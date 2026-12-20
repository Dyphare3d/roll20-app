package com.roll20app.vttvault;

import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Mode Combat / HUD minimal : un seul écran avec l'essentiel en partie — PV et PV temporaires,
 * CA, initiative, concentration (avec le DD du jet de sauvegarde), jets contre la mort et
 * actions clés. Pas de malus listés ici : ils restent dans l'onglet Conditions.
 */
final class CombatHudController {

    static final String TAB = "hud";

    private final MainActivity a;
    View hudSection;
    TextView tvName, tvHp, tvTemp, tvAc, tvInit, tvSpeed, tvConcentration, tvConcentrationDc, tvDeath;
    Button btnEndConcentration, btnUndo;
    LinearLayout deathCard;
    final Button[] successBoxes = new Button[3];
    final Button[] failBoxes = new Button[3];

    CombatHudController(MainActivity a) {
        this.a = a;
    }

    private int dp(int v) {
        return R20UiFactory.dp(a, v);
    }

    View buildHudSection() {
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setContentDescription("HUD de combat");

        // En-tête : titre + sortie du mode
        LinearLayout top = new LinearLayout(a);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(a);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView mode = label("⚔️ MODE COMBAT", 11f, Parchment.ACCENT, true);
        mode.setLetterSpacing(0.08f);
        titles.addView(mode);
        tvName = label("", 20f, Parchment.INK, false);
        Parchment.serif(tvName);
        titles.addView(tvName);
        top.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button exit = pill("📋 Fiche complète", Parchment.SURFACE, Parchment.INK, Parchment.BORDER);
        exit.setContentDescription("Quitter le mode combat");
        exit.setOnClickListener(v -> a.setPlayMode(PlayMode.STANDARD));
        top.addView(exit);
        col.addView(top, margins(0, 0, 0, 10));

        // PV
        LinearLayout hpCard = card();
        hpCard.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView hpTitle = label("POINTS DE VIE", 11f, Parchment.MUTED, true);
        hpTitle.setGravity(Gravity.CENTER);
        hpCard.addView(hpTitle);
        tvHp = label("", 44f, Parchment.INK, false);
        Parchment.serif(tvHp);
        Parchment.tabular(tvHp);
        tvHp.setGravity(Gravity.CENTER);
        hpCard.addView(tvHp);
        tvTemp = label("", 13f, Parchment.INFO_INK, true);
        tvTemp.setGravity(Gravity.CENTER);
        hpCard.addView(tvTemp);
        java.util.List<View> hpButtons = java.util.Arrays.asList(
                action("💥 Dégâts", "dmg"), action("💚 Soins", "heal"), action("🛡 PV temp.", "temp"));
        int cols = ResponsiveLayout.quickActionColumns(ResponsiveLayout.widthDp(a), ResponsiveLayout.fontScale(a)) >= 4 ? 3 : 2;
        LinearLayout hpActions = ResponsiveLayout.grid(a, hpButtons, cols, 6);
        btnUndo = CombatTabController.undoButton(a);
        ((LinearLayout) hpActions.getChildAt(hpActions.getChildCount() - 1)).addView(btnUndo);
        hpCard.addView(hpActions, margins(0, 8, 0, 0));
        col.addView(hpCard, margins(0, 0, 0, 10));

        // CA / Initiative / Vitesse
        LinearLayout stats = row();
        tvAc = statCard(stats, "CA");
        tvInit = statCard(stats, "Initiative 🎲");
        ((View) tvInit.getParent()).setOnClickListener(v -> {
            if (a.currentCharacter != null) {
                a.rollCheck("Initiative", CharacterSheet.getAbilityMod(a.currentCharacter.getAbility("dex")),
                        RulesEngine.RollKind.INITIATIVE, "dex");
            }
        });
        tvSpeed = statCard(stats, "Vitesse");
        col.addView(stats, margins(0, 0, 0, 10));

        // Concentration
        LinearLayout concCard = card();
        tvConcentration = label("", 15f, Parchment.INK, true);
        concCard.addView(tvConcentration);
        tvConcentrationDc = label("", 12.5f, Parchment.MUTED, false);
        concCard.addView(tvConcentrationDc);
        LinearLayout concActions = row();
        Button choose = pill("🧠 Choisir…", Parchment.SURFACE, Parchment.INK, Parchment.BORDER);
        choose.setOnClickListener(v -> EffectsDialogs.showEffectsPanel(a, a.currentCharacter, a::refreshAfterSession));
        concActions.addView(choose, weight());
        btnEndConcentration = pill("Terminer", Parchment.ACCENT_TINT, Parchment.ACCENT_INK, Parchment.ACCENT_SOFT);
        btnEndConcentration.setOnClickListener(v -> {
            if (a.currentCharacter == null) return;
            a.currentCharacter.breakConcentration("fin manuelle (HUD)");
            a.refreshAfterSession();
        });
        concActions.addView(btnEndConcentration, weight());
        concCard.addView(concActions, margins(0, 6, 0, 0));
        col.addView(concCard, margins(0, 0, 0, 10));

        // Jets contre la mort
        deathCard = card();
        tvDeath = label("💀 JETS CONTRE LA MORT", 11f, Parchment.MUTED, true);
        deathCard.addView(tvDeath);
        deathCard.addView(deathRow("Succès", successBoxes, true), margins(0, 4, 0, 0));
        deathCard.addView(deathRow("Échecs", failBoxes, false), margins(0, 4, 0, 0));
        Button roll = pill("🎲 Jet contre la mort", Parchment.ACCENT_TINT, Parchment.ACCENT_INK, Parchment.ACCENT_SOFT);
        roll.setOnClickListener(v -> ExtensionDialogs.showDeathSaves(a, a.currentCharacter, a.diceTray, a::refreshAfterSession));
        deathCard.addView(roll, margins(0, 6, 0, 0));
        col.addView(deathCard, margins(0, 0, 0, 10));

        // Actions clés
        LinearLayout keys = card();
        keys.addView(label("ACTIONS CLÉS", 11f, Parchment.MUTED, true));
        LinearLayout k1 = row();
        Button dice = pill("🎲 Dés", Parchment.SURFACE, Parchment.INK, Parchment.BORDER);
        dice.setOnClickListener(v -> a.diceTray.show());
        k1.addView(dice, weight());
        if (a.uiOptions.isEnabled(UiOptions.Flag.INITIATIVE)) {
            Button init = pill("⚔️ Initiative", Parchment.SURFACE, Parchment.INK, Parchment.BORDER);
            init.setOnClickListener(v -> ExtensionDialogs.showInitiativeTracker(a, a.currentCharacter, a.diceTray, a::refreshAfterSession));
            k1.addView(init, weight());
        }
        keys.addView(k1, margins(0, 6, 0, 0));
        LinearLayout k2 = row();
        Button shortRest = pill("☕ Repos court", Parchment.SURFACE, Parchment.INK, Parchment.BORDER);
        shortRest.setOnClickListener(v -> SessionDialogs.showShortRest(a, a.currentCharacter, a.diceTray, a::refreshAfterSession));
        k2.addView(shortRest, weight());
        Button longRest = pill("🏕️ Repos long", Parchment.SURFACE, Parchment.INK, Parchment.BORDER);
        longRest.setOnClickListener(v -> a.performLongRest());
        k2.addView(longRest, weight());
        keys.addView(k2, margins(0, 6, 0, 0));
        col.addView(keys, margins(0, 0, 0, 10));

        hudSection = col;
        return col;
    }

    void refresh() {
        CharacterSheet c = a.currentCharacter;
        if (c == null || hudSection == null) return;
        tvName.setText(c.name);
        tvHp.setText(c.hpCurrent + " / " + c.hpMax);
        tvHp.setTextColor(c.hpCurrent <= 0 ? Parchment.ACCENT : Parchment.INK);
        tvTemp.setText(c.hpTemp > 0 ? "+" + c.hpTemp + " PV temporaires" : "Aucun PV temporaire");
        tvTemp.setTextColor(c.hpTemp > 0 ? Parchment.INFO_INK : Parchment.HINT);
        tvAc.setText(String.valueOf(c.ac));
        tvInit.setText(CharacterSheet.formatSigned(CharacterSheet.getAbilityMod(c.getAbility("dex"))));
        String speed = RulesEngine.speedWithExhaustion(c.speed, c.exhaustionLevel);
        tvSpeed.setText(speed.isEmpty() ? "—" : speed);
        btnUndo.setVisibility(a.hpHistory.canUndo() ? View.VISIBLE : View.GONE);
        tvConcentration.setText(SheetSummary.hudConcentrationLine(c.concentrationSpell));
        tvConcentration.setTextColor(c.isConcentrating() ? Parchment.MAGIC_INK : Parchment.MUTED);
        tvConcentrationDc.setText(SheetSummary.concentrationDcHint(c.isConcentrating()));
        btnEndConcentration.setVisibility(c.isConcentrating() ? View.VISIBLE : View.GONE);
        boolean down = c.hpCurrent <= 0;
        deathCard.setBackground(R20UiFactory.roundedBox(a, Parchment.CARD, down ? Parchment.ACCENT : Parchment.BORDER, down ? 2 : 1, Parchment.RADIUS_DP));
        tvDeath.setTextColor(down ? Parchment.ACCENT : Parchment.MUTED);
        for (int i = 0; i < 3; i++) {
            styleBox(successBoxes[i], c.deathSuccess[i], true);
            styleBox(failBoxes[i], c.deathFail[i], false);
        }
    }

    // --------------------------------------------------------------------------------------

    private LinearLayout deathRow(String title, Button[] boxes, boolean success) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = label(title, 13f, Parchment.INK, true);
        r.addView(t, new LinearLayout.LayoutParams(dp(80), ViewGroup.LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            Button b = new Button(a);
            b.setAllCaps(false);
            b.setMinWidth(dp(Parchment.TOUCH_DP));
            b.setMinimumWidth(dp(Parchment.TOUCH_DP));
            b.setMinHeight(dp(Parchment.TOUCH_DP));
            b.setMinimumHeight(dp(Parchment.TOUCH_DP));
            b.setContentDescription(title + " " + (i + 1));
            b.setOnClickListener(v -> {
                CharacterSheet c = a.currentCharacter;
                if (c == null) return;
                boolean[] arr = success ? c.deathSuccess : c.deathFail;
                arr[idx] = !arr[idx];
                a.refreshAfterSession();
            });
            boxes[i] = b;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(Parchment.TOUCH_DP), dp(Parchment.TOUCH_DP));
            lp.setMargins(0, 0, dp(8), 0);
            r.addView(b, lp);
        }
        return r;
    }

    private void styleBox(Button b, boolean checked, boolean success) {
        int on = success ? Parchment.GREEN : Parchment.ACCENT;
        b.setText(checked ? (success ? "✓" : "✕") : "");
        b.setTextColor(Color.WHITE);
        b.setTypeface(null, Typeface.BOLD);
        b.setBackground(R20UiFactory.roundedBox(a, checked ? on : Parchment.SURFACE, checked ? on : Parchment.BORDER, 1, 8));
    }

    private Button action(String text, String key) {
        Button b = pill(text, Parchment.SURFACE, Parchment.INK, Parchment.BORDER);
        b.setOnClickListener(v -> a.combatTab.runQuickAction(key));
        return b;
    }

    private TextView statCard(LinearLayout parent, String title) {
        LinearLayout box = card();
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setMinimumHeight(dp(Parchment.TOUCH_DP + 24));
        TextView t = label(title, 11.5f, Parchment.MUTED, true);
        ResponsiveLayout.captionText(t, 11.5f);
        t.setGravity(Gravity.CENTER);
        box.addView(t);
        TextView v = label("", 24f, Parchment.INK, false);
        Parchment.serif(v);
        Parchment.tabular(v);
        v.setGravity(Gravity.CENTER);
        box.addView(v);
        LinearLayout.LayoutParams lp = weight();
        parent.addView(box, lp);
        return v;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        c.setBackground(R20UiFactory.roundedBox(a, Parchment.CARD, Parchment.BORDER, 1, Parchment.RADIUS_DP));
        return c;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.HORIZONTAL);
        return r;
    }

    private Button pill(String text, int fill, int textColor, int stroke) {
        Button b = R20UiFactory.createPillButton(a, text, fill, textColor, stroke);
        b.setMinHeight(dp(Parchment.TOUCH_DP));
        b.setMinimumHeight(dp(Parchment.TOUCH_DP));
        return b;
    }

    private TextView label(String text, float sp, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(text);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    private LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(3), 0, dp(3), 0);
        return lp;
    }

    private LinearLayout.LayoutParams margins(int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(l), dp(t), dp(r), dp(b));
        return lp;
    }
}
