package com.roll20app.vttvault;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class LevelUpDialog {

    private static class SelectableFeature {
        final Dnd5eCompendium.LevelFeature feature;
        final CheckBox checkBox;

        SelectableFeature(Dnd5eCompendium.LevelFeature feature, CheckBox checkBox) {
            this.feature = feature;
            this.checkBox = checkBox;
        }
    }

    private final Context context;
    private final CharacterSheet sheet;
    private final OnlineCompendiumSync.CompendiumBundle compendiumBundle;
    private final Runnable onAppliedCallback;
    private final Random random = new Random();

    private final List<OnlineCompendiumSync.RemoteSpell> currentAllowedSpells = new ArrayList<>();
    private final List<SelectableFeature> selectableFeatures = new ArrayList<>();

    private int rolledHpValue = -1;
    private TextView tvClassLevelBadge;
    private TextView tvMulticlassWarning;
    private TextView tvHpPreview;
    private LinearLayout asiBoxContainer;
    private LinearLayout featuresChoicesContainer;
    private Spinner spinnerClass;
    private Spinner spinnerSubclass;
    private Spinner spinnerAsi1;
    private Spinner spinnerAsi2;
    private Spinner spinnerClassSpell;
    private Spinner spinnerUpgradeSpell;
    private Spinner spinnerUpcastSlot;
    private RadioGroup rgHpMode;
    private CheckBox cbApplyClassProficiencies;
    private CheckBox cbUpdateSpellSlots;

    public LevelUpDialog(
            Context context,
            CharacterSheet sheet,
            OnlineCompendiumSync.CompendiumBundle compendiumBundle,
            Runnable onAppliedCallback
    ) {
        this.context = context;
        this.sheet = sheet;
        this.compendiumBundle = compendiumBundle != null
                ? compendiumBundle
                : OnlineCompendiumSync.loadCachedOrFallback(context);
        this.onAppliedCallback = onAppliedCallback;
    }

    public void show() {
        int currentTotal = sheet.getTotalLevel();
        if (currentTotal >= 20) {
            Toast.makeText(context, "Niveau total maximum (20/20) déjà atteint !", Toast.LENGTH_SHORT).show();
            return;
        }

        final int totalNextLevel = currentTotal + 1;
        int currentXp = 0;
        try {
            currentXp = Integer.parseInt(sheet.xp.replaceAll("\\D", ""));
        } catch (NumberFormatException ignored) {}
        int xpNeeded = CharacterSheet.XP_TABLE[totalNextLevel];

        if (currentXp < xpNeeded) {
            Toast.makeText(
                    context,
                    "XP insuffisant (" + currentXp + " / " + xpNeeded + " XP) pour passer au niveau global " + totalNextLevel + "/20.",
                    Toast.LENGTH_LONG
            ).show();
            return;
        }

        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        ScrollView scroll = new ScrollView(context);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(R20UiFactory.dp(context, 16), R20UiFactory.dp(context, 16),
                R20UiFactory.dp(context, 16), R20UiFactory.dp(context, 16));
        root.setBackground(R20UiFactory.roundedBox(context, R20UiFactory.COLOR_PAPER, 0xFF27272A, 2, 14));
        scroll.addView(root);

        TextView title = new TextView(context);
        title.setText("⬆️ MONTÉE DE NIVEAU GLOBAL : " + currentTotal + " → " + totalNextLevel + " / 20");
        title.setTypeface(Typeface.SERIF, Typeface.BOLD);
        title.setTextSize(15.5f);
        title.setTextColor(R20UiFactory.COLOR_R20_RED);
        root.addView(title);

        StringBuilder repartition = new StringBuilder();
        if (!sheet.classLevels.isEmpty()) {
            for (int i = 0; i < sheet.classLevels.size(); i++) {
                if (i > 0) repartition.append(" / ");
                repartition.append(sheet.classLevels.get(i).formatDisplay());
            }
        } else {
            repartition.append(sheet.clazz).append(" ").append(currentTotal);
        }

        TextView sub = new TextView(context);
        sub.setText("Actuel : " + repartition + " • Maîtrise globale : "
                + CharacterSheet.formatSigned(CharacterSheet.getProficiencyBonus(totalNextLevel)));
        sub.setTextSize(11.5f);
        sub.setTypeface(null, Typeface.BOLD);
        sub.setTextColor(R20UiFactory.COLOR_MUTED);
        sub.setPadding(0, R20UiFactory.dp(context, 2), 0, R20UiFactory.dp(context, 10));
        root.addView(sub);

        // 1. Choix de la classe ou spécialisation
        LinearLayout classBox = R20UiFactory.createR20Box(context);
        TextView lblClass = new TextView(context);
        lblClass.setText("1. CLASSE OU SPÉCIALISATION (+1 NIVEAU DE CLASSE)");
        lblClass.setTextSize(10.5f);
        lblClass.setTypeface(null, Typeface.BOLD);
        lblClass.setTextColor(R20UiFactory.COLOR_INK);
        classBox.addView(lblClass);

        List<String> classNames = new ArrayList<>();
        for (CharacterSheet.ClassLevelEntry entry : sheet.classLevels) {
            if (!classNames.contains(entry.className)) {
                classNames.add(entry.className);
            }
        }
        if (compendiumBundle != null && !compendiumBundle.classNames.isEmpty()) {
            for (String cn : compendiumBundle.classNames) {
                if (!classNames.contains(cn)) classNames.add(cn);
            }
        } else {
            for (String cn : Dnd5eCompendium.getAllClassNames()) {
                if (!classNames.contains(cn)) classNames.add(cn);
            }
        }

        spinnerClass = new Spinner(context);
        spinnerClass.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, classNames));
        classBox.addView(spinnerClass);

        tvClassLevelBadge = new TextView(context);
        tvClassLevelBadge.setTextSize(11.5f);
        tvClassLevelBadge.setTypeface(null, Typeface.BOLD);
        tvClassLevelBadge.setTextColor(R20UiFactory.COLOR_R20_RED);
        tvClassLevelBadge.setPadding(0, R20UiFactory.dp(context, 2), 0, R20UiFactory.dp(context, 2));
        classBox.addView(tvClassLevelBadge);

        tvMulticlassWarning = new TextView(context);
        tvMulticlassWarning.setTextSize(11f);
        tvMulticlassWarning.setTextColor(0xFFB45309);
        tvMulticlassWarning.setPadding(0, 0, 0, R20UiFactory.dp(context, 4));
        classBox.addView(tvMulticlassWarning);

        spinnerSubclass = new Spinner(context);
        classBox.addView(spinnerSubclass);

        cbApplyClassProficiencies = new CheckBox(context);
        cbApplyClassProficiencies.setText("Appliquer maîtrises multiclasse / carac. d'incantation de cette classe");
        cbApplyClassProficiencies.setTextSize(11.5f);
        cbApplyClassProficiencies.setTextColor(R20UiFactory.COLOR_INK);
        cbApplyClassProficiencies.setChecked(true);
        classBox.addView(cbApplyClassProficiencies);

        root.addView(classBox);

        // 2. Points de vie
        LinearLayout hpBox = R20UiFactory.createR20Box(context);
        TextView lblHp = new TextView(context);
        lblHp.setText("2. POINTS DE VIE SUPPLÉMENTAIRES");
        lblHp.setTextSize(10.5f);
        lblHp.setTypeface(null, Typeface.BOLD);
        lblHp.setTextColor(R20UiFactory.COLOR_INK);
        hpBox.addView(lblHp);

        rgHpMode = new RadioGroup(context);
        rgHpMode.setOrientation(LinearLayout.HORIZONTAL);

        RadioButton rbFixed = new RadioButton(context);
        rbFixed.setId(View.generateViewId());
        rbFixed.setText("Valeur fixe moyenne");
        rbFixed.setTextSize(12f);
        rbFixed.setTextColor(R20UiFactory.COLOR_INK);
        rbFixed.setChecked(true);

        RadioButton rbRoll = new RadioButton(context);
        rbRoll.setId(View.generateViewId());
        rbRoll.setText("Lancer le dé de vie");
        rbRoll.setTextSize(12f);
        rbRoll.setTextColor(R20UiFactory.COLOR_INK);

        rgHpMode.addView(rbFixed);
        rgHpMode.addView(rbRoll);
        hpBox.addView(rgHpMode);

        LinearLayout hpPreviewRow = new LinearLayout(context);
        hpPreviewRow.setOrientation(LinearLayout.HORIZONTAL);
        hpPreviewRow.setGravity(Gravity.CENTER_VERTICAL);

        tvHpPreview = new TextView(context);
        tvHpPreview.setTextSize(13f);
        tvHpPreview.setTypeface(null, Typeface.BOLD);
        tvHpPreview.setTextColor(R20UiFactory.COLOR_R20_RED);
        hpPreviewRow.addView(tvHpPreview, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button btnRerollHp = R20UiFactory.createPillButton(context, "🎲 Lancer", R20UiFactory.COLOR_R20_RED, Color.WHITE, 0xFFDC2626);
        btnRerollHp.setOnClickListener(v -> {
            rbRoll.setChecked(true);
            int die = getSelectedDieSides();
            rolledHpValue = random.nextInt(die) + 1;
            updatePreviews(totalNextLevel);
        });
        hpPreviewRow.addView(btnRerollHp);
        hpBox.addView(hpPreviewRow);
        root.addView(hpBox);

        // 3. Amélioration de caractéristiques (ASI selon le niveau de classe)
        asiBoxContainer = R20UiFactory.createR20Box(context);
        TextView lblAsi = new TextView(context);
        lblAsi.setText("3. AMÉLIORATION DE CARACTÉRISTIQUES (ASI — MAX 20)");
        lblAsi.setTextSize(10.5f);
        lblAsi.setTypeface(null, Typeface.BOLD);
        lblAsi.setTextColor(R20UiFactory.COLOR_R20_RED);
        asiBoxContainer.addView(lblAsi);

        List<String> asiOptions = new ArrayList<>();
        asiOptions.add("Aucune (+0)");
        for (int i = 0; i < CharacterSheet.ABILITY_KEYS.length; i++) {
            asiOptions.add("+1 " + CharacterSheet.ABILITY_LABELS[i]
                    + " (" + sheet.getAbility(CharacterSheet.ABILITY_KEYS[i]) + ")");
        }

        spinnerAsi1 = new Spinner(context);
        spinnerAsi1.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, asiOptions));
        asiBoxContainer.addView(spinnerAsi1);

        spinnerAsi2 = new Spinner(context);
        spinnerAsi2.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, asiOptions));
        asiBoxContainer.addView(spinnerAsi2);
        root.addView(asiBoxContainer);

        // 4. Capacités débloquées
        LinearLayout featBox = R20UiFactory.createR20Box(context);
        TextView lblFeat = new TextView(context);
        lblFeat.setText("4. CAPACITÉS DE CLASSE / SOUS-CLASSE DÉBLOQUÉES");
        lblFeat.setTextSize(10.5f);
        lblFeat.setTypeface(null, Typeface.BOLD);
        lblFeat.setTextColor(R20UiFactory.COLOR_INK);
        featBox.addView(lblFeat);

        featuresChoicesContainer = new LinearLayout(context);
        featuresChoicesContainer.setOrientation(LinearLayout.VERTICAL);
        featuresChoicesContainer.setPadding(0, R20UiFactory.dp(context, 4), 0, R20UiFactory.dp(context, 4));
        featBox.addView(featuresChoicesContainer);
        root.addView(featBox);

        // 5. Sorts & emplacements
        LinearLayout spellBox = R20UiFactory.createR20Box(context);
        TextView lblSpell = new TextView(context);
        lblSpell.setText("5. SORTS, EMPLACEMENTS & ÉCHELLE D&D 5e");
        lblSpell.setTextSize(10.5f);
        lblSpell.setTypeface(null, Typeface.BOLD);
        lblSpell.setTextColor(R20UiFactory.COLOR_INK);
        spellBox.addView(lblSpell);

        cbUpdateSpellSlots = new CheckBox(context);
        cbUpdateSpellSlots.setText("Recalculer les emplacements de sorts (table multiclasse)");
        cbUpdateSpellSlots.setTextSize(11.5f);
        cbUpdateSpellSlots.setTextColor(R20UiFactory.COLOR_INK);
        cbUpdateSpellSlots.setChecked(true);
        spellBox.addView(cbUpdateSpellSlots);

        TextView lblNewSpell = new TextView(context);
        lblNewSpell.setText("AJOUTER UN SORT DE LA CLASSE");
        lblNewSpell.setTextSize(9.5f);
        lblNewSpell.setTypeface(null, Typeface.BOLD);
        lblNewSpell.setTextColor(R20UiFactory.COLOR_R20_RED);
        lblNewSpell.setPadding(0, R20UiFactory.dp(context, 6), 0, R20UiFactory.dp(context, 2));
        spellBox.addView(lblNewSpell);

        spinnerClassSpell = new Spinner(context);
        spellBox.addView(spinnerClassSpell);

        TextView lblUpgradeSpell = new TextView(context);
        lblUpgradeSpell.setText("AMÉLIORER UN SORT EXISTANT");
        lblUpgradeSpell.setTextSize(9.5f);
        lblUpgradeSpell.setTypeface(null, Typeface.BOLD);
        lblUpgradeSpell.setTextColor(R20UiFactory.COLOR_R20_RED);
        lblUpgradeSpell.setPadding(0, R20UiFactory.dp(context, 8), 0, R20UiFactory.dp(context, 2));
        spellBox.addView(lblUpgradeSpell);

        List<String> existingSpellNames = new ArrayList<>();
        existingSpellNames.add("Aucune amélioration de sort existant");
        for (CharacterSheet.SpellItem sp : sheet.spells) {
            existingSpellNames.add((sp.level == 0 ? "Tour" : "Niv." + sp.level) + " — " + sp.name);
        }
        spinnerUpgradeSpell = new Spinner(context);
        spinnerUpgradeSpell.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, existingSpellNames));
        spellBox.addView(spinnerUpgradeSpell);

        List<String> slotChoices = new ArrayList<>();
        int maxSlot = Math.max(1, Math.min(9, (totalNextLevel + 1) / 2));
        for (int s = 1; s <= maxSlot; s++) {
            slotChoices.add("Emplacement Niv." + s);
        }
        spinnerUpcastSlot = new Spinner(context);
        spinnerUpcastSlot.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, slotChoices));
        spellBox.addView(spinnerUpcastSlot);

        root.addView(spellBox);

        // Boutons Annuler / Valider
        LinearLayout btnRow = new LinearLayout(context);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, R20UiFactory.dp(context, 8), 0, 0);

        Button btnCancel = R20UiFactory.createPillButton(context, "Annuler", 0xFFE4E4E7, R20UiFactory.COLOR_INK, 0xFFA1A1AA);
        btnCancel.setOnClickListener(v -> dialog.dismiss());

        Button btnConfirm = R20UiFactory.createPillButton(context, "Valider (Total " + totalNextLevel + "/20)",
                R20UiFactory.COLOR_R20_RED, Color.WHITE, 0xFF7F1D1D);
        btnConfirm.setOnClickListener(v -> {
            applyLevelUp(totalNextLevel, rbRoll.isChecked());
            dialog.dismiss();
            if (onAppliedCallback != null) onAppliedCallback.run();
        });

        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bLp.setMargins(R20UiFactory.dp(context, 4), 0, R20UiFactory.dp(context, 4), 0);
        btnRow.addView(btnCancel, bLp);
        btnRow.addView(btnConfirm, bLp);
        root.addView(btnRow);

        spinnerClass.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                rolledHpValue = -1;
                populateSubclassSpinner();
                updatePreviews(totalNextLevel);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        spinnerSubclass.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                updatePreviews(totalNextLevel);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        rgHpMode.setOnCheckedChangeListener((group, checkedId) -> updatePreviews(totalNextLevel));

        populateSubclassSpinner();
        updatePreviews(totalNextLevel);

        dialog.setContentView(scroll);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout(
                    (int) (context.getResources().getDisplayMetrics().widthPixels * 0.94),
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }
        dialog.show();
    }

    private String checkMulticlassPrerequisite(String className) {
        if (sheet.hasClass(className)) return null;
        Dnd5eCompendium.ClassDefinition def = Dnd5eCompendium.getClassDef(className);
        if (def == null || "none".equals(def.spellAbility)) return null;
        int score = sheet.getAbility(def.spellAbility);
        if (score < 13) {
            return "Prérequis multiclasse : " + def.spellAbility.toUpperCase() + " 13 conseillé (actuel : " + score + ").";
        }
        return null;
    }

    private void populateSubclassSpinner() {
        String selectedClass = (String) spinnerClass.getSelectedItem();
        Dnd5eCompendium.ClassDefinition def = Dnd5eCompendium.getClassDef(selectedClass);
        List<String> subs = new ArrayList<>();
        String existingSub = "";
        for (CharacterSheet.ClassLevelEntry entry : sheet.classLevels) {
            if (entry.className.equalsIgnoreCase(selectedClass) && !entry.subclassName.isEmpty()) {
                existingSub = entry.subclassName;
                break;
            }
        }
        subs.add(!existingSub.isEmpty() ? existingSub : "Aucune / À choisir");
        if (def != null) {
            for (String sc : def.subclasses) {
                if (!subs.contains(sc)) subs.add(sc);
            }
        }
        spinnerSubclass.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, subs));
    }

    private int getSelectedDieSides() {
        String selectedClass = (String) spinnerClass.getSelectedItem();
        Dnd5eCompendium.ClassDefinition def = Dnd5eCompendium.getClassDef(selectedClass);
        if (def != null) return def.hitDieSides;
        if (compendiumBundle != null && compendiumBundle.classHitDice.containsKey(selectedClass)) {
            Integer hd = compendiumBundle.classHitDice.get(selectedClass);
            if (hd != null && hd > 0) return hd;
        }
        return 8;
    }

    private int computeHpGain(boolean isRollMode) {
        int die = getSelectedDieSides();
        int conMod = CharacterSheet.getAbilityMod(sheet.getAbility("con"));
        int base = isRollMode
                ? (rolledHpValue > 0 ? rolledHpValue : (random.nextInt(die) + 1))
                : ((die / 2) + 1);
        if (isRollMode && rolledHpValue <= 0) rolledHpValue = base;
        return Math.max(1, base + conMod);
    }

    private void updatePreviews(int totalNextLevel) {
        String selectedClass = (String) spinnerClass.getSelectedItem();
        String selectedSub = (String) spinnerSubclass.getSelectedItem();
        int currentClassLvl = sheet.getClassLevel(selectedClass);
        int nextClassLvl = currentClassLvl + 1;

        tvClassLevelBadge.setText("Progression : " + selectedClass + " Niv. " + currentClassLvl + " → Niv. " + nextClassLvl
                + " (Total : " + totalNextLevel + "/20)");

        String prereqMsg = checkMulticlassPrerequisite(selectedClass);
        if (prereqMsg != null) {
            tvMulticlassWarning.setText("⚠️ " + prereqMsg);
            tvMulticlassWarning.setVisibility(View.VISIBLE);
        } else {
            tvMulticlassWarning.setVisibility(View.GONE);
        }

        asiBoxContainer.setVisibility(Dnd5eCompendium.isAsiLevel(nextClassLvl) ? View.VISIBLE : View.GONE);

        int die = getSelectedDieSides();
        int conMod = CharacterSheet.getAbilityMod(sheet.getAbility("con"));
        int fixedBase = (die / 2) + 1;
        int fixedGain = Math.max(1, fixedBase + conMod);

        if (rolledHpValue > 0) {
            int rollGain = Math.max(1, rolledHpValue + conMod);
            tvHpPreview.setText("Fixe : +" + fixedGain + " PV (d" + die + "→" + fixedBase + " " + CharacterSheet.formatSigned(conMod) + " CON)\n"
                    + "Jet d" + die + " : " + rolledHpValue + " → +" + rollGain + " PV");
        } else {
            tvHpPreview.setText("Gain PV (d" + die + ") : +" + fixedGain + " PV (" + fixedBase + " " + CharacterSheet.formatSigned(conMod) + " CON)");
        }

        featuresChoicesContainer.removeAllViews();
        selectableFeatures.clear();

        Dnd5eCompendium.ClassDefinition def = Dnd5eCompendium.getClassDef(selectedClass);
        if (def == null) {
            TextView info = new TextView(context);
            info.setText("• Progression pour " + selectedClass + " niveau " + nextClassLvl + " (dé de vie d" + die + ").");
            info.setTextSize(12f);
            info.setTextColor(R20UiFactory.COLOR_INK);
            featuresChoicesContainer.addView(info);
        } else {
            List<Dnd5eCompendium.LevelFeature> unlocked = def.getFeaturesForLevel(nextClassLvl, selectedSub);
            if (unlocked.isEmpty()) {
                TextView info = new TextView(context);
                info.setText("• Aucune nouvelle capacité figée au niveau " + nextClassLvl + " de " + selectedClass + ".");
                info.setTextSize(12f);
                info.setTextColor(R20UiFactory.COLOR_MUTED);
                featuresChoicesContainer.addView(info);
            } else {
                for (Dnd5eCompendium.LevelFeature f : unlocked) {
                    CheckBox cb = new CheckBox(context);
                    cb.setText(f.name + " [" + f.source + " Niv." + nextClassLvl + "] — " + f.desc);
                    cb.setTextSize(11.5f);
                    cb.setTextColor(R20UiFactory.COLOR_INK);
                    cb.setChecked(true);
                    featuresChoicesContainer.addView(cb);
                    selectableFeatures.add(new SelectableFeature(f, cb));
                }
            }
        }

        int maxSpellLevelAccessible = Math.max(0, Math.min(9, (nextClassLvl + 1) / 2));
        currentAllowedSpells.clear();
        currentAllowedSpells.addAll(
                OnlineCompendiumSync.getSpellsForClass(compendiumBundle, selectedClass, maxSpellLevelAccessible)
        );

        List<String> spellChoices = new ArrayList<>();
        spellChoices.add("Aucun nouveau sort ajouté");
        for (OnlineCompendiumSync.RemoteSpell sp : currentAllowedSpells) {
            spellChoices.add((sp.level == 0 ? "Tour" : "Niv." + sp.level)
                    + " — " + sp.name + (sp.school != null && !sp.school.isEmpty() ? " (" + sp.school + ")" : ""));
        }
        spinnerClassSpell.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, spellChoices));
    }

    private void applyLevelUp(int totalNextLevel, boolean isRollMode) {
        if (sheet.getTotalLevel() >= 20) return;

        String selectedClass = (String) spinnerClass.getSelectedItem();
        String selectedSub = (String) spinnerSubclass.getSelectedItem();
        String cleanSub = (selectedSub != null && !selectedSub.startsWith("Aucune")) ? selectedSub : "";
        boolean isNewMulticlass = !sheet.hasClass(selectedClass) && !sheet.classLevels.isEmpty();

        sheet.addOrIncrementClassLevel(selectedClass, cleanSub);
        sheet.hitDiceTotal = sheet.buildGroupedHitDicePool();
        sheet.hitDiceCurrent = String.valueOf(totalNextLevel);

        int hpGain = computeHpGain(isRollMode);
        sheet.hpMax += hpGain;
        sheet.hpCurrent += hpGain;

        if (asiBoxContainer.getVisibility() == View.VISIBLE && spinnerAsi1 != null && spinnerAsi2 != null) {
            int idx1 = spinnerAsi1.getSelectedItemPosition();
            int idx2 = spinnerAsi2.getSelectedItemPosition();
            if (idx1 > 0) {
                String k1 = CharacterSheet.ABILITY_KEYS[idx1 - 1];
                sheet.setAbility(k1, Math.min(20, sheet.getAbility(k1) + 1));
            }
            if (idx2 > 0) {
                String k2 = CharacterSheet.ABILITY_KEYS[idx2 - 1];
                sheet.setAbility(k2, Math.min(20, sheet.getAbility(k2) + 1));
            }
        }

        Dnd5eCompendium.ClassDefinition def = Dnd5eCompendium.getClassDef(selectedClass);
        if (def != null && cbApplyClassProficiencies.isChecked()) {
            if (!"none".equals(def.spellAbility)) {
                sheet.spellAbility = def.spellAbility;
                sheet.spellcastingClass = selectedClass;
            }
            if (isNewMulticlass) {
                String note = "\n[Multiclasse " + selectedClass + " : maîtrises de classe à vérifier]";
                if (!sheet.proficiencies.contains(selectedClass)) {
                    sheet.proficiencies = (sheet.proficiencies == null ? "" : sheet.proficiencies) + note;
                }
            }
        }

        if (cbUpdateSpellSlots.isChecked()) {
            int effectiveCasterLevel = computeMulticlassCasterLevel();
            if (effectiveCasterLevel > 0) {
                int[] newSlots = Dnd5eCompendium.getSpellSlotsForClass("Magicien", effectiveCasterLevel);
                for (int i = 0; i < 9; i++) {
                    sheet.spellSlotsMax[i] = newSlots[i];
                }
            }
        }

        for (SelectableFeature sf : selectableFeatures) {
            if (!sf.checkBox.isChecked()) continue;
            boolean alreadyHas = false;
            for (CharacterSheet.FeatureItem existing : sheet.features) {
                if (existing.name.equalsIgnoreCase(sf.feature.name)) {
                    alreadyHas = true;
                    break;
                }
            }
            if (!alreadyHas) {
                sheet.features.add(new CharacterSheet.FeatureItem(sf.feature.name, selectedClass + " (" + sf.feature.source + ")", sf.feature.desc));
            }
        }

        if (spinnerClassSpell != null) {
            int spPos = spinnerClassSpell.getSelectedItemPosition();
            if (spPos > 0 && spPos - 1 < currentAllowedSpells.size()) {
                OnlineCompendiumSync.RemoteSpell chosenSpell = currentAllowedSpells.get(spPos - 1);
                sheet.spells.add(new CharacterSheet.SpellItem(
                        chosenSpell.level, chosenSpell.name, chosenSpell.school, chosenSpell.summary
                ));
            }
        }

        if (spinnerUpgradeSpell != null) {
            int upIdx = spinnerUpgradeSpell.getSelectedItemPosition() - 1;
            if (upIdx >= 0 && upIdx < sheet.spells.size()) {
                CharacterSheet.SpellItem targetSpell = sheet.spells.get(upIdx);
                int chosenSlotLevel = spinnerUpcastSlot != null ? (spinnerUpcastSlot.getSelectedItemPosition() + 1) : totalNextLevel;
                targetSpell.notes = Dnd5eCompendium.upgradeSpellText(targetSpell, totalNextLevel, chosenSlotLevel);
            }
        }

        Toast.makeText(
                context,
                sheet.name + " : " + sheet.clazz + " (Total " + sheet.getTotalLevel() + "/20, +" + hpGain + " PV) !",
                Toast.LENGTH_LONG
        ).show();
    }

    private int computeMulticlassCasterLevel() {
        int total = 0;
        for (CharacterSheet.ClassLevelEntry entry : sheet.classLevels) {
            Dnd5eCompendium.ClassDefinition d = Dnd5eCompendium.getClassDef(entry.className);
            if (d == null) continue;
            if ("full".equals(d.casterType)) {
                total += entry.level;
            } else if ("half".equals(d.casterType)) {
                total += entry.level / 2;
            }
        }
        return Math.min(20, total);
    }
}