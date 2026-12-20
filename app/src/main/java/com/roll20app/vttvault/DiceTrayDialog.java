package com.roll20app.vttvault;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class DiceTrayDialog {

    private static final int MAX_HISTORY = 25;

    private final Context context;
    private final Random random = new Random();
    private final List<String> history = new ArrayList<>();
    private String rollMode = "normal";
    private Dialog dialog;
    private TextView logTextView;
    /** Historique replié par défaut : seul le dernier jet est affiché (anti-surcharge). */
    private boolean historyExpanded = false;
    private android.widget.Button historyToggle;
    private ScrollView logScrollView;

    public DiceTrayDialog(Context context) {
        this.context = context;
    }

    /** Résultat d'un jet de d20. */
    public static final class RollResult {
        public final int natural;
        public final int total;
        public final boolean autoFail;

        RollResult(int natural, int total, boolean autoFail) {
            this.natural = natural;
            this.total = total;
            this.autoFail = autoFail;
        }
    }

    public void rollD20WithMod(String label, int mod) {
        rollD20(label, mod, null);
    }

    /**
     * Jet de 1d20 + mod. Le mode du lanceur (normal / av. / désav.) se combine avec les effets des
     * conditions ({@code adjust}) : avantage et désavantage s'annulent ; l'échec automatique
     * (Paralysé, Étourdi…) est affiché sans lancer.
     */
    public RollResult rollD20(String label, int mod, RulesEngine.RollAdjust adjust) {
        return rollD20(label, mod, adjust, 20);
    }

    /** Comme {@link #rollD20(String, int, RulesEngine.RollAdjust)} avec un seuil de critique (19 Champion…). */
    public RollResult rollD20(String label, int mod, RulesEngine.RollAdjust adjust, int critThreshold) {
        int critAt = Math.max(2, Math.min(20, critThreshold));
        String reasons = adjust != null && !adjust.reasons.isEmpty() ? "  [" + String.join(", ", adjust.reasons) + "]" : "";
        if (adjust != null && adjust.autoFail) {
            history.add(0, "• " + label + " : ÉCHEC AUTOMATIQUE" + reasons);
            trimHistory();
            show();
            return new RollResult(0, Integer.MIN_VALUE, true);
        }
        boolean adv = "adv".equals(rollMode) || (adjust != null && adjust.advantage);
        boolean dis = "dis".equals(rollMode) || (adjust != null && adjust.disadvantage);
        int mode = RulesEngine.resolveMode(adv, dis);
        int r1 = random.nextInt(20) + 1;
        int r2 = random.nextInt(20) + 1;
        int chosen = r1;
        String detail = String.valueOf(r1);
        if (mode > 0) {
            chosen = Math.max(r1, r2);
            detail = "av. max(" + r1 + ", " + r2 + ")";
        } else if (mode < 0) {
            chosen = Math.min(r1, r2);
            detail = "désav. min(" + r1 + ", " + r2 + ")";
        }
        int total = chosen + mod;
        String crit = chosen >= critAt ? "  🎯 CRITIQUE !" + (critAt < 20 ? " (" + critAt + "-20)" : "")
                : (chosen == 1 ? "  💀 ÉCHEC CRITIQUE" : "");
        String line = "• " + label + " : " + total + " (" + detail + " " + CharacterSheet.formatSigned(mod) + ")" + crit + reasons;
        history.add(0, line);
        trimHistory();
        show();
        return new RollResult(chosen, total, false);
    }

    /** Jet contextuel sans effet de condition (voir la surcharge avec {@link RulesEngine.RollAdjust}). */
    public int showContextualRoll(String label, String diceExpression, RulesEngine.RollMode rollMode, int critThreshold) {
        return showContextualRoll(label, diceExpression, rollMode, critThreshold, null);
    }

    /**
     * Jet contextuel à partir d'une expression (« 1d20+5 », « 8d6 », « 2d6 + 1d4 - 1 »).
     * Le mode (normal / avantage / désavantage) ne s'applique qu'à un d20 unique ; il se combine
     * avec le mode du lanceur et les conditions. Un d20 naturel >= {@code critThreshold} est un critique.
     * @return total, ou {@link Integer#MIN_VALUE} si l'expression est illisible ou l'échec automatique
     */
    public int showContextualRoll(String label, String diceExpression, RulesEngine.RollMode rollMode,
                                  int critThreshold, RulesEngine.RollAdjust adjust) {
        String safeLabel = label != null ? label : "Jet";
        RulesEngine.DiceExpression ex = RulesEngine.parseDiceExpression(diceExpression);
        if (ex == null) {
            history.add(0, "• " + safeLabel + " : expression illisible « " + diceExpression + " »");
            trimHistory();
            show();
            return Integer.MIN_VALUE;
        }
        String reasons = adjust != null && !adjust.reasons.isEmpty() ? "  [" + String.join(", ", adjust.reasons) + "]" : "";
        if (adjust != null && adjust.autoFail && ex.hasD20()) {
            history.add(0, "• " + safeLabel + " : ÉCHEC AUTOMATIQUE" + reasons);
            trimHistory();
            show();
            return Integer.MIN_VALUE;
        }
        boolean adv = rollMode == RulesEngine.RollMode.ADVANTAGE || "adv".equals(this.rollMode) || (adjust != null && adjust.advantage);
        boolean dis = rollMode == RulesEngine.RollMode.DISADVANTAGE || "dis".equals(this.rollMode) || (adjust != null && adjust.disadvantage);
        int mode = RulesEngine.resolveMode(adv, dis);
        int critAt = Math.max(2, Math.min(20, critThreshold));
        RulesEngine.ExpressionRoll res = RulesEngine.rollExpression(ex, mode, critAt, random);
        int total = res.total;
        List<String> parts = res.parts;
        String flag = res.critical ? "  🎯 CRITIQUE !" + (critAt < 20 ? " (" + critAt + "-20)" : "")
                : (res.fumble ? "  💀 ÉCHEC CRITIQUE" : "");
        history.add(0, "• " + safeLabel + " : " + total + " (" + ex + (parts.isEmpty() ? "" : " : [" + String.join(", ", parts) + "]")
                + ")" + flag + reasons);
        trimHistory();
        show();
        return total;
    }

    /** Lance {@code count}d{@code sides} + bonus (dégâts, soins, dés de sort), affiche et retourne le total. */
    public int rollDice(String label, int count, int sides, int bonus) {
        int n = Math.max(1, Math.min(100, count));
        int s = Math.max(2, sides);
        int sum = 0;
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int r = random.nextInt(s) + 1;
            sum += r;
            if (n <= 12) parts.add(String.valueOf(r));
        }
        int total = sum + bonus;
        String detail = n + "d" + s + (bonus != 0 ? " " + CharacterSheet.formatSigned(bonus) : "")
                + (parts.isEmpty() ? "" : " : [" + String.join(", ", parts) + "]");
        history.add(0, "• " + label + " : " + total + " (" + detail + ")");
        trimHistory();
        show();
        return total;
    }

    /** Lance un dé sans ouvrir le lanceur (ex. dés de vie pendant un repos court). */
    public int rollSilently(int sides) {
        return random.nextInt(Math.max(2, sides)) + 1;
    }

    /** Ajoute une ligne à l'historique (borné à {@link #MAX_HISTORY}) sans ouvrir le lanceur. */
    public void record(String line) {
        if (line == null || line.trim().isEmpty()) return;
        history.add(0, "• " + line.trim());
        trimHistory();
        refreshLog();
    }

    /** Copie de l'historique (le plus récent en premier). */
    public List<String> getHistory() {
        return new ArrayList<>(history);
    }

    public void quickRoll(int sides) {
        if (sides <= 0) return;
        int res = random.nextInt(sides) + 1;
        history.add(0, "• d" + sides + " : " + res);
        trimHistory();
        refreshLog();
    }

    private void trimHistory() {
        while (history.size() > MAX_HISTORY) {
            history.remove(history.size() - 1);
        }
    }

    /** Faux si le contexte est une Activity en cours de fermeture/destruction (évite BadTokenException). */
    private boolean isHostAlive() {
        if (context instanceof Activity) {
            Activity a = (Activity) context;
            return !a.isFinishing() && !a.isDestroyed();
        }
        return context != null;
    }

    /** Ferme le lanceur sans risque (à appeler depuis onDestroy de l'Activity hôte). */
    public void dismiss() {
        if (dialog != null && dialog.isShowing()) {
            try {
                dialog.dismiss();
            } catch (IllegalArgumentException ignored) {
                // Fenêtre déjà détachée.
            }
        }
        dialog = null;
        logTextView = null;
    }

    public void show() {
        if (!isHostAlive()) return;
        if (dialog != null && dialog.isShowing()) {
            refreshLog();
            return;
        }

        dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(R20UiFactory.dp(context, 14), R20UiFactory.dp(context, 14),
            R20UiFactory.dp(context, 14), R20UiFactory.dp(context, 14));
        root.setBackground(R20UiFactory.roundedBox(context, 0xFF18181B, 0xFF3F3F46, 1, 14));

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(context);
        title.setText("🎲 LANCEUR DE DÉS");
        title.setTextColor(0xFFF87171);
        title.setTextSize(13f);
        title.setTypeface(null, Typeface.BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button btnClose = R20UiFactory.createPillButton(context, "✕", 0xFF27272A, Color.WHITE, 0xFF3F3F46);
        btnClose.setOnClickListener(v -> dismiss());
        header.addView(btnClose);
        root.addView(header);

        LinearLayout modeRow = new LinearLayout(context);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        modeRow.setPadding(0, R20UiFactory.dp(context, 8), 0, R20UiFactory.dp(context, 8));

        Button bNorm = R20UiFactory.createPillButton(context, "Normal",
            "normal".equals(rollMode) ? R20UiFactory.COLOR_R20_RED : 0xFF27272A, Color.WHITE, 0xFF52525B);
        Button bAdv = R20UiFactory.createPillButton(context, "Av.",
            "adv".equals(rollMode) ? R20UiFactory.COLOR_R20_RED : 0xFF27272A, Color.WHITE, 0xFF52525B);
        Button bDis = R20UiFactory.createPillButton(context, "Désav.",
            "dis".equals(rollMode) ? R20UiFactory.COLOR_R20_RED : 0xFF27272A, Color.WHITE, 0xFF52525B);

        bNorm.setOnClickListener(v -> updateMode("normal", bNorm, bAdv, bDis));
        bAdv.setOnClickListener(v -> updateMode("adv", bNorm, bAdv, bDis));
        bDis.setOnClickListener(v -> updateMode("dis", bNorm, bAdv, bDis));

        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mLp.setMargins(R20UiFactory.dp(context, 2), 0, R20UiFactory.dp(context, 2), 0);
        modeRow.addView(bNorm, mLp);
        modeRow.addView(bAdv, mLp);
        modeRow.addView(bDis, mLp);
        root.addView(modeRow);

        GridLayout diceGrid = new GridLayout(context);
        diceGrid.setColumnCount(4);
        int[] sides = {20, 12, 10, 8, 6, 4, 100};
        for (int s : sides) {
            Button db = R20UiFactory.createPillButton(context, "d" + s, 0xFF27272A, Color.WHITE, 0xFF3F3F46);
            db.setOnClickListener(v -> quickRoll(s));
            GridLayout.LayoutParams gLp = new GridLayout.LayoutParams();
            gLp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            gLp.width = 0;
            gLp.setMargins(R20UiFactory.dp(context, 2), R20UiFactory.dp(context, 2),
                R20UiFactory.dp(context, 2), R20UiFactory.dp(context, 2));
            diceGrid.addView(db, gLp);
        }
        root.addView(diceGrid);

        ScrollView logScroll = new ScrollView(context);
        logScrollView = logScroll;
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scLp.topMargin = R20UiFactory.dp(context, 8);

        logTextView = new TextView(context);
        logTextView.setTextColor(0xFFE4E4E7);
        logTextView.setTextSize(12.5f);
        logScroll.addView(logTextView);
        root.addView(logScroll, scLp);

        historyToggle = R20UiFactory.createPillButton(context, "", 0xFF27272A, 0xFFA1A1AA, 0xFF3F3F46);
        historyToggle.setMinimumHeight(R20UiFactory.dp(context, 44));
        historyToggle.setMinHeight(R20UiFactory.dp(context, 44));
        historyToggle.setOnClickListener(v -> {
            historyExpanded = !historyExpanded;
            refreshLog();
        });
        LinearLayout.LayoutParams htLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        htLp.topMargin = R20UiFactory.dp(context, 4);
        root.addView(historyToggle, htLp);

        refreshLog();
        dialog.setContentView(root);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout(
                (int) (context.getResources().getDisplayMetrics().widthPixels * 0.92),
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }
        if (isHostAlive()) {
            dialog.show();
        }
    }

    private void updateMode(String mode, Button bNorm, Button bAdv, Button bDis) {
        rollMode = mode;
        bNorm.setBackground(R20UiFactory.roundedBox(context,
            "normal".equals(mode) ? R20UiFactory.COLOR_R20_RED : 0xFF27272A, 0xFF52525B, 1, 8));
        bAdv.setBackground(R20UiFactory.roundedBox(context,
            "adv".equals(mode) ? R20UiFactory.COLOR_R20_RED : 0xFF27272A, 0xFF52525B, 1, 8));
        bDis.setBackground(R20UiFactory.roundedBox(context,
            "dis".equals(mode) ? R20UiFactory.COLOR_R20_RED : 0xFF27272A, 0xFF52525B, 1, 8));
    }

    private void refreshLog() {
        if (logTextView == null) return;
        if (history.isEmpty()) {
            logTextView.setText("Touchez une caractéristique, compétence, sauvegarde ou attaque sur la fiche pour lancer.");
        } else if (historyExpanded) {
            logTextView.setText(String.join("\n\n", history));
        } else {
            logTextView.setText(history.get(0));
        }
        if (logScrollView != null) {
            ViewGroup.LayoutParams lp = logScrollView.getLayoutParams();
            if (lp != null) {
                lp.height = historyExpanded && history.size() > 1
                        ? R20UiFactory.dp(context, 200) : ViewGroup.LayoutParams.WRAP_CONTENT;
                logScrollView.setLayoutParams(lp);
            }
        }
        if (historyToggle != null) {
            int older = Math.max(0, history.size() - 1);
            historyToggle.setVisibility(older > 0 ? android.view.View.VISIBLE : android.view.View.GONE);
            historyToggle.setText(historyExpanded ? "▴ Masquer l'historique" : "▾ Historique (" + older + " jet(s) précédent(s))");
        }
    }
}
