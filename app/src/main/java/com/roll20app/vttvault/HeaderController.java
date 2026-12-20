package com.roll20app.vttvault;

import android.graphics.Color;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * En-tête : marque, sélecteur de fiche, mode édition, actions rapides et bloc d'identité.
 * Extrait de {@link MainActivity} : l'état partagé (fiche courante, mode édition…) reste dans
 * l'activité, les vues propres à cette zone vivent ici.
 */
final class HeaderController {

    private final MainActivity a;

    HeaderController(MainActivity a) {
        this.a = a;
    }

    View buildTopHeader() {
        LinearLayout header = new LinearLayout(a);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackgroundColor(R20UiFactory.COLOR_HEADER_DARK);
        header.setPadding(
                R20UiFactory.dp(a, 10), R20UiFactory.dp(a, 8),
                R20UiFactory.dp(a, 10), R20UiFactory.dp(a, 8)
        );

        LinearLayout row1 = new LinearLayout(a);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setGravity(Gravity.CENTER_VERTICAL);

        android.widget.ImageView badgeD20 = new android.widget.ImageView(a);
        badgeD20.setImageResource(R.drawable.ic_logo_dnd_sheet);
        badgeD20.setContentDescription(a.getString(R.string.app_name));
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(
                R20UiFactory.dp(a, 32), R20UiFactory.dp(a, 32)
        );
        iconLp.rightMargin = R20UiFactory.dp(a, 8);
        row1.addView(badgeD20, iconLp);

        LinearLayout brandCol = new LinearLayout(a);
        brandCol.setOrientation(LinearLayout.VERTICAL);
        TextView brandTitle = new TextView(a);
        brandTitle.setText(R.string.app_name);
        brandTitle.setTypeface(Typeface.SERIF, Typeface.BOLD);
        brandTitle.setTextColor(Color.WHITE);

        brandTitle.setTextSize(11f);
        brandCol.addView(brandTitle);
        brandCol.addView(buildCharacterSpinner(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, R20UiFactory.dp(a, 40)));
        row1.addView(brandCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Mode édition : simple icône (✏️ édition / 🔒 lecture), l'état est mémorisé.
        a.btnEditMode = R20UiFactory.createPillButton(a, "✏️", 0xFF451A03, 0xFFFCD34D, 0xFFB45309);
        a.btnEditMode.setOnClickListener(v -> a.toggleEditMode());
        a.btnEditMode.setOnLongClickListener(v -> {
            Toast.makeText(a, a.isEditMode ? "Mode édition" : "Mode lecture (fiche verrouillée)", Toast.LENGTH_SHORT).show();
            return true;
        });
        LinearLayout.LayoutParams editLp = new LinearLayout.LayoutParams(
                R20UiFactory.dp(a, DisplayProfile.MIN_TOUCH_DP), R20UiFactory.dp(a, DisplayProfile.MIN_TOUCH_DP));
        editLp.leftMargin = R20UiFactory.dp(a, 8);
        row1.addView(a.btnEditMode, editLp);

        Button btnMenu = R20UiFactory.createPillButton(a, "⋮", 0xFF27272A, Color.WHITE, 0xFF3F3F46);
        btnMenu.setContentDescription("Menu");
        LinearLayout.LayoutParams menuLp = new LinearLayout.LayoutParams(
                R20UiFactory.dp(a, DisplayProfile.MIN_TOUCH_DP), R20UiFactory.dp(a, DisplayProfile.MIN_TOUCH_DP)
        );
        menuLp.leftMargin = R20UiFactory.dp(a, 6);
        btnMenu.setOnClickListener(v -> a.showQuickActionsDialog());
        row1.addView(btnMenu, menuLp);

        header.addView(row1);
        a.headerActionBar = buildHeaderActionBar();
        header.addView(a.headerActionBar);
        return header;
    }

    /** Sélecteur de fiche (intégré à la ligne de marque : plus de rangée dédiée ni de bouton Importer, qui reste dans le menu ⋮). */
    View buildCharacterSpinner() {
        a.spinnerCharacters = new Spinner(a);
        a.spinnerCharacters.setBackground(R20UiFactory.roundedBox(a, 0xFF27272A, 0xFF3F3F46, 1, 8));
        a.spinnerCharacters.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (a.isBindingUI) return;
                if (position >= 0 && position < a.savedCharacters.size()) {
                    CharacterSheet selected = a.savedCharacters.get(position);
                    if (a.currentCharacter == null || !selected.id.equals(a.currentCharacter.id)) {
                        a.loadCharacterIntoUI(selected);
                    }
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        a.spinnerCharacters.setContentDescription("Choisir la fiche");
        return a.spinnerCharacters;
    }

    /**
     * Barre de raccourcis : repos court / long, lecture rapide, initiative, carnet. Les dés et le
     * Compendium sont déjà dans la barre du bas : pas de doublon ici. Masquable (Options d'affichage).
     */
    View buildHeaderActionBar() {
        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.topMargin = R20UiFactory.dp(a, 6);
        bar.setLayoutParams(barLp);
        String[][] defs = {
                {"☕", a.getString(R.string.action_short_rest), "short"},
                {"🏕", a.getString(R.string.action_long_rest), "long"},
                {"👁", a.getString(R.string.action_quick_view), "quick"}, {"⚔", a.getString(R.string.action_initiative), "init"},
                {"📓", a.getString(R.string.action_notebook), "notes"}};
        for (String[] d : defs) {
            Button b = R20UiFactory.createPillButton(a, d[0], 0xFF27272A, Color.WHITE, 0xFF3F3F46);
            b.setTextSize(15f);
            b.setContentDescription(d[1]);
            b.setMinimumHeight(R20UiFactory.dp(a, DisplayProfile.MIN_TOUCH_DP));
            b.setMinHeight(R20UiFactory.dp(a, DisplayProfile.MIN_TOUCH_DP));
            b.setOnClickListener(v -> onHeaderAction(d[2]));
            a.headerActionButtons.put(d[2], b);
            b.setOnLongClickListener(v -> {
                Toast.makeText(a, d[1], Toast.LENGTH_SHORT).show();
                return true;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(R20UiFactory.dp(a, 2), 0, R20UiFactory.dp(a, 2), 0);
            bar.addView(b, lp);
        }
        return bar;
    }

    void onHeaderAction(String key) {
        if (a.currentCharacter == null) return;
        switch (key) {
            case "short":
                SessionDialogs.showShortRest(a, a.currentCharacter, a.diceTray, a::refreshAfterSession);
                break;
            case "long":
                a.performLongRest();
                break;
            case "quick":
                ExtensionDialogs.showQuickView(a, a.currentCharacter);
                break;
            case "init":
                ExtensionDialogs.showInitiativeTracker(a, a.currentCharacter, a.diceTray, a::refreshAfterSession);
                break;
            default:
                ExtensionDialogs.showCampaignNotebook(a, a.currentCharacter, a::persistCurrentCharacter);
                break;
        }
    }

    View buildIdentityHeaderBlock() {
        LinearLayout container = new LinearLayout(a);
        container.setOrientation(LinearLayout.VERTICAL);

        LinearLayout nameBox = R20UiFactory.createR20Box(a);
        LinearLayout nameRow = new LinearLayout(a);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);

        a.etName = R20UiFactory.createR20Input(a, "Nom du personnage", InputType.TYPE_CLASS_TEXT, a.isEditMode, s -> {
            if (!a.isBindingUI && a.currentCharacter != null) {
                a.currentCharacter.name = s;
                a.refreshSpinner();
                a.persistCurrentCharacter();
            }
        });
        a.etName.setTypeface(Typeface.SERIF, Typeface.BOLD);
        a.etName.setTextSize(19f);
        nameRow.addView(a.etName, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        a.btnInspiration = new Button(a);
        a.btnInspiration.setText("★");
        a.btnInspiration.setTextSize(15f);
        a.btnInspiration.setPadding(0, 0, 0, 0);
        a.btnInspiration.setOnClickListener(v -> {
            if (a.currentCharacter == null) return;
            a.currentCharacter.inspiration = !a.currentCharacter.inspiration;
            a.updateInspirationButton();
            a.persistCurrentCharacter();
        });
        nameRow.addView(a.btnInspiration, new LinearLayout.LayoutParams(
                R20UiFactory.dp(a, 36), R20UiFactory.dp(a, 36)
        ));
        nameBox.addView(nameRow);

        LinearLayout tierRow = new LinearLayout(a);
        tierRow.setOrientation(LinearLayout.HORIZONTAL);
        tierRow.setPadding(0, R20UiFactory.dp(a, 4), 0, 0);

        TextView lblNom = new TextView(a);
        lblNom.setText("NOM DU PERSONNAGE");
        lblNom.setTextSize(9f);
        lblNom.setTypeface(null, Typeface.BOLD);
        lblNom.setTextColor(R20UiFactory.COLOR_MUTED);
        tierRow.addView(lblNom, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        a.tvTierBadge = new TextView(a);
        a.tvTierBadge.setTextSize(10f);
        a.tvTierBadge.setTypeface(null, Typeface.BOLD);
        a.tvTierBadge.setTextColor(R20UiFactory.COLOR_R20_RED);
        tierRow.addView(a.tvTierBadge);
        nameBox.addView(tierRow);
        container.addView(nameBox);

        LinearLayout metaBox = R20UiFactory.createR20Box(a);

        LinearLayout classRow = new LinearLayout(a);
        classRow.setOrientation(LinearLayout.HORIZONTAL);
        classRow.setGravity(Gravity.CENTER_VERTICAL);

        a.etClass = R20UiFactory.createR20Input(a, "Classe", InputType.TYPE_CLASS_TEXT, a.isEditMode, s -> {
            if (!a.isBindingUI && a.currentCharacter != null) {
                a.currentCharacter.clazz = s;
                if (a.currentCharacter.classLevels.size() == 1) {
                    a.currentCharacter.classLevels.get(0).className = s;
                }
                a.persistCurrentCharacter();
            }
        });
        a.etClass.setTypeface(null, Typeface.BOLD);
        classRow.addView(a.etClass, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView lblNiv = new TextView(a);
        lblNiv.setText(" Niv. ");
        lblNiv.setTextSize(11f);
        lblNiv.setTextColor(R20UiFactory.COLOR_MUTED);
        classRow.addView(lblNiv);

        a.etLevel = R20UiFactory.createR20Input(a, "1", InputType.TYPE_CLASS_NUMBER, a.isEditMode, s -> {
            if (!a.isBindingUI && a.currentCharacter != null) {
                int parsedLevel = Math.max(1, Math.min(20, a.parseIntSafe(s, a.currentCharacter.getTotalLevel())));
                a.currentCharacter.level = parsedLevel;
                if (a.currentCharacter.classLevels.size() == 1) {
                    a.currentCharacter.classLevels.get(0).level = parsedLevel;
                }
                a.refreshComputedStats();
                a.updateXpBar();
                a.refreshSpinner();
                a.persistCurrentCharacter();
            }
        });
        a.etLevel.setTypeface(null, Typeface.BOLD);
        a.etLevel.setTextColor(R20UiFactory.COLOR_R20_RED);
        a.etLevel.setGravity(Gravity.CENTER);
        classRow.addView(a.etLevel, new LinearLayout.LayoutParams(
                R20UiFactory.dp(a, 44), ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        metaBox.addView(classRow);

        a.etSubclass = R20UiFactory.createR20Input(a, "Sous-classe / Archétype...", InputType.TYPE_CLASS_TEXT, a.isEditMode, s -> {
            if (!a.isBindingUI && a.currentCharacter != null) {
                if (a.currentCharacter.classLevels.size() == 1) {
                    CharacterSheet.ClassLevelEntry only = a.currentCharacter.classLevels.get(0);
                    // Sous-classe verrouillée : modification uniquement via l'éditeur de correction.
                    if (only.subclassLocked && !s.trim().equalsIgnoreCase(only.subclassName != null ? only.subclassName.trim() : "")) {
                        return;
                    }
                    only.subclassName = s;
                    only.subclassId = "";
                    a.currentCharacter.normalizeSubclassState(false);
                }
                a.currentCharacter.subclass = s;
                a.persistCurrentCharacter();
            }
        });
        a.etSubclass.setTextSize(11.5f);
        a.etSubclass.setTextColor(R20UiFactory.COLOR_R20_RED);
        metaBox.addView(a.etSubclass);
        R20UiFactory.addBoxFooterTitle(a, metaBox, "Classe, sous-classe & niveau (Max 20)");

        GridLayout gridMeta = new GridLayout(a);
        gridMeta.setColumnCount(2);

        a.etBackground = addLabeledMetaField(gridMeta, "Historique", s -> a.currentCharacter.background = s);
        a.etPlayerName = addLabeledMetaField(gridMeta, "Nom du joueur", s -> a.currentCharacter.playerName = s);
        a.etRace = addLabeledMetaField(gridMeta, "Race", s -> a.currentCharacter.race = s);
        a.etAlignment = addLabeledMetaField(gridMeta, "Alignement", s -> a.currentCharacter.alignment = s);
        metaBox.addView(gridMeta);

        LinearLayout xpRow = new LinearLayout(a);
        xpRow.setOrientation(LinearLayout.HORIZONTAL);
        xpRow.setGravity(Gravity.CENTER_VERTICAL);
        a.etXp = R20UiFactory.createR20Input(a, "0", InputType.TYPE_CLASS_NUMBER, a.isEditMode, s -> {
            if (!a.isBindingUI && a.currentCharacter != null) {
                a.currentCharacter.xp = s;
                a.updateXpBar();
                a.persistCurrentCharacter();
            }
        });
        xpRow.addView(a.etXp, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        a.tvXpNext = new TextView(a);
        a.tvXpNext.setTextSize(10.5f);
        a.tvXpNext.setTypeface(null, Typeface.BOLD);
        a.tvXpNext.setTextColor(R20UiFactory.COLOR_R20_RED);
        xpRow.addView(a.tvXpNext);
        metaBox.addView(xpRow);

        a.xpProgressBar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        a.xpProgressBar.setMax(100);
        metaBox.addView(a.xpProgressBar);
        R20UiFactory.addBoxFooterTitle(a, metaBox, "Points d'expérience");

        container.addView(metaBox);
        return container;
    }

    EditText addLabeledMetaField(GridLayout grid, String label, Consumer<String> setter) {
        LinearLayout cell = new LinearLayout(a);
        cell.setOrientation(LinearLayout.VERTICAL);
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        lp.width = 0;
        lp.setMargins(
                R20UiFactory.dp(a, 3), R20UiFactory.dp(a, 4),
                R20UiFactory.dp(a, 3), R20UiFactory.dp(a, 2)
        );

        EditText ed = R20UiFactory.createR20Input(a, label, InputType.TYPE_CLASS_TEXT, a.isEditMode, s -> {
            if (!a.isBindingUI && a.currentCharacter != null) {
                setter.accept(s);
                a.persistCurrentCharacter();
            }
        });
        cell.addView(ed);

        TextView lbl = new TextView(a);
        lbl.setText(label.toUpperCase(Locale.ROOT));
        lbl.setTextSize(8.5f);
        lbl.setTypeface(null, Typeface.BOLD);
        lbl.setTextColor(R20UiFactory.COLOR_MUTED);
        cell.addView(lbl);

        grid.addView(cell, lp);
        return ed;
    }
}
