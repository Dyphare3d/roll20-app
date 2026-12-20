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
    public static final String OPTIONS_TITLE = "⚙️ Options d'affichage";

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
        List<String> out = new ArrayList<>();
        Object[][] probes = {
                {"Attaques", RulesEngine.RollKind.ATTACK, null},
                {"Tests / compétences", RulesEngine.RollKind.SKILL, "dex"},
                {"JS Force", RulesEngine.RollKind.SAVE, "str"},
                {"JS Dextérité", RulesEngine.RollKind.SAVE, "dex"},
        };
        for (Object[] p : probes) {
            RulesEngine.RollAdjust adj = RulesEngine.conditionAdjust(conditions, (RulesEngine.RollKind) p[1], (String) p[2]);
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
            tv.setTextColor(0xFF92400E);
            root.addView(tv);
        }
        Button manage = pill(a, "Gérer les conditions…");
        manage.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            SessionDialogs.showConditionsPicker(a, s, onChanged);
        });
        root.addView(manage);

        List<String> impact = rollImpactLines(s.conditions);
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
     * Options d'affichage : interrupteurs anti-surcharge + profil d'affichage.
     * {@code onApply} est appelé après enregistrement (la fiche doit se reconstruire / rafraîchir).
     */
    public static void showUiOptions(Activity a, Runnable beforeRecreate, Runnable onApply) {
        if (!SessionDialogs.alive(a)) return;
        UiOptions opts = UiOptions.load(a);
        LinearLayout root = form(a);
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
        Button profile = pill(a, "🎨 Profil d'affichage (" + DisplayProfile.load(a).label + ")");
        root.addView(profile);
        ScrollView sv = new ScrollView(a);
        sv.addView(root);
        AlertDialog d = new AlertDialog.Builder(a)
                .setTitle(OPTIONS_TITLE)
                .setView(sv)
                .setPositiveButton("Appliquer", (dlg, w) -> {
                    for (int i = 0; i < flags.length; i++) opts.set(flags[i], boxes[i].isChecked());
                    opts.save(a);
                    if (onApply != null) onApply.run();
                })
                .setNeutralButton("Par défaut", (dlg, w) -> {
                    new UiOptions().save(a);
                    if (onApply != null) onApply.run();
                })
                .setNegativeButton("Annuler", null)
                .create();
        profile.setOnClickListener(v -> {
            d.dismiss();
            ExtensionDialogs.showDisplayProfilePicker(a, beforeRecreate);
        });
        if (SessionDialogs.alive(a)) d.show();
    }

    /** Visibilité d'un élément optionnel (helper). */
    static int visibleIf(boolean b) {
        return b ? View.VISIBLE : View.GONE;
    }
}
