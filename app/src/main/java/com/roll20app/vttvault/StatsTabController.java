package com.roll20app.vttvault;

import android.graphics.Color;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;

/**
 * Onglet « Stats » : caractéristiques, jets de sauvegarde, compétences et jets associés.
 * Extrait de {@link MainActivity} : l'état partagé (fiche courante, mode édition…) reste dans
 * l'activité, les vues propres à cette zone vivent ici.
 */
final class StatsTabController {

    private final MainActivity a;

    StatsTabController(MainActivity a) {
        this.a = a;
    }

    LinearLayout buildStatsSection() {
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        // Résumé (maquette Parchemin moderne) : identité, CA / PV / Maîtrise / Sagesse passive.
        col.addView(a.summary.buildIdentityCard());
        col.addView(a.summary.buildStatCards());

        GridLayout abilitiesGrid = new GridLayout(a);
        abilitiesGrid.setColumnCount(ResponsiveLayout.abilityColumns(a.getResources().getConfiguration().screenWidthDp));
        for (int i = 0; i < CharacterSheet.ABILITY_KEYS.length; i++) {
            final String key = CharacterSheet.ABILITY_KEYS[i];
            final String label = CharacterSheet.ABILITY_LABELS[i];
            EditText[] outScore = new EditText[1];
            TextView[] outOval = new TextView[1];

            FrameLayout card = R20UiFactory.createAbilityCard(
                    a, label, 10, 0, a.isEditMode,
                    val -> {
                        if (!a.isBindingUI && a.currentCharacter != null) {
                            a.currentCharacter.setAbility(key, val);
                            a.refreshComputedStats();
                            a.persistCurrentCharacter();
                        }
                    },
                    () -> {
                        if (a.currentCharacter != null) {
                            rollCheck(
                                    "Test " + label,
                                    CharacterSheet.getAbilityMod(a.currentCharacter.getAbility(key)),
                                    RulesEngine.RollKind.ABILITY_CHECK,
                                    key
                            );
                        }
                    },
                    outScore, outOval
            );
            a.abilityInputs.put(key, outScore[0]);
            a.abilityModOvals.put(key, outOval[0]);

            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            lp.width = 0;
            lp.setMargins(
                    R20UiFactory.dp(a, 3), R20UiFactory.dp(a, 3),
                    R20UiFactory.dp(a, 3), R20UiFactory.dp(a, 3)
            );
            abilitiesGrid.addView(card, lp);
        }
        col.addView(abilitiesGrid);
        col.addView(a.summary.buildResourcesCard());

        LinearLayout profBox = R20UiFactory.createR20Box(a);
        LinearLayout profRow = new LinearLayout(a);
        profRow.setOrientation(LinearLayout.HORIZONTAL);
        profRow.setGravity(Gravity.CENTER_VERTICAL);

        a.tvProfBox = new TextView(a);
        a.tvProfBox.setText("+2");
        a.tvProfBox.setTypeface(null, Typeface.BOLD);
        a.tvProfBox.setTextColor(R20UiFactory.COLOR_INK);
        a.tvProfBox.setGravity(Gravity.CENTER);
        a.tvProfBox.setBackground(R20UiFactory.roundedBox(a, Parchment.CARD, R20UiFactory.COLOR_BORDER, 1, 999));
        profRow.addView(a.tvProfBox, new LinearLayout.LayoutParams(
                R20UiFactory.dp(a, 32), R20UiFactory.dp(a, 32)
        ));

        TextView profLbl = new TextView(a);
        profLbl.setText("  BONUS DE MAÎTRISE");
        profLbl.setTextSize(11f);
        profLbl.setTypeface(null, Typeface.BOLD);
        profLbl.setTextColor(R20UiFactory.COLOR_BORDER);
        profRow.addView(profLbl);
        profBox.addView(profRow);
        profBox.setVisibility(View.GONE); // affiché dans les cartes du Résumé
        col.addView(profBox);

        LinearLayout savesBox = R20UiFactory.createR20Box(a);
        GridLayout savesGrid = new GridLayout(a);
        savesGrid.setColumnCount(2);
        for (int i = 0; i < CharacterSheet.ABILITY_KEYS.length; i++) {
            final String key = CharacterSheet.ABILITY_KEYS[i];
            final String label = CharacterSheet.ABILITY_LABELS[i];

            LinearLayout item = new LinearLayout(a);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);

            CheckBox cb = new CheckBox(a);
            cb.setText(label.substring(0, 1) + label.substring(1).toLowerCase(Locale.ROOT));
            cb.setTextSize(11.5f);
            cb.setTextColor(R20UiFactory.COLOR_INK);
            cb.setOnCheckedChangeListener((bv, checked) -> {
                if (!a.isBindingUI && a.currentCharacter != null) {
                    a.currentCharacter.saveProfs.put(key, checked);
                    a.refreshComputedStats();
                    a.persistCurrentCharacter();
                }
            });
            a.saveCheckboxes.put(key, cb);
            item.addView(cb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView valTv = new TextView(a);
            valTv.setTextSize(12f);
            valTv.setTypeface(null, Typeface.BOLD);
            valTv.setTextColor(R20UiFactory.COLOR_INK);
            valTv.setPadding(R20UiFactory.dp(a, 4), 0, R20UiFactory.dp(a, 6), 0);
            valTv.setOnClickListener(v -> {
                if (a.currentCharacter == null) return;
                int mod = CharacterSheet.getAbilityMod(a.currentCharacter.getAbility(key));
                int prof = Boolean.TRUE.equals(a.currentCharacter.saveProfs.get(key))
                        ? CharacterSheet.getProficiencyBonus(a.currentCharacter.getTotalLevel()) : 0;
                rollCheck("Sauvegarde " + label, mod + prof, RulesEngine.RollKind.SAVE, key);
            });
            a.saveTotals.put(key, valTv);
            item.addView(valTv);

            GridLayout.LayoutParams sLp = new GridLayout.LayoutParams();
            sLp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            sLp.width = 0;
            savesGrid.addView(item, sLp);
        }
        savesBox.addView(savesGrid);
        R20UiFactory.addBoxFooterTitle(a, savesBox, "Jets de sauvegarde");
        col.addView(savesBox);

        LinearLayout skillsBox = R20UiFactory.createR20Box(a);
        for (String[] sk : CharacterSheet.SKILLS_META) {
            final String skKey = sk[0];
            final String skLabel = sk[1];
            final String abKey = sk[2];
            final String abShort = sk[3];

            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, R20UiFactory.dp(a, 2), 0, R20UiFactory.dp(a, 2));

            Button rankBtn = R20UiFactory.createPillButton(a, "○", Color.TRANSPARENT, R20UiFactory.COLOR_MUTED, Color.TRANSPARENT);
            rankBtn.setOnClickListener(v -> {
                if (a.currentCharacter == null) return;
                int next = (a.currentCharacter.getSkillRank(skKey) + 1) % 3;
                a.currentCharacter.skillProfs.put(skKey, next);
                a.refreshComputedStats();
                a.persistCurrentCharacter();
            });
            a.skillRankButtons.put(skKey, rankBtn);
            row.addView(rankBtn);

            TextView nameTv = new TextView(a);
            nameTv.setText(skLabel + " (" + abShort + ")");
            nameTv.setTextSize(12f);
            nameTv.setTextColor(R20UiFactory.COLOR_INK);
            nameTv.setOnClickListener(v -> rollSkill(skKey, skLabel, abKey));
            row.addView(nameTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView totalTv = new TextView(a);
            totalTv.setTextSize(12.5f);
            totalTv.setTypeface(null, Typeface.BOLD);
            totalTv.setTextColor(R20UiFactory.COLOR_INK);
            totalTv.setOnClickListener(v -> rollSkill(skKey, skLabel, abKey));
            a.skillTotals.put(skKey, totalTv);
            row.addView(totalTv);

            skillsBox.addView(row);
        }
        R20UiFactory.addBoxFooterTitle(a, skillsBox, "Compétences (○ / ● / ★★)");
        col.addView(skillsBox);

        LinearLayout passBox = R20UiFactory.createR20Box(a);
        LinearLayout passRow = new LinearLayout(a);
        passRow.setOrientation(LinearLayout.HORIZONTAL);
        passRow.setGravity(Gravity.CENTER_VERTICAL);

        a.tvPassivePerception = new TextView(a);
        a.tvPassivePerception.setText("10");
        a.tvPassivePerception.setTypeface(null, Typeface.BOLD);
        a.tvPassivePerception.setTextColor(R20UiFactory.COLOR_INK);
        a.tvPassivePerception.setGravity(Gravity.CENTER);
        a.tvPassivePerception.setBackground(R20UiFactory.roundedBox(a, Parchment.CARD, Parchment.BORDER, 2, 999));
        passRow.addView(a.tvPassivePerception, new LinearLayout.LayoutParams(
                R20UiFactory.dp(a, 34), R20UiFactory.dp(a, 34)
        ));

        TextView passLbl = new TextView(a);
        passLbl.setText("  SAGESSE PASSIVE (PERCEPTION)");
        passLbl.setTextSize(10.5f);
        passLbl.setTypeface(null, Typeface.BOLD);
        passLbl.setTextColor(R20UiFactory.COLOR_BORDER);
        passRow.addView(passLbl);
        passBox.addView(passRow);
        passBox.setVisibility(View.GONE); // affiché dans les cartes du Résumé
        col.addView(passBox);

        LinearLayout otherProfBox = R20UiFactory.createR20Box(a);
        a.etProficiencies = R20UiFactory.createR20Input(
                a, "ARMURE / ARME / OUTIL / LANGUE...",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE,
                a.isEditMode,
                s -> {
                    if (!a.isBindingUI && a.currentCharacter != null) {
                        a.currentCharacter.proficiencies = s;
                        a.persistCurrentCharacter();
                    }
                }
        );
        a.etProficiencies.setMinLines(4);
        otherProfBox.addView(a.etProficiencies);
        R20UiFactory.addBoxFooterTitle(a, otherProfBox, "Autres maîtrises et langues");
        col.addView(otherProfBox);

        return col;
    }

    void rollSkill(String skKey, String skLabel, String abKey) {
        if (a.currentCharacter == null) return;
        int mod = CharacterSheet.getAbilityMod(a.currentCharacter.getAbility(abKey))
                + a.currentCharacter.getSkillRank(skKey) * CharacterSheet.getProficiencyBonus(a.currentCharacter.getTotalLevel());
        rollCheck(skLabel, mod, RulesEngine.RollKind.SKILL, abKey);
    }

    /** Jet de d20 contextuel : maîtrise déjà incluse dans {@code mod}, conditions appliquées. */
    void rollCheck(String label, int mod, RulesEngine.RollKind kind, String abilityKey) {
        if (a.currentCharacter == null) return;
        RulesEngine.RollAdjust adj = RulesEngine.conditionAdjust(a.currentCharacter.conditions, kind, abilityKey);
        // Attaques : seuil de critique du personnage (19 / 18 pour le Champion).
        int crit = kind == RulesEngine.RollKind.ATTACK ? RulesEngine.critThreshold(a.currentCharacter) : 20;
        a.diceTray.rollD20(label, mod, adj, crit);
    }
}
