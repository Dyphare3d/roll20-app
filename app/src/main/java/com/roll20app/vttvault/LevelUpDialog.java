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
    private TextView tvSubclassInfo;
    private Button btnCorrectSubclass;
    /** Options de la liste des sous-classes (index 0 = invite « à choisir », ou sous-classe verrouillée). */
    private final List<Dnd5eCompendium.SubclassDefinition> subclassOptions = new ArrayList<>();
    /** true : la sous-classe existante est affichée seule et verrouillée. */
    private boolean subclassLockedDisplay = false;
    /** true : correction explicite d'une sous-classe verrouillée demandée par l'utilisateur. */
    private boolean subclassCorrection = false;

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
        // Sous-classes externes : homebrew de l'appareil et archétypes Open5e (référence secondaire).
        CompendiumStore.registerHomebrewSubclasses(context);
        OnlineCompendiumSync.registerArchetypes(this.compendiumBundle);
    }

    public void show() {
        // Cycle de vie : jamais de fenêtre sur une Activity en fermeture (BadTokenException).
        if (context instanceof android.app.Activity) {
            android.app.Activity act = (android.app.Activity) context;
            if (act.isFinishing() || act.isDestroyed()) return;
        }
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
        root.setBackground(R20UiFactory.roundedBox(context, R20UiFactory.COLOR_PAPER, Parchment.BORDER, 2, 14));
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

        LinearLayout classBox = R20UiFactory.createR20Box(context);
        TextView lblClass = new TextView(context);
        lblClass.setText("1. CLASSE OU SPÉCIALISATION (+1 NIVEAU DE CLASSE)");
        lblClass.setTextSize(10.5f);
        lblClass.setTypeface(null, Typeface.BOLD);
        lblClass.setTextColor(R20UiFactory.COLOR_INK);
        classBox.addView(lblClass);

        List<String> classNames = new ArrayList<>();
        for (CharacterSheet.ClassLevelEntry entry : sheet.classLevels) {
            if (!classNames.contains(entry.className)) classNames.add(entry.className);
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
        tvMulticlassWarning.setTextColor(Parchment.GOLD_INK);
        tvMulticlassWarning.setPadding(0, 0, 0, R20UiFactory.dp(context, 4));
        classBox.addView(tvMulticlassWarning);

        TextView lblSub = new TextView(context);
        lblSub.setText("SOUS-CLASSE (une seule par classe)");
        lblSub.setTextSize(10f);
        lblSub.setTypeface(null, Typeface.BOLD);
        lblSub.setTextColor(R20UiFactory.COLOR_MUTED);
        lblSub.setPadding(0, R20UiFactory.dp(context, 4), 0, 0);
        classBox.addView(lblSub);

        spinnerSubclass = new Spinner(context);
        classBox.addView(spinnerSubclass);

        tvSubclassInfo = new TextView(context);
        tvSubclassInfo.setTextSize(11f);
        tvSubclassInfo.setPadding(0, R20UiFactory.dp(context, 2), 0, R20UiFactory.dp(context, 4));
        classBox.addView(tvSubclassInfo);

        btnCorrectSubclass = R20UiFactory.createPillButton(context, "✎ Corriger la sous-classe verrouillée",
                Parchment.GOLD_TINT, Parchment.GOLD_INK, Parchment.GOLD_BORDER);
        btnCorrectSubclass.setTextSize(11f);
        btnCorrectSubclass.setVisibility(View.GONE);
        btnCorrectSubclass.setOnClickListener(v -> confirmSubclassCorrection());
        classBox.addView(btnCorrectSubclass);

        cbApplyClassProficiencies = new CheckBox(context);
        cbApplyClassProficiencies.setText("Appliquer maîtrises multiclasse / carac. d'incantation de cette classe");
        cbApplyClassProficiencies.setTextSize(11.5f);
        cbApplyClassProficiencies.setTextColor(R20UiFactory.COLOR_INK);
        cbApplyClassProficiencies.setChecked(true);
        classBox.addView(cbApplyClassProficiencies);
        root.addView(classBox);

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

        Button btnRerollHp = R20UiFactory.createPillButton(context, "🎲 Lancer", R20UiFactory.COLOR_R20_RED, Color.WHITE, Parchment.ACCENT_DARK);
        btnRerollHp.setOnClickListener(v -> {
            rbRoll.setChecked(true);
            int die = getSelectedDieSides();
            rolledHpValue = random.nextInt(die) + 1;
            updatePreviews(totalNextLevel);
        });
        hpPreviewRow.addView(btnRerollHp);
        hpBox.addView(hpPreviewRow);
        root.addView(hpBox);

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

        spinnerClassSpell = new Spinner(context);
        spellBox.addView(spinnerClassSpell);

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
        for (int s = 1; s <= maxSlot; s++) slotChoices.add("Emplacement Niv." + s);
        spinnerUpcastSlot = new Spinner(context);
        spinnerUpcastSlot.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, slotChoices));
        spellBox.addView(spinnerUpcastSlot);
        root.addView(spellBox);

        LinearLayout btnRow = new LinearLayout(context);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, R20UiFactory.dp(context, 8), 0, 0);

        Button btnCancel = R20UiFactory.createPillButton(context, "Annuler", Parchment.SURFACE, R20UiFactory.COLOR_INK, Parchment.HINT);
        btnCancel.setOnClickListener(v -> dialog.dismiss());

        Button btnConfirm = R20UiFactory.createPillButton(context, "Valider (Total " + totalNextLevel + "/20)",
                R20UiFactory.COLOR_R20_RED, Color.WHITE, Parchment.ACCENT_DARK);
        btnConfirm.setOnClickListener(v -> {
            if (isSubclassChoiceMissing()) {
                Toast.makeText(context, "Choisissez une sous-classe : elle est obligatoire au niveau "
                        + Dnd5eCompendium.getSubclassUnlockLevel(selectedClassName()) + " de " + selectedClassName() + ".",
                        Toast.LENGTH_LONG).show();
                spinnerSubclass.requestFocus();
                return;
            }
            boolean roll = rbRoll.isChecked();
            // Prévisualisation « Avant / Après » (dry-run) : rien n'est modifié avant confirmation.
            String preview = buildPreviewText(totalNextLevel, roll);
            new android.app.AlertDialog.Builder(context)
                    .setTitle("Récapitulatif avant validation")
                    .setMessage(preview)
                    .setPositiveButton("Confirmer", (d, w) -> {
                        applyLevelUp(totalNextLevel, roll);
                        dialog.dismiss();
                        if (onAppliedCallback != null) onAppliedCallback.run();
                    })
                    .setNegativeButton("Retour", null)
                    .show();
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
                subclassCorrection = false;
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

    private static final String SUB_PLACEHOLDER = "— Choisir une sous-classe —";

    /** Prérequis de multiclassage (avertissement non bloquant), ou null. */
    private String checkMulticlassPrerequisite(String className) {
        List<String> warnings = RulesEngine.checkMulticlassPrerequisites(sheet, className);
        return warnings.isEmpty() ? null : String.join("\n⚠️ ", warnings);
    }

    private String selectedClassName() {
        Object o = spinnerClass != null ? spinnerClass.getSelectedItem() : null;
        return o != null ? o.toString() : "";
    }

    /** Sous-classe déjà présente sur la fiche pour la classe sélectionnée ("" si aucune). */
    private String existingSubclass(String className) {
        CharacterSheet.ClassLevelEntry e = sheet.getClassEntry(className);
        return e != null && e.hasSubclass() ? e.subclassName.trim() : "";
    }

    /** Nom de la sous-classe retenue : celle verrouillée, ou celle choisie dans la liste ("" si aucune). */
    private String selectedSubclassName() {
        if (subclassLockedDisplay) return existingSubclass(selectedClassName());
        int pos = spinnerSubclass != null ? spinnerSubclass.getSelectedItemPosition() : -1;
        if (pos < 0 || pos >= subclassOptions.size()) return "";
        Dnd5eCompendium.SubclassDefinition d = subclassOptions.get(pos);
        return d != null ? d.name : "";
    }

    /** true si une nouvelle sous-classe va être appliquée (premier choix, rattrapage ou correction). */
    private boolean isNewSubclassChoice() {
        return !subclassLockedDisplay && !selectedSubclassName().isEmpty();
    }

    /** Palier atteint sans sous-classe : le choix est obligatoire avant validation. */
    private boolean isSubclassChoiceMissing() {
        String cls = selectedClassName();
        if (subclassLockedDisplay || !existingSubclass(cls).isEmpty()) return false;
        int next = sheet.getClassLevel(cls) + 1;
        return next == Dnd5eCompendium.getSubclassUnlockLevel(cls)
                && !Dnd5eCompendium.getSubclassesForClass(cls).isEmpty()
                && selectedSubclassName().isEmpty();
    }

    private static String shortSource(Dnd5eCompendium.SubclassDefinition d) {
        if (d.isSrd()) return "SRD";
        if (d.isHomebrew()) return "Homebrew";
        if (Dnd5eCompendium.SubclassDefinition.SOURCE_OPEN5E.equals(d.source)) return "Open5e";
        return "hors SRD";
    }

    private void populateSubclassSpinner() {
        String selectedClass = selectedClassName();
        String existing = existingSubclass(selectedClass);
        int nextClassLvl = sheet.getClassLevel(selectedClass) + 1;
        int unlock = Dnd5eCompendium.getSubclassUnlockLevel(selectedClass);
        subclassOptions.clear();
        List<String> labels = new ArrayList<>();
        int preselect = 0;
        if (!existing.isEmpty() && !subclassCorrection) {
            // Sous-classe déjà choisie : verrouillée par défaut.
            subclassLockedDisplay = true;
            subclassOptions.add(Dnd5eCompendium.getSubclassDef(selectedClass, existing));
            labels.add("🔒 " + existing);
        } else {
            subclassLockedDisplay = false;
            subclassOptions.add(null);
            labels.add(SUB_PLACEHOLDER);
            for (Dnd5eCompendium.SubclassDefinition d : Dnd5eCompendium.getSubclassesForClass(selectedClass)) {
                subclassOptions.add(d);
                labels.add(d.name + " [" + shortSource(d) + "]");
                if (!existing.isEmpty() && d.matches(existing)) preselect = subclassOptions.size() - 1;
            }
        }
        spinnerSubclass.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, labels));
        spinnerSubclass.setSelection(preselect);
        spinnerSubclass.setEnabled(!subclassLockedDisplay && nextClassLvl >= unlock);
        if (btnCorrectSubclass != null) {
            btnCorrectSubclass.setVisibility(!existing.isEmpty() && !subclassCorrection ? View.VISIBLE : View.GONE);
        }
    }

    private void updateSubclassInfo(String selectedClass, int nextClassLvl) {
        if (tvSubclassInfo == null) return;
        int unlock = Dnd5eCompendium.getSubclassUnlockLevel(selectedClass);
        String existing = existingSubclass(selectedClass);
        StringBuilder sb = new StringBuilder();
        if (!Dnd5eCompendium.isOfficialClass(selectedClass)) {
            sb.append("Classe homebrew / non-SRD : sous-classe au niveau ").append(unlock).append(" (palier configurable).\n");
        }
        int color = R20UiFactory.COLOR_MUTED;
        if (subclassLockedDisplay) {
            sb.append("🔒 ").append(existing).append(" : sous-classe verrouillée. Ses capacités du niveau ")
                    .append(nextClassLvl).append(" sont chargées automatiquement.");
        } else if (subclassCorrection) {
            sb.append("✎ Correction : « ").append(existing).append(" » sera remplacée. Les capacités déjà sur la fiche ne sont pas retirées.");
            color = Parchment.GOLD_INK;
        } else if (nextClassLvl < unlock) {
            sb.append("Sous-classe de ").append(selectedClass).append(" : choix au niveau ").append(unlock)
                    .append(" de classe (ce niveau : ").append(nextClassLvl).append(").");
        } else if (nextClassLvl == unlock) {
            sb.append("⚠️ Niveau ").append(unlock).append(" de ").append(selectedClass)
                    .append(" : choix de sous-classe OBLIGATOIRE avant validation.");
            color = R20UiFactory.COLOR_R20_RED;
        } else {
            sb.append("⚠️ Rattrapage : la sous-classe aurait dû être choisie au niveau ").append(unlock)
                    .append(". Les capacités des niveaux ").append(unlock).append(" à ").append(nextClassLvl).append(" seront proposées.");
            color = Parchment.GOLD_INK;
        }
        String chosen = selectedSubclassName();
        Dnd5eCompendium.SubclassDefinition sd = Dnd5eCompendium.getSubclassDef(selectedClass, chosen);
        if (sd != null) {
            sb.append("\n").append(sd.name).append(" — ").append(sd.source);
            if (!sd.summary.isEmpty()) sb.append(" : ").append(sd.summary);
            List<String> spellNames = new ArrayList<>();
            List<Dnd5eCompendium.BonusSpell> bonus = isNewSubclassChoice()
                    ? sd.getBonusSpellsUpTo(nextClassLvl) : sd.getBonusSpellsAt(nextClassLvl);
            for (Dnd5eCompendium.BonusSpell b : bonus) spellNames.add(b.name + " (niv. " + b.spellLevel + ")");
            if (!spellNames.isEmpty()) {
                sb.append(sd.alwaysPreparedBonusSpells ? "\nSorts toujours préparés : " : "\nSorts ajoutés à votre liste : ")
                        .append(String.join(", ", spellNames));
            }
        } else if (!chosen.isEmpty()) {
            sb.append("\n").append(chosen).append(" : hors compendium (capacités à saisir manuellement).");
        }
        tvSubclassInfo.setText(sb.toString());
        tvSubclassInfo.setTextColor(color);
    }

    private void confirmSubclassCorrection() {
        String existing = existingSubclass(selectedClassName());
        new android.app.AlertDialog.Builder(context)
                .setTitle("Corriger une sous-classe verrouillée ?")
                .setMessage("« " + existing + " » a été validée à son palier. La remplacer est une correction de fiche "
                        + "(erreur de saisie, import PDF…). Les capacités et sorts déjà présents ne seront pas retirés : "
                        + "à nettoyer manuellement si besoin. L'annulation de montée de niveau reste possible.")
                .setPositiveButton("Corriger", (d, w) -> {
                    subclassCorrection = true;
                    populateSubclassSpinner();
                    updatePreviews(sheet.getTotalLevel() + 1);
                })
                .setNegativeButton("Annuler", null)
                .show();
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
        String selectedClass = selectedClassName();
        String selectedSub = selectedSubclassName();
        int currentClassLvl = sheet.getClassLevel(selectedClass);
        int nextClassLvl = currentClassLvl + 1;
        updateSubclassInfo(selectedClass, nextClassLvl);

        tvClassLevelBadge.setText("Progression : " + selectedClass + " Niv. " + currentClassLvl + " → Niv. " + nextClassLvl
                + " (Total : " + totalNextLevel + "/20)");

        String prereqMsg = checkMulticlassPrerequisite(selectedClass);
        tvMulticlassWarning.setText(prereqMsg != null ? "⚠️ " + prereqMsg : "");
        tvMulticlassWarning.setVisibility(prereqMsg != null ? View.VISIBLE : View.GONE);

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
            // Premier choix tardif (rattrapage) : capacités de sous-classe des paliers précédents.
            Dnd5eCompendium.SubclassDefinition sd = Dnd5eCompendium.getSubclassDef(selectedClass, selectedSub);
            if (sd != null && isNewSubclassChoice()) {
                List<Dnd5eCompendium.LevelFeature> back = sd.getFeaturesBetween(sd.unlockLevel, nextClassLvl - 1);
                back.addAll(unlocked);
                unlocked = back;
            }
            // Pas de doublon : ni avec la fiche, ni dans la liste.
            List<Dnd5eCompendium.LevelFeature> filtered = new ArrayList<>();
            for (Dnd5eCompendium.LevelFeature f : unlocked) {
                if (f == null || sheet.hasFeature(f.name)) continue;
                boolean dup = false;
                for (Dnd5eCompendium.LevelFeature g : filtered) {
                    if (g.name.equalsIgnoreCase(f.name)) {
                        dup = true;
                        break;
                    }
                }
                if (!dup) filtered.add(f);
            }
            unlocked = filtered;
            if (unlocked.isEmpty()) {
                TextView info = new TextView(context);
                info.setText("• Aucune nouvelle capacité figée au niveau " + nextClassLvl + " de " + selectedClass + ".");
                info.setTextSize(12f);
                info.setTextColor(R20UiFactory.COLOR_MUTED);
                featuresChoicesContainer.addView(info);
            } else {
                for (Dnd5eCompendium.LevelFeature f : unlocked) {
                    CheckBox cb = new CheckBox(context);
                    cb.setText(f.name + " [" + f.source + " Niv." + f.level + "] — " + f.desc);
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

    /** Répartition des classes après la montée de niveau, sans modifier la fiche. */
    private List<CharacterSheet.ClassLevelEntry> simulateClassLevels(String selectedClass) {
        List<CharacterSheet.ClassLevelEntry> out = new ArrayList<>();
        String chosen = isNewSubclassChoice() ? selectedSubclassName() : null;
        for (CharacterSheet.ClassLevelEntry e : sheet.classLevels) {
            boolean target = selectedClass != null && e.className.equalsIgnoreCase(selectedClass.trim());
            out.add(new CharacterSheet.ClassLevelEntry(e.className, target && chosen != null ? chosen : e.subclassName, e.level));
        }
        if (out.isEmpty() && sheet.clazz != null && !sheet.clazz.trim().isEmpty()) {
            out.add(new CharacterSheet.ClassLevelEntry(sheet.clazz.trim(), sheet.subclass, sheet.level));
        }
        if (selectedClass == null) return out;
        for (CharacterSheet.ClassLevelEntry e : out) {
            if (e.className.equalsIgnoreCase(selectedClass.trim())) {
                e.level = Math.min(20, e.level + 1);
                return out;
            }
        }
        out.add(new CharacterSheet.ClassLevelEntry(selectedClass.trim(), chosen != null ? chosen : "", 1));
        return out;
    }

    private static String formatSlots(int[] slots) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 9; i++) {
            int v = slots != null && i < slots.length ? slots[i] : 0;
            if (v <= 0) continue;
            if (sb.length() > 0) sb.append("  ");
            sb.append("N").append(i + 1).append(":").append(v);
        }
        return sb.length() > 0 ? sb.toString() : "aucun";
    }

    private String buildPreviewText(int totalNextLevel, boolean isRollMode) {
        String selectedClass = selectedClassName();
        int curTotal = sheet.getTotalLevel();
        int profBefore = CharacterSheet.getProficiencyBonus(curTotal);
        int profAfter = CharacterSheet.getProficiencyBonus(totalNextLevel);
        int hpGain = computeHpGain(isRollMode);

        StringBuilder sb = new StringBuilder();
        sb.append("Classe : ").append(selectedClass).append(" niv. ")
                .append(sheet.getClassLevel(selectedClass)).append(" → ").append(sheet.getClassLevel(selectedClass) + 1).append("\n");
        sb.append("Niveau total : ").append(curTotal).append(" → ").append(totalNextLevel).append("\n");
        String subName = selectedSubclassName();
        if (!subName.isEmpty()) {
            sb.append("Sous-classe : ").append(subName)
                    .append(subclassLockedDisplay ? " (verrouillée)" : subclassCorrection ? " (correction)" : " (nouveau choix, sera verrouillée)")
                    .append("\n");
            Dnd5eCompendium.SubclassDefinition psd = Dnd5eCompendium.getSubclassDef(selectedClass, subName);
            if (psd != null) {
                int nextLvl = sheet.getClassLevel(selectedClass) + 1;
                List<String> grant = new ArrayList<>();
                List<Dnd5eCompendium.BonusSpell> bs = isNewSubclassChoice() ? psd.getBonusSpellsUpTo(nextLvl) : psd.getBonusSpellsAt(nextLvl);
                for (Dnd5eCompendium.BonusSpell b : bs) {
                    if (sheet.findSpell(b.name) == null) grant.add(b.name);
                }
                if (!grant.isEmpty()) {
                    sb.append(psd.alwaysPreparedBonusSpells ? "Sorts toujours préparés ajoutés : " : "Sorts ajoutés à la liste (à apprendre) : ")
                            .append(String.join(", ", grant)).append("\n");
                }
                List<String> profs = new ArrayList<>(psd.extraArmorProficiencies);
                profs.addAll(psd.extraWeaponProficiencies);
                profs.addAll(psd.extraToolProficiencies);
                if (!profs.isEmpty() && nextLvl >= psd.unlockLevel) {
                    sb.append("Maîtrises de sous-classe : ").append(String.join(", ", profs)).append("\n");
                }
            }
        } else if (sheet.getClassLevel(selectedClass) + 1 >= Dnd5eCompendium.getSubclassUnlockLevel(selectedClass)) {
            sb.append("Sous-classe : aucune (à choisir)\n");
        }
        if (!sheet.hasClass(selectedClass) && !sheet.classLevels.isEmpty()) {
            List<String> mp = Dnd5eCompendium.getMulticlassProficiencies(selectedClass);
            sb.append("Maîtrises de multiclasse : ")
                    .append(mp == null ? "à vérifier (classe homebrew)" : mp.isEmpty() ? "aucune" : String.join(", ", mp))
                    .append("\n");
        }
        sb.append("PV max : ").append(sheet.hpMax).append(" → ").append(sheet.hpMax + hpGain)
                .append(" (+").append(hpGain).append(isRollMode ? ", jet" : ", fixe").append(")\n");
        sb.append("Bonus de maîtrise : ").append(CharacterSheet.formatSigned(profBefore))
                .append(" → ").append(CharacterSheet.formatSigned(profAfter)).append("\n");

        Dnd5eCompendium.ClassDefinition def = Dnd5eCompendium.getClassDef(selectedClass);
        String abilityAfter = sheet.spellAbility;
        if (def != null && cbApplyClassProficiencies.isChecked() && !"none".equals(def.spellAbility)) {
            abilityAfter = def.spellAbility;
        }
        if (sheet.spellAbility != null && !"none".equals(sheet.spellAbility)
                || abilityAfter != null && !"none".equals(abilityAfter)) {
            String before = describeSpellStats(sheet.spellAbility, profBefore);
            String after = describeSpellStats(abilityAfter, profAfter);
            sb.append("Sorts (DD / attaque) : ").append(before).append(" → ").append(after).append("\n");
        }

        if (cbUpdateSpellSlots.isChecked()) {
            List<CharacterSheet.ClassLevelEntry> hypo = simulateClassLevels(selectedClass);
            int[] after = RulesEngine.computeSpellSlots(hypo);
            sb.append("Emplacements : ").append(formatSlots(sheet.spellSlotsMax)).append("\n   → ")
                    .append(after != null ? formatSlots(after) : "inchangés (classe hors compendium)").append("\n");
            int[] pact = RulesEngine.computePactMagic(hypo);
            if (pact[0] > 0 || sheet.pactSlotsMax > 0) {
                sb.append("Magie de pacte : ").append(sheet.pactSlotsMax).append(" × niv.").append(sheet.pactSlotLevel)
                        .append(" → ").append(pact[0]).append(" × niv.").append(pact[1]).append("\n");
            }
        }

        List<String> feats = new ArrayList<>();
        for (SelectableFeature sf : selectableFeatures) {
            if (sf.checkBox.isChecked()) feats.add(sf.feature.name);
        }
        sb.append("Nouvelles capacités : ").append(feats.isEmpty() ? "aucune" : String.join(", ", feats)).append("\n");

        if (asiBoxContainer.getVisibility() == View.VISIBLE && spinnerAsi1 != null && spinnerAsi2 != null) {
            List<String> asi = new ArrayList<>();
            if (spinnerAsi1.getSelectedItemPosition() > 0) asi.add(String.valueOf(spinnerAsi1.getSelectedItem()));
            if (spinnerAsi2.getSelectedItemPosition() > 0) asi.add(String.valueOf(spinnerAsi2.getSelectedItem()));
            sb.append("Amélioration de caractéristiques : ").append(asi.isEmpty() ? "aucune" : String.join(" + ", asi)).append("\n");
        }

        if (spinnerClassSpell != null && spinnerClassSpell.getSelectedItemPosition() > 0) {
            sb.append("Nouveau sort : ").append(spinnerClassSpell.getSelectedItem()).append("\n");
        }

        CharSequence warn = tvMulticlassWarning.getVisibility() == View.VISIBLE ? tvMulticlassWarning.getText() : "";
        if (warn != null && warn.length() > 0) sb.append("\n").append(warn).append("\n");
        sb.append("\nUn instantané est conservé : la montée de niveau pourra être annulée.");
        return sb.toString().trim();
    }

    private String describeSpellStats(String ability, int prof) {
        if (ability == null || "none".equals(ability)) return "—";
        int mod = CharacterSheet.getAbilityMod(sheet.getAbility(ability));
        return "DD " + (8 + prof + mod) + " / " + CharacterSheet.formatSigned(prof + mod);
    }

    private void applyLevelUp(int totalNextLevel, boolean isRollMode) {
        if (sheet.getTotalLevel() >= 20) return;

        String selectedClass = selectedClassName();
        if (selectedClass.trim().isEmpty()) return;
        if (isSubclassChoiceMissing()) return;
        // Instantané léger pour « Annuler la dernière montée de niveau ».
        sheet.captureLevelSnapshot();
        int levelBefore = sheet.getTotalLevel();
        String chosenSub = selectedSubclassName();
        boolean newSubclass = isNewSubclassChoice();
        boolean isNewMulticlass = !sheet.hasClass(selectedClass) && !sheet.classLevels.isEmpty();

        // Préserve les dés de vie déjà dépensés : disponibles = (disponibles avant) + 1, plafonné au nouveau total.
        int previousTotalDice = sheet.getTotalLevel(); // 1 dé de vie par niveau de personnage
        int previousAvailable = countHitDice(sheet.hitDiceCurrent, previousTotalDice);
        previousAvailable = Math.max(0, Math.min(previousAvailable, previousTotalDice));

        // La sous-classe n'est jamais passée ici : choix / correction explicites ci-dessous.
        sheet.addOrIncrementClassLevel(selectedClass, "");
        CharacterSheet.ClassLevelEntry classEntry = sheet.getClassEntry(selectedClass);
        if (newSubclass && classEntry != null) {
            String previousSub = classEntry.hasSubclass() ? classEntry.subclassName : "";
            if (sheet.chooseSubclass(selectedClass, chosenSub, subclassCorrection)) {
                sheet.addLog(previousSub.isEmpty()
                        ? "Sous-classe choisie : " + classEntry.subclassName + " (" + selectedClass + " niv. " + classEntry.level + ")"
                        : "Sous-classe corrigée : " + previousSub + " → " + classEntry.subclassName);
            }
        }
        sheet.normalizeSubclassState(true);
        sheet.hitDiceTotal = sheet.buildGroupedHitDicePool();
        int newTotalDice = sheet.getTotalLevel();
        sheet.hitDiceCurrent = String.valueOf(Math.max(0, Math.min(previousAvailable + 1, newTotalDice)));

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
                // Multiclasse : seulement les maîtrises de la table de multiclassage, jamais celles du niveau 1.
                List<String> mp = Dnd5eCompendium.getMulticlassProficiencies(selectedClass);
                String note = "\n[Multiclasse " + selectedClass + " : "
                        + (mp == null ? "maîtrises à vérifier (classe homebrew)" : mp.isEmpty() ? "aucune maîtrise" : String.join(", ", mp)) + "]";
                if (sheet.proficiencies == null || !sheet.proficiencies.contains(selectedClass)) {
                    sheet.proficiencies = (sheet.proficiencies == null ? "" : sheet.proficiencies) + note;
                }
            }
        }

        if (cbUpdateSpellSlots.isChecked()) {
            // Table propre à la classe (une seule classe d'incantation) ou table multiclasse ;
            // null = aucune classe connue : on ne touche pas aux valeurs saisies à la main.
            int[] newSlots = RulesEngine.computeSpellSlots(sheet.classLevels);
            if (newSlots != null) {
                for (int i = 0; i < 9; i++) {
                    sheet.spellSlotsMax[i] = i < newSlots.length ? Math.max(0, newSlots[i]) : 0;
                    sheet.spellSlotsUsed[i] = Math.max(0, Math.min(sheet.spellSlotsUsed[i], sheet.spellSlotsMax[i]));
                }
            }
            // Magie de pacte (Occultiste) : emplacements séparés, rechargés au repos court.
            int[] pact = RulesEngine.computePactMagic(sheet.classLevels);
            sheet.pactSlotsMax = pact[0];
            sheet.pactSlotLevel = pact[1];
            sheet.pactSlotsUsed = Math.max(0, Math.min(sheet.pactSlotsUsed, sheet.pactSlotsMax));
        }

        for (SelectableFeature sf : selectableFeatures) {
            if (!sf.checkBox.isChecked()) continue;
            boolean alreadyHas = false;
            for (CharacterSheet.FeatureItem existing : sheet.features) {
                if (existing != null && sf.feature.name != null && sf.feature.name.equalsIgnoreCase(existing.name)) {
                    alreadyHas = true;
                    break;
                }
            }
            if (!alreadyHas) {
                sheet.features.add(new CharacterSheet.FeatureItem(sf.feature.name, selectedClass + " (" + sf.feature.source + ")", sf.feature.desc));
            }
        }

        // Sous-classe : sorts toujours préparés, maîtrises explicites et caractéristique d'incantation.
        if (classEntry != null && classEntry.hasSubclass()) {
            sheet.addSubclassBonusSpells(classEntry);
            sheet.addSubclassProficiencies(classEntry);
            Dnd5eCompendium.SubclassDefinition asd = Dnd5eCompendium.getSubclassDef(classEntry.className, classEntry.subclassName);
            if (asd != null && asd.overrideSpellAbility != null && classEntry.level >= asd.unlockLevel
                    && cbApplyClassProficiencies.isChecked()
                    && (sheet.spellAbility == null || "none".equals(sheet.spellAbility))) {
                sheet.spellAbility = asd.overrideSpellAbility;
                sheet.spellcastingClass = selectedClass;
            }
        }

        if (spinnerClassSpell != null) {
            int spPos = spinnerClassSpell.getSelectedItemPosition();
            if (spPos > 0 && spPos - 1 < currentAllowedSpells.size()) {
                OnlineCompendiumSync.RemoteSpell chosenSpell = currentAllowedSpells.get(spPos - 1);
                boolean alreadyKnown = false;
                for (CharacterSheet.SpellItem existing : sheet.spells) {
                    if (existing != null && existing.level == chosenSpell.level
                            && chosenSpell.name.trim().equalsIgnoreCase(existing.name != null ? existing.name.trim() : null)) {
                        alreadyKnown = true;
                        break;
                    }
                }
                if (!alreadyKnown && !chosenSpell.name.trim().isEmpty()) {
                    sheet.spells.add(new CharacterSheet.SpellItem(
                            chosenSpell.level, chosenSpell.name, chosenSpell.school, chosenSpell.summary
                    ));
                }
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

        // Ressources de classe / sous-classe (Rage, Ki, Conduit divin…) : nouveaux maximums.
        sheet.syncClassResources();
        sheet.addLog("Montée de niveau " + levelBefore + " → " + sheet.getTotalLevel()
                + " (" + selectedClass + ", +" + hpGain + " PV)");
        Toast.makeText(
                context,
                sheet.name + " : " + sheet.clazz + " (Total " + sheet.getTotalLevel() + "/20, +" + hpGain + " PV) !",
                Toast.LENGTH_LONG
        ).show();
    }

    /**
     * Compte les dés de vie d'une expression ("3", "3d8", "2d8 + 1d10").
     * Retourne {@code fallback} si rien n'est lisible.
     */
    static int countHitDice(String expr, int fallback) {
        return RulesEngine.countHitDice(expr, fallback);
    }

}