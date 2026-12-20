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

    /**
     * Barre d'outils « parchemin » : logo + « D&D Sheet » (serif), mode édition, avatar de la fiche
     * (48 dp, ouvre le choix de fiche) et menu ⋮. Raccourcis optionnels en dessous.
     */
    View buildTopHeader() {
        LinearLayout header = new LinearLayout(a);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackgroundColor(Parchment.BG);

        LinearLayout row1 = new LinearLayout(a);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setGravity(Gravity.CENTER_VERTICAL);
        int vPad = ResponsiveLayout.isShort(ResponsiveLayout.config(a).screenHeightDp) ? 2 : 6;
        row1.setPadding(R20UiFactory.dp(a, Parchment.MARGIN_DP), R20UiFactory.dp(a, vPad),
                R20UiFactory.dp(a, 8), R20UiFactory.dp(a, vPad));

        android.widget.ImageView logo = new android.widget.ImageView(a);
        logo.setImageResource(R.drawable.ic_logo_dnd_sheet);
        logo.setContentDescription(a.getString(R.string.app_name));
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(
                R20UiFactory.dp(a, 30), R20UiFactory.dp(a, 30));
        iconLp.rightMargin = R20UiFactory.dp(a, 10);
        row1.addView(logo, iconLp);

        TextView brandTitle = new TextView(a);
        brandTitle.setText(R.string.app_name);
        brandTitle.setTextColor(Parchment.INK);
        ResponsiveLayout.chromeText(brandTitle, 20f);
        Parchment.serif(brandTitle);
        // Petit écran : logo seul (le titre passerait sur deux lignes) ; la place reste réservée.
        if (!ResponsiveLayout.showBrandTitle(ResponsiveLayout.widthDp(a), ResponsiveLayout.fontScale(a))) {
            brandTitle.setVisibility(View.INVISIBLE);
        }
        row1.addView(brandTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Badge malus (option) : masqué tant qu'aucune condition n'est active.
        effectsBadge = R20UiFactory.createPillButton(a, "", Parchment.GOLD_TINT, Parchment.GOLD_INK, Parchment.GOLD_BORDER);
        effectsBadge.setMinWidth(0);
        effectsBadge.setMinimumWidth(R20UiFactory.dp(a, Parchment.TOUCH_DP));
        effectsBadge.setVisibility(View.GONE);
        effectsBadge.setOnClickListener(v -> EffectsDialogs.showEffectsPanel(a, a.currentCharacter, a::refreshAfterSession));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, R20UiFactory.dp(a, Parchment.TOUCH_DP));
        badgeLp.rightMargin = R20UiFactory.dp(a, 6);
        row1.addView(effectsBadge, badgeLp);

        // Mode édition : icône (✏️ édition / 🔒 lecture), l'état est mémorisé.
        a.btnEditMode = R20UiFactory.createPillButton(a, "✏️", Parchment.CARD, Parchment.INK, Parchment.BORDER);
        a.btnEditMode.setOnClickListener(v -> a.toggleEditMode());
        a.btnEditMode.setOnLongClickListener(v -> {
            Toast.makeText(a, a.isEditMode ? "Mode édition" : "Mode lecture (fiche verrouillée)", Toast.LENGTH_SHORT).show();
            return true;
        });
        int touch = R20UiFactory.dp(a, Parchment.TOUCH_DP);
        row1.addView(a.btnEditMode, new LinearLayout.LayoutParams(touch, touch));

        // Avatar de la fiche (initiales) : ouvre le choix de fiche.
        avatar = new TextView(a);
        avatar.setGravity(Gravity.CENTER);
        avatar.setTextColor(Color.WHITE);
        avatar.setTextSize(15f);
        Parchment.serif(avatar);
        avatar.setBackground(R20UiFactory.roundedBox(a, Parchment.ACCENT, Parchment.ACCENT_DARK, 2, 999));
        avatar.setContentDescription("Choisir la fiche");
        avatar.setOnClickListener(v -> showCharacterPicker());
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(touch, touch);
        avLp.leftMargin = R20UiFactory.dp(a, 8);
        row1.addView(avatar, avLp);

        Button btnMenu = new Button(a);
        btnMenu.setText("⋮");
        btnMenu.setTextSize(20f);
        btnMenu.setTextColor(Parchment.INK);
        btnMenu.setBackgroundColor(Color.TRANSPARENT);
        btnMenu.setContentDescription("Menu");
        btnMenu.setMinWidth(0);
        btnMenu.setMinimumWidth(0);
        btnMenu.setOnClickListener(v -> a.showQuickActionsDialog());
        // Appui long sur ⋮ : accès direct au panneau Options & Affichage (thème, mode, densité).
        btnMenu.setOnLongClickListener(v -> {
            a.openUiOptions();
            return true;
        });
        row1.addView(btnMenu, new LinearLayout.LayoutParams(touch, touch));

        header.addView(row1);
        buildCharacterSpinner(); // conservé (hors écran) pour la liste et la sélection des fiches
        a.headerActionBar = buildHeaderActionBar();
        a.headerActionBar.setPadding(R20UiFactory.dp(a, 12), 0, R20UiFactory.dp(a, 12), R20UiFactory.dp(a, 6));
        header.addView(a.headerActionBar);

        View divider = new View(a);
        divider.setBackgroundColor(Parchment.BORDER);
        header.addView(divider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, R20UiFactory.dp(a, 1)));
        return header;
    }

    TextView avatar;
    Button effectsBadge;

    /** Badge « ⚠️ N » de l'en-tête : visible seulement avec l'option et au moins un malus actif. */
    void refreshEffectsBadge() {
        if (effectsBadge == null) return;
        int n = a.currentCharacter != null ? a.currentCharacter.conditions.size() : 0;
        boolean show = n > 0 && a.uiOptions != null && a.uiOptions.isEnabled(UiOptions.Flag.HEADER_EFFECTS_BADGE);
        effectsBadge.setText(headerBadgeText(n));
        effectsBadge.setContentDescription(n + " malus actif" + (n > 1 ? "s" : ""));
        effectsBadge.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    static String headerBadgeText(int conditions) {
        return conditions > 0 ? "⚠️ " + conditions : "";
    }

    /** Initiales de la fiche courante dans l'avatar. */
    void refreshAvatar() {
        if (avatar == null || a.currentCharacter == null) return;
        avatar.setText(initials(a.currentCharacter.name));
    }

    static String initials(String name) {
        if (name == null || name.trim().isEmpty()) return "?";
        String[] parts = name.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            sb.appendCodePoint(Character.toUpperCase(p.codePointAt(0)));
            if (sb.length() >= 2) break;
        }
        return sb.toString();
    }

    /** Choix de la fiche active (remplace le menu déroulant de l'en-tête). */
    void showCharacterPicker() {
        if (a.isFinishing() || a.isDestroyed()) return;
        int n = a.savedCharacters.size();
        String[] labels = new String[n + 1];
        int checked = -1;
        for (int i = 0; i < n; i++) {
            CharacterSheet c = a.savedCharacters.get(i);
            labels[i] = c.name + "  •  Niv. " + c.getTotalLevel();
            if (a.currentCharacter != null && c.id.equals(a.currentCharacter.id)) checked = i;
        }
        labels[n] = "＋ Nouvelle fiche vierge";
        new android.app.AlertDialog.Builder(a)
                .setTitle("Fiches")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    d.dismiss();
                    if (which == n) {
                        a.loadCharacterIntoUI(new CharacterSheet("char_" + System.currentTimeMillis()));
                    } else if (which >= 0 && which < n) {
                        CharacterSheet sel = a.savedCharacters.get(which);
                        if (a.currentCharacter == null || !sel.id.equals(a.currentCharacter.id)) a.loadCharacterIntoUI(sel);
                    }
                })
                .setNegativeButton("Fermer", null)
                .show();
    }

    /** Sélecteur de fiche (liste et sélection ; l'affichage passe par l'avatar). */
    View buildCharacterSpinner() {
        a.spinnerCharacters = new Spinner(a);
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
            Button b = R20UiFactory.createPillButton(a, d[0], Parchment.CARD, Parchment.INK, Parchment.BORDER);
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
