package com.roll20app.vttvault;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.Consumer;

public final class R20UiFactory {

    /** Bouton texte discret pour replier / déplier une longue liste (cible tactile ≥ 48 dp). */
    public static Button createFoldToggle(Context ctx, String label, Runnable onClick) {
        Button b = new Button(ctx);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(12.5f);
        b.setTypeface(null, Typeface.BOLD);
        b.setTextColor(COLOR_R20_RED);
        b.setBackground(roundedBox(ctx, Parchment.ACCENT_TINT, Parchment.ACCENT_SOFT, 1, Parchment.RADIUS_DP));
        b.setMinHeight(dp(ctx, DisplayProfile.MIN_TOUCH_DP));
        b.setMinimumHeight(dp(ctx, DisplayProfile.MIN_TOUCH_DP));
        b.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ctx, 4);
        lp.bottomMargin = dp(ctx, 4);
        b.setLayoutParams(lp);
        return b;
    }

    // Noms historiques conservés : valeurs du thème « Parchemin moderne » (voir {@link Parchment}).
    public static int COLOR_BG_DARK = Parchment.BG;
    public static int COLOR_HEADER_DARK = Parchment.BG;
    public static int COLOR_PAPER = Parchment.BG;
    public static int COLOR_CARD = Parchment.CARD;
    public static int COLOR_R20_RED = Parchment.ACCENT;
    public static int COLOR_R20_RED_DARK = Parchment.ACCENT_DARK;
    public static int COLOR_R20_RED_TINT = Parchment.ACCENT_TINT;
    public static int COLOR_INK = Parchment.INK;
    public static int COLOR_MUTED = Parchment.MUTED;
    public static int COLOR_BORDER = Parchment.BORDER;
    public static int COLOR_BORDER_LIGHT = Parchment.BORDER_SOFT;

    /** Relit la palette active ({@link Parchment#apply(boolean)}) : thème clair ou sombre. */
    static void syncPalette() {
        COLOR_BG_DARK = Parchment.BG;
        COLOR_HEADER_DARK = Parchment.BG;
        COLOR_PAPER = Parchment.BG;
        COLOR_CARD = Parchment.CARD;
        COLOR_R20_RED = Parchment.ACCENT;
        COLOR_R20_RED_DARK = Parchment.ACCENT_DARK;
        COLOR_R20_RED_TINT = Parchment.ACCENT_TINT;
        COLOR_INK = Parchment.INK;
        COLOR_MUTED = Parchment.MUTED;
        COLOR_BORDER = Parchment.BORDER;
        COLOR_BORDER_LIGHT = Parchment.BORDER_SOFT;
    }

    /** Zone tactile minimale des boutons (dp) imposée par le profil d'affichage (0 = aucune). */
    public static volatile int minTouchTargetDp = 0;

    private R20UiFactory() {}

    public static int dp(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable roundedBox(Context ctx, int fillColor, int strokeColor, int strokeDp, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        if (strokeDp > 0) {
            gd.setStroke(dp(ctx, strokeDp), strokeColor);
        }
        gd.setCornerRadius(dp(ctx, radiusDp));
        return gd;
    }

    public static GradientDrawable shieldDrawable(Context ctx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(COLOR_CARD);
        gd.setStroke(dp(ctx, 2), Parchment.ACCENT_SOFT);
        float top = dp(ctx, 12);
        float bottom = dp(ctx, 26);
        gd.setCornerRadii(new float[]{top, top, top, top, bottom, bottom, bottom, bottom});
        return gd;
    }

    public static LinearLayout createR20SheetContainer(Context ctx) {
        LinearLayout sheet = new LinearLayout(ctx);
        sheet.setOrientation(LinearLayout.VERTICAL);
        // Plus de « feuille » encadrée : les cartes reposent directement sur le parchemin.
        sheet.setPadding(0, 0, 0, dp(ctx, 88)); // place pour le bouton flottant d20
        return sheet;
    }

    public static LinearLayout createR20Box(Context ctx) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(ctx, 14), dp(ctx, 12), dp(ctx, 14), dp(ctx, 10));
        box.setBackground(roundedBox(ctx, Parchment.CARD, Parchment.BORDER, 1, Parchment.RADIUS_DP));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 12);
        box.setLayoutParams(lp);
        return box;
    }

    public static void addBoxFooterTitle(Context ctx, ViewGroup parent, String title) {
        View divider = new View(ctx);
        divider.setBackgroundColor(COLOR_BORDER_LIGHT);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1));
        divLp.topMargin = dp(ctx, 5);
        divLp.bottomMargin = dp(ctx, 3);
        parent.addView(divider, divLp);

        TextView tv = new TextView(ctx);
        tv.setText(title != null ? title.toUpperCase(java.util.Locale.ROOT) : "");
        ResponsiveLayout.captionText(tv, 10f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(Parchment.MUTED);
        tv.setGravity(Gravity.CENTER);
        tv.setLetterSpacing(0.05f);
        parent.addView(tv);
    }

    /** Champ en mode édition (cadre) ou lecture (texte nu) : réappliqué à chaque bascule. */
    public static void styleInputForMode(Context ctx, EditText ed, boolean editMode) {
        Object tag = ed.getTag(R.id.tag_input_style);
        if (tag == null) {
            // Champs créés ailleurs (dialogues, cartes) : seul l'état activé change.
            if (ed.isEnabled() != editMode) ed.setEnabled(editMode);
            return;
        }
        String wanted = editMode ? "r20:edit" : "r20:read";
        // Déjà dans le bon état : rien à refaire (évite ~150 nouveaux fonds et relayouts par liaison).
        if (wanted.equals(tag) && ed.isEnabled() == editMode) return;
        ed.setTag(R.id.tag_input_style, wanted);
        ed.setBackground(roundedBox(ctx, editMode ? Parchment.CARD : Color.TRANSPARENT,
                editMode ? Parchment.BORDER : Color.TRANSPARENT, editMode ? 1 : 0, 8));
        ed.setEnabled(editMode);
    }

    public static EditText createR20Input(Context ctx, String hint, int inputType, boolean editMode, Consumer<String> onChanged) {
        EditText ed = new EditText(ctx);
        ed.setTag(R.id.tag_input_style, "r20:new");
        ed.setHint(hint);
        ed.setHintTextColor(Parchment.HINT);
        Parchment.tabular(ed);
        ed.setInputType(inputType);
        ed.setTextColor(COLOR_INK);
        ed.setTextSize(13.5f);
        ed.setPadding(dp(ctx, 4), dp(ctx, 4), dp(ctx, 4), dp(ctx, 4));
        styleInputForMode(ctx, ed, editMode);
        ed.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (onChanged != null) onChanged.accept(s.toString());
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        return ed;
    }

    public static FrameLayout createAbilityCard(
        Context ctx,
        String label,
        int score,
        int mod,
        boolean editMode,
        Consumer<Integer> onScoreChanged,
        Runnable onRollClicked,
        EditText[] outScoreInput,
        TextView[] outModBadge
    ) {
        // Carte d'attribut « parchemin » : abréviation, score en serif, modificateur mis en avant.
        FrameLayout wrapper = new FrameLayout(ctx);
        wrapper.setPadding(0, 0, 0, dp(ctx, 8));

        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(ctx, 4), dp(ctx, 10), dp(ctx, 4), dp(ctx, 10));
        card.setBackground(roundedBox(ctx, Parchment.CARD, Parchment.ATTRIBUTE_BORDER, 1, Parchment.RADIUS_DP));
        card.setOnClickListener(v -> { if (onRollClicked != null) onRollClicked.run(); });

        TextView lbl = new TextView(ctx);
        lbl.setText(abilityAbbreviation(label));
        lbl.setTextSize(12f);
        lbl.setTypeface(null, Typeface.BOLD);
        lbl.setTextColor(Parchment.INK);
        lbl.setGravity(Gravity.CENTER);
        lbl.setLetterSpacing(0.04f);
        lbl.setContentDescription(label);
        lbl.setOnClickListener(v -> { if (onRollClicked != null) onRollClicked.run(); });
        card.addView(lbl);

        EditText scoreEd = new EditText(ctx);
        scoreEd.setText(String.valueOf(score));
        scoreEd.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        scoreEd.setGravity(Gravity.CENTER);
        scoreEd.setTextSize(24f);
        Parchment.serif(scoreEd);
        Parchment.tabular(scoreEd);
        scoreEd.setTextColor(Parchment.INK);
        scoreEd.setBackgroundColor(Color.TRANSPARENT);
        scoreEd.setPadding(0, 0, 0, 0);
        scoreEd.setEnabled(editMode);
        scoreEd.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                try {
                    int val = Integer.parseInt(s.toString().trim());
                    if (onScoreChanged != null) onScoreChanged.accept(val);
                } catch (NumberFormatException ignored) {}
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        card.addView(scoreEd);
        if (outScoreInput != null && outScoreInput.length > 0) outScoreInput[0] = scoreEd;

        TextView modTv = new TextView(ctx);
        modTv.setText(CharacterSheet.formatSigned(mod));
        modTv.setTextSize(13f);
        modTv.setTypeface(null, Typeface.BOLD);
        Parchment.tabular(modTv);
        modTv.setTextColor(Parchment.modifierColor(mod));
        modTv.setGravity(Gravity.CENTER);
        modTv.setContentDescription("Modificateur " + label + " (toucher pour lancer)");
        modTv.setOnClickListener(v -> { if (onRollClicked != null) onRollClicked.run(); });
        card.addView(modTv);
        if (outModBadge != null && outModBadge.length > 0) outModBadge[0] = modTv;

        wrapper.addView(card, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrapper;
    }

    /** « FORCE » -> « FOR », « DEXTÉRITÉ » -> « DEX »… (libellé inchangé s'il est déjà court). */
    public static String abilityAbbreviation(String label) {
        if (label == null) return "";
        String l = label.trim().toUpperCase(java.util.Locale.ROOT);
        if (l.startsWith("FOR")) return "FOR";
        if (l.startsWith("DEX")) return "DEX";
        if (l.startsWith("CON")) return "CON";
        if (l.startsWith("INT")) return "INT";
        if (l.startsWith("SAG")) return "SAG";
        if (l.startsWith("CHA")) return "CHA";
        return l;
    }

    public static Button createPillButton(Context ctx, String text, int fillColor, int textColor, int strokeColor) {
        Button btn = new Button(ctx);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setTextSize(11.5f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setTextColor(textColor);
        btn.setBackground(roundedBox(ctx, fillColor, strokeColor, 1, Parchment.RADIUS_DP));
        btn.setPadding(dp(ctx, 10), dp(ctx, 6), dp(ctx, 10), dp(ctx, 6));
        int minTouch = minTouchTargetDp > 0 ? dp(ctx, minTouchTargetDp) : 0;
        btn.setMinimumHeight(minTouch);
        btn.setMinHeight(minTouch);
        btn.setMinimumWidth(minTouch);
        btn.setMinWidth(minTouch);
        return btn;
    }

    public static Button createDashedAddButton(Context ctx, String text, int color) {
        Button btn = new Button(ctx);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setTextSize(11.5f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setTextColor(color);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.TRANSPARENT);
        gd.setStroke(dp(ctx, 1), color, dp(ctx, 4), dp(ctx, 3));
        gd.setCornerRadius(dp(ctx, Parchment.RADIUS_DP));
        btn.setBackground(gd);
        btn.setPadding(dp(ctx, 8), dp(ctx, 6), dp(ctx, 8), dp(ctx, 6));
        btn.setMinimumHeight(0);
        btn.setMinHeight(0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ctx, 6);
        btn.setLayoutParams(lp);
        return btn;
    }
}
