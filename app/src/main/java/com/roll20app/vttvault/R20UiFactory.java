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
        b.setBackground(roundedBox(ctx, 0xFFFFF7F7, 0xFFFCA5A5, 1, 8));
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

    public static final int COLOR_BG_DARK = 0xFF09090B;
    public static final int COLOR_HEADER_DARK = 0xFF18181B;
    public static final int COLOR_PAPER = 0xFFFAF9F6;
    public static final int COLOR_CARD = 0xFFFFFFFF;
    public static final int COLOR_R20_RED = 0xFF991B1B;
    public static final int COLOR_R20_RED_DARK = 0xFF7F1D1D;
    public static final int COLOR_R20_RED_TINT = 0xFFFEF2F2;
    public static final int COLOR_INK = 0xFF18181B;
    public static final int COLOR_MUTED = 0xFF52525B;
    public static final int COLOR_BORDER = 0xFF3F3F46;
    public static final int COLOR_BORDER_LIGHT = 0xFFD4D4D8;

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
        gd.setStroke(dp(ctx, 2), 0xFF27272A);
        float top = dp(ctx, 12);
        float bottom = dp(ctx, 26);
        gd.setCornerRadii(new float[]{top, top, top, top, bottom, bottom, bottom, bottom});
        return gd;
    }

    public static LinearLayout createR20SheetContainer(Context ctx) {
        LinearLayout sheet = new LinearLayout(ctx);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(ctx, 12), dp(ctx, 12), dp(ctx, 12), dp(ctx, 16));
        sheet.setBackground(roundedBox(ctx, COLOR_PAPER, 0xFF27272A, 2, 14));
        return sheet;
    }

    public static LinearLayout createR20Box(Context ctx) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8));
        box.setBackground(roundedBox(ctx, COLOR_CARD, COLOR_BORDER, 1, 8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 8);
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
        tv.setTextSize(9.5f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(COLOR_BORDER);
        tv.setGravity(Gravity.CENTER);
        tv.setLetterSpacing(0.05f);
        parent.addView(tv);
    }

    public static EditText createR20Input(Context ctx, String hint, int inputType, boolean editMode, Consumer<String> onChanged) {
        EditText ed = new EditText(ctx);
        ed.setHint(hint);
        ed.setHintTextColor(0xFFA1A1AA);
        ed.setInputType(inputType);
        ed.setTextColor(COLOR_INK);
        ed.setTextSize(13.5f);
        ed.setPadding(dp(ctx, 4), dp(ctx, 4), dp(ctx, 4), dp(ctx, 4));
        ed.setBackground(roundedBox(ctx, editMode ? COLOR_R20_RED_TINT : Color.TRANSPARENT,
            editMode ? COLOR_R20_RED : Color.TRANSPARENT, editMode ? 1 : 0, 4));
        ed.setEnabled(editMode);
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
        FrameLayout wrapper = new FrameLayout(ctx);
        wrapper.setPadding(0, 0, 0, dp(ctx, 10));

        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(ctx, 4), dp(ctx, 6), dp(ctx, 4), dp(ctx, 16));
        card.setBackground(roundedBox(ctx, COLOR_CARD, 0xFF27272A, 1, 10));

        TextView lbl = new TextView(ctx);
        lbl.setText(label);
        lbl.setTextSize(9f);
        lbl.setTypeface(null, Typeface.BOLD);
        lbl.setTextColor(COLOR_BORDER);
        lbl.setGravity(Gravity.CENTER);
        lbl.setOnClickListener(v -> { if (onRollClicked != null) onRollClicked.run(); });
        card.addView(lbl);

        EditText scoreEd = new EditText(ctx);
        scoreEd.setText(String.valueOf(score));
        scoreEd.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        scoreEd.setGravity(Gravity.CENTER);
        scoreEd.setTextSize(19f);
        scoreEd.setTypeface(null, Typeface.BOLD);
        scoreEd.setTextColor(COLOR_INK);
        scoreEd.setBackgroundColor(Color.TRANSPARENT);
        scoreEd.setPadding(0, dp(ctx, 2), 0, dp(ctx, 2));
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

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wrapper.addView(card, cardLp);

        TextView oval = new TextView(ctx);
        oval.setText(CharacterSheet.formatSigned(mod));
        oval.setTextSize(12.5f);
        oval.setTypeface(null, Typeface.BOLD);
        oval.setTextColor(COLOR_INK);
        oval.setGravity(Gravity.CENTER);
        oval.setBackground(roundedBox(ctx, COLOR_CARD, 0xFF27272A, 1, 999));
        oval.setOnClickListener(v -> { if (onRollClicked != null) onRollClicked.run(); });

        FrameLayout.LayoutParams ovalLp = new FrameLayout.LayoutParams(dp(ctx, 48), dp(ctx, 24));
        ovalLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        wrapper.addView(oval, ovalLp);
        if (outModBadge != null && outModBadge.length > 0) outModBadge[0] = oval;

        return wrapper;
    }

    public static Button createPillButton(Context ctx, String text, int fillColor, int textColor, int strokeColor) {
        Button btn = new Button(ctx);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setTextSize(11.5f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setTextColor(textColor);
        btn.setBackground(roundedBox(ctx, fillColor, strokeColor, 1, 8));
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
        gd.setCornerRadius(dp(ctx, 6));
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
