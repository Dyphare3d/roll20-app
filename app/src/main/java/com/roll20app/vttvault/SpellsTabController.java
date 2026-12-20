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
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

/**
 * Onglet « Sorts » : en-tête d'incantation, emplacements, sorts de pacte, liste des sorts et badges.
 * Extrait de {@link MainActivity} : l'état partagé (fiche courante, mode édition…) reste dans
 * l'activité, les vues propres à cette zone vivent ici.
 */
final class SpellsTabController {

    private final MainActivity a;
    LinearLayout pactSlotsBox;
    LinearLayout spellsListContainer;
    TextView tvPactSlots;
    TextView tvPreparedCounter;

    SpellsTabController(MainActivity a) {
        this.a = a;
    }

    LinearLayout buildSpellsSection() {
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);

        LinearLayout headerBox = R20UiFactory.createR20Box(a);
        a.etSpellClass = R20UiFactory.createR20Input(a, "Classe d'incantation", InputType.TYPE_CLASS_TEXT, a.isEditMode, s -> {
            if (!a.isBindingUI && a.currentCharacter != null) {
                a.currentCharacter.spellcastingClass = s;
                a.persistCurrentCharacter();
            }
        });
        a.etSpellClass.setTypeface(null, Typeface.BOLD);
        headerBox.addView(a.etSpellClass);

        a.spinnerSpellAbility = new Spinner(a);
        // Libellés lisibles ; la valeur enregistrée reste la clé (none / int / wis / cha).
        ArrayAdapter<String> spAdapter = new ArrayAdapter<>(
                a, android.R.layout.simple_spinner_dropdown_item, SPELL_ABILITY_LABELS
        );
        a.spinnerSpellAbility.setAdapter(spAdapter);
        a.spinnerSpellAbility.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (a.isBindingUI || a.currentCharacter == null) return;
                if (position < 0 || position >= MainActivity.SPELL_ABILITIES.length) return;
                a.currentCharacter.spellAbility = MainActivity.SPELL_ABILITIES[position];
                a.refreshComputedStats();
                a.persistCurrentCharacter();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        headerBox.addView(a.spinnerSpellAbility);

        LinearLayout dcAtkRow = new LinearLayout(a);
        dcAtkRow.setOrientation(LinearLayout.HORIZONTAL);
        dcAtkRow.setPadding(0, R20UiFactory.dp(a, 6), 0, 0);

        a.tvSpellDc = new TextView(a);
        a.tvSpellDc.setText("DD : —");
        a.tvSpellDc.setTextSize(15f);
        a.tvSpellDc.setTypeface(null, Typeface.BOLD);
        a.tvSpellDc.setTextColor(R20UiFactory.COLOR_R20_RED);
        a.tvSpellDc.setGravity(Gravity.CENTER);
        dcAtkRow.addView(a.tvSpellDc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        a.tvSpellAtk = new TextView(a);
        a.tvSpellAtk.setText("Attaque : —");
        a.tvSpellAtk.setTextSize(15f);
        a.tvSpellAtk.setTypeface(null, Typeface.BOLD);
        a.tvSpellAtk.setTextColor(R20UiFactory.COLOR_R20_RED);
        a.tvSpellAtk.setGravity(Gravity.CENTER);
        dcAtkRow.addView(a.tvSpellAtk, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        headerBox.addView(dcAtkRow);
        R20UiFactory.addBoxFooterTitle(a, headerBox, "Incantation & DD de sauvegarde");
        col.addView(headerBox);

        LinearLayout slotsBox = R20UiFactory.createR20Box(a);
        GridLayout slotsGrid = new GridLayout(a);
        slotsGrid.setColumnCount(3);
        for (int i = 0; i < 9; i++) {
            final int idx = i;
            LinearLayout cell = new LinearLayout(a);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setBackground(R20UiFactory.roundedBox(a, Parchment.CARD, R20UiFactory.COLOR_BORDER_LIGHT, 1, 6));
            cell.setPadding(
                    R20UiFactory.dp(a, 4), R20UiFactory.dp(a, 4),
                    R20UiFactory.dp(a, 4), R20UiFactory.dp(a, 4)
            );

            TextView lvlTv = new TextView(a);
            lvlTv.setText("NIV. " + (i + 1));
            lvlTv.setTextSize(9f);
            lvlTv.setTypeface(null, Typeface.BOLD);
            lvlTv.setTextColor(R20UiFactory.COLOR_MUTED);
            lvlTv.setGravity(Gravity.CENTER);
            cell.addView(lvlTv);

            LinearLayout pair = new LinearLayout(a);
            pair.setOrientation(LinearLayout.HORIZONTAL);
            pair.setGravity(Gravity.CENTER);

            EditText usedEd = R20UiFactory.createR20Input(a, "0", InputType.TYPE_CLASS_NUMBER, a.isEditMode, s -> {
                if (!a.isBindingUI && a.currentCharacter != null) {
                    a.currentCharacter.spellSlotsUsed[idx] = Math.max(0, a.parseIntSafe(s, 0));
                    a.persistCurrentCharacter();
                }
            });
            usedEd.setGravity(Gravity.CENTER);
            usedEd.setTextColor(R20UiFactory.COLOR_R20_RED);
            usedEd.setTypeface(null, Typeface.BOLD);
            a.slotUsedInputs[i] = usedEd;
            pair.addView(usedEd, new LinearLayout.LayoutParams(
                    R20UiFactory.dp(a, 30), ViewGroup.LayoutParams.WRAP_CONTENT
            ));

            TextView slash = new TextView(a);
            slash.setText("/");
            pair.addView(slash);

            EditText maxEd = R20UiFactory.createR20Input(a, "0", InputType.TYPE_CLASS_NUMBER, a.isEditMode, s -> {
                if (!a.isBindingUI && a.currentCharacter != null) {
                    a.currentCharacter.spellSlotsMax[idx] = Math.max(0, a.parseIntSafe(s, 0));
                    a.persistCurrentCharacter();
                }
            });
            maxEd.setGravity(Gravity.CENTER);
            maxEd.setTypeface(null, Typeface.BOLD);
            a.slotMaxInputs[i] = maxEd;
            pair.addView(maxEd, new LinearLayout.LayoutParams(
                    R20UiFactory.dp(a, 30), ViewGroup.LayoutParams.WRAP_CONTENT
            ));

            cell.addView(pair);
            GridLayout.LayoutParams gLp = new GridLayout.LayoutParams();
            gLp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            gLp.width = 0;
            gLp.setMargins(
                    R20UiFactory.dp(a, 2), R20UiFactory.dp(a, 2),
                    R20UiFactory.dp(a, 2), R20UiFactory.dp(a, 2)
            );
            slotCells[i] = cell;
            slotsGrid.addView(cell, gLp);
        }
        slotsBox.addView(slotsGrid);
        btnSlotsToggle = R20UiFactory.createFoldToggle(a, "", () -> {
            showAllSlotLevels = !showAllSlotLevels;
            refreshSlotCells();
        });
        slotsBox.addView(btnSlotsToggle);
        R20UiFactory.addBoxFooterTitle(a, slotsBox, "Emplacements de sorts (Utilisés / Max)");
        col.addView(slotsBox);

        pactSlotsBox = R20UiFactory.createR20Box(a);
        LinearLayout pactRow = new LinearLayout(a);
        pactRow.setOrientation(LinearLayout.HORIZONTAL);
        pactRow.setGravity(Gravity.CENTER_VERTICAL);
        tvPactSlots = new TextView(a);
        tvPactSlots.setTextSize(13f);
        tvPactSlots.setTypeface(null, Typeface.BOLD);
        tvPactSlots.setTextColor(Parchment.MAGIC_INK);
        pactRow.addView(tvPactSlots, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button pactUse = R20UiFactory.createPillButton(a, "Utiliser", R20UiFactory.COLOR_R20_RED_TINT, Parchment.ACCENT_INK, Parchment.ACCENT_SOFT);
        pactUse.setOnClickListener(v -> {
            if (a.currentCharacter == null) return;
            if (a.currentCharacter.pactSlotsUsed >= a.currentCharacter.pactSlotsMax) {
                Toast.makeText(a, "Plus d'emplacement de pacte (repos court)", Toast.LENGTH_SHORT).show();
                return;
            }
            a.currentCharacter.pactSlotsUsed++;
            a.refreshAfterSession();
        });
        pactRow.addView(pactUse);
        Button pactRestore = R20UiFactory.createPillButton(a, "+1", Parchment.SURFACE, R20UiFactory.COLOR_INK, Parchment.BORDER);
        pactRestore.setOnClickListener(v -> {
            if (a.currentCharacter == null || a.currentCharacter.pactSlotsUsed <= 0) return;
            a.currentCharacter.pactSlotsUsed--;
            a.refreshAfterSession();
        });
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prLp.leftMargin = R20UiFactory.dp(a, 6);
        pactRow.addView(pactRestore, prLp);
        pactSlotsBox.addView(pactRow);
        R20UiFactory.addBoxFooterTitle(a, pactSlotsBox, "Magie de pacte (rechargée au repos court)");
        col.addView(pactSlotsBox);

        LinearLayout grimoireBox = R20UiFactory.createR20Box(a);
        spellsListContainer = new LinearLayout(a);
        spellsListContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout prepRow = new LinearLayout(a);
        prepRow.setOrientation(LinearLayout.VERTICAL);
        tvPreparedCounter = new TextView(a);
        tvPreparedCounter.setTextSize(12.5f);
        tvPreparedCounter.setTypeface(null, Typeface.BOLD);
        prepRow.addView(tvPreparedCounter);
        // Deux actions côte à côte (au lieu de deux gros boutons empilés).
        LinearLayout spellActions = new LinearLayout(a);
        spellActions.setOrientation(LinearLayout.HORIZONTAL);
        Button btnPrepare = R20UiFactory.createPillButton(a, "📖 Préparer",
                Parchment.SURFACE, R20UiFactory.COLOR_INK, Parchment.BORDER);
        btnPrepare.setContentDescription("Repos long : changer les sorts préparés");
        btnPrepare.setOnClickListener(v -> SessionDialogs.showPreparedSpellsPicker(a, a.currentCharacter, () -> {
            renderSpellsList();
            a.persistCurrentCharacter();
        }));
        LinearLayout.LayoutParams prepLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        prepLp.rightMargin = R20UiFactory.dp(a, 4);
        spellActions.addView(btnPrepare, prepLp);
        Button btnRituals = R20UiFactory.createPillButton(a, "🕯 Rituels",
                Parchment.SURFACE, R20UiFactory.COLOR_INK, Parchment.BORDER);
        btnRituals.setContentDescription("Rituels lançables sans emplacement");
        btnRituals.setOnClickListener(v -> ExtensionDialogs.showRitualCaster(a, a.currentCharacter, a::refreshAfterSession));
        spellActions.addView(btnRituals, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actLp.topMargin = R20UiFactory.dp(a, 4);
        prepRow.addView(spellActions, actLp);
        prepRow.setPadding(0, 0, 0, R20UiFactory.dp(a, 6));
        grimoireBox.addView(prepRow);
        grimoireBox.addView(spellsListContainer);

        a.btnAddSpell = R20UiFactory.createDashedAddButton(a, "+ Ajouter un sort ou tour de magie", R20UiFactory.COLOR_R20_RED);
        a.btnAddSpell.setOnClickListener(v -> {
            if (a.currentCharacter == null) return;
            a.currentCharacter.spells.add(new CharacterSheet.SpellItem(1, "Nouveau sort", "Évocation", ""));
            renderSpellsList();
            a.persistCurrentCharacter();
        });
        grimoireBox.addView(a.btnAddSpell);
        R20UiFactory.addBoxFooterTitle(a, grimoireBox, "Grimoire & Tours de magie");
        col.addView(grimoireBox);

        return col;
    }

    /** Grimoire déplié par l'utilisateur (sinon replié au-delà de {@link ListFolding#LIMIT} sorts). */
    boolean spellsExpanded;

    /** Libellés affichés pour {@link MainActivity#SPELL_ABILITIES} (même ordre). */
    static final String[] SPELL_ABILITY_LABELS = {"Aucune", "Intelligence", "Sagesse", "Charisme"};

    final View[] slotCells = new View[9];
    Button btnSlotsToggle;
    /** Niveaux d'emplacements vides (0 / 0) affichés à la demande seulement. */
    boolean showAllSlotLevels;

    /** Masque les niveaux d'emplacements sans emplacement (anti-surcharge : 9 cases « 0 / 0 » inutiles). */
    void refreshSlotCells() {
        if (a.currentCharacter == null || btnSlotsToggle == null) return;
        int hidden = 0;
        for (int i = 0; i < 9; i++) {
            boolean used = a.currentCharacter.spellSlotsMax[i] > 0 || a.currentCharacter.spellSlotsUsed[i] > 0;
            boolean show = showAllSlotLevels || used;
            if (!show) hidden++;
            if (slotCells[i] != null) slotCells[i].setVisibility(show ? View.VISIBLE : View.GONE);
        }
        btnSlotsToggle.setVisibility(hidden > 0 || showAllSlotLevels ? View.VISIBLE : View.GONE);
        btnSlotsToggle.setText(showAllSlotLevels ? "▴ Masquer les niveaux vides"
                : hidden == 9 ? "＋ Définir des emplacements de sorts" : "▾ Afficher les niveaux vides (" + hidden + ")");
    }

    void renderSpellsList() {
        spellsListContainer.removeAllViews();
        if (a.currentCharacter == null) return;
        refreshPreparedCounter();
        boolean fold = a.uiOptions.isEnabled(UiOptions.Flag.COLLAPSE_LONG_LISTS);
        int total = a.currentCharacter.spells.size();
        int shown = ListFolding.visibleCount(total, fold, spellsExpanded, false);
        for (int i = 0; i < shown; i++) {
            final int idx = i;
            CharacterSheet.SpellItem sp = a.currentCharacter.spells.get(i);
            LinearLayout card = new LinearLayout(a);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(
                    R20UiFactory.dp(a, 8), R20UiFactory.dp(a, 6),
                    R20UiFactory.dp(a, 8), R20UiFactory.dp(a, 6)
            );
            card.setBackground(R20UiFactory.roundedBox(a, Parchment.CARD, R20UiFactory.COLOR_BORDER_LIGHT, 1, 8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.bottomMargin = R20UiFactory.dp(a, 6);

            LinearLayout top = new LinearLayout(a);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);

            TextView lvlBadge = new TextView(a);
            lvlBadge.setText(sp.level == 0 ? "Tour" : "Niv." + sp.level);
            lvlBadge.setTextSize(10.5f);
            lvlBadge.setTypeface(null, Typeface.BOLD);
            lvlBadge.setTextColor(R20UiFactory.COLOR_R20_RED);
            lvlBadge.setPadding(0, 0, R20UiFactory.dp(a, 6), 0);
            top.addView(lvlBadge);

            EditText nameEd = R20UiFactory.createR20Input(a, "Nom du sort", InputType.TYPE_CLASS_TEXT, a.isEditMode, s -> {
                sp.name = s;
                a.persistCurrentCharacter();
            });
            nameEd.setText(sp.name);
            nameEd.setTypeface(null, Typeface.BOLD);
            top.addView(nameEd, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button castBtn = R20UiFactory.createPillButton(a, "🎲", R20UiFactory.COLOR_R20_RED_TINT, Parchment.ACCENT_INK, Parchment.ACCENT_SOFT);
            castBtn.setContentDescription("Lancer le sort");
            castBtn.setOnClickListener(v -> SessionDialogs.showSpellRoll(
                    a, a.currentCharacter, sp, a.diceTray, a::refreshAfterSession));
            top.addView(castBtn);

            Button del = R20UiFactory.createPillButton(a, "✕", Color.TRANSPARENT, R20UiFactory.COLOR_MUTED, Color.TRANSPARENT);
            del.setVisibility(a.isEditMode ? View.VISIBLE : View.GONE);
            del.setOnClickListener(v -> {
                a.currentCharacter.spells.remove(idx);
                renderSpellsList();
                a.persistCurrentCharacter();
            });
            top.addView(del);
            card.addView(top);
            card.addView(buildSpellBadges(sp));

            String fullNotes = (sp.school != null && !sp.school.isEmpty() && (sp.notes == null || !sp.notes.startsWith(sp.school)))
                    ? sp.school + (sp.notes != null && !sp.notes.isEmpty() ? " • " + sp.notes : "")
                    : (sp.notes != null ? sp.notes : "");

            EditText notesEd = R20UiFactory.createR20Input(a, "École, portée, durée, dégâts...", InputType.TYPE_CLASS_TEXT, a.isEditMode, s -> {
                sp.school = "";
                sp.notes = s;
                a.persistCurrentCharacter();
            });
            notesEd.setText(fullNotes);
            notesEd.setTextSize(11.5f);
            card.addView(notesEd);

            spellsListContainer.addView(card, lp);
        }
        if (ListFolding.needsToggle(total, fold, false)) {
            spellsListContainer.addView(R20UiFactory.createFoldToggle(a, ListFolding.toggleLabel(total, spellsExpanded, "sorts"), () -> {
                spellsExpanded = !spellsExpanded;
                renderSpellsList();
            }));
        }
    }

    void refreshPactSlots() {
        if (pactSlotsBox == null || a.currentCharacter == null) return;
        boolean has = a.currentCharacter.pactSlotsMax > 0;
        pactSlotsBox.setVisibility(has ? View.VISIBLE : View.GONE);
        if (has) {
            int left = Math.max(0, a.currentCharacter.pactSlotsMax - a.currentCharacter.pactSlotsUsed);
            tvPactSlots.setText("Disponibles : " + left + " / " + a.currentCharacter.pactSlotsMax
                    + " • emplacements niv. " + a.currentCharacter.pactSlotLevel);
        }
    }

    void refreshPreparedCounter() {
        if (tvPreparedCounter == null || a.currentCharacter == null) return;
        int limit = a.currentCharacter.getPreparedSpellLimit();
        int always = 0;
        for (CharacterSheet.SpellItem sp : a.currentCharacter.spells) if (sp != null && sp.alwaysPrepared) always++;
        if (limit < 0) {
            tvPreparedCounter.setText("Sorts connus (pas de préparation quotidienne)"
                    + (always > 0 ? " • " + always + " toujours préparé(s)" : ""));
            tvPreparedCounter.setTextColor(R20UiFactory.COLOR_MUTED);
        } else {
            int n = a.currentCharacter.countPreparedAgainstLimit();
            tvPreparedCounter.setText("Préparés : " + n + " / " + limit
                    + (always > 0 ? "  (+" + always + " toujours préparé(s))" : ""));
            tvPreparedCounter.setTextColor(n > limit ? Parchment.ACCENT : R20UiFactory.COLOR_INK);
        }
    }

    TextView spellBadge(String text, int bg, int fg) {
        TextView b = new TextView(a);
        b.setText(text);
        b.setTextSize(10f);
        b.setTypeface(null, Typeface.BOLD);
        b.setTextColor(fg);
        b.setPadding(R20UiFactory.dp(a, 6), R20UiFactory.dp(a, 2), R20UiFactory.dp(a, 6), R20UiFactory.dp(a, 2));
        b.setBackground(R20UiFactory.roundedBox(a, bg, bg, 0, 8));
        return b;
    }

    View buildSpellBadges(CharacterSheet.SpellItem sp) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, R20UiFactory.dp(a, 2), 0, R20UiFactory.dp(a, 2));
        List<TextView> badges = new ArrayList<>();
        int limit = a.currentCharacter.getPreparedSpellLimit();
        boolean tech = a.uiOptions.isEnabled(UiOptions.Flag.TECH_BADGES);
        if (sp.alwaysPrepared) {
            badges.add(spellBadge("Toujours préparé" + (!tech || sp.getSourceSubclass().isEmpty() ? "" : " · " + sp.getSourceSubclass()),
                    Parchment.MAGIC_TINT, Parchment.MAGIC_INK));
        } else if (sp.level > 0 && limit >= 0) {
            TextView prep = spellBadge(sp.prepared ? "✓ Préparé" : "○ Non préparé",
                    sp.prepared ? Parchment.GREEN_TINT : Parchment.SURFACE, sp.prepared ? Parchment.GREEN : R20UiFactory.COLOR_MUTED);
            prep.setOnClickListener(v -> {
                if (!a.currentCharacter.togglePrepared(sp)) {
                    Toast.makeText(a, "Plafond atteint (" + a.currentCharacter.getPreparedSpellLimit() + ") : retirez un sort préparé",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                renderSpellsList();
                a.persistCurrentCharacter();
            });
            badges.add(prep);
        }
        if (tech && sp.isRitual()) badges.add(spellBadge("Rituel", Parchment.INFO_TINT, Parchment.INFO_INK));
        if (tech && sp.isConcentration()) badges.add(spellBadge("Concentration", Parchment.GOLD_TINT, Parchment.GOLD_INK));
        SpellCasting.Components comp = tech ? SpellCasting.componentsOf(sp) : new SpellCasting.Components();
        if (!comp.isEmpty()) {
            TextView cb = spellBadge(comp.badge(), comp.costGp > 0 ? Parchment.GOLD_TINT : Parchment.SURFACE, comp.costGp > 0 ? Parchment.GOLD_INK : R20UiFactory.COLOR_MUTED);
            cb.setContentDescription("Composantes " + comp.code() + (comp.costGp > 0 ? ", coût " + comp.costGp + " pièces d'or" : ""));
            cb.setOnClickListener(v -> ExtensionDialogs.showComponentsInfo(a, sp));
            badges.add(cb);
        }
        for (TextView b : badges) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = R20UiFactory.dp(a, 4);
            row.addView(b, lp);
        }
        row.setVisibility(badges.isEmpty() ? View.GONE : View.VISIBLE);
        return row;
    }
}
