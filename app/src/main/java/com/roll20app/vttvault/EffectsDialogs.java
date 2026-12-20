package com.roll20app.vttvault;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Panneau secondaire « Effets & Malus » (conditions, concentration, impact sur les jets,
 * résistances / vulnérabilités / immunités) et écran « Options d'affichage ». Ces éléments ne
 * s'empilent plus sur la fiche principale : un badge compact y mène. Thread principal uniquement.
 */
public final class EffectsDialogs {

    private EffectsDialogs() {}

    public static final String PANEL_TITLE = "⚠️ Effets & Malus";
    public static final String OPTIONS_TITLE = "⚙️ Options & Affichage";

    private static TextView text(Activity a, String s, float size, boolean bold) {
        TextView tv = new TextView(a);
        tv.setText(s);
        tv.setTextSize(size);
        if (bold) tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(0, R20UiFactory.dp(a, 4), 0, R20UiFactory.dp(a, 2));
        return tv;
    }

    private static LinearLayout form(Activity a) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = R20UiFactory.dp(a, 18);
        l.setPadding(p, R20UiFactory.dp(a, 8), p, R20UiFactory.dp(a, 4));
        return l;
    }

    private static Button pill(Activity a, String label) {
        Button b = R20UiFactory.createPillButton(a, label, Parchment.SURFACE, R20UiFactory.COLOR_INK, Parchment.BORDER);
        b.setMinimumHeight(R20UiFactory.dp(a, DisplayProfile.MIN_TOUCH_DP));
        b.setMinHeight(R20UiFactory.dp(a, DisplayProfile.MIN_TOUCH_DP));
        return b;
    }

    /** Résumé lisible de l'impact des conditions sur les jets (pur, testable). */
    static List<String> rollImpactLines(List<String> conditions) {
        return rollImpactLines(conditions, 0);
    }

    /** Idem, avec le niveau d'épuisement (désavantage aux attaques et JS dès le niveau 3). */
    static List<String> rollImpactLines(List<String> conditions, int exhaustionLevel) {
        List<String> out = new ArrayList<>();
        Object[][] probes = {
                {"Attaques", RulesEngine.RollKind.ATTACK, null},
                {"Tests / compétences", RulesEngine.RollKind.SKILL, "dex"},
                {"JS Force", RulesEngine.RollKind.SAVE, "str"},
                {"JS Dextérité", RulesEngine.RollKind.SAVE, "dex"},
        };
        for (Object[] p : probes) {
            RulesEngine.RollAdjust adj = RulesEngine.conditionAdjust(conditions, (RulesEngine.RollKind) p[1], (String) p[2], exhaustionLevel);
            String effect = adj.autoFail ? "échec automatique"
                    : adj.mode() > 0 ? "avantage" : adj.mode() < 0 ? "désavantage" : null;
            if (effect != null) out.add(p[0] + " : " + effect + " (" + String.join(", ", adj.reasons) + ")");
        }
        return out;
    }

    /** Panneau dédié : concentration, conditions actives, impact sur les jets, traits de dégâts. */
    public static void showEffectsPanel(Activity a, CharacterSheet s, Runnable onChanged) {
        if (!SessionDialogs.alive(a) || s == null) return;
        LinearLayout root = form(a);
        AlertDialog[] holder = new AlertDialog[1];

        root.addView(text(a, "🧠 Concentration", 13f, true));
        root.addView(text(a, s.isConcentrating() ? s.concentrationSpell : "Aucune", 12.5f, false));
        LinearLayout concRow = new LinearLayout(a);
        Button choose = pill(a, "Choisir…");
        choose.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            SessionDialogs.showSetConcentration(a, s, onChanged);
        });
        concRow.addView(choose, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (s.isConcentrating()) {
            Button end = pill(a, "Terminer");
            end.setOnClickListener(v -> {
                s.breakConcentration("arrêt volontaire");
                if (onChanged != null) onChanged.run();
                if (holder[0] != null) holder[0].dismiss();
            });
            concRow.addView(end, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        root.addView(concRow);

        root.addView(text(a, "⚠️ Conditions actives (" + s.conditions.size() + ")", 13f, true));
        if (s.conditions.isEmpty()) root.addView(text(a, "Aucune.", 12f, false));
        for (String key : s.conditions) {
            RulesEngine.Condition c = RulesEngine.Condition.fromKey(key);
            if (c == null) continue;
            TextView tv = text(a, "• " + c.label + " — " + c.reminder, 12f, false);
            tv.setTextColor(Parchment.GOLD_INK);
            root.addView(tv);
        }
        Button manage = pill(a, "Gérer les conditions…");
        manage.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            SessionDialogs.showConditionsPicker(a, s, onChanged);
        });
        root.addView(manage);

        root.addView(buildExhaustionStepper(a, s, onChanged));

        List<String> impact = rollImpactLines(s.conditions, s.exhaustionLevel);
        if (!impact.isEmpty()) {
            root.addView(text(a, "🎲 Impact sur les jets (appliqué automatiquement)", 13f, true));
            for (String l : impact) root.addView(text(a, "• " + l, 11.5f, false));
        }

        root.addView(text(a, "🛡 Résistances / vulnérabilités / immunités", 13f, true));
        root.addView(text(a, "Types séparés par des virgules (" + String.join(", ", CombatMath.DAMAGE_TYPES)
                + "). Utilisées par le calculateur de dégâts.", 10.5f, false));
        EditText res = field(a, "Résistances", s.resistances);
        EditText vul = field(a, "Vulnérabilités", s.vulnerabilities);
        EditText imm = field(a, "Immunités", s.immunities);
        root.addView(res);
        root.addView(vul);
        root.addView(imm);

        ScrollView sv = new ScrollView(a);
        sv.addView(root);
        holder[0] = new AlertDialog.Builder(a)
                .setTitle(PANEL_TITLE)
                .setView(sv)
                .setPositiveButton("Enregistrer", (d, w) -> {
                    boolean changedTraits = replace(s.resistances, CombatMath.parseTypeList(res.getText().toString()))
                            | replace(s.vulnerabilities, CombatMath.parseTypeList(vul.getText().toString()))
                            | replace(s.immunities, CombatMath.parseTypeList(imm.getText().toString()));
                    if (changedTraits) {
                        s.addLog("Traits de dégâts mis à jour");
                        if (onChanged != null) onChanged.run();
                    }
                })
                .setNegativeButton("Fermer", null)
                .create();
        if (SessionDialogs.alive(a)) holder[0].show();
    }

    /** Libellé du niveau d'épuisement (pur, testable). */
    static String exhaustionTitle(int level) {
        return "😩 Épuisement : " + (level <= 0 ? "aucun" : "niveau " + level + " / " + RulesEngine.EXHAUSTION_MAX);
    }

    /** Sélecteur − / + du niveau d'épuisement, avec ses effets cumulés (mis à jour sur place). */
    private static View buildExhaustionStepper(Activity a, CharacterSheet s, Runnable onChanged) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView title = text(a, exhaustionTitle(s.exhaustionLevel), 13f, true);
        row.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button minus = pill(a, "−");
        minus.setContentDescription("Réduire l'épuisement");
        Button plus = pill(a, "+");
        plus.setContentDescription("Augmenter l'épuisement");
        row.addView(minus);
        row.addView(plus);
        box.addView(row);
        LinearLayout effects = new LinearLayout(a);
        effects.setOrientation(LinearLayout.VERTICAL);
        box.addView(effects);
        Runnable render = () -> {
            title.setText(exhaustionTitle(s.exhaustionLevel));
            effects.removeAllViews();
            for (String line : RulesEngine.exhaustionEffects(s.exhaustionLevel)) {
                TextView tv = text(a, "• " + line, 11.5f, false);
                tv.setTextColor(Parchment.GOLD_INK);
                effects.addView(tv);
            }
            minus.setEnabled(s.exhaustionLevel > 0);
            plus.setEnabled(s.exhaustionLevel < RulesEngine.EXHAUSTION_MAX);
        };
        View.OnClickListener step = v -> {
            int before = s.exhaustionLevel;
            s.setExhaustionLevel(before + (v == plus ? 1 : -1));
            if (s.exhaustionLevel == before) return;
            s.addLog("Épuisement : niv. " + before + " → " + s.exhaustionLevel
                    + (s.exhaustionLevel >= RulesEngine.EXHAUSTION_MAX ? " (mort)" : ""));
            render.run();
            if (onChanged != null) onChanged.run();
        };
        minus.setOnClickListener(step);
        plus.setOnClickListener(step);
        render.run();
        return box;
    }

    private static EditText field(Activity a, String hint, List<String> values) {
        EditText ed = new EditText(a);
        ed.setHint(hint);
        ed.setSingleLine(true);
        ed.setInputType(InputType.TYPE_CLASS_TEXT);
        ed.setText(String.join(", ", values));
        return ed;
    }

    private static boolean replace(List<String> target, List<String> next) {
        if (target.equals(next)) return false;
        target.clear();
        target.addAll(next);
        return true;
    }

    /**
     * Panneau « Options & Affichage » : thème (Sombre / Clair / Système), mode de jeu (Standard /
     * Combat HUD), densité (Compact / Confort / Texte agrandi) et interrupteurs anti-surcharge.
     * Thème ou densité modifiés = recréation de l'activité ({@code beforeRecreate} enregistre la
     * fiche d'abord) ; {@code onApply} rafraîchit la fiche pour les interrupteurs.
     */
    public static void showUiOptions(Activity a, Runnable beforeRecreate, Runnable onApply) {
        if (!SessionDialogs.alive(a)) return;
        UiOptions opts = UiOptions.load(a);
        LinearLayout root = form(a);

        root.addView(text(a, "🎨 Thème visuel", 14f, true));
        ThemeMode currentTheme = ThemeMode.load(a);
        RadioGroup themes = radios(a, labels(ThemeMode.values()), currentTheme.ordinal());
        root.addView(themes);

        root.addView(text(a, "🎲 Mode de jeu", 14f, true));
        PlayMode currentPlay = PlayMode.load(a);
        RadioGroup plays = radios(a, labels(PlayMode.values()), currentPlay.ordinal());
        root.addView(plays);

        root.addView(text(a, "🔠 Densité d'affichage", 14f, true));
        DisplayProfile currentProfile = DisplayProfile.load(a);
        RadioGroup profiles = radios(a, labels(DisplayProfile.values()), currentProfile.ordinal());
        root.addView(profiles);

        root.addView(text(a, "🧹 Anti-surcharge", 14f, true));
        root.addView(text(a, "Masquez ce qui ne sert pas à votre table : la fiche reste épurée. "
                + "Tout reste accessible depuis le menu ⋮.", 11.5f, false));
        UiOptions.Flag[] flags = UiOptions.Flag.values();
        CheckBox[] boxes = new CheckBox[flags.length];
        for (int i = 0; i < flags.length; i++) {
            CheckBox cb = new CheckBox(a);
            cb.setText(flags[i].label);
            cb.setChecked(opts.isEnabled(flags[i]));
            cb.setMinHeight(R20UiFactory.dp(a, DisplayProfile.MIN_TOUCH_DP));
            boxes[i] = cb;
            root.addView(cb);
        }
        ScrollView sv = new ScrollView(a);
        sv.addView(root);
        AlertDialog d = new AlertDialog.Builder(a)
                .setTitle(OPTIONS_TITLE)
                .setView(sv)
                .setPositiveButton("Appliquer", (dlg, w) -> {
                    for (int i = 0; i < flags.length; i++) opts.set(flags[i], boxes[i].isChecked());
                    opts.save(a);
                    applyChoices(a, beforeRecreate, onApply,
                            ThemeMode.values()[checkedIndex(themes, currentTheme.ordinal())],
                            PlayMode.values()[checkedIndex(plays, currentPlay.ordinal())],
                            DisplayProfile.values()[checkedIndex(profiles, currentProfile.ordinal())]);
                })
                .setNeutralButton("Défauts", (dlg, w) -> {
                    new UiOptions().save(a);
                    applyChoices(a, beforeRecreate, onApply, ThemeMode.DEFAULT, PlayMode.STANDARD, DisplayProfile.STANDARD);
                })
                .setNegativeButton("Annuler", null)
                .create();
        if (SessionDialogs.alive(a)) d.show();
    }

    /** Enregistre thème / mode / densité puis applique (recréation seulement si nécessaire). */
    static void applyChoices(Activity a, Runnable beforeRecreate, Runnable onApply,
                             ThemeMode theme, PlayMode play, DisplayProfile profile) {
        boolean themeChanged = theme != ThemeMode.load(a);
        boolean profileChanged = profile != DisplayProfile.load(a);
        ThemeMode.save(a, theme);
        DisplayProfile.save(a, profile);
        if (a instanceof MainActivity) {
            MainActivity m = (MainActivity) a;
            if (play != m.playMode) m.setPlayMode(play);
        } else {
            PlayMode.save(a, play);
        }
        if (onApply != null) onApply.run();
        if (!themeChanged && !profileChanged) return;
        if (beforeRecreate != null) beforeRecreate.run();
        boolean systemNight = ThemeMode.isNight(android.content.res.Resources.getSystem().getConfiguration());
        boolean paletteChanges = theme.resolveDark(systemNight) != Parchment.dark;
        // AppCompat recrée l'activité si la configuration jour / nuit change ; sinon (densité seule) on recrée.
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(theme.nightMode);
        if (!paletteChanges && profileChanged && SessionDialogs.alive(a)) a.recreate();
    }

    private static String[] labels(Enum<?>[] values) {
        String[] out = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            Object v = values[i];
            out[i] = v instanceof ThemeMode ? ((ThemeMode) v).label
                    : v instanceof PlayMode ? ((PlayMode) v).label
                    : v instanceof DisplayProfile ? ((DisplayProfile) v).label
                    : values[i].name();
        }
        return out;
    }

    private static RadioGroup radios(Activity a, String[] labels, int checked) {
        RadioGroup g = new RadioGroup(a);
        g.setOrientation(RadioGroup.VERTICAL);
        for (int i = 0; i < labels.length; i++) {
            RadioButton rb = new RadioButton(a);
            rb.setId(View.generateViewId());
            rb.setText(labels[i]);
            rb.setMinHeight(R20UiFactory.dp(a, DisplayProfile.MIN_TOUCH_DP));
            g.addView(rb);
            if (i == checked) g.check(rb.getId());
        }
        return g;
    }

    private static int checkedIndex(RadioGroup g, int fallback) {
        int id = g.getCheckedRadioButtonId();
        for (int i = 0; i < g.getChildCount(); i++) if (g.getChildAt(i).getId() == id) return i;
        return fallback;
    }

    /** Visibilité d'un élément optionnel (helper). */
    static int visibleIf(boolean b) {
        return b ? View.VISIBLE : View.GONE;
    }
}
