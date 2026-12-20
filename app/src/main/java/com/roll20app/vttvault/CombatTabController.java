package com.roll20app.vttvault;

import android.graphics.Color;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;

/**
 * Onglet « Combat » : bandeau d'état, ressources de classe, CA / initiative / vitesse, PV, dés de vie, jets contre la mort, attaques et inventaire.
 * Extrait de {@link MainActivity} : l'état partagé (fiche courante, mode édition…) reste dans
 * l'activité, les vues propres à cette zone vivent ici.
 */
final class CombatTabController {

    private final MainActivity a;
    LinearLayout attacksListContainer;
    Button btnEffectsBadge;
    /** « ↶ » : visible seulement s'il y a une modification de PV à annuler. */
    Button btnUndoHp;
    Button btnEndConcentration;
    View conditionsScroll;
    LinearLayout equipmentListContainer;
    String equipmentQuery = "";
    String equipmentSort = "";
    ProgressBar hpProgressBar;
    View resourcesActionsRow;
    LinearLayout resourcesContainer;
    LinearLayout statusConditionsRow;
    TextView tvArmorSummary;
    TextView tvCoinSummary;
    TextView tvConcentration;

    CombatTabController(MainActivity a) {
        this.a = a;
    }

    LinearLayout buildCombatSection() {
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(buildStatusBand());
        col.addView(buildResourcesBox());

        LinearLayout topRow = new LinearLayout(a);
        topRow.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout acShield = new LinearLayout(a);
        acShield.setOrientation(LinearLayout.VERTICAL);
        acShield.setGravity(Gravity.CENTER);
        acShield.setPadding(
                R20UiFactory.dp(a, 6), R20UiFactory.dp(a, 8),
                R20UiFactory.dp(a, 6), R20UiFactory.dp(a, 10)
        );
        acShield.setBackground(R20UiFactory.shieldDrawable(a));
        a.etAc = R20UiFactory.createR20Input(a, "10", InputType.TYPE_CLASS_NUMBER, a.isEditMode, s -> {
            if (!a.isBindingUI && a.currentCharacter != null) {
                a.currentCharacter.ac = Math.max(0, a.parseIntSafe(s, a.currentCharacter.ac));
                a.persistCurrentCharacter();
            }
        });
        a.etAc.setGravity(Gravity.CENTER);
        a.etAc.setTextSize(20f);
        a.etAc.setTypeface(null, Typeface.BOLD);
        acShield.addView(a.etAc);
        TextView acLbl = new TextView(a);
        acLbl.setText("CLASSE D'ARMURE");
        ResponsiveLayout.captionText(acLbl, 8.5f);
        acLbl.setTypeface(null, Typeface.BOLD);
        acLbl.setTextColor(R20UiFactory.COLOR_MUTED);
        acLbl.setGravity(Gravity.CENTER);
        acShield.addView(acLbl);

        LinearLayout initBox = R20UiFactory.createR20Box(a);
        initBox.setGravity(Gravity.CENTER);
        a.tvInitiative = new TextView(a);
        a.tvInitiative.setText("+0");
        a.tvInitiative.setTextSize(20f);
        a.tvInitiative.setTypeface(null, Typeface.BOLD);
        a.tvInitiative.setTextColor(R20UiFactory.COLOR_INK);
        a.tvInitiative.setGravity(Gravity.CENTER);
        a.tvInitiative.setOnClickListener(v -> {
            if (a.currentCharacter != null) {
                a.rollCheck(
                        "Initiative",
                        CharacterSheet.getAbilityMod(a.currentCharacter.getAbility("dex")),
                        RulesEngine.RollKind.INITIATIVE,
                        "dex"
                );
            }
        });
        initBox.addView(a.tvInitiative);
        R20UiFactory.addBoxFooterTitle(a, initBox, "Initiative 🎲");

        LinearLayout speedBox = R20UiFactory.createR20Box(a);
        speedBox.setGravity(Gravity.CENTER);
        a.etSpeed = R20UiFactory.createR20Input(a, "9 m", InputType.TYPE_CLASS_TEXT, a.isEditMode, s -> {
            if (!a.isBindingUI && a.currentCharacter != null) {
                a.currentCharacter.speed = s;
                a.persistCurrentCharacter();
            }
        });
        a.etSpeed.setGravity(Gravity.CENTER);
        a.etSpeed.setTextSize(17f);
        a.etSpeed.setTypeface(null, Typeface.BOLD);
        speedBox.addView(a.etSpeed);
        R20UiFactory.addBoxFooterTitle(a, speedBox, "Vitesse");

        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        tLp.setMargins(R20UiFactory.dp(a, 3), 0, R20UiFactory.dp(a, 3), R20UiFactory.dp(a, 8));
        topRow.addView(acShield, tLp);
        topRow.addView(initBox, tLp);
        topRow.addView(speedBox, tLp);
        col.addView(topRow);

        LinearLayout hpBox = R20UiFactory.createR20Box(a);
        LinearLayout maxRow = new LinearLayout(a);
        maxRow.setOrientation(LinearLayout.HORIZONTAL);
        maxRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView maxLbl = new TextView(a);
        maxLbl.setText("POINTS DE VIE MAX");
        maxLbl.setTextSize(9.5f);
        maxLbl.setTypeface(null, Typeface.BOLD);
        maxLbl.setTextColor(R20UiFactory.COLOR_MUTED);
        maxRow.addView(maxLbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        a.etHpMax = R20UiFactory.createR20Input(a, "10", InputType.TYPE_CLASS_NUMBER, a.isEditMode, s -> {
            if (!a.isBindingUI && a.currentCharacter != null) {
                a.currentCharacter.hpMax = Math.max(1, a.parseIntSafe(s, a.currentCharacter.hpMax));
                updateHpBar();
                a.persistCurrentCharacter();
            }
        });
        a.etHpMax.setGravity(Gravity.END);
        a.etHpMax.setTypeface(null, Typeface.BOLD);
        maxRow.addView(a.etHpMax, new LinearLayout.LayoutParams(
                R20UiFactory.dp(a, 64), ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        hpBox.addView(maxRow);

        LinearLayout curRow = new LinearLayout(a);
        curRow.setOrientation(LinearLayout.HORIZONTAL);
        curRow.setGravity(Gravity.CENTER_VERTICAL);
        Button btnMinus = R20UiFactory.createPillButton(a, "-1", Parchment.ACCENT_TINT, Parchment.ACCENT_INK, Parchment.ACCENT_SOFT);
        btnMinus.setOnClickListener(v -> adjustHp(-1));
        curRow.addView(btnMinus);

        a.etHpCurrent = R20UiFactory.createR20Input(a, "10", InputType.TYPE_CLASS_NUMBER, a.isEditMode, s -> {
            if (!a.isBindingUI && a.currentCharacter != null) {
                a.currentCharacter.hpCurrent = Math.max(0, a.parseIntSafe(s, a.currentCharacter.hpCurrent));
                updateHpBar();
                a.persistCurrentCharacter();
            }
        });
        a.etHpCurrent.setGravity(Gravity.CENTER);
        a.etHpCurrent.setTextSize(26f);
        a.etHpCurrent.setTypeface(null, Typeface.BOLD);
        curRow.addView(a.etHpCurrent, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button btnPlus = R20UiFactory.createPillButton(a, "+1", Parchment.GREEN_TINT, Parchment.GREEN_INK, Parchment.GREEN_BORDER);
        btnPlus.setOnClickListener(v -> adjustHp(1));
        curRow.addView(btnPlus);
        hpBox.addView(curRow);

        hpProgressBar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        hpProgressBar.setMax(100);
        hpBox.addView(hpProgressBar);

        LinearLayout tempRow = new LinearLayout(a);
        tempRow.setOrientation(LinearLayout.HORIZONTAL);
        tempRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView tempLbl = new TextView(a);
        tempLbl.setText("POINTS DE VIE TEMPORAIRES");
        tempLbl.setTextSize(9.5f);
        tempLbl.setTypeface(null, Typeface.BOLD);
        tempLbl.setTextColor(R20UiFactory.COLOR_MUTED);
        tempRow.addView(tempLbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        a.etHpTemp = R20UiFactory.createR20Input(a, "0", InputType.TYPE_CLASS_NUMBER, a.isEditMode, s -> {
            if (!a.isBindingUI && a.currentCharacter != null) {
                a.currentCharacter.hpTemp = Math.max(0, a.parseIntSafe(s, 0));
                a.persistCurrentCharacter();
            }
        });
        a.etHpTemp.setGravity(Gravity.END);
        a.etHpTemp.setTextColor(Parchment.INFO_INK);
        a.etHpTemp.setTypeface(null, Typeface.BOLD);
        tempRow.addView(a.etHpTemp, new LinearLayout.LayoutParams(
                R20UiFactory.dp(a, 64), ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        hpBox.addView(tempRow);
        R20UiFactory.addBoxFooterTitle(a, hpBox, "Points de vie actuels");
        col.addView(hpBox);

        LinearLayout hdDsRow = new LinearLayout(a);
        // Côte à côte si la place le permet ; sinon empilées (cases des jets contre la mort jamais rognées).
        boolean sideBySide = ResponsiveLayout.sideBySide(ResponsiveLayout.widthDp(a), ResponsiveLayout.fontScale(a));
        hdDsRow.setOrientation(sideBySide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);

        LinearLayout hdBox = R20UiFactory.createR20Box(a);
        a.etHitDiceTotal = R20UiFactory.createR20Input(a, "Total (ex: 3d8)", InputType.TYPE_CLASS_TEXT, a.isEditMode, s -> {
            if (!a.isBindingUI && a.currentCharacter != null) {
                a.currentCharacter.hitDiceTotal = s;
                a.persistCurrentCharacter();
            }
        });
        a.etHitDiceTotal.setTextSize(11f);
        hdBox.addView(a.etHitDiceTotal);

        a.etHitDiceCurrent = R20UiFactory.createR20Input(a, "3", InputType.TYPE_CLASS_TEXT, a.isEditMode, s -> {
            if (!a.isBindingUI && a.currentCharacter != null) {
                a.currentCharacter.hitDiceCurrent = s;
                a.persistCurrentCharacter();
            }
        });
        a.etHitDiceCurrent.setGravity(Gravity.CENTER);
        a.etHitDiceCurrent.setTypeface(null, Typeface.BOLD);
        a.etHitDiceCurrent.setTextSize(16f);
        hdBox.addView(a.etHitDiceCurrent);
        R20UiFactory.addBoxFooterTitle(a, hdBox, "Dés de vie");

        LinearLayout dsBox = R20UiFactory.createR20Box(a);
        LinearLayout succRow = new LinearLayout(a);
        succRow.setOrientation(LinearLayout.HORIZONTAL);
        succRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView sLbl = new TextView(a);
        sLbl.setText("SUCCÈS ");
        sLbl.setTextSize(9f);
        sLbl.setTypeface(null, Typeface.BOLD);
        succRow.addView(sLbl);
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            CheckBox cb = new CheckBox(a);
            cb.setOnCheckedChangeListener((bv, checked) -> {
                if (!a.isBindingUI && a.currentCharacter != null) {
                    a.currentCharacter.deathSuccess[idx] = checked;
                    a.persistCurrentCharacter();
                }
            });
            a.deathSuccessBoxes[i] = cb;
            succRow.addView(cb);
        }
        dsBox.addView(succRow);

        LinearLayout failRow = new LinearLayout(a);
        failRow.setOrientation(LinearLayout.HORIZONTAL);
        failRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView fLbl = new TextView(a);
        fLbl.setText("ÉCHECS ");
        fLbl.setTextSize(9f);
        fLbl.setTypeface(null, Typeface.BOLD);
        failRow.addView(fLbl);
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            CheckBox cb = new CheckBox(a);
            cb.setOnCheckedChangeListener((bv, checked) -> {
                if (!a.isBindingUI && a.currentCharacter != null) {
                    a.currentCharacter.deathFail[idx] = checked;
                    a.persistCurrentCharacter();
                }
            });
            a.deathFailBoxes[i] = cb;
            failRow.addView(cb);
        }
        dsBox.addView(failRow);
        Button deathRoll = R20UiFactory.createPillButton(a, "🎲 Jet d20", R20UiFactory.COLOR_R20_RED_TINT, Parchment.ACCENT_INK, Parchment.ACCENT_SOFT);
        deathRoll.setContentDescription("Jet contre la mort");
        deathRoll.setOnClickListener(v -> ExtensionDialogs.showDeathSaves(a, a.currentCharacter, a.diceTray, a::refreshAfterSession));
        dsBox.addView(deathRoll);
        R20UiFactory.addBoxFooterTitle(a, dsBox, "Sauvegardes mort");

        LinearLayout.LayoutParams halfLp = sideBySide
                ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        halfLp.setMargins(R20UiFactory.dp(a, 3), 0, R20UiFactory.dp(a, 3), R20UiFactory.dp(a, 8));
        hdDsRow.addView(hdBox, halfLp);
        hdDsRow.addView(dsBox, new LinearLayout.LayoutParams(halfLp));
        col.addView(hdDsRow);

        LinearLayout atkBox = R20UiFactory.createR20Box(a);
        attacksListContainer = new LinearLayout(a);
        attacksListContainer.setOrientation(LinearLayout.VERTICAL);
        atkBox.addView(attacksListContainer);

        a.btnAddAttack = R20UiFactory.createDashedAddButton(a, "+ Ajouter une attaque", R20UiFactory.COLOR_R20_RED);
        a.btnAddAttack.setOnClickListener(v -> {
            if (a.currentCharacter == null) return;
            a.currentCharacter.attacks.add(new CharacterSheet.AttackItem("Nouvelle attaque", "+2", "1d6"));
            renderAttacksList();
            a.persistCurrentCharacter();
        });
        atkBox.addView(a.btnAddAttack);
        R20UiFactory.addBoxFooterTitle(a, atkBox, "Attaques et incantations");
        col.addView(atkBox);

        LinearLayout eqBox = R20UiFactory.createR20Box(a);
        GridLayout coinsGrid = new GridLayout(a);
        coinsGrid.setColumnCount(5);
        String[][] coinDefs = {{"cp", "PC"}, {"sp", "PA"}, {"ep", "PE"}, {"gp", "PO"}, {"pp", "PP"}};
        for (String[] cd : coinDefs) {
            LinearLayout cCell = new LinearLayout(a);
            cCell.setOrientation(LinearLayout.VERTICAL);
            cCell.setGravity(Gravity.CENTER);
            cCell.setBackground(R20UiFactory.roundedBox(a, Parchment.CARD, Parchment.HINT, 1, 6));
            cCell.setPadding(
                    R20UiFactory.dp(a, 2), R20UiFactory.dp(a, 2),
                    R20UiFactory.dp(a, 2), R20UiFactory.dp(a, 2)
            );

            TextView cl = new TextView(a);
            cl.setText(cd[1]);
            cl.setTextSize(8.5f);
            cl.setTypeface(null, Typeface.BOLD);
            cl.setTextColor(Parchment.ACCENT_INK);
            cl.setGravity(Gravity.CENTER);
            cCell.addView(cl);

            EditText ce = R20UiFactory.createR20Input(a, "0", InputType.TYPE_CLASS_NUMBER, a.isEditMode, s -> {
                if (!a.isBindingUI && a.currentCharacter != null) {
                    a.currentCharacter.coins.put(cd[0], Math.max(0, a.parseIntSafe(s, 0)));
                    refreshInventorySummaries();
                    a.persistCurrentCharacter();
                }
            });
            ce.setGravity(Gravity.CENTER);
            ce.setTextSize(11.5f);
            ce.setTypeface(null, Typeface.BOLD);
            cCell.addView(ce);
            a.coinInputs.put(cd[0], ce);
            a.coinCells.put(cd[0], cCell);

            GridLayout.LayoutParams cLp = new GridLayout.LayoutParams();
            cLp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            cLp.width = 0;
            cLp.setMargins(R20UiFactory.dp(a, 2), 0, R20UiFactory.dp(a, 2), R20UiFactory.dp(a, 6));
            coinsGrid.addView(cCell, cLp);
        }
        eqBox.addView(coinsGrid);

        LinearLayout purseRow = new LinearLayout(a);
        a.purseRow = purseRow;
        purseRow.setOrientation(LinearLayout.HORIZONTAL);
        purseRow.setGravity(Gravity.CENTER_VERTICAL);
        tvCoinSummary = new TextView(a);
        tvCoinSummary.setTextSize(10.5f);
        tvCoinSummary.setTextColor(R20UiFactory.COLOR_MUTED);
        purseRow.addView(tvCoinSummary, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button btnPurse = R20UiFactory.createPillButton(a, "💱 Bourse", Parchment.SURFACE, R20UiFactory.COLOR_INK, Parchment.BORDER);
        btnPurse.setContentDescription("Bourse : conversion et paiements");
        btnPurse.setOnClickListener(v -> ExtensionDialogs.showCoinPurse(a, a.currentCharacter, a::refreshAfterSession));
        purseRow.addView(btnPurse);
        eqBox.addView(purseRow);

        LinearLayout acRow = new LinearLayout(a);
        acRow.setOrientation(LinearLayout.HORIZONTAL);
        acRow.setGravity(Gravity.CENTER_VERTICAL);
        tvArmorSummary = new TextView(a);
        tvArmorSummary.setTextSize(10.5f);
        tvArmorSummary.setTextColor(R20UiFactory.COLOR_MUTED);
        acRow.addView(tvArmorSummary, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button btnAc = R20UiFactory.createPillButton(a, "🛡 CA", Parchment.SURFACE, R20UiFactory.COLOR_INK, Parchment.BORDER);
        btnAc.setContentDescription("Classe d'armure calculée");
        btnAc.setOnClickListener(v -> ExtensionDialogs.showArmorClass(a, a.currentCharacter, () -> {
            if (a.currentCharacter != null && a.etAc != null) {
                a.isBindingUI = true;
                try {
                    a.etAc.setText(String.valueOf(a.currentCharacter.ac));
                } finally {
                    a.isBindingUI = false;
                }
            }
            a.refreshAfterSession();
        }));
        acRow.addView(btnAc);
        eqBox.addView(acRow);

        LinearLayout searchRow = new LinearLayout(a);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        EditText eqSearch = new EditText(a);
        eqSearch.setHint("🔎 Rechercher un objet");
        eqSearch.setSingleLine(true);
        eqSearch.setTextSize(12.5f);
        eqSearch.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                equipmentQuery = s.toString();
                renderEquipmentList();
            }
        });
        searchRow.addView(eqSearch, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Spinner eqSort = new Spinner(a);
        String[] sortLabels = {"Ordre", "Nom", "Poids", "Catégorie"};
        String[] sortKeys = {"", InventoryRules.SORT_NAME, InventoryRules.SORT_WEIGHT, InventoryRules.SORT_CATEGORY};
        eqSort.setAdapter(new ArrayAdapter<>(a, android.R.layout.simple_spinner_dropdown_item, sortLabels));
        eqSort.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                String k = sortKeys[Math.max(0, Math.min(sortKeys.length - 1, position))];
                if (!k.equals(equipmentSort)) {
                    equipmentSort = k;
                    renderEquipmentList();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        searchRow.addView(eqSort);
        eqBox.addView(searchRow);

        equipmentListContainer = new LinearLayout(a);
        equipmentListContainer.setOrientation(LinearLayout.VERTICAL);
        eqBox.addView(equipmentListContainer);

        a.btnAddEquipment = R20UiFactory.createDashedAddButton(a, "+ Ajouter un objet", R20UiFactory.COLOR_BORDER);
        a.btnAddEquipment.setOnClickListener(v -> {
            if (a.currentCharacter == null) return;
            a.currentCharacter.equipment.add(new CharacterSheet.EquipmentItem("Nouvel objet", 1));
            renderEquipmentList();
            a.persistCurrentCharacter();
        });
        eqBox.addView(a.btnAddEquipment);
        R20UiFactory.addBoxFooterTitle(a, eqBox, "Équipement");
        col.addView(eqBox);

        return col;
    }

    void updateHpBar() {
        if (a.currentCharacter == null) return;
        int pct = a.currentCharacter.hpMax > 0
                ? Math.max(0, Math.min(100, (a.currentCharacter.hpCurrent * 100) / a.currentCharacter.hpMax))
                : 0;
        hpProgressBar.setProgress(pct);
    }

    void renderAttacksList() {
        attacksListContainer.removeAllViews();
        if (a.currentCharacter == null) return;
        for (int i = 0; i < a.currentCharacter.attacks.size(); i++) {
            final int idx = i;
            CharacterSheet.AttackItem atk = a.currentCharacter.attacks.get(i);
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, R20UiFactory.dp(a, 3), 0, R20UiFactory.dp(a, 3));

            EditText nameEd = R20UiFactory.createR20Input(a, "Nom", InputType.TYPE_CLASS_TEXT, a.isEditMode, s -> {
                atk.name = s;
                a.persistCurrentCharacter();
            });
            nameEd.setText(atk.name);
            nameEd.setTypeface(null, Typeface.BOLD);
            row.addView(nameEd, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f));

            Button bonusBtn = R20UiFactory.createPillButton(
                    a, atk.bonus, R20UiFactory.COLOR_R20_RED_TINT, Parchment.ACCENT_INK, Parchment.ACCENT_SOFT
            );
            bonusBtn.setOnClickListener(v -> {
                int b = a.parseIntSafe(atk.bonus, 0);
                a.rollCheck("Jet d'attaque — " + atk.name, b, RulesEngine.RollKind.ATTACK, null);
            });
            row.addView(bonusBtn);

            EditText dmgEd = R20UiFactory.createR20Input(a, "Dégâts", InputType.TYPE_CLASS_TEXT, a.isEditMode, s -> {
                atk.damage = s;
                a.persistCurrentCharacter();
            });
            dmgEd.setText(atk.damage);
            row.addView(dmgEd, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button dmgRoll = R20UiFactory.createPillButton(a, "🎲", Color.TRANSPARENT, R20UiFactory.COLOR_R20_RED, Color.TRANSPARENT);
            dmgRoll.setContentDescription("Lancer les dégâts");
            dmgRoll.setOnClickListener(v -> {
                String expr = RulesEngine.extractDiceExpression(atk.damage);
                if (expr == null || RulesEngine.parseDiceExpression(expr) == null) {
                    Toast.makeText(a, "Aucun jet de dés lisible (ex. 1d8 + 3)", Toast.LENGTH_SHORT).show();
                    return;
                }
                a.diceTray.showContextualRoll("Dégâts — " + atk.name, expr, RulesEngine.RollMode.NORMAL, 20);
            });
            row.addView(dmgRoll);

            Button del = R20UiFactory.createPillButton(a, "✕", Color.TRANSPARENT, R20UiFactory.COLOR_MUTED, Color.TRANSPARENT);
            del.setVisibility(a.isEditMode ? View.VISIBLE : View.GONE);
            del.setOnClickListener(v -> {
                a.currentCharacter.attacks.remove(idx);
                renderAttacksList();
                a.persistCurrentCharacter();
            });
            row.addView(del);

            attacksListContainer.addView(row);
        }
    }

    /** Inventaire déplié par l'utilisateur (sinon replié au-delà de {@link ListFolding#LIMIT} objets). */
    boolean equipmentExpanded;

    void renderEquipmentList() {
        equipmentListContainer.removeAllViews();
        if (a.currentCharacter == null) return;
        refreshInventorySummaries();
        List<CharacterSheet.EquipmentItem> visible = InventoryRules.filterAndSort(a.currentCharacter.equipment, equipmentQuery, equipmentSort);
        if (visible.isEmpty() && !a.currentCharacter.equipment.isEmpty()) {
            TextView none = new TextView(a);
            none.setText("Aucun objet ne correspond à « " + equipmentQuery + " »");
            none.setTextSize(11.5f);
            none.setTextColor(R20UiFactory.COLOR_MUTED);
            equipmentListContainer.addView(none);
        }
        boolean fold = a.uiOptions.isEnabled(UiOptions.Flag.COLLAPSE_LONG_LISTS);
        boolean filtering = equipmentQuery != null && !equipmentQuery.trim().isEmpty();
        int shown = ListFolding.visibleCount(visible.size(), fold, equipmentExpanded, filtering);
        for (CharacterSheet.EquipmentItem item : visible.subList(0, shown)) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            EditText qtyEd = R20UiFactory.createR20Input(a, "1", InputType.TYPE_CLASS_NUMBER, a.isEditMode, s -> {
                item.qty = Math.max(0, a.parseIntSafe(s, item.qty));
                a.persistCurrentCharacter();
            });
            qtyEd.setText(String.valueOf(item.qty));
            qtyEd.setGravity(Gravity.CENTER);
            qtyEd.setTypeface(null, Typeface.BOLD);
            row.addView(qtyEd, new LinearLayout.LayoutParams(
                    R20UiFactory.dp(a, 38), ViewGroup.LayoutParams.WRAP_CONTENT
            ));

            EditText nameEd = R20UiFactory.createR20Input(a, "Objet", InputType.TYPE_CLASS_TEXT, a.isEditMode, s -> {
                item.name = s;
                a.persistCurrentCharacter();
            });
            nameEd.setText(item.name);
            row.addView(nameEd, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            String tags = (item.equipped ? "E" : "") + (item.attuned ? "✦" : item.requiresAttunement ? "◇" : "")
                    + (!InventoryRules.effectiveArmorType(item).isEmpty() ? "🛡" : "");
            if (!tags.isEmpty()) {
                TextView tag = new TextView(a);
                tag.setText(tags);
                tag.setTextSize(11f);
                tag.setTypeface(null, Typeface.BOLD);
                tag.setTextColor(item.equipped ? Parchment.GREEN : R20UiFactory.COLOR_MUTED);
                tag.setContentDescription((item.equipped ? "Équipé. " : "") + (item.attuned ? "Harmonisé. " : ""));
                tag.setPadding(R20UiFactory.dp(a, 4), 0, R20UiFactory.dp(a, 2), 0);
                row.addView(tag);
            }
            Button cfg = R20UiFactory.createPillButton(a, "⚙", Color.TRANSPARENT, R20UiFactory.COLOR_MUTED, Color.TRANSPARENT);
            cfg.setContentDescription("Détails de " + item.name);
            cfg.setOnClickListener(v -> ExtensionDialogs.showEquipmentEditor(a, a.currentCharacter, item, () -> {
                renderEquipmentList();
                a.persistCurrentCharacter();
            }));
            row.addView(cfg);

            Button del = R20UiFactory.createPillButton(a, "✕", Color.TRANSPARENT, R20UiFactory.COLOR_MUTED, Color.TRANSPARENT);
            del.setVisibility(a.isEditMode ? View.VISIBLE : View.GONE);
            del.setOnClickListener(v -> {
                a.currentCharacter.equipment.remove(item);
                renderEquipmentList();
                a.persistCurrentCharacter();
            });
            row.addView(del);

            equipmentListContainer.addView(row);
        }
        if (ListFolding.needsToggle(visible.size(), fold, filtering)) {
            equipmentListContainer.addView(R20UiFactory.createFoldToggle(a, ListFolding.toggleLabel(visible.size(), equipmentExpanded, "objets"), () -> {
                equipmentExpanded = !equipmentExpanded;
                renderEquipmentList();
            }));
        }
    }

    void adjustHp(int delta) {
        if (a.currentCharacter == null) return;
        a.markHpBaseline();
        if (delta < 0) {
            // Les PV temporaires absorbent les dégâts en premier.
            int[] r = RulesEngine.applyDamage(a.currentCharacter.hpCurrent, a.currentCharacter.hpTemp, -delta);
            a.currentCharacter.hpCurrent = r[0];
            a.currentCharacter.hpTemp = r[1];
            if (a.currentCharacter.concentrationSpell != null && !a.currentCharacter.concentrationSpell.isEmpty()) {
                Toast.makeText(a, "Concentration (" + a.currentCharacter.concentrationSpell
                        + ") : JS de CON DD " + RulesEngine.concentrationDc(-delta) + " — utilisez « 💥 Dégâts » pour le lancer",
                        Toast.LENGTH_SHORT).show();
            }
        } else {
            a.currentCharacter.hpCurrent = RulesEngine.applyHealing(a.currentCharacter.hpCurrent, a.currentCharacter.hpMax, delta);
        }
        a.refreshAfterSession();
    }

    View buildStatusBand() {
        LinearLayout band = R20UiFactory.createR20Box(a);

        LinearLayout concRow = new LinearLayout(a);
        concRow.setOrientation(LinearLayout.HORIZONTAL);
        concRow.setGravity(Gravity.CENTER_VERTICAL);
        tvConcentration = new TextView(a);
        tvConcentration.setTextSize(12.5f);
        tvConcentration.setTypeface(null, Typeface.BOLD);
        tvConcentration.setTextColor(Parchment.MAGIC_INK);
        tvConcentration.setOnClickListener(v -> SessionDialogs.showSetConcentration(a, a.currentCharacter, a::refreshAfterSession));
        concRow.addView(tvConcentration, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        btnEndConcentration = R20UiFactory.createPillButton(a, "✕", Color.TRANSPARENT, R20UiFactory.COLOR_MUTED, Parchment.BORDER);
        btnEndConcentration.setContentDescription("Mettre fin à la concentration");
        btnEndConcentration.setOnClickListener(v -> {
            if (a.currentCharacter == null || a.currentCharacter.concentrationSpell.isEmpty()) return;
            a.currentCharacter.addLog("Fin de concentration (" + a.currentCharacter.concentrationSpell + ")");
            a.currentCharacter.concentrationSpell = "";
            a.refreshAfterSession();
        });
        concRow.addView(btnEndConcentration);
        band.addView(concRow);

        btnEffectsBadge = R20UiFactory.createPillButton(a, "", Parchment.GOLD_TINT, Parchment.GOLD_INK, Parchment.GOLD_BORDER);
        btnEffectsBadge.setContentDescription("Ouvrir Effets et Malus");
        btnEffectsBadge.setMinimumHeight(R20UiFactory.dp(a, DisplayProfile.MIN_TOUCH_DP));
        btnEffectsBadge.setMinHeight(R20UiFactory.dp(a, DisplayProfile.MIN_TOUCH_DP));
        btnEffectsBadge.setOnClickListener(v -> EffectsDialogs.showEffectsPanel(a, a.currentCharacter, a::refreshAfterSession));
        btnEffectsBadge.setVisibility(View.GONE);
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.topMargin = R20UiFactory.dp(a, 4);
        band.addView(btnEffectsBadge, badgeLp);

        HorizontalScrollView condScroll = new HorizontalScrollView(a);
        conditionsScroll = condScroll;
        condScroll.setHorizontalScrollBarEnabled(false);
        statusConditionsRow = new LinearLayout(a);
        statusConditionsRow.setOrientation(LinearLayout.HORIZONTAL);
        statusConditionsRow.setPadding(0, R20UiFactory.dp(a, 4), 0, R20UiFactory.dp(a, 4));
        condScroll.addView(statusConditionsRow);
        band.addView(condScroll);

        String[][] defs = {{"💥 Dégâts", "dmg"}, {"💚 Soins", "heal"}, {"🛡 PV temp.", "temp"}, {"⚠️ Effets", "cond"}};
        List<View> buttons = new java.util.ArrayList<>();
        for (String[] d : defs) {
            Button b = R20UiFactory.createPillButton(a, d[0], Parchment.SURFACE, R20UiFactory.COLOR_INK, Parchment.BORDER);
            b.setOnClickListener(v -> runQuickAction(d[1]));
            buttons.add(b);
        }
        // 4 colonnes, ou 2 × 2 si le budget texte est faible (petit écran / grande police).
        LinearLayout actions = ResponsiveLayout.grid(a, buttons,
                ResponsiveLayout.quickActionColumns(ResponsiveLayout.widthDp(a), ResponsiveLayout.fontScale(a)), 4);
        btnUndoHp = undoButton(a);
        ((LinearLayout) actions.getChildAt(actions.getChildCount() - 1)).addView(btnUndoHp);
        band.addView(actions);

        R20UiFactory.addBoxFooterTitle(a, band, "État en jeu");
        return band;
    }

    /** Bouton compact d'annulation des PV, partagé par l'onglet Combat et le HUD. */
    static Button undoButton(MainActivity a) {
        Button b = R20UiFactory.createPillButton(a, "↶", Parchment.SURFACE, R20UiFactory.COLOR_INK, Parchment.BORDER);
        b.setContentDescription("Annuler la dernière modification des PV");
        b.setMinWidth(R20UiFactory.dp(a, Parchment.TOUCH_DP));
        b.setMinimumWidth(R20UiFactory.dp(a, Parchment.TOUCH_DP));
        b.setOnClickListener(v -> a.undoLastHpChange());
        b.setVisibility(View.GONE);
        return b;
    }

    void refreshStatusBand() {
        if (btnUndoHp != null) btnUndoHp.setVisibility(a.hpHistory.canUndo() ? View.VISIBLE : View.GONE);
        if (tvConcentration == null || statusConditionsRow == null || a.currentCharacter == null) return;
        String conc = a.currentCharacter.concentrationSpell != null ? a.currentCharacter.concentrationSpell : "";
        // Anti-surcharge : sans concentration, la ligne disparaît (choix via le panneau « Effets »).
        tvConcentration.setText("🧠 Concentration : " + conc);
        if (tvConcentration.getParent() instanceof View) {
            ((View) tvConcentration.getParent()).setVisibility(conc.isEmpty() ? View.GONE : View.VISIBLE);
        }

        if (btnEffectsBadge != null) {
            // Badge compact : au plus « N malus » (la concentration a déjà sa ligne dédiée).
            String badge = UiOptions.effectsBadge(a.currentCharacter.conditions, "");
            boolean show = a.uiOptions.isEnabled(UiOptions.Flag.EFFECTS_PANEL) && !badge.isEmpty();
            btnEffectsBadge.setText(badge + "  ›");
            btnEffectsBadge.setVisibility(show ? View.VISIBLE : View.GONE);
        }
        boolean listOnSheet = a.uiOptions.isEnabled(UiOptions.Flag.CONDITIONS_ON_SHEET) && !a.currentCharacter.conditions.isEmpty();
        if (conditionsScroll != null) conditionsScroll.setVisibility(listOnSheet ? View.VISIBLE : View.GONE);
        statusConditionsRow.removeAllViews();
        if (!listOnSheet) return;
        for (String key : a.currentCharacter.conditions) {
            RulesEngine.Condition c = RulesEngine.Condition.fromKey(key);
            if (c == null) continue;
            Button chip = R20UiFactory.createPillButton(a, c.label, Parchment.GOLD_TINT, Parchment.GOLD_INK, Parchment.GOLD_BORDER);
            chip.setTextSize(10.5f);
            chip.setOnClickListener(v -> SessionDialogs.showConditionReminder(a, c));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = R20UiFactory.dp(a, 6);
            statusConditionsRow.addView(chip, lp);
        }
    }

    View buildResourcesBox() {
        LinearLayout box = R20UiFactory.createR20Box(a);
        resourcesContainer = new LinearLayout(a);
        resourcesContainer.setOrientation(LinearLayout.VERTICAL);
        box.addView(resourcesContainer);
        LinearLayout actions = new LinearLayout(a);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button sync = R20UiFactory.createPillButton(a, "⟳ Ressources de classe", Parchment.SURFACE, R20UiFactory.COLOR_INK, Parchment.BORDER);
        sync.setOnClickListener(v -> {
            if (a.currentCharacter == null) return;
            int n = a.currentCharacter.syncClassResources();
            Toast.makeText(a, n == 0 ? "Ressources déjà à jour" : n + " ressource(s) mise(s) à jour", Toast.LENGTH_SHORT).show();
            a.refreshAfterSession();
        });
        Button add = R20UiFactory.createPillButton(a, "+ Ressource", Parchment.SURFACE, R20UiFactory.COLOR_INK, Parchment.BORDER);
        add.setOnClickListener(v -> SessionDialogs.showResourceEditor(a, a.currentCharacter, null, a::refreshAfterSession));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(R20UiFactory.dp(a, 2), R20UiFactory.dp(a, 4), R20UiFactory.dp(a, 2), 0);
        actions.addView(sync, lp);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp2.setMargins(R20UiFactory.dp(a, 2), R20UiFactory.dp(a, 4), R20UiFactory.dp(a, 2), 0);
        actions.addView(add, lp2);
        box.addView(actions);
        resourcesActionsRow = actions;
        R20UiFactory.addBoxFooterTitle(a, box, "Ressources de classe / sous-classe");
        return box;
    }

    void renderResources() {
        if (resourcesContainer == null) return;
        resourcesContainer.removeAllViews();
        if (a.currentCharacter == null) return;
        boolean empty = a.currentCharacter.resources.isEmpty();
        if (resourcesActionsRow != null) resourcesActionsRow.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (empty) {
            // Boîte vide repliée sur une seule ligne (anti-surcharge) : texte court + deux actions compactes.
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView none = new TextView(a);
            none.setText("Aucune ressource de classe");
            none.setTextSize(11.5f);
            none.setTextColor(R20UiFactory.COLOR_MUTED);
            row.addView(none, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button sync = R20UiFactory.createPillButton(a, "⟳", Parchment.SURFACE, R20UiFactory.COLOR_INK, Parchment.BORDER);
            sync.setContentDescription("Calculer les ressources de classe");
            sync.setOnClickListener(v -> {
                int n = a.currentCharacter.syncClassResources();
                Toast.makeText(a, n == 0 ? "Aucune ressource pour ces classes" : n + " ressource(s) ajoutée(s)", Toast.LENGTH_SHORT).show();
                a.refreshAfterSession();
            });
            row.addView(sync);
            Button add = R20UiFactory.createPillButton(a, "+", Parchment.SURFACE, R20UiFactory.COLOR_INK, Parchment.BORDER);
            add.setContentDescription("Ajouter une ressource");
            add.setOnClickListener(v -> SessionDialogs.showResourceEditor(a, a.currentCharacter, null, a::refreshAfterSession));
            LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            addLp.leftMargin = R20UiFactory.dp(a, 4);
            row.addView(add, addLp);
            resourcesContainer.addView(row);
            return;
        }
        for (CharacterSheet.ResourcePool p : a.currentCharacter.resources) {
            if (p == null) continue;
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, R20UiFactory.dp(a, 2), 0, R20UiFactory.dp(a, 2));
            TextView tv = new TextView(a);
            tv.setText(p.label + "  " + p.current + " / " + p.max + "\n"
                    + (p.sourceClassOrSubclass.isEmpty() ? "" : p.sourceClassOrSubclass + " • ")
                    + "recharge : " + CharacterSheet.ResourcePool.resetLabel(p.resetOn));
            tv.setTextSize(12f);
            tv.setTextColor(p.current > 0 ? R20UiFactory.COLOR_INK : R20UiFactory.COLOR_MUTED);
            tv.setOnClickListener(v -> SessionDialogs.showResourceEditor(a, a.currentCharacter, p, a::refreshAfterSession));
            row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button minus = R20UiFactory.createPillButton(a, "−1", R20UiFactory.COLOR_R20_RED_TINT, Parchment.ACCENT_INK, Parchment.ACCENT_SOFT);
            minus.setContentDescription("Utiliser " + p.label);
            minus.setOnClickListener(v -> {
                if (p.current <= 0) {
                    Toast.makeText(a, p.label + " : épuisé (" + CharacterSheet.ResourcePool.resetLabel(p.resetOn) + ")", Toast.LENGTH_SHORT).show();
                    return;
                }
                p.current--;
                a.refreshAfterSession();
            });
            row.addView(minus);
            Button plus = R20UiFactory.createPillButton(a, "+1", Parchment.SURFACE, R20UiFactory.COLOR_INK, Parchment.BORDER);
            plus.setOnClickListener(v -> {
                if (p.current >= p.max) return;
                p.current++;
                a.refreshAfterSession();
            });
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            plp.leftMargin = R20UiFactory.dp(a, 6);
            row.addView(plus, plp);
            resourcesContainer.addView(row);
        }
    }

    /** Poids porté (équipement + pièces) et capacité de charge (FOR × 15). */
    static String carriedSummary(CharacterSheet c) {
        double lb = InventoryRules.totalWeight(c.equipment) + CoinPurse.weightPounds(c.coins);
        return InventoryRules.formatWeight(lb) + InventoryRules.encumbranceSuffix(lb, c.getAbility("str"));
    }

    /** Résumés de la bourse et de la CA calculée sous l'inventaire. */
    void refreshInventorySummaries() {
        if (a.currentCharacter == null) return;
        if (tvCoinSummary != null) tvCoinSummary.setText(CoinPurse.summary(a.currentCharacter.coins));
        if (tvArmorSummary != null) {
            InventoryRules.ArmorClassResult r = InventoryRules.computeArmorClass(a.currentCharacter);
            tvArmorSummary.setText("CA calculée " + r.total + (r.total != a.currentCharacter.ac ? " (fiche : " + a.currentCharacter.ac + ")" : " ✓")
                    + " • Harmonisation " + InventoryRules.countAttuned(a.currentCharacter.equipment) + "/" + InventoryRules.MAX_ATTUNED
                    + " • Poids " + carriedSummary(a.currentCharacter));
        }
    }

    /** Actions rapides PV / effets, partagées par l'onglet Combat et le HUD de combat. */
    void runQuickAction(String key) {
        if (a.currentCharacter == null) return;
        a.markHpBaseline();
        switch (key) {
            case "dmg":
                if (a.uiOptions.isEnabled(UiOptions.Flag.ADVANCED_DAMAGE)) {
                    ExtensionDialogs.showHpCalculator(a, a.currentCharacter, false, a.diceTray, a::refreshAfterSession);
                } else {
                    SessionDialogs.showDamageDialog(a, a.currentCharacter, a.diceTray, a::refreshAfterSession);
                }
                break;
            case "heal":
                if (a.uiOptions.isEnabled(UiOptions.Flag.ADVANCED_DAMAGE)) {
                    ExtensionDialogs.showHpCalculator(a, a.currentCharacter, true, a.diceTray, a::refreshAfterSession);
                } else {
                    SessionDialogs.showHealDialog(a, a.currentCharacter, a::refreshAfterSession);
                }
                break;
            case "temp":
                SessionDialogs.showTempHpDialog(a, a.currentCharacter, a::refreshAfterSession);
                break;
            default:
                EffectsDialogs.showEffectsPanel(a, a.currentCharacter, a::refreshAfterSession);
                break;
        }
    }
}
