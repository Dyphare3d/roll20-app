package com.roll20app.vttvault;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.SystemBarStyle;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "vtt_vault_native_prefs";
    private static final String KEY_CHARS = "saved_characters_v2";
    private static final String KEY_ACTIVE = "active_character_id_v2";
    private static final String[] SPELL_ABILITIES = {"none", "int", "wis", "cha"};

    final List<CharacterSheet> savedCharacters = new ArrayList<>();
    CharacterSheet currentCharacter;
    OnlineCompendiumSync.CompendiumBundle compendiumBundle;
    private boolean isEditMode = true;
    private String activeMobileTab = "stats";
    private boolean isBindingUI = false;

    final ExecutorService backgroundExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    DiceTrayDialog diceTray;
    private ActivityResultLauncher<Intent> importLauncher;
    private ActivityResultLauncher<Intent> exportLauncher;

    private Spinner spinnerCharacters;
    private Button btnEditMode;
    private Button btnInspiration;
    private TextView tvTierBadge;
    private TextView tvProfBox;
    private TextView tvPassivePerception;
    private TextView tvInitiative;
    private TextView tvXpNext;
    private ProgressBar xpProgressBar;
    private ProgressBar hpProgressBar;
    private TextView tvSpellDc;
    private TextView tvSpellAtk;

    private EditText etName, etClass, etSubclass, etLevel, etBackground, etPlayerName, etRace, etAlignment, etXp;
    private EditText etProficiencies, etAc, etSpeed, etHpMax, etHpCurrent, etHpTemp, etHitDiceTotal, etHitDiceCurrent;
    private EditText etTraits, etIdeals, etBonds, etFlaws, etAppearance, etBackstory, etSpellClass;
    private Spinner spinnerSpellAbility;

    private Button btnAddAttack, btnAddEquipment, btnAddFeature, btnAddSpell;

    private final Map<String, EditText> abilityInputs = new HashMap<>();
    private final Map<String, TextView> abilityModOvals = new HashMap<>();
    private final Map<String, CheckBox> saveCheckboxes = new HashMap<>();
    private final Map<String, TextView> saveTotals = new HashMap<>();
    private final Map<String, Button> skillRankButtons = new HashMap<>();
    private final Map<String, TextView> skillTotals = new HashMap<>();
    private final Map<String, EditText> coinInputs = new HashMap<>();
    private final CheckBox[] deathSuccessBoxes = new CheckBox[3];
    private final CheckBox[] deathFailBoxes = new CheckBox[3];
    private final EditText[] slotUsedInputs = new EditText[9];
    private final EditText[] slotMaxInputs = new EditText[9];

    private LinearLayout sheetContainer;
    private LinearLayout attacksListContainer;
    private LinearLayout equipmentListContainer;
    /** Recherche / tri de l'inventaire et résumés (bourse, CA calculée). */
    private String equipmentQuery = "";
    private String equipmentSort = "";
    private TextView tvCoinSummary;
    private TextView tvArmorSummary;
    /** JSON des fiches illisible au démarrage (conservé pour la restauration), sinon null. */
    private String corruptedSheetsRaw = null;
    private int skippedSheetEntries = 0;
    private LinearLayout featuresListContainer;
    private LinearLayout spellsListContainer;

    private ScrollView playerScrollView;
    private LinearLayout sectionStats;
    private LinearLayout sectionCombat;
    private LinearLayout sectionTraits;
    private LinearLayout sectionSpells;
    CompendiumTabView sectionCompendium;
    private LinearLayout statusConditionsRow;
    private View resourcesActionsRow;
    /** Options d'affichage (anti-surcharge). */
    UiOptions uiOptions = new UiOptions();
    private Button btnEffectsBadge;
    private View conditionsScroll;
    private View purseRow;
    private final Map<String, View> coinCells = new HashMap<>();
    private final Map<String, View> headerActionButtons = new HashMap<>();
    private static final String KEY_DELETED_PRESETS = "deleted_presets";
    private TextView tvConcentration;
    private Button btnEndConcentration;
    private LinearLayout pactSlotsBox;
    private TextView tvPactSlots;
    private LinearLayout resourcesContainer;
    private TextView tvPreparedCounter;
    private final Map<String, Button> bottomNavButtons = new HashMap<>();

    @Override
    protected void attachBaseContext(android.content.Context newBase) {
        // Profil d'affichage (Compact / Confort / Contraste élevé) : échelle de texte.
        super.attachBaseContext(DisplayProfile.load(newBase).wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(
                this,
                SystemBarStyle.dark(R20UiFactory.COLOR_BG_DARK),
                SystemBarStyle.dark(R20UiFactory.COLOR_BG_DARK)
        );
        super.onCreate(savedInstanceState);
        AppDiagnostics.startupBegin();
        enableStrictModeInDebug();

        diceTray = new DiceTrayDialog(this);
        setupActivityLaunchers();
        uiOptions = UiOptions.load(this);
        DisplayProfile displayProfile = DisplayProfile.load(this);
        R20UiFactory.minTouchTargetDp = displayProfile.minTouchDp;
        buildRootLayout();
        displayProfile.applyTo(getWindow().getDecorView());
        AppDiagnostics.startupMark("construction UI");
        if (sectionCompendium != null) {
            sectionCompendium.setHost(new CompendiumTabView.Host() {
                @Override
                public void onForceResync() {
                    startCompendiumSync(true);
                }

                @Override
                public void onCompendiumStateChanged() {
                    persistCurrentCharacter();
                }
            });
        }
        loadCharactersFromStorage();
        AppDiagnostics.startupMark("fiches");

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String activeId = prefs.getString(KEY_ACTIVE, null);
        CharacterSheet initial = findCharacterById(activeId);
        if (initial == null && !savedCharacters.isEmpty()) {
            initial = savedCharacters.get(0);
        }
        if (initial == null) {
            initial = CharacterSheet.createEsyPreset();
        }
        loadCharacterIntoUI(initial);
        applyUiOptions();
        switchMobileTab(activeMobileTab);
        AppDiagnostics.startupMark("liaison fiche");

        getWindow().getDecorView().post(AppDiagnostics::startupEnd);
        loadCompendiumCacheInBackground();
        if (corruptedSheetsRaw != null || skippedSheetEntries > 0) handleCorruptedSheets();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                finish();
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (diceTray != null) {
            diceTray.dismiss();
        }
        persistHandler.removeCallbacksAndMessages(null);
        mainHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
        // shutdown (et non shutdownNow) : un instantané de sauvegarde en cours se termine proprement.
        backgroundExecutor.shutdown();
    }

    private void setupActivityLaunchers() {
        importLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri uri = result.getData().getData();
                        if (uri != null) {
                            importFileFromUri(uri);
                        }
                    }
                }
        );
        exportLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri uri = result.getData().getData();
                        if (uri != null && currentCharacter != null) {
                            JSONObject json = currentCharacter.toJson();
                            String formatted;
                            try {
                                formatted = json.toString(2);
                            } catch (JSONException e) {
                                formatted = json.toString();
                            }
                            writeTextToUri(uri, formatted);
                        }
                    }
                }
        );
    }

    private void buildRootLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(R20UiFactory.COLOR_BG_DARK);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return windowInsets;
        });

        root.addView(buildTopHeader());

        FrameLayout tabContentContainer = new FrameLayout(this);
        LinearLayout.LayoutParams contentLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);

        playerScrollView = new ScrollView(this);
        playerScrollView.setFillViewport(true);

        LinearLayout paperWrapper = new LinearLayout(this);
        paperWrapper.setOrientation(LinearLayout.VERTICAL);
        paperWrapper.setPadding(
                R20UiFactory.dp(this, 8), R20UiFactory.dp(this, 8),
                R20UiFactory.dp(this, 8), R20UiFactory.dp(this, 16)
        );

        sheetContainer = R20UiFactory.createR20SheetContainer(this);
        sheetContainer.addView(buildIdentityHeaderBlock());

        sectionStats = buildStatsSection();
        sectionCombat = buildCombatSection();
        sectionTraits = buildTraitsAndBioSection();
        sectionSpells = buildSpellsSection();

        sheetContainer.addView(sectionStats);
        sheetContainer.addView(sectionCombat);
        sheetContainer.addView(sectionTraits);
        sheetContainer.addView(sectionSpells);

        paperWrapper.addView(sheetContainer);
        playerScrollView.addView(paperWrapper);
        tabContentContainer.addView(playerScrollView,
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        sectionCompendium = buildCompendiumSection();
        sectionCompendium.setVisibility(View.GONE);
        tabContentContainer.addView(sectionCompendium,
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        root.addView(tabContentContainer, contentLp);
        root.addView(buildBottomNavBar());
        setContentView(root);
    }

    private View buildTopHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackgroundColor(R20UiFactory.COLOR_HEADER_DARK);
        header.setPadding(
                R20UiFactory.dp(this, 10), R20UiFactory.dp(this, 8),
                R20UiFactory.dp(this, 10), R20UiFactory.dp(this, 8)
        );

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setGravity(Gravity.CENTER_VERTICAL);

        android.widget.ImageView badgeD20 = new android.widget.ImageView(this);
        badgeD20.setImageResource(R.drawable.ic_logo_dnd_sheet);
        badgeD20.setContentDescription(getString(R.string.app_name));
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(
                R20UiFactory.dp(this, 32), R20UiFactory.dp(this, 32)
        );
        iconLp.rightMargin = R20UiFactory.dp(this, 8);
        row1.addView(badgeD20, iconLp);

        LinearLayout brandCol = new LinearLayout(this);
        brandCol.setOrientation(LinearLayout.VERTICAL);
        TextView brandTitle = new TextView(this);
        brandTitle.setText(R.string.app_name);
        brandTitle.setTypeface(Typeface.SERIF, Typeface.BOLD);
        brandTitle.setTextColor(Color.WHITE);
        brandTitle.setTextSize(15f);
        brandCol.addView(brandTitle);

        TextView brandSub = new TextView(this);
        brandSub.setText(R.string.brand_subtitle);
        brandSub.setTextColor(0xFFFCA5A5);
        brandSub.setTextSize(9.5f);
        brandSub.setTypeface(null, Typeface.BOLD);
        brandCol.addView(brandSub);
        row1.addView(brandCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        btnEditMode = R20UiFactory.createPillButton(this, "Édition : ON", 0xFF451A03, 0xFFFCD34D, 0xFFB45309);
        btnEditMode.setOnClickListener(v -> toggleEditMode());
        row1.addView(btnEditMode);

        Button btnMenu = R20UiFactory.createPillButton(this, "⋮", 0xFF27272A, Color.WHITE, 0xFF3F3F46);
        LinearLayout.LayoutParams menuLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        menuLp.leftMargin = R20UiFactory.dp(this, 6);
        btnMenu.setOnClickListener(v -> showQuickActionsDialog());
        row1.addView(btnMenu, menuLp);

        header.addView(row1);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        r2Lp.topMargin = R20UiFactory.dp(this, 6);

        spinnerCharacters = new Spinner(this);
        spinnerCharacters.setBackground(R20UiFactory.roundedBox(this, 0xFF27272A, 0xFF3F3F46, 1, 8));
        spinnerCharacters.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (isBindingUI) return;
                if (position >= 0 && position < savedCharacters.size()) {
                    CharacterSheet selected = savedCharacters.get(position);
                    if (currentCharacter == null || !selected.id.equals(currentCharacter.id)) {
                        loadCharacterIntoUI(selected);
                    }
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        row2.addView(spinnerCharacters, new LinearLayout.LayoutParams(0, R20UiFactory.dp(this, 36), 1f));

        Button btnImport = R20UiFactory.createPillButton(this, "Importer", R20UiFactory.COLOR_R20_RED, Color.WHITE, 0xFFDC2626);
        LinearLayout.LayoutParams impLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        impLp.leftMargin = R20UiFactory.dp(this, 6);
        btnImport.setOnClickListener(v -> triggerImportPicker());
        row2.addView(btnImport, impLp);

        header.addView(row2, r2Lp);
        header.addView(buildHeaderActionBar());
        return header;
    }

    /** Barre d'actions rapides de l'en-tête : dés, repos court / long, compendium, lecture rapide, initiative, carnet. */
    private View buildHeaderActionBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.topMargin = R20UiFactory.dp(this, 6);
        bar.setLayoutParams(barLp);
        String[][] defs = {
                {"🎲", getString(R.string.action_dice), "dice"}, {"☕", getString(R.string.action_short_rest), "short"},
                {"🏕", getString(R.string.action_long_rest), "long"}, {"📖", getString(R.string.action_compendium), "comp"},
                {"👁", getString(R.string.action_quick_view), "quick"}, {"⚔", getString(R.string.action_initiative), "init"},
                {"📓", getString(R.string.action_notebook), "notes"}};
        for (String[] d : defs) {
            Button b = R20UiFactory.createPillButton(this, d[0], 0xFF27272A, Color.WHITE, 0xFF3F3F46);
            b.setTextSize(15f);
            b.setContentDescription(d[1]);
            b.setMinimumHeight(R20UiFactory.dp(this, DisplayProfile.MIN_TOUCH_DP));
            b.setMinHeight(R20UiFactory.dp(this, DisplayProfile.MIN_TOUCH_DP));
            b.setOnClickListener(v -> onHeaderAction(d[2]));
            headerActionButtons.put(d[2], b);
            b.setOnLongClickListener(v -> {
                Toast.makeText(this, d[1], Toast.LENGTH_SHORT).show();
                return true;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(R20UiFactory.dp(this, 2), 0, R20UiFactory.dp(this, 2), 0);
            bar.addView(b, lp);
        }
        return bar;
    }

    private void onHeaderAction(String key) {
        if (currentCharacter == null && !"dice".equals(key) && !"comp".equals(key)) return;
        switch (key) {
            case "dice":
                diceTray.show();
                break;
            case "short":
                SessionDialogs.showShortRest(this, currentCharacter, diceTray, this::refreshAfterSession);
                break;
            case "long":
                performLongRest();
                break;
            case "comp":
                switchMobileTab("compendium");
                break;
            case "quick":
                ExtensionDialogs.showQuickView(this, currentCharacter);
                break;
            case "init":
                ExtensionDialogs.showInitiativeTracker(this, currentCharacter, diceTray, this::refreshAfterSession);
                break;
            default:
                ExtensionDialogs.showCampaignNotebook(this, currentCharacter, this::persistCurrentCharacter);
                break;
        }
    }

    private View buildIdentityHeaderBlock() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);

        LinearLayout nameBox = R20UiFactory.createR20Box(this);
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);

        etName = R20UiFactory.createR20Input(this, "Nom du personnage", InputType.TYPE_CLASS_TEXT, isEditMode, s -> {
            if (!isBindingUI && currentCharacter != null) {
                currentCharacter.name = s;
                refreshSpinner();
                persistCurrentCharacter();
            }
        });
        etName.setTypeface(Typeface.SERIF, Typeface.BOLD);
        etName.setTextSize(19f);
        nameRow.addView(etName, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        btnInspiration = new Button(this);
        btnInspiration.setText("★");
        btnInspiration.setTextSize(15f);
        btnInspiration.setPadding(0, 0, 0, 0);
        btnInspiration.setOnClickListener(v -> {
            if (currentCharacter == null) return;
            currentCharacter.inspiration = !currentCharacter.inspiration;
            updateInspirationButton();
            persistCurrentCharacter();
        });
        nameRow.addView(btnInspiration, new LinearLayout.LayoutParams(
                R20UiFactory.dp(this, 36), R20UiFactory.dp(this, 36)
        ));
        nameBox.addView(nameRow);

        LinearLayout tierRow = new LinearLayout(this);
        tierRow.setOrientation(LinearLayout.HORIZONTAL);
        tierRow.setPadding(0, R20UiFactory.dp(this, 4), 0, 0);

        TextView lblNom = new TextView(this);
        lblNom.setText("NOM DU PERSONNAGE");
        lblNom.setTextSize(9f);
        lblNom.setTypeface(null, Typeface.BOLD);
        lblNom.setTextColor(R20UiFactory.COLOR_MUTED);
        tierRow.addView(lblNom, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        tvTierBadge = new TextView(this);
        tvTierBadge.setTextSize(10f);
        tvTierBadge.setTypeface(null, Typeface.BOLD);
        tvTierBadge.setTextColor(R20UiFactory.COLOR_R20_RED);
        tierRow.addView(tvTierBadge);
        nameBox.addView(tierRow);
        container.addView(nameBox);

        LinearLayout metaBox = R20UiFactory.createR20Box(this);

        LinearLayout classRow = new LinearLayout(this);
        classRow.setOrientation(LinearLayout.HORIZONTAL);
        classRow.setGravity(Gravity.CENTER_VERTICAL);

        etClass = R20UiFactory.createR20Input(this, "Classe", InputType.TYPE_CLASS_TEXT, isEditMode, s -> {
            if (!isBindingUI && currentCharacter != null) {
                currentCharacter.clazz = s;
                if (currentCharacter.classLevels.size() == 1) {
                    currentCharacter.classLevels.get(0).className = s;
                }
                persistCurrentCharacter();
            }
        });
        etClass.setTypeface(null, Typeface.BOLD);
        classRow.addView(etClass, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView lblNiv = new TextView(this);
        lblNiv.setText(" Niv. ");
        lblNiv.setTextSize(11f);
        lblNiv.setTextColor(R20UiFactory.COLOR_MUTED);
        classRow.addView(lblNiv);

        etLevel = R20UiFactory.createR20Input(this, "1", InputType.TYPE_CLASS_NUMBER, isEditMode, s -> {
            if (!isBindingUI && currentCharacter != null) {
                int parsedLevel = Math.max(1, Math.min(20, parseIntSafe(s, currentCharacter.getTotalLevel())));
                currentCharacter.level = parsedLevel;
                if (currentCharacter.classLevels.size() == 1) {
                    currentCharacter.classLevels.get(0).level = parsedLevel;
                }
                refreshComputedStats();
                updateXpBar();
                refreshSpinner();
                persistCurrentCharacter();
            }
        });
        etLevel.setTypeface(null, Typeface.BOLD);
        etLevel.setTextColor(R20UiFactory.COLOR_R20_RED);
        etLevel.setGravity(Gravity.CENTER);
        classRow.addView(etLevel, new LinearLayout.LayoutParams(
                R20UiFactory.dp(this, 44), ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        metaBox.addView(classRow);

        etSubclass = R20UiFactory.createR20Input(this, "Sous-classe / Archétype...", InputType.TYPE_CLASS_TEXT, isEditMode, s -> {
            if (!isBindingUI && currentCharacter != null) {
                if (currentCharacter.classLevels.size() == 1) {
                    CharacterSheet.ClassLevelEntry only = currentCharacter.classLevels.get(0);
                    // Sous-classe verrouillée : modification uniquement via l'éditeur de correction.
                    if (only.subclassLocked && !s.trim().equalsIgnoreCase(only.subclassName != null ? only.subclassName.trim() : "")) {
                        return;
                    }
                    only.subclassName = s;
                    only.subclassId = "";
                    currentCharacter.normalizeSubclassState(false);
                }
                currentCharacter.subclass = s;
                persistCurrentCharacter();
            }
        });
        etSubclass.setTextSize(11.5f);
        etSubclass.setTextColor(R20UiFactory.COLOR_R20_RED);
        metaBox.addView(etSubclass);
        R20UiFactory.addBoxFooterTitle(this, metaBox, "Classe, sous-classe & niveau (Max 20)");

        GridLayout gridMeta = new GridLayout(this);
        gridMeta.setColumnCount(2);

        etBackground = addLabeledMetaField(gridMeta, "Historique", s -> currentCharacter.background = s);
        etPlayerName = addLabeledMetaField(gridMeta, "Nom du joueur", s -> currentCharacter.playerName = s);
        etRace = addLabeledMetaField(gridMeta, "Race", s -> currentCharacter.race = s);
        etAlignment = addLabeledMetaField(gridMeta, "Alignement", s -> currentCharacter.alignment = s);
        metaBox.addView(gridMeta);

        LinearLayout xpRow = new LinearLayout(this);
        xpRow.setOrientation(LinearLayout.HORIZONTAL);
        xpRow.setGravity(Gravity.CENTER_VERTICAL);
        etXp = R20UiFactory.createR20Input(this, "0", InputType.TYPE_CLASS_NUMBER, isEditMode, s -> {
            if (!isBindingUI && currentCharacter != null) {
                currentCharacter.xp = s;
                updateXpBar();
                persistCurrentCharacter();
            }
        });
        xpRow.addView(etXp, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        tvXpNext = new TextView(this);
        tvXpNext.setTextSize(10.5f);
        tvXpNext.setTypeface(null, Typeface.BOLD);
        tvXpNext.setTextColor(R20UiFactory.COLOR_R20_RED);
        xpRow.addView(tvXpNext);
        metaBox.addView(xpRow);

        xpProgressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        xpProgressBar.setMax(100);
        metaBox.addView(xpProgressBar);
        R20UiFactory.addBoxFooterTitle(this, metaBox, "Points d'expérience");

        container.addView(metaBox);
        return container;
    }

    private EditText addLabeledMetaField(GridLayout grid, String label, Consumer<String> setter) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        lp.width = 0;
        lp.setMargins(
                R20UiFactory.dp(this, 3), R20UiFactory.dp(this, 4),
                R20UiFactory.dp(this, 3), R20UiFactory.dp(this, 2)
        );

        EditText ed = R20UiFactory.createR20Input(this, label, InputType.TYPE_CLASS_TEXT, isEditMode, s -> {
            if (!isBindingUI && currentCharacter != null) {
                setter.accept(s);
                persistCurrentCharacter();
            }
        });
        cell.addView(ed);

        TextView lbl = new TextView(this);
        lbl.setText(label.toUpperCase(Locale.ROOT));
        lbl.setTextSize(8.5f);
        lbl.setTypeface(null, Typeface.BOLD);
        lbl.setTextColor(R20UiFactory.COLOR_MUTED);
        cell.addView(lbl);

        grid.addView(cell, lp);
        return ed;
    }

    private LinearLayout buildStatsSection() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        GridLayout abilitiesGrid = new GridLayout(this);
        abilitiesGrid.setColumnCount(3);
        for (int i = 0; i < CharacterSheet.ABILITY_KEYS.length; i++) {
            final String key = CharacterSheet.ABILITY_KEYS[i];
            final String label = CharacterSheet.ABILITY_LABELS[i];
            EditText[] outScore = new EditText[1];
            TextView[] outOval = new TextView[1];

            FrameLayout card = R20UiFactory.createAbilityCard(
                    this, label, 10, 0, isEditMode,
                    val -> {
                        if (!isBindingUI && currentCharacter != null) {
                            currentCharacter.setAbility(key, val);
                            refreshComputedStats();
                            persistCurrentCharacter();
                        }
                    },
                    () -> {
                        if (currentCharacter != null) {
                            rollCheck(
                                    "Test " + label,
                                    CharacterSheet.getAbilityMod(currentCharacter.getAbility(key)),
                                    RulesEngine.RollKind.ABILITY_CHECK,
                                    key
                            );
                        }
                    },
                    outScore, outOval
            );
            abilityInputs.put(key, outScore[0]);
            abilityModOvals.put(key, outOval[0]);

            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            lp.width = 0;
            lp.setMargins(
                    R20UiFactory.dp(this, 3), R20UiFactory.dp(this, 3),
                    R20UiFactory.dp(this, 3), R20UiFactory.dp(this, 3)
            );
            abilitiesGrid.addView(card, lp);
        }
        col.addView(abilitiesGrid);

        LinearLayout profBox = R20UiFactory.createR20Box(this);
        LinearLayout profRow = new LinearLayout(this);
        profRow.setOrientation(LinearLayout.HORIZONTAL);
        profRow.setGravity(Gravity.CENTER_VERTICAL);

        tvProfBox = new TextView(this);
        tvProfBox.setText("+2");
        tvProfBox.setTypeface(null, Typeface.BOLD);
        tvProfBox.setTextColor(R20UiFactory.COLOR_INK);
        tvProfBox.setGravity(Gravity.CENTER);
        tvProfBox.setBackground(R20UiFactory.roundedBox(this, 0xFFFAFAFA, R20UiFactory.COLOR_BORDER, 1, 999));
        profRow.addView(tvProfBox, new LinearLayout.LayoutParams(
                R20UiFactory.dp(this, 32), R20UiFactory.dp(this, 32)
        ));

        TextView profLbl = new TextView(this);
        profLbl.setText("  BONUS DE MAÎTRISE");
        profLbl.setTextSize(11f);
        profLbl.setTypeface(null, Typeface.BOLD);
        profLbl.setTextColor(R20UiFactory.COLOR_BORDER);
        profRow.addView(profLbl);
        profBox.addView(profRow);
        col.addView(profBox);

        LinearLayout savesBox = R20UiFactory.createR20Box(this);
        GridLayout savesGrid = new GridLayout(this);
        savesGrid.setColumnCount(2);
        for (int i = 0; i < CharacterSheet.ABILITY_KEYS.length; i++) {
            final String key = CharacterSheet.ABILITY_KEYS[i];
            final String label = CharacterSheet.ABILITY_LABELS[i];

            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);

            CheckBox cb = new CheckBox(this);
            cb.setText(label.substring(0, 1) + label.substring(1).toLowerCase(Locale.ROOT));
            cb.setTextSize(11.5f);
            cb.setTextColor(R20UiFactory.COLOR_INK);
            cb.setOnCheckedChangeListener((bv, checked) -> {
                if (!isBindingUI && currentCharacter != null) {
                    currentCharacter.saveProfs.put(key, checked);
                    refreshComputedStats();
                    persistCurrentCharacter();
                }
            });
            saveCheckboxes.put(key, cb);
            item.addView(cb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView valTv = new TextView(this);
            valTv.setTextSize(12f);
            valTv.setTypeface(null, Typeface.BOLD);
            valTv.setTextColor(R20UiFactory.COLOR_INK);
            valTv.setPadding(R20UiFactory.dp(this, 4), 0, R20UiFactory.dp(this, 6), 0);
            valTv.setOnClickListener(v -> {
                if (currentCharacter == null) return;
                int mod = CharacterSheet.getAbilityMod(currentCharacter.getAbility(key));
                int prof = Boolean.TRUE.equals(currentCharacter.saveProfs.get(key))
                        ? CharacterSheet.getProficiencyBonus(currentCharacter.getTotalLevel()) : 0;
                rollCheck("Sauvegarde " + label, mod + prof, RulesEngine.RollKind.SAVE, key);
            });
            saveTotals.put(key, valTv);
            item.addView(valTv);

            GridLayout.LayoutParams sLp = new GridLayout.LayoutParams();
            sLp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            sLp.width = 0;
            savesGrid.addView(item, sLp);
        }
        savesBox.addView(savesGrid);
        R20UiFactory.addBoxFooterTitle(this, savesBox, "Jets de sauvegarde");
        col.addView(savesBox);

        LinearLayout skillsBox = R20UiFactory.createR20Box(this);
        for (String[] sk : CharacterSheet.SKILLS_META) {
            final String skKey = sk[0];
            final String skLabel = sk[1];
            final String abKey = sk[2];
            final String abShort = sk[3];

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, R20UiFactory.dp(this, 2), 0, R20UiFactory.dp(this, 2));

            Button rankBtn = R20UiFactory.createPillButton(this, "○", Color.TRANSPARENT, R20UiFactory.COLOR_MUTED, Color.TRANSPARENT);
            rankBtn.setOnClickListener(v -> {
                if (currentCharacter == null) return;
                int next = (currentCharacter.getSkillRank(skKey) + 1) % 3;
                currentCharacter.skillProfs.put(skKey, next);
                refreshComputedStats();
                persistCurrentCharacter();
            });
            skillRankButtons.put(skKey, rankBtn);
            row.addView(rankBtn);

            TextView nameTv = new TextView(this);
            nameTv.setText(skLabel + " (" + abShort + ")");
            nameTv.setTextSize(12f);
            nameTv.setTextColor(R20UiFactory.COLOR_INK);
            nameTv.setOnClickListener(v -> rollSkill(skKey, skLabel, abKey));
            row.addView(nameTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView totalTv = new TextView(this);
            totalTv.setTextSize(12.5f);
            totalTv.setTypeface(null, Typeface.BOLD);
            totalTv.setTextColor(R20UiFactory.COLOR_INK);
            totalTv.setOnClickListener(v -> rollSkill(skKey, skLabel, abKey));
            skillTotals.put(skKey, totalTv);
            row.addView(totalTv);

            skillsBox.addView(row);
        }
        R20UiFactory.addBoxFooterTitle(this, skillsBox, "Compétences (○ / ● / ★★)");
        col.addView(skillsBox);

        LinearLayout passBox = R20UiFactory.createR20Box(this);
        LinearLayout passRow = new LinearLayout(this);
        passRow.setOrientation(LinearLayout.HORIZONTAL);
        passRow.setGravity(Gravity.CENTER_VERTICAL);

        tvPassivePerception = new TextView(this);
        tvPassivePerception.setText("10");
        tvPassivePerception.setTypeface(null, Typeface.BOLD);
        tvPassivePerception.setTextColor(R20UiFactory.COLOR_INK);
        tvPassivePerception.setGravity(Gravity.CENTER);
        tvPassivePerception.setBackground(R20UiFactory.roundedBox(this, 0xFFFAFAFA, 0xFF27272A, 2, 999));
        passRow.addView(tvPassivePerception, new LinearLayout.LayoutParams(
                R20UiFactory.dp(this, 34), R20UiFactory.dp(this, 34)
        ));

        TextView passLbl = new TextView(this);
        passLbl.setText("  SAGESSE PASSIVE (PERCEPTION)");
        passLbl.setTextSize(10.5f);
        passLbl.setTypeface(null, Typeface.BOLD);
        passLbl.setTextColor(R20UiFactory.COLOR_BORDER);
        passRow.addView(passLbl);
        passBox.addView(passRow);
        col.addView(passBox);

        LinearLayout otherProfBox = R20UiFactory.createR20Box(this);
        etProficiencies = R20UiFactory.createR20Input(
                this, "ARMURE / ARME / OUTIL / LANGUE...",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE,
                isEditMode,
                s -> {
                    if (!isBindingUI && currentCharacter != null) {
                        currentCharacter.proficiencies = s;
                        persistCurrentCharacter();
                    }
                }
        );
        etProficiencies.setMinLines(4);
        otherProfBox.addView(etProficiencies);
        R20UiFactory.addBoxFooterTitle(this, otherProfBox, "Autres maîtrises et langues");
        col.addView(otherProfBox);

        return col;
    }

    private LinearLayout buildCombatSection() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(buildStatusBand());
        col.addView(buildResourcesBox());

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout acShield = new LinearLayout(this);
        acShield.setOrientation(LinearLayout.VERTICAL);
        acShield.setGravity(Gravity.CENTER);
        acShield.setPadding(
                R20UiFactory.dp(this, 6), R20UiFactory.dp(this, 8),
                R20UiFactory.dp(this, 6), R20UiFactory.dp(this, 10)
        );
        acShield.setBackground(R20UiFactory.shieldDrawable(this));
        etAc = R20UiFactory.createR20Input(this, "10", InputType.TYPE_CLASS_NUMBER, isEditMode, s -> {
            if (!isBindingUI && currentCharacter != null) {
                currentCharacter.ac = Math.max(0, parseIntSafe(s, currentCharacter.ac));
                persistCurrentCharacter();
            }
        });
        etAc.setGravity(Gravity.CENTER);
        etAc.setTextSize(20f);
        etAc.setTypeface(null, Typeface.BOLD);
        acShield.addView(etAc);
        TextView acLbl = new TextView(this);
        acLbl.setText("CLASSE D'ARMURE");
        acLbl.setTextSize(8.5f);
        acLbl.setTypeface(null, Typeface.BOLD);
        acLbl.setTextColor(R20UiFactory.COLOR_MUTED);
        acLbl.setGravity(Gravity.CENTER);
        acShield.addView(acLbl);

        LinearLayout initBox = R20UiFactory.createR20Box(this);
        initBox.setGravity(Gravity.CENTER);
        tvInitiative = new TextView(this);
        tvInitiative.setText("+0");
        tvInitiative.setTextSize(20f);
        tvInitiative.setTypeface(null, Typeface.BOLD);
        tvInitiative.setTextColor(R20UiFactory.COLOR_INK);
        tvInitiative.setGravity(Gravity.CENTER);
        tvInitiative.setOnClickListener(v -> {
            if (currentCharacter != null) {
                rollCheck(
                        "Initiative",
                        CharacterSheet.getAbilityMod(currentCharacter.getAbility("dex")),
                        RulesEngine.RollKind.INITIATIVE,
                        "dex"
                );
            }
        });
        initBox.addView(tvInitiative);
        R20UiFactory.addBoxFooterTitle(this, initBox, "Initiative 🎲");

        LinearLayout speedBox = R20UiFactory.createR20Box(this);
        speedBox.setGravity(Gravity.CENTER);
        etSpeed = R20UiFactory.createR20Input(this, "9 m", InputType.TYPE_CLASS_TEXT, isEditMode, s -> {
            if (!isBindingUI && currentCharacter != null) {
                currentCharacter.speed = s;
                persistCurrentCharacter();
            }
        });
        etSpeed.setGravity(Gravity.CENTER);
        etSpeed.setTextSize(17f);
        etSpeed.setTypeface(null, Typeface.BOLD);
        speedBox.addView(etSpeed);
        R20UiFactory.addBoxFooterTitle(this, speedBox, "Vitesse");

        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        tLp.setMargins(R20UiFactory.dp(this, 3), 0, R20UiFactory.dp(this, 3), R20UiFactory.dp(this, 8));
        topRow.addView(acShield, tLp);
        topRow.addView(initBox, tLp);
        topRow.addView(speedBox, tLp);
        col.addView(topRow);

        LinearLayout hpBox = R20UiFactory.createR20Box(this);
        LinearLayout maxRow = new LinearLayout(this);
        maxRow.setOrientation(LinearLayout.HORIZONTAL);
        maxRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView maxLbl = new TextView(this);
        maxLbl.setText("POINTS DE VIE MAX");
        maxLbl.setTextSize(9.5f);
        maxLbl.setTypeface(null, Typeface.BOLD);
        maxLbl.setTextColor(R20UiFactory.COLOR_MUTED);
        maxRow.addView(maxLbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        etHpMax = R20UiFactory.createR20Input(this, "10", InputType.TYPE_CLASS_NUMBER, isEditMode, s -> {
            if (!isBindingUI && currentCharacter != null) {
                currentCharacter.hpMax = Math.max(1, parseIntSafe(s, currentCharacter.hpMax));
                updateHpBar();
                persistCurrentCharacter();
            }
        });
        etHpMax.setGravity(Gravity.END);
        etHpMax.setTypeface(null, Typeface.BOLD);
        maxRow.addView(etHpMax, new LinearLayout.LayoutParams(
                R20UiFactory.dp(this, 64), ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        hpBox.addView(maxRow);

        LinearLayout curRow = new LinearLayout(this);
        curRow.setOrientation(LinearLayout.HORIZONTAL);
        curRow.setGravity(Gravity.CENTER_VERTICAL);
        Button btnMinus = R20UiFactory.createPillButton(this, "-1", 0xFFFEE2E2, R20UiFactory.COLOR_R20_RED_DARK, 0xFFFCA5A5);
        btnMinus.setOnClickListener(v -> adjustHp(-1));
        curRow.addView(btnMinus);

        etHpCurrent = R20UiFactory.createR20Input(this, "10", InputType.TYPE_CLASS_NUMBER, isEditMode, s -> {
            if (!isBindingUI && currentCharacter != null) {
                currentCharacter.hpCurrent = Math.max(0, parseIntSafe(s, currentCharacter.hpCurrent));
                updateHpBar();
                persistCurrentCharacter();
            }
        });
        etHpCurrent.setGravity(Gravity.CENTER);
        etHpCurrent.setTextSize(26f);
        etHpCurrent.setTypeface(null, Typeface.BOLD);
        curRow.addView(etHpCurrent, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button btnPlus = R20UiFactory.createPillButton(this, "+1", 0xFFDCFCE7, 0xFF14532D, 0xFF86EFAC);
        btnPlus.setOnClickListener(v -> adjustHp(1));
        curRow.addView(btnPlus);
        hpBox.addView(curRow);

        hpProgressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        hpProgressBar.setMax(100);
        hpBox.addView(hpProgressBar);

        LinearLayout tempRow = new LinearLayout(this);
        tempRow.setOrientation(LinearLayout.HORIZONTAL);
        tempRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView tempLbl = new TextView(this);
        tempLbl.setText("POINTS DE VIE TEMPORAIRES");
        tempLbl.setTextSize(9.5f);
        tempLbl.setTypeface(null, Typeface.BOLD);
        tempLbl.setTextColor(R20UiFactory.COLOR_MUTED);
        tempRow.addView(tempLbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        etHpTemp = R20UiFactory.createR20Input(this, "0", InputType.TYPE_CLASS_NUMBER, isEditMode, s -> {
            if (!isBindingUI && currentCharacter != null) {
                currentCharacter.hpTemp = Math.max(0, parseIntSafe(s, 0));
                persistCurrentCharacter();
            }
        });
        etHpTemp.setGravity(Gravity.END);
        etHpTemp.setTextColor(0xFF0369A1);
        etHpTemp.setTypeface(null, Typeface.BOLD);
        tempRow.addView(etHpTemp, new LinearLayout.LayoutParams(
                R20UiFactory.dp(this, 64), ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        hpBox.addView(tempRow);
        R20UiFactory.addBoxFooterTitle(this, hpBox, "Points de vie actuels");
        col.addView(hpBox);

        LinearLayout hdDsRow = new LinearLayout(this);
        hdDsRow.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout hdBox = R20UiFactory.createR20Box(this);
        etHitDiceTotal = R20UiFactory.createR20Input(this, "Total (ex: 3d8)", InputType.TYPE_CLASS_TEXT, isEditMode, s -> {
            if (!isBindingUI && currentCharacter != null) {
                currentCharacter.hitDiceTotal = s;
                persistCurrentCharacter();
            }
        });
        etHitDiceTotal.setTextSize(11f);
        hdBox.addView(etHitDiceTotal);

        etHitDiceCurrent = R20UiFactory.createR20Input(this, "3", InputType.TYPE_CLASS_TEXT, isEditMode, s -> {
            if (!isBindingUI && currentCharacter != null) {
                currentCharacter.hitDiceCurrent = s;
                persistCurrentCharacter();
            }
        });
        etHitDiceCurrent.setGravity(Gravity.CENTER);
        etHitDiceCurrent.setTypeface(null, Typeface.BOLD);
        etHitDiceCurrent.setTextSize(16f);
        hdBox.addView(etHitDiceCurrent);
        R20UiFactory.addBoxFooterTitle(this, hdBox, "Dés de vie");

        LinearLayout dsBox = R20UiFactory.createR20Box(this);
        LinearLayout succRow = new LinearLayout(this);
        succRow.setOrientation(LinearLayout.HORIZONTAL);
        succRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView sLbl = new TextView(this);
        sLbl.setText("SUCCÈS ");
        sLbl.setTextSize(9f);
        sLbl.setTypeface(null, Typeface.BOLD);
        succRow.addView(sLbl);
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            CheckBox cb = new CheckBox(this);
            cb.setOnCheckedChangeListener((bv, checked) -> {
                if (!isBindingUI && currentCharacter != null) {
                    currentCharacter.deathSuccess[idx] = checked;
                    persistCurrentCharacter();
                }
            });
            deathSuccessBoxes[i] = cb;
            succRow.addView(cb);
        }
        dsBox.addView(succRow);

        LinearLayout failRow = new LinearLayout(this);
        failRow.setOrientation(LinearLayout.HORIZONTAL);
        failRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView fLbl = new TextView(this);
        fLbl.setText("ÉCHECS ");
        fLbl.setTextSize(9f);
        fLbl.setTypeface(null, Typeface.BOLD);
        failRow.addView(fLbl);
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            CheckBox cb = new CheckBox(this);
            cb.setOnCheckedChangeListener((bv, checked) -> {
                if (!isBindingUI && currentCharacter != null) {
                    currentCharacter.deathFail[idx] = checked;
                    persistCurrentCharacter();
                }
            });
            deathFailBoxes[i] = cb;
            failRow.addView(cb);
        }
        dsBox.addView(failRow);
        Button deathRoll = R20UiFactory.createPillButton(this, "🎲 Jet d20", R20UiFactory.COLOR_R20_RED_TINT, R20UiFactory.COLOR_R20_RED, 0xFFFCA5A5);
        deathRoll.setContentDescription("Jet contre la mort");
        deathRoll.setOnClickListener(v -> ExtensionDialogs.showDeathSaves(this, currentCharacter, diceTray, this::refreshAfterSession));
        dsBox.addView(deathRoll);
        R20UiFactory.addBoxFooterTitle(this, dsBox, "Sauvegardes mort");

        LinearLayout.LayoutParams halfLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        halfLp.setMargins(R20UiFactory.dp(this, 3), 0, R20UiFactory.dp(this, 3), R20UiFactory.dp(this, 8));
        hdDsRow.addView(hdBox, halfLp);
        hdDsRow.addView(dsBox, halfLp);
        col.addView(hdDsRow);

        LinearLayout atkBox = R20UiFactory.createR20Box(this);
        attacksListContainer = new LinearLayout(this);
        attacksListContainer.setOrientation(LinearLayout.VERTICAL);
        atkBox.addView(attacksListContainer);

        btnAddAttack = R20UiFactory.createDashedAddButton(this, "+ Ajouter une attaque", R20UiFactory.COLOR_R20_RED);
        btnAddAttack.setOnClickListener(v -> {
            if (currentCharacter == null) return;
            currentCharacter.attacks.add(new CharacterSheet.AttackItem("Nouvelle attaque", "+2", "1d6"));
            renderAttacksList();
            persistCurrentCharacter();
        });
        atkBox.addView(btnAddAttack);
        R20UiFactory.addBoxFooterTitle(this, atkBox, "Attaques et incantations");
        col.addView(atkBox);

        LinearLayout eqBox = R20UiFactory.createR20Box(this);
        GridLayout coinsGrid = new GridLayout(this);
        coinsGrid.setColumnCount(5);
        String[][] coinDefs = {{"cp", "PC"}, {"sp", "PA"}, {"ep", "PE"}, {"gp", "PO"}, {"pp", "PP"}};
        for (String[] cd : coinDefs) {
            LinearLayout cCell = new LinearLayout(this);
            cCell.setOrientation(LinearLayout.VERTICAL);
            cCell.setGravity(Gravity.CENTER);
            cCell.setBackground(R20UiFactory.roundedBox(this, 0xFFFAFAFA, 0xFFA1A1AA, 1, 6));
            cCell.setPadding(
                    R20UiFactory.dp(this, 2), R20UiFactory.dp(this, 2),
                    R20UiFactory.dp(this, 2), R20UiFactory.dp(this, 2)
            );

            TextView cl = new TextView(this);
            cl.setText(cd[1]);
            cl.setTextSize(8.5f);
            cl.setTypeface(null, Typeface.BOLD);
            cl.setTextColor(R20UiFactory.COLOR_R20_RED_DARK);
            cl.setGravity(Gravity.CENTER);
            cCell.addView(cl);

            EditText ce = R20UiFactory.createR20Input(this, "0", InputType.TYPE_CLASS_NUMBER, isEditMode, s -> {
                if (!isBindingUI && currentCharacter != null) {
                    currentCharacter.coins.put(cd[0], Math.max(0, parseIntSafe(s, 0)));
                    refreshInventorySummaries();
                    persistCurrentCharacter();
                }
            });
            ce.setGravity(Gravity.CENTER);
            ce.setTextSize(11.5f);
            ce.setTypeface(null, Typeface.BOLD);
            cCell.addView(ce);
            coinInputs.put(cd[0], ce);
            coinCells.put(cd[0], cCell);

            GridLayout.LayoutParams cLp = new GridLayout.LayoutParams();
            cLp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            cLp.width = 0;
            cLp.setMargins(R20UiFactory.dp(this, 2), 0, R20UiFactory.dp(this, 2), R20UiFactory.dp(this, 6));
            coinsGrid.addView(cCell, cLp);
        }
        eqBox.addView(coinsGrid);

        LinearLayout purseRow = new LinearLayout(this);
        this.purseRow = purseRow;
        purseRow.setOrientation(LinearLayout.HORIZONTAL);
        purseRow.setGravity(Gravity.CENTER_VERTICAL);
        tvCoinSummary = new TextView(this);
        tvCoinSummary.setTextSize(10.5f);
        tvCoinSummary.setTextColor(R20UiFactory.COLOR_MUTED);
        purseRow.addView(tvCoinSummary, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button btnPurse = R20UiFactory.createPillButton(this, "💱 Bourse", 0xFFF4F4F5, R20UiFactory.COLOR_INK, 0xFFD4D4D8);
        btnPurse.setContentDescription("Bourse : conversion et paiements");
        btnPurse.setOnClickListener(v -> ExtensionDialogs.showCoinPurse(this, currentCharacter, this::refreshAfterSession));
        purseRow.addView(btnPurse);
        eqBox.addView(purseRow);

        LinearLayout acRow = new LinearLayout(this);
        acRow.setOrientation(LinearLayout.HORIZONTAL);
        acRow.setGravity(Gravity.CENTER_VERTICAL);
        tvArmorSummary = new TextView(this);
        tvArmorSummary.setTextSize(10.5f);
        tvArmorSummary.setTextColor(R20UiFactory.COLOR_MUTED);
        acRow.addView(tvArmorSummary, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button btnAc = R20UiFactory.createPillButton(this, "🛡 CA", 0xFFF4F4F5, R20UiFactory.COLOR_INK, 0xFFD4D4D8);
        btnAc.setContentDescription("Classe d'armure calculée");
        btnAc.setOnClickListener(v -> ExtensionDialogs.showArmorClass(this, currentCharacter, () -> {
            if (currentCharacter != null && etAc != null) {
                isBindingUI = true;
                try {
                    etAc.setText(String.valueOf(currentCharacter.ac));
                } finally {
                    isBindingUI = false;
                }
            }
            refreshAfterSession();
        }));
        acRow.addView(btnAc);
        eqBox.addView(acRow);

        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        EditText eqSearch = new EditText(this);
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
        Spinner eqSort = new Spinner(this);
        String[] sortLabels = {"Ordre", "Nom", "Poids", "Catégorie"};
        String[] sortKeys = {"", InventoryRules.SORT_NAME, InventoryRules.SORT_WEIGHT, InventoryRules.SORT_CATEGORY};
        eqSort.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, sortLabels));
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

        equipmentListContainer = new LinearLayout(this);
        equipmentListContainer.setOrientation(LinearLayout.VERTICAL);
        eqBox.addView(equipmentListContainer);

        btnAddEquipment = R20UiFactory.createDashedAddButton(this, "+ Ajouter un objet", R20UiFactory.COLOR_BORDER);
        btnAddEquipment.setOnClickListener(v -> {
            if (currentCharacter == null) return;
            currentCharacter.equipment.add(new CharacterSheet.EquipmentItem("Nouvel objet", 1));
            renderEquipmentList();
            persistCurrentCharacter();
        });
        eqBox.addView(btnAddEquipment);
        R20UiFactory.addBoxFooterTitle(this, eqBox, "Équipement");
        col.addView(eqBox);

        return col;
    }

    private LinearLayout buildTraitsAndBioSection() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        etTraits = addRpCard(col, "Traits de personnalité", s -> currentCharacter.traits = s);
        etIdeals = addRpCard(col, "Idéaux", s -> currentCharacter.ideals = s);
        etBonds = addRpCard(col, "Liens", s -> currentCharacter.bonds = s);
        etFlaws = addRpCard(col, "Défauts", s -> currentCharacter.flaws = s);

        LinearLayout featBox = R20UiFactory.createR20Box(this);
        featuresListContainer = new LinearLayout(this);
        featuresListContainer.setOrientation(LinearLayout.VERTICAL);
        featBox.addView(featuresListContainer);

        btnAddFeature = R20UiFactory.createDashedAddButton(this, "+ Ajouter une capacité / trait", R20UiFactory.COLOR_R20_RED);
        btnAddFeature.setOnClickListener(v -> {
            if (currentCharacter == null) return;
            currentCharacter.features.add(new CharacterSheet.FeatureItem("Nouvelle capacité", "Classe", ""));
            renderFeaturesList();
            persistCurrentCharacter();
        });
        featBox.addView(btnAddFeature);
        R20UiFactory.addBoxFooterTitle(this, featBox, "Capacités et traits");
        col.addView(featBox);

        etAppearance = addRpCard(col, "Apparence & Allure du personnage", s -> currentCharacter.appearance = s);
        etBackstory = addRpCard(col, "Histoire & Notes de campagne", s -> currentCharacter.backstory = s);

        return col;
    }

    private EditText addRpCard(LinearLayout parent, String title, Consumer<String> setter) {
        LinearLayout box = R20UiFactory.createR20Box(this);
        EditText ed = R20UiFactory.createR20Input(
                this, title + "...",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE,
                isEditMode,
                s -> {
                    if (!isBindingUI && currentCharacter != null) {
                        setter.accept(s);
                        persistCurrentCharacter();
                    }
                }
        );
        ed.setMinLines(2);
        box.addView(ed);
        R20UiFactory.addBoxFooterTitle(this, box, title);
        parent.addView(box);
        return ed;
    }

    private LinearLayout buildSpellsSection() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        LinearLayout headerBox = R20UiFactory.createR20Box(this);
        etSpellClass = R20UiFactory.createR20Input(this, "Classe d'incantation", InputType.TYPE_CLASS_TEXT, isEditMode, s -> {
            if (!isBindingUI && currentCharacter != null) {
                currentCharacter.spellcastingClass = s;
                persistCurrentCharacter();
            }
        });
        etSpellClass.setTypeface(null, Typeface.BOLD);
        headerBox.addView(etSpellClass);

        spinnerSpellAbility = new Spinner(this);
        ArrayAdapter<String> spAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_dropdown_item, SPELL_ABILITIES
        );
        spinnerSpellAbility.setAdapter(spAdapter);
        spinnerSpellAbility.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (isBindingUI || currentCharacter == null) return;
                currentCharacter.spellAbility = (String) parent.getItemAtPosition(position);
                refreshComputedStats();
                persistCurrentCharacter();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        headerBox.addView(spinnerSpellAbility);

        LinearLayout dcAtkRow = new LinearLayout(this);
        dcAtkRow.setOrientation(LinearLayout.HORIZONTAL);
        dcAtkRow.setPadding(0, R20UiFactory.dp(this, 6), 0, 0);

        tvSpellDc = new TextView(this);
        tvSpellDc.setText("DD : —");
        tvSpellDc.setTextSize(15f);
        tvSpellDc.setTypeface(null, Typeface.BOLD);
        tvSpellDc.setTextColor(R20UiFactory.COLOR_R20_RED);
        tvSpellDc.setGravity(Gravity.CENTER);
        dcAtkRow.addView(tvSpellDc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        tvSpellAtk = new TextView(this);
        tvSpellAtk.setText("Attaque : —");
        tvSpellAtk.setTextSize(15f);
        tvSpellAtk.setTypeface(null, Typeface.BOLD);
        tvSpellAtk.setTextColor(R20UiFactory.COLOR_R20_RED);
        tvSpellAtk.setGravity(Gravity.CENTER);
        dcAtkRow.addView(tvSpellAtk, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        headerBox.addView(dcAtkRow);
        R20UiFactory.addBoxFooterTitle(this, headerBox, "Incantation & DD de sauvegarde");
        col.addView(headerBox);

        LinearLayout slotsBox = R20UiFactory.createR20Box(this);
        GridLayout slotsGrid = new GridLayout(this);
        slotsGrid.setColumnCount(3);
        for (int i = 0; i < 9; i++) {
            final int idx = i;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setBackground(R20UiFactory.roundedBox(this, 0xFFFAFAFA, R20UiFactory.COLOR_BORDER_LIGHT, 1, 6));
            cell.setPadding(
                    R20UiFactory.dp(this, 4), R20UiFactory.dp(this, 4),
                    R20UiFactory.dp(this, 4), R20UiFactory.dp(this, 4)
            );

            TextView lvlTv = new TextView(this);
            lvlTv.setText("NIV. " + (i + 1));
            lvlTv.setTextSize(9f);
            lvlTv.setTypeface(null, Typeface.BOLD);
            lvlTv.setTextColor(R20UiFactory.COLOR_MUTED);
            lvlTv.setGravity(Gravity.CENTER);
            cell.addView(lvlTv);

            LinearLayout pair = new LinearLayout(this);
            pair.setOrientation(LinearLayout.HORIZONTAL);
            pair.setGravity(Gravity.CENTER);

            EditText usedEd = R20UiFactory.createR20Input(this, "0", InputType.TYPE_CLASS_NUMBER, isEditMode, s -> {
                if (!isBindingUI && currentCharacter != null) {
                    currentCharacter.spellSlotsUsed[idx] = Math.max(0, parseIntSafe(s, 0));
                    persistCurrentCharacter();
                }
            });
            usedEd.setGravity(Gravity.CENTER);
            usedEd.setTextColor(R20UiFactory.COLOR_R20_RED);
            usedEd.setTypeface(null, Typeface.BOLD);
            slotUsedInputs[i] = usedEd;
            pair.addView(usedEd, new LinearLayout.LayoutParams(
                    R20UiFactory.dp(this, 30), ViewGroup.LayoutParams.WRAP_CONTENT
            ));

            TextView slash = new TextView(this);
            slash.setText("/");
            pair.addView(slash);

            EditText maxEd = R20UiFactory.createR20Input(this, "0", InputType.TYPE_CLASS_NUMBER, isEditMode, s -> {
                if (!isBindingUI && currentCharacter != null) {
                    currentCharacter.spellSlotsMax[idx] = Math.max(0, parseIntSafe(s, 0));
                    persistCurrentCharacter();
                }
            });
            maxEd.setGravity(Gravity.CENTER);
            maxEd.setTypeface(null, Typeface.BOLD);
            slotMaxInputs[i] = maxEd;
            pair.addView(maxEd, new LinearLayout.LayoutParams(
                    R20UiFactory.dp(this, 30), ViewGroup.LayoutParams.WRAP_CONTENT
            ));

            cell.addView(pair);
            GridLayout.LayoutParams gLp = new GridLayout.LayoutParams();
            gLp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            gLp.width = 0;
            gLp.setMargins(
                    R20UiFactory.dp(this, 2), R20UiFactory.dp(this, 2),
                    R20UiFactory.dp(this, 2), R20UiFactory.dp(this, 2)
            );
            slotsGrid.addView(cell, gLp);
        }
        slotsBox.addView(slotsGrid);
        R20UiFactory.addBoxFooterTitle(this, slotsBox, "Emplacements de sorts (Utilisés / Max)");
        col.addView(slotsBox);

        pactSlotsBox = R20UiFactory.createR20Box(this);
        LinearLayout pactRow = new LinearLayout(this);
        pactRow.setOrientation(LinearLayout.HORIZONTAL);
        pactRow.setGravity(Gravity.CENTER_VERTICAL);
        tvPactSlots = new TextView(this);
        tvPactSlots.setTextSize(13f);
        tvPactSlots.setTypeface(null, Typeface.BOLD);
        tvPactSlots.setTextColor(0xFF6D28D9);
        pactRow.addView(tvPactSlots, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button pactUse = R20UiFactory.createPillButton(this, "Utiliser", R20UiFactory.COLOR_R20_RED_TINT, R20UiFactory.COLOR_R20_RED, 0xFFFCA5A5);
        pactUse.setOnClickListener(v -> {
            if (currentCharacter == null) return;
            if (currentCharacter.pactSlotsUsed >= currentCharacter.pactSlotsMax) {
                Toast.makeText(this, "Plus d'emplacement de pacte (repos court)", Toast.LENGTH_SHORT).show();
                return;
            }
            currentCharacter.pactSlotsUsed++;
            refreshAfterSession();
        });
        pactRow.addView(pactUse);
        Button pactRestore = R20UiFactory.createPillButton(this, "+1", 0xFFF4F4F5, R20UiFactory.COLOR_INK, 0xFFD4D4D8);
        pactRestore.setOnClickListener(v -> {
            if (currentCharacter == null || currentCharacter.pactSlotsUsed <= 0) return;
            currentCharacter.pactSlotsUsed--;
            refreshAfterSession();
        });
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prLp.leftMargin = R20UiFactory.dp(this, 6);
        pactRow.addView(pactRestore, prLp);
        pactSlotsBox.addView(pactRow);
        R20UiFactory.addBoxFooterTitle(this, pactSlotsBox, "Magie de pacte (rechargée au repos court)");
        col.addView(pactSlotsBox);

        LinearLayout grimoireBox = R20UiFactory.createR20Box(this);
        spellsListContainer = new LinearLayout(this);
        spellsListContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout prepRow = new LinearLayout(this);
        prepRow.setOrientation(LinearLayout.VERTICAL);
        tvPreparedCounter = new TextView(this);
        tvPreparedCounter.setTextSize(12.5f);
        tvPreparedCounter.setTypeface(null, Typeface.BOLD);
        prepRow.addView(tvPreparedCounter);
        Button btnPrepare = R20UiFactory.createPillButton(this, "📖 Repos long : changer les sorts préparés",
                0xFFF4F4F5, R20UiFactory.COLOR_INK, 0xFFD4D4D8);
        btnPrepare.setOnClickListener(v -> SessionDialogs.showPreparedSpellsPicker(this, currentCharacter, () -> {
            renderSpellsList();
            persistCurrentCharacter();
        }));
        prepRow.addView(btnPrepare);
        Button btnRituals = R20UiFactory.createPillButton(this, "🕯 Rituels lançables sans emplacement",
                0xFFF4F4F5, R20UiFactory.COLOR_INK, 0xFFD4D4D8);
        btnRituals.setOnClickListener(v -> ExtensionDialogs.showRitualCaster(this, currentCharacter, this::refreshAfterSession));
        LinearLayout.LayoutParams ritLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ritLp.topMargin = R20UiFactory.dp(this, 4);
        prepRow.addView(btnRituals, ritLp);
        prepRow.setPadding(0, 0, 0, R20UiFactory.dp(this, 6));
        grimoireBox.addView(prepRow);
        grimoireBox.addView(spellsListContainer);

        btnAddSpell = R20UiFactory.createDashedAddButton(this, "+ Ajouter un sort ou tour de magie", R20UiFactory.COLOR_R20_RED);
        btnAddSpell.setOnClickListener(v -> {
            if (currentCharacter == null) return;
            currentCharacter.spells.add(new CharacterSheet.SpellItem(1, "Nouveau sort", "Évocation", ""));
            renderSpellsList();
            persistCurrentCharacter();
        });
        grimoireBox.addView(btnAddSpell);
        R20UiFactory.addBoxFooterTitle(this, grimoireBox, "Grimoire & Tours de magie");
        col.addView(grimoireBox);

        return col;
    }

    private CompendiumTabView buildCompendiumSection() {
        return new CompendiumTabView(this, importedSpell -> {
            if (currentCharacter == null || importedSpell == null) return;
            // Passe par addCompendiumEntryToSheet : niveau borné 0..9 et dédoublonnage (niveau + nom).
            currentCharacter.addCompendiumEntryToSheet(new CharacterSheet.CompendiumEntry(
                    "",
                    CharacterSheet.CompendiumCategory.SPELLS,
                    importedSpell.name,
                    importedSpell.school,
                    importedSpell.level,
                    null,
                    "",
                    importedSpell.notes
            ));
            CharacterSheet.SpellItem added = currentCharacter.findSpell(importedSpell.name);
            if (added != null) {
                added.ritual |= importedSpell.ritual;
                added.concentration |= importedSpell.concentration;
                // Nouveau sort : préparé seulement s'il reste de la place sous le plafond.
                int limit = currentCharacter.getPreparedSpellLimit();
                if (limit >= 0 && added.level > 0 && !added.alwaysPrepared && added.prepared
                        && currentCharacter.countPreparedAgainstLimit() > limit) {
                    added.prepared = false;
                    Toast.makeText(this, added.name + " ajouté non préparé (plafond " + limit + " atteint)", Toast.LENGTH_SHORT).show();
                }
            }
            renderSpellsList();
            persistCurrentCharacter();
        });
    }

    private View buildBottomNavBar() {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(R20UiFactory.COLOR_BG_DARK);
        nav.setPadding(
                R20UiFactory.dp(this, 4), R20UiFactory.dp(this, 6),
                R20UiFactory.dp(this, 4), R20UiFactory.dp(this, 6)
        );

        String[][] tabs = {
                {"stats", getString(R.string.nav_stats)},
                {"combat", getString(R.string.nav_combat)},
                {"traits", getString(R.string.nav_bio)},
                {"spells", getString(R.string.nav_spells)},
                {"compendium", getString(R.string.nav_compendium)}
        };
        for (String[] t : tabs) {
            final String key = t[0];
            Button btn = new Button(this);
            btn.setText(t[1]);
            btn.setAllCaps(false);
            btn.setTextSize(10f);
            btn.setTypeface(null, Typeface.BOLD);
            btn.setOnClickListener(v -> switchMobileTab(key));
            bottomNavButtons.put(key, btn);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(R20UiFactory.dp(this, 2), 0, R20UiFactory.dp(this, 2), 0);
            nav.addView(btn, lp);
        }

        Button diceBtn = R20UiFactory.createPillButton(this, getString(R.string.nav_dice), 0xFF27272A, 0xFFFCD34D, 0xFFB45309);
        diceBtn.setTextSize(10f);
        diceBtn.setOnClickListener(v -> diceTray.show());
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        dLp.setMargins(R20UiFactory.dp(this, 2), 0, R20UiFactory.dp(this, 2), 0);
        nav.addView(diceBtn, dLp);

        return nav;
    }

    void switchMobileTab(String tab) {
        activeMobileTab = tab;
        boolean isCompendium = "compendium".equals(tab);
        if (playerScrollView != null) {
            playerScrollView.setVisibility(isCompendium ? View.GONE : View.VISIBLE);
        }
        if (sectionCompendium != null) {
            sectionCompendium.setVisibility(isCompendium ? View.VISIBLE : View.GONE);
        }

        if (!isCompendium) {
            sectionStats.setVisibility("stats".equals(tab) ? View.VISIBLE : View.GONE);
            sectionCombat.setVisibility("combat".equals(tab) ? View.VISIBLE : View.GONE);
            sectionTraits.setVisibility("traits".equals(tab) ? View.VISIBLE : View.GONE);
            sectionSpells.setVisibility("spells".equals(tab) ? View.VISIBLE : View.GONE);
        }

        for (Map.Entry<String, Button> entry : bottomNavButtons.entrySet()) {
            boolean active = entry.getKey().equals(tab);
            Button b = entry.getValue();
            b.setBackground(R20UiFactory.roundedBox(
                    this,
                    active ? R20UiFactory.COLOR_HEADER_DARK : Color.TRANSPARENT,
                    active ? 0xFF3F3F46 : Color.TRANSPARENT,
                    active ? 1 : 0,
                    8
            ));
            b.setTextColor(active ? 0xFFF87171 : 0xFFA1A1AA);
        }
    }

    void loadCharacterIntoUI(CharacterSheet c) {
        isBindingUI = true;
        currentCharacter = c;

        etName.setText(c.name);
        etClass.setText(c.clazz);
        etSubclass.setText(c.subclass);
        applySubclassLockUi(c);
        c.syncClassResources();
        renderResources();
        etLevel.setText(String.valueOf(c.getTotalLevel()));
        etBackground.setText(c.background);
        etPlayerName.setText(c.playerName);
        etRace.setText(c.race);
        etAlignment.setText(c.alignment);
        etXp.setText(c.xp);
        etProficiencies.setText(c.proficiencies);

        for (String k : CharacterSheet.ABILITY_KEYS) {
            EditText ed = abilityInputs.get(k);
            if (ed != null) ed.setText(String.valueOf(c.getAbility(k)));
            CheckBox cb = saveCheckboxes.get(k);
            if (cb != null) cb.setChecked(Boolean.TRUE.equals(c.saveProfs.get(k)));
        }

        etAc.setText(String.valueOf(c.ac));
        etSpeed.setText(c.speed);
        etHpMax.setText(String.valueOf(c.hpMax));
        etHpCurrent.setText(String.valueOf(c.hpCurrent));
        etHpTemp.setText(String.valueOf(c.hpTemp));
        etHitDiceTotal.setText(c.hitDiceTotal);
        etHitDiceCurrent.setText(c.hitDiceCurrent);

        for (int i = 0; i < 3; i++) {
            deathSuccessBoxes[i].setChecked(c.deathSuccess[i]);
            deathFailBoxes[i].setChecked(c.deathFail[i]);
        }

        for (Map.Entry<String, EditText> entry : coinInputs.entrySet()) {
            Integer val = c.coins.get(entry.getKey());
            entry.getValue().setText(String.valueOf(val != null ? val : 0));
        }

        etTraits.setText(c.traits);
        etIdeals.setText(c.ideals);
        etBonds.setText(c.bonds);
        etFlaws.setText(c.flaws);
        etAppearance.setText(c.appearance);
        etBackstory.setText(c.backstory);

        etSpellClass.setText(c.spellcastingClass);
        int spIdx = Arrays.asList(SPELL_ABILITIES).indexOf(
                c.spellAbility != null ? c.spellAbility.toLowerCase(Locale.ROOT) : "none"
        );
        spinnerSpellAbility.setSelection(Math.max(0, spIdx));

        for (int i = 0; i < 9; i++) {
            slotUsedInputs[i].setText(String.valueOf(c.spellSlotsUsed[i]));
            slotMaxInputs[i].setText(String.valueOf(c.spellSlotsMax[i]));
        }

        updateInspirationButton();
        updateXpBar();
        updateHpBar();
        refreshComputedStats();
        renderAttacksList();
        renderEquipmentList();
        renderFeaturesList();
        renderSpellsList();
        applyEditModeToSheet();
        refreshStatusBand();
        refreshPactSlots();
        if (sectionCompendium != null) {
            // Chaque fiche conserve son propre état de compendium (filtres, recherche).
            sectionCompendium.bindSheet(c);
        }

        isBindingUI = false;
        persistCurrentCharacter();
        refreshSpinner();
    }

    private void refreshComputedStats() {
        if (currentCharacter == null) return;
        int totalLvl = currentCharacter.getTotalLevel();
        int prof = CharacterSheet.getProficiencyBonus(totalLvl);
        tvProfBox.setText(CharacterSheet.formatSigned(prof));
        tvTierBadge.setText(CharacterSheet.getTierLabel(totalLvl) + " • Maîtrise " + CharacterSheet.formatSigned(prof));
        tvInitiative.setText(CharacterSheet.formatSigned(CharacterSheet.getAbilityMod(currentCharacter.getAbility("dex"))));

        for (String k : CharacterSheet.ABILITY_KEYS) {
            int mod = CharacterSheet.getAbilityMod(currentCharacter.getAbility(k));
            TextView oval = abilityModOvals.get(k);
            if (oval != null) oval.setText(CharacterSheet.formatSigned(mod));

            boolean isProf = Boolean.TRUE.equals(currentCharacter.saveProfs.get(k));
            TextView sTv = saveTotals.get(k);
            if (sTv != null) sTv.setText(CharacterSheet.formatSigned(mod + (isProf ? prof : 0)));
        }

        for (String[] sk : CharacterSheet.SKILLS_META) {
            int rank = currentCharacter.getSkillRank(sk[0]);
            int tot = CharacterSheet.getAbilityMod(currentCharacter.getAbility(sk[2])) + rank * prof;
            Button rb = skillRankButtons.get(sk[0]);
            if (rb != null) {
                rb.setText(rank == 2 ? "★★" : (rank == 1 ? "●" : "○"));
                rb.setTextColor(rank > 0 ? R20UiFactory.COLOR_R20_RED : R20UiFactory.COLOR_MUTED);
            }
            TextView tv = skillTotals.get(sk[0]);
            if (tv != null) tv.setText(CharacterSheet.formatSigned(tot));
        }

        int percRank = currentCharacter.getSkillRank("perception");
        tvPassivePerception.setText(String.valueOf(
                10 + CharacterSheet.getAbilityMod(currentCharacter.getAbility("wis")) + percRank * prof
        ));

        if (currentCharacter.spellAbility != null && !"none".equals(currentCharacter.spellAbility)) {
            int mod = CharacterSheet.getAbilityMod(currentCharacter.getAbility(currentCharacter.spellAbility));
            tvSpellDc.setText("DD : " + (8 + prof + mod));
            tvSpellAtk.setText("Attaque : " + CharacterSheet.formatSigned(prof + mod));
        } else {
            tvSpellDc.setText("DD : —");
            tvSpellAtk.setText("Attaque : —");
        }
    }

    private void updateInspirationButton() {
        boolean active = currentCharacter != null && currentCharacter.inspiration;
        btnInspiration.setBackground(R20UiFactory.roundedBox(
                this,
                active ? 0xFFFBBF24 : 0xFFF4F4F5,
                active ? 0xFFD97706 : 0xFFA1A1AA,
                2,
                999
        ));
        btnInspiration.setTextColor(active ? 0xFF18181B : 0xFFA1A1AA);
    }

    private void updateXpBar() {
        if (currentCharacter == null) return;
        int lvl = currentCharacter.getTotalLevel();
        int xp = parseCurrentXp(currentCharacter);
        if (lvl >= 20) {
            tvXpNext.setText("Max (20/20)");
            xpProgressBar.setProgress(100);
        } else {
            int floor = CharacterSheet.XP_TABLE[lvl];
            int ceil = CharacterSheet.XP_TABLE[lvl + 1];
            tvXpNext.setText(" / " + ceil);
            int pct = ceil > floor
                    ? Math.max(0, Math.min(100, (int) (((xp - floor) * 100f) / (ceil - floor))))
                    : 0;
            xpProgressBar.setProgress(pct);
        }
    }

    private void updateHpBar() {
        if (currentCharacter == null) return;
        int pct = currentCharacter.hpMax > 0
                ? Math.max(0, Math.min(100, (currentCharacter.hpCurrent * 100) / currentCharacter.hpMax))
                : 0;
        hpProgressBar.setProgress(pct);
    }

    private void renderAttacksList() {
        attacksListContainer.removeAllViews();
        if (currentCharacter == null) return;
        for (int i = 0; i < currentCharacter.attacks.size(); i++) {
            final int idx = i;
            CharacterSheet.AttackItem atk = currentCharacter.attacks.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, R20UiFactory.dp(this, 3), 0, R20UiFactory.dp(this, 3));

            EditText nameEd = R20UiFactory.createR20Input(this, "Nom", InputType.TYPE_CLASS_TEXT, isEditMode, s -> {
                atk.name = s;
                persistCurrentCharacter();
            });
            nameEd.setText(atk.name);
            nameEd.setTypeface(null, Typeface.BOLD);
            row.addView(nameEd, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f));

            Button bonusBtn = R20UiFactory.createPillButton(
                    this, atk.bonus, R20UiFactory.COLOR_R20_RED_TINT, R20UiFactory.COLOR_R20_RED, 0xFFFCA5A5
            );
            bonusBtn.setOnClickListener(v -> {
                int b = parseIntSafe(atk.bonus, 0);
                rollCheck("Jet d'attaque — " + atk.name, b, RulesEngine.RollKind.ATTACK, null);
            });
            row.addView(bonusBtn);

            EditText dmgEd = R20UiFactory.createR20Input(this, "Dégâts", InputType.TYPE_CLASS_TEXT, isEditMode, s -> {
                atk.damage = s;
                persistCurrentCharacter();
            });
            dmgEd.setText(atk.damage);
            row.addView(dmgEd, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button dmgRoll = R20UiFactory.createPillButton(this, "🎲", Color.TRANSPARENT, R20UiFactory.COLOR_R20_RED, Color.TRANSPARENT);
            dmgRoll.setContentDescription("Lancer les dégâts");
            dmgRoll.setOnClickListener(v -> {
                String expr = RulesEngine.extractDiceExpression(atk.damage);
                if (expr == null || RulesEngine.parseDiceExpression(expr) == null) {
                    Toast.makeText(this, "Aucun jet de dés lisible (ex. 1d8 + 3)", Toast.LENGTH_SHORT).show();
                    return;
                }
                diceTray.showContextualRoll("Dégâts — " + atk.name, expr, RulesEngine.RollMode.NORMAL, 20);
            });
            row.addView(dmgRoll);

            Button del = R20UiFactory.createPillButton(this, "✕", Color.TRANSPARENT, R20UiFactory.COLOR_MUTED, Color.TRANSPARENT);
            del.setVisibility(isEditMode ? View.VISIBLE : View.GONE);
            del.setOnClickListener(v -> {
                currentCharacter.attacks.remove(idx);
                renderAttacksList();
                persistCurrentCharacter();
            });
            row.addView(del);

            attacksListContainer.addView(row);
        }
    }

    private void renderEquipmentList() {
        equipmentListContainer.removeAllViews();
        if (currentCharacter == null) return;
        refreshInventorySummaries();
        List<CharacterSheet.EquipmentItem> visible = InventoryRules.filterAndSort(currentCharacter.equipment, equipmentQuery, equipmentSort);
        if (visible.isEmpty() && !currentCharacter.equipment.isEmpty()) {
            TextView none = new TextView(this);
            none.setText("Aucun objet ne correspond à « " + equipmentQuery + " »");
            none.setTextSize(11.5f);
            none.setTextColor(R20UiFactory.COLOR_MUTED);
            equipmentListContainer.addView(none);
        }
        for (CharacterSheet.EquipmentItem item : visible) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            EditText qtyEd = R20UiFactory.createR20Input(this, "1", InputType.TYPE_CLASS_NUMBER, isEditMode, s -> {
                item.qty = Math.max(0, parseIntSafe(s, item.qty));
                persistCurrentCharacter();
            });
            qtyEd.setText(String.valueOf(item.qty));
            qtyEd.setGravity(Gravity.CENTER);
            qtyEd.setTypeface(null, Typeface.BOLD);
            row.addView(qtyEd, new LinearLayout.LayoutParams(
                    R20UiFactory.dp(this, 38), ViewGroup.LayoutParams.WRAP_CONTENT
            ));

            EditText nameEd = R20UiFactory.createR20Input(this, "Objet", InputType.TYPE_CLASS_TEXT, isEditMode, s -> {
                item.name = s;
                persistCurrentCharacter();
            });
            nameEd.setText(item.name);
            row.addView(nameEd, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            String tags = (item.equipped ? "E" : "") + (item.attuned ? "✦" : item.requiresAttunement ? "◇" : "")
                    + (!InventoryRules.effectiveArmorType(item).isEmpty() ? "🛡" : "");
            if (!tags.isEmpty()) {
                TextView tag = new TextView(this);
                tag.setText(tags);
                tag.setTextSize(11f);
                tag.setTypeface(null, Typeface.BOLD);
                tag.setTextColor(item.equipped ? 0xFF166534 : R20UiFactory.COLOR_MUTED);
                tag.setContentDescription((item.equipped ? "Équipé. " : "") + (item.attuned ? "Harmonisé. " : ""));
                tag.setPadding(R20UiFactory.dp(this, 4), 0, R20UiFactory.dp(this, 2), 0);
                row.addView(tag);
            }
            Button cfg = R20UiFactory.createPillButton(this, "⚙", Color.TRANSPARENT, R20UiFactory.COLOR_MUTED, Color.TRANSPARENT);
            cfg.setContentDescription("Détails de " + item.name);
            cfg.setOnClickListener(v -> ExtensionDialogs.showEquipmentEditor(this, currentCharacter, item, () -> {
                renderEquipmentList();
                persistCurrentCharacter();
            }));
            row.addView(cfg);

            Button del = R20UiFactory.createPillButton(this, "✕", Color.TRANSPARENT, R20UiFactory.COLOR_MUTED, Color.TRANSPARENT);
            del.setVisibility(isEditMode ? View.VISIBLE : View.GONE);
            del.setOnClickListener(v -> {
                currentCharacter.equipment.remove(item);
                renderEquipmentList();
                persistCurrentCharacter();
            });
            row.addView(del);

            equipmentListContainer.addView(row);
        }
    }

    private void renderFeaturesList() {
        featuresListContainer.removeAllViews();
        if (currentCharacter == null) return;
        for (int i = 0; i < currentCharacter.features.size(); i++) {
            final int idx = i;
            CharacterSheet.FeatureItem f = currentCharacter.features.get(i);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(
                    R20UiFactory.dp(this, 8), R20UiFactory.dp(this, 6),
                    R20UiFactory.dp(this, 8), R20UiFactory.dp(this, 6)
            );
            card.setBackground(R20UiFactory.roundedBox(this, 0xFFFAFAFA, R20UiFactory.COLOR_BORDER_LIGHT, 1, 8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.bottomMargin = R20UiFactory.dp(this, 6);

            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            EditText nameEd = R20UiFactory.createR20Input(this, "Nom", InputType.TYPE_CLASS_TEXT, isEditMode, s -> {
                f.name = s;
                persistCurrentCharacter();
            });
            nameEd.setText(f.name);
            nameEd.setTypeface(null, Typeface.BOLD);
            top.addView(nameEd, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            EditText srcEd = R20UiFactory.createR20Input(this, "Source", InputType.TYPE_CLASS_TEXT, isEditMode, s -> {
                f.source = s;
                persistCurrentCharacter();
            });
            srcEd.setText(f.source);
            srcEd.setTextColor(R20UiFactory.COLOR_R20_RED);
            srcEd.setTextSize(11f);
            top.addView(srcEd);

            Button del = R20UiFactory.createPillButton(this, "✕", Color.TRANSPARENT, R20UiFactory.COLOR_MUTED, Color.TRANSPARENT);
            del.setVisibility(isEditMode ? View.VISIBLE : View.GONE);
            del.setOnClickListener(v -> {
                currentCharacter.features.remove(idx);
                renderFeaturesList();
                persistCurrentCharacter();
            });
            top.addView(del);
            card.addView(top);

            EditText descEd = R20UiFactory.createR20Input(
                    this, "Description",
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE,
                    isEditMode,
                    s -> {
                        f.desc = s;
                        persistCurrentCharacter();
                    }
            );
            descEd.setText(f.desc);
            descEd.setTextSize(11.5f);
            card.addView(descEd);

            if (f.usesMax > 0 || isEditMode) {
                LinearLayout usesRow = new LinearLayout(this);
                usesRow.setOrientation(LinearLayout.HORIZONTAL);
                usesRow.setGravity(Gravity.CENTER_VERTICAL);
                if (f.usesMax > 0) {
                    String rechargeLbl = CharacterSheet.FeatureItem.RECHARGE_SHORT.equals(f.recharge) ? " • repos court"
                            : CharacterSheet.FeatureItem.RECHARGE_LONG.equals(f.recharge) ? " • repos long" : "";
                    Button useBtn = R20UiFactory.createPillButton(this,
                            "Utiliser (" + f.usesCurrent + "/" + f.usesMax + rechargeLbl + ")",
                            f.usesCurrent > 0 ? R20UiFactory.COLOR_R20_RED_TINT : 0xFFF4F4F5,
                            f.usesCurrent > 0 ? R20UiFactory.COLOR_R20_RED : R20UiFactory.COLOR_MUTED, 0xFFFCA5A5);
                    useBtn.setOnClickListener(v -> {
                        if (f.usesCurrent <= 0) {
                            Toast.makeText(this, "Plus de charge : attendez un repos", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        f.usesCurrent--;
                        currentCharacter.addLog("Utilise " + f.name + " (" + f.usesCurrent + "/" + f.usesMax + ")");
                        renderFeaturesList();
                        persistCurrentCharacter();
                    });
                    usesRow.addView(useBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                }
                Button gear = R20UiFactory.createPillButton(this, "⚙ Charges", Color.TRANSPARENT, R20UiFactory.COLOR_MUTED, 0xFFD4D4D8);
                gear.setOnClickListener(v -> SessionDialogs.showFeatureChargesEditor(this, f, () -> {
                    renderFeaturesList();
                    persistCurrentCharacter();
                }));
                LinearLayout.LayoutParams gLp2 = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                gLp2.leftMargin = R20UiFactory.dp(this, 6);
                usesRow.addView(gear, gLp2);
                card.addView(usesRow);
            }

            featuresListContainer.addView(card, lp);
        }
    }

    void renderSpellsList() {
        spellsListContainer.removeAllViews();
        if (currentCharacter == null) return;
        refreshPreparedCounter();
        for (int i = 0; i < currentCharacter.spells.size(); i++) {
            final int idx = i;
            CharacterSheet.SpellItem sp = currentCharacter.spells.get(i);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(
                    R20UiFactory.dp(this, 8), R20UiFactory.dp(this, 6),
                    R20UiFactory.dp(this, 8), R20UiFactory.dp(this, 6)
            );
            card.setBackground(R20UiFactory.roundedBox(this, 0xFFFAFAFA, R20UiFactory.COLOR_BORDER_LIGHT, 1, 8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.bottomMargin = R20UiFactory.dp(this, 6);

            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);

            TextView lvlBadge = new TextView(this);
            lvlBadge.setText(sp.level == 0 ? "Tour" : "Niv." + sp.level);
            lvlBadge.setTextSize(10.5f);
            lvlBadge.setTypeface(null, Typeface.BOLD);
            lvlBadge.setTextColor(R20UiFactory.COLOR_R20_RED);
            lvlBadge.setPadding(0, 0, R20UiFactory.dp(this, 6), 0);
            top.addView(lvlBadge);

            EditText nameEd = R20UiFactory.createR20Input(this, "Nom du sort", InputType.TYPE_CLASS_TEXT, isEditMode, s -> {
                sp.name = s;
                persistCurrentCharacter();
            });
            nameEd.setText(sp.name);
            nameEd.setTypeface(null, Typeface.BOLD);
            top.addView(nameEd, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button castBtn = R20UiFactory.createPillButton(this, "🎲", R20UiFactory.COLOR_R20_RED_TINT, R20UiFactory.COLOR_R20_RED, 0xFFFCA5A5);
            castBtn.setContentDescription("Lancer le sort");
            castBtn.setOnClickListener(v -> SessionDialogs.showSpellRoll(
                    this, currentCharacter, sp, diceTray, this::refreshAfterSession));
            top.addView(castBtn);

            Button del = R20UiFactory.createPillButton(this, "✕", Color.TRANSPARENT, R20UiFactory.COLOR_MUTED, Color.TRANSPARENT);
            del.setVisibility(isEditMode ? View.VISIBLE : View.GONE);
            del.setOnClickListener(v -> {
                currentCharacter.spells.remove(idx);
                renderSpellsList();
                persistCurrentCharacter();
            });
            top.addView(del);
            card.addView(top);
            card.addView(buildSpellBadges(sp));

            String fullNotes = (sp.school != null && !sp.school.isEmpty() && (sp.notes == null || !sp.notes.startsWith(sp.school)))
                    ? sp.school + (sp.notes != null && !sp.notes.isEmpty() ? " • " + sp.notes : "")
                    : (sp.notes != null ? sp.notes : "");

            EditText notesEd = R20UiFactory.createR20Input(this, "École, portée, durée, dégâts...", InputType.TYPE_CLASS_TEXT, isEditMode, s -> {
                sp.school = "";
                sp.notes = s;
                persistCurrentCharacter();
            });
            notesEd.setText(fullNotes);
            notesEd.setTextSize(11.5f);
            card.addView(notesEd);

            spellsListContainer.addView(card, lp);
        }
    }

    private void rollSkill(String skKey, String skLabel, String abKey) {
        if (currentCharacter == null) return;
        int mod = CharacterSheet.getAbilityMod(currentCharacter.getAbility(abKey))
                + currentCharacter.getSkillRank(skKey) * CharacterSheet.getProficiencyBonus(currentCharacter.getTotalLevel());
        rollCheck(skLabel, mod, RulesEngine.RollKind.SKILL, abKey);
    }

    private void adjustHp(int delta) {
        if (currentCharacter == null) return;
        if (delta < 0) {
            // Les PV temporaires absorbent les dégâts en premier.
            int[] r = RulesEngine.applyDamage(currentCharacter.hpCurrent, currentCharacter.hpTemp, -delta);
            currentCharacter.hpCurrent = r[0];
            currentCharacter.hpTemp = r[1];
            if (currentCharacter.concentrationSpell != null && !currentCharacter.concentrationSpell.isEmpty()) {
                Toast.makeText(this, "Concentration (" + currentCharacter.concentrationSpell
                        + ") : JS de CON DD " + RulesEngine.concentrationDc(-delta) + " — utilisez « 💥 Dégâts » pour le lancer",
                        Toast.LENGTH_SHORT).show();
            }
        } else {
            currentCharacter.hpCurrent = RulesEngine.applyHealing(currentCharacter.hpCurrent, currentCharacter.hpMax, delta);
        }
        refreshAfterSession();
    }

    /** Jet de d20 contextuel : maîtrise déjà incluse dans {@code mod}, conditions appliquées. */
    private void rollCheck(String label, int mod, RulesEngine.RollKind kind, String abilityKey) {
        if (currentCharacter == null) return;
        RulesEngine.RollAdjust adj = RulesEngine.conditionAdjust(currentCharacter.conditions, kind, abilityKey);
        // Attaques : seuil de critique du personnage (19 / 18 pour le Champion).
        int crit = kind == RulesEngine.RollKind.ATTACK ? RulesEngine.critThreshold(currentCharacter) : 20;
        diceTray.rollD20(label, mod, adj, crit);
    }

    private View buildStatusBand() {
        LinearLayout band = R20UiFactory.createR20Box(this);

        LinearLayout concRow = new LinearLayout(this);
        concRow.setOrientation(LinearLayout.HORIZONTAL);
        concRow.setGravity(Gravity.CENTER_VERTICAL);
        tvConcentration = new TextView(this);
        tvConcentration.setTextSize(12.5f);
        tvConcentration.setTypeface(null, Typeface.BOLD);
        tvConcentration.setTextColor(0xFF6D28D9);
        tvConcentration.setOnClickListener(v -> SessionDialogs.showSetConcentration(this, currentCharacter, this::refreshAfterSession));
        concRow.addView(tvConcentration, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        btnEndConcentration = R20UiFactory.createPillButton(this, "✕", Color.TRANSPARENT, R20UiFactory.COLOR_MUTED, 0xFFD4D4D8);
        btnEndConcentration.setContentDescription("Mettre fin à la concentration");
        btnEndConcentration.setOnClickListener(v -> {
            if (currentCharacter == null || currentCharacter.concentrationSpell.isEmpty()) return;
            currentCharacter.addLog("Fin de concentration (" + currentCharacter.concentrationSpell + ")");
            currentCharacter.concentrationSpell = "";
            refreshAfterSession();
        });
        concRow.addView(btnEndConcentration);
        band.addView(concRow);

        btnEffectsBadge = R20UiFactory.createPillButton(this, "", 0xFFFEF3C7, 0xFF92400E, 0xFFF59E0B);
        btnEffectsBadge.setContentDescription("Ouvrir Effets et Malus");
        btnEffectsBadge.setMinimumHeight(R20UiFactory.dp(this, DisplayProfile.MIN_TOUCH_DP));
        btnEffectsBadge.setMinHeight(R20UiFactory.dp(this, DisplayProfile.MIN_TOUCH_DP));
        btnEffectsBadge.setOnClickListener(v -> EffectsDialogs.showEffectsPanel(this, currentCharacter, this::refreshAfterSession));
        btnEffectsBadge.setVisibility(View.GONE);
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.topMargin = R20UiFactory.dp(this, 4);
        band.addView(btnEffectsBadge, badgeLp);

        HorizontalScrollView condScroll = new HorizontalScrollView(this);
        conditionsScroll = condScroll;
        condScroll.setHorizontalScrollBarEnabled(false);
        statusConditionsRow = new LinearLayout(this);
        statusConditionsRow.setOrientation(LinearLayout.HORIZONTAL);
        statusConditionsRow.setPadding(0, R20UiFactory.dp(this, 4), 0, R20UiFactory.dp(this, 4));
        condScroll.addView(statusConditionsRow);
        band.addView(condScroll);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        String[][] defs = {{"💥 Dégâts", "dmg"}, {"💚 Soins", "heal"}, {"🛡 PV temp.", "temp"}, {"⚠️ Effets", "cond"}};
        for (String[] d : defs) {
            Button b = R20UiFactory.createPillButton(this, d[0], 0xFFF4F4F5, R20UiFactory.COLOR_INK, 0xFFD4D4D8);
            b.setOnClickListener(v -> {
                if (currentCharacter == null) return;
                switch (d[1]) {
                    case "dmg":
                        if (uiOptions.isEnabled(UiOptions.Flag.ADVANCED_DAMAGE)) {
                            ExtensionDialogs.showHpCalculator(this, currentCharacter, false, diceTray, this::refreshAfterSession);
                        } else {
                            SessionDialogs.showDamageDialog(this, currentCharacter, diceTray, this::refreshAfterSession);
                        }
                        break;
                    case "heal":
                        if (uiOptions.isEnabled(UiOptions.Flag.ADVANCED_DAMAGE)) {
                            ExtensionDialogs.showHpCalculator(this, currentCharacter, true, diceTray, this::refreshAfterSession);
                        } else {
                            SessionDialogs.showHealDialog(this, currentCharacter, this::refreshAfterSession);
                        }
                        break;
                    case "temp":
                        SessionDialogs.showTempHpDialog(this, currentCharacter, this::refreshAfterSession);
                        break;
                    default:
                        EffectsDialogs.showEffectsPanel(this, currentCharacter, this::refreshAfterSession);
                        break;
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(R20UiFactory.dp(this, 2), 0, R20UiFactory.dp(this, 2), 0);
            actions.addView(b, lp);
        }
        band.addView(actions);

        R20UiFactory.addBoxFooterTitle(this, band, "État en jeu");
        return band;
    }

    private void refreshStatusBand() {
        if (tvConcentration == null || statusConditionsRow == null || currentCharacter == null) return;
        String conc = currentCharacter.concentrationSpell != null ? currentCharacter.concentrationSpell : "";
        tvConcentration.setText(conc.isEmpty()
                ? "🧠 Aucune concentration (toucher pour choisir)"
                : "🧠 Concentration : " + conc);
        btnEndConcentration.setVisibility(conc.isEmpty() ? View.GONE : View.VISIBLE);

        if (btnEffectsBadge != null) {
            // Badge compact : au plus « N malus » (la concentration a déjà sa ligne dédiée).
            String badge = UiOptions.effectsBadge(currentCharacter.conditions, "");
            boolean show = uiOptions.isEnabled(UiOptions.Flag.EFFECTS_PANEL) && !badge.isEmpty();
            btnEffectsBadge.setText(badge + "  ›");
            btnEffectsBadge.setVisibility(show ? View.VISIBLE : View.GONE);
        }
        boolean listOnSheet = uiOptions.isEnabled(UiOptions.Flag.CONDITIONS_ON_SHEET) && !currentCharacter.conditions.isEmpty();
        if (conditionsScroll != null) conditionsScroll.setVisibility(listOnSheet ? View.VISIBLE : View.GONE);
        statusConditionsRow.removeAllViews();
        if (!listOnSheet) return;
        for (String key : currentCharacter.conditions) {
            RulesEngine.Condition c = RulesEngine.Condition.fromKey(key);
            if (c == null) continue;
            Button chip = R20UiFactory.createPillButton(this, c.label, 0xFFFEF3C7, 0xFF92400E, 0xFFF59E0B);
            chip.setTextSize(10.5f);
            chip.setOnClickListener(v -> SessionDialogs.showConditionReminder(this, c));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = R20UiFactory.dp(this, 6);
            statusConditionsRow.addView(chip, lp);
        }
    }

    private void refreshPactSlots() {
        if (pactSlotsBox == null || currentCharacter == null) return;
        boolean has = currentCharacter.pactSlotsMax > 0;
        pactSlotsBox.setVisibility(has ? View.VISIBLE : View.GONE);
        if (has) {
            int left = Math.max(0, currentCharacter.pactSlotsMax - currentCharacter.pactSlotsUsed);
            tvPactSlots.setText("Disponibles : " + left + " / " + currentCharacter.pactSlotsMax
                    + " • emplacements niv. " + currentCharacter.pactSlotLevel);
        }
    }

    /** Rafraîchit les champs touchés par les actions de partie (repos, dégâts, sorts…) et sauvegarde. */
    // ------------------------------------------------------------------------------------------
    // Ressources de classe, sorts préparés, duplication
    // ------------------------------------------------------------------------------------------

    private View buildResourcesBox() {
        LinearLayout box = R20UiFactory.createR20Box(this);
        resourcesContainer = new LinearLayout(this);
        resourcesContainer.setOrientation(LinearLayout.VERTICAL);
        box.addView(resourcesContainer);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button sync = R20UiFactory.createPillButton(this, "⟳ Ressources de classe", 0xFFF4F4F5, R20UiFactory.COLOR_INK, 0xFFD4D4D8);
        sync.setOnClickListener(v -> {
            if (currentCharacter == null) return;
            int n = currentCharacter.syncClassResources();
            Toast.makeText(this, n == 0 ? "Ressources déjà à jour" : n + " ressource(s) mise(s) à jour", Toast.LENGTH_SHORT).show();
            refreshAfterSession();
        });
        Button add = R20UiFactory.createPillButton(this, "+ Ressource", 0xFFF4F4F5, R20UiFactory.COLOR_INK, 0xFFD4D4D8);
        add.setOnClickListener(v -> SessionDialogs.showResourceEditor(this, currentCharacter, null, this::refreshAfterSession));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(R20UiFactory.dp(this, 2), R20UiFactory.dp(this, 4), R20UiFactory.dp(this, 2), 0);
        actions.addView(sync, lp);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp2.setMargins(R20UiFactory.dp(this, 2), R20UiFactory.dp(this, 4), R20UiFactory.dp(this, 2), 0);
        actions.addView(add, lp2);
        box.addView(actions);
        resourcesActionsRow = actions;
        R20UiFactory.addBoxFooterTitle(this, box, "Ressources de classe / sous-classe");
        return box;
    }

    private void renderResources() {
        if (resourcesContainer == null) return;
        resourcesContainer.removeAllViews();
        if (currentCharacter == null) return;
        boolean empty = currentCharacter.resources.isEmpty();
        if (resourcesActionsRow != null) resourcesActionsRow.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (empty) {
            // Boîte vide repliée sur une seule ligne (anti-surcharge) : texte court + deux actions compactes.
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView none = new TextView(this);
            none.setText("Aucune ressource de classe");
            none.setTextSize(11.5f);
            none.setTextColor(R20UiFactory.COLOR_MUTED);
            row.addView(none, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button sync = R20UiFactory.createPillButton(this, "⟳", 0xFFF4F4F5, R20UiFactory.COLOR_INK, 0xFFD4D4D8);
            sync.setContentDescription("Calculer les ressources de classe");
            sync.setOnClickListener(v -> {
                int n = currentCharacter.syncClassResources();
                Toast.makeText(this, n == 0 ? "Aucune ressource pour ces classes" : n + " ressource(s) ajoutée(s)", Toast.LENGTH_SHORT).show();
                refreshAfterSession();
            });
            row.addView(sync);
            Button add = R20UiFactory.createPillButton(this, "+", 0xFFF4F4F5, R20UiFactory.COLOR_INK, 0xFFD4D4D8);
            add.setContentDescription("Ajouter une ressource");
            add.setOnClickListener(v -> SessionDialogs.showResourceEditor(this, currentCharacter, null, this::refreshAfterSession));
            LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            addLp.leftMargin = R20UiFactory.dp(this, 4);
            row.addView(add, addLp);
            resourcesContainer.addView(row);
            return;
        }
        for (CharacterSheet.ResourcePool p : currentCharacter.resources) {
            if (p == null) continue;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, R20UiFactory.dp(this, 2), 0, R20UiFactory.dp(this, 2));
            TextView tv = new TextView(this);
            tv.setText(p.label + "  " + p.current + " / " + p.max + "\n"
                    + (p.sourceClassOrSubclass.isEmpty() ? "" : p.sourceClassOrSubclass + " • ")
                    + "recharge : " + CharacterSheet.ResourcePool.resetLabel(p.resetOn));
            tv.setTextSize(12f);
            tv.setTextColor(p.current > 0 ? R20UiFactory.COLOR_INK : R20UiFactory.COLOR_MUTED);
            tv.setOnClickListener(v -> SessionDialogs.showResourceEditor(this, currentCharacter, p, this::refreshAfterSession));
            row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button minus = R20UiFactory.createPillButton(this, "−1", R20UiFactory.COLOR_R20_RED_TINT, R20UiFactory.COLOR_R20_RED, 0xFFFCA5A5);
            minus.setContentDescription("Utiliser " + p.label);
            minus.setOnClickListener(v -> {
                if (p.current <= 0) {
                    Toast.makeText(this, p.label + " : épuisé (" + CharacterSheet.ResourcePool.resetLabel(p.resetOn) + ")", Toast.LENGTH_SHORT).show();
                    return;
                }
                p.current--;
                refreshAfterSession();
            });
            row.addView(minus);
            Button plus = R20UiFactory.createPillButton(this, "+1", 0xFFF4F4F5, R20UiFactory.COLOR_INK, 0xFFD4D4D8);
            plus.setOnClickListener(v -> {
                if (p.current >= p.max) return;
                p.current++;
                refreshAfterSession();
            });
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            plp.leftMargin = R20UiFactory.dp(this, 6);
            row.addView(plus, plp);
            resourcesContainer.addView(row);
        }
    }

    private void refreshPreparedCounter() {
        if (tvPreparedCounter == null || currentCharacter == null) return;
        int limit = currentCharacter.getPreparedSpellLimit();
        int always = 0;
        for (CharacterSheet.SpellItem sp : currentCharacter.spells) if (sp != null && sp.alwaysPrepared) always++;
        if (limit < 0) {
            tvPreparedCounter.setText("Sorts connus (pas de préparation quotidienne)"
                    + (always > 0 ? " • " + always + " toujours préparé(s)" : ""));
            tvPreparedCounter.setTextColor(R20UiFactory.COLOR_MUTED);
        } else {
            int n = currentCharacter.countPreparedAgainstLimit();
            tvPreparedCounter.setText("Préparés : " + n + " / " + limit
                    + (always > 0 ? "  (+" + always + " toujours préparé(s))" : ""));
            tvPreparedCounter.setTextColor(n > limit ? 0xFFB91C1C : R20UiFactory.COLOR_INK);
        }
    }

    private TextView spellBadge(String text, int bg, int fg) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(10f);
        b.setTypeface(null, Typeface.BOLD);
        b.setTextColor(fg);
        b.setPadding(R20UiFactory.dp(this, 6), R20UiFactory.dp(this, 2), R20UiFactory.dp(this, 6), R20UiFactory.dp(this, 2));
        b.setBackground(R20UiFactory.roundedBox(this, bg, bg, 0, 8));
        return b;
    }

    private View buildSpellBadges(CharacterSheet.SpellItem sp) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, R20UiFactory.dp(this, 2), 0, R20UiFactory.dp(this, 2));
        List<TextView> badges = new ArrayList<>();
        int limit = currentCharacter.getPreparedSpellLimit();
        boolean tech = uiOptions.isEnabled(UiOptions.Flag.TECH_BADGES);
        if (sp.alwaysPrepared) {
            badges.add(spellBadge("Toujours préparé" + (!tech || sp.getSourceSubclass().isEmpty() ? "" : " · " + sp.getSourceSubclass()),
                    0xFFEDE9FE, 0xFF5B21B6));
        } else if (sp.level > 0 && limit >= 0) {
            TextView prep = spellBadge(sp.prepared ? "✓ Préparé" : "○ Non préparé",
                    sp.prepared ? 0xFFDCFCE7 : 0xFFF4F4F5, sp.prepared ? 0xFF166534 : R20UiFactory.COLOR_MUTED);
            prep.setOnClickListener(v -> {
                if (!currentCharacter.togglePrepared(sp)) {
                    Toast.makeText(this, "Plafond atteint (" + currentCharacter.getPreparedSpellLimit() + ") : retirez un sort préparé",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                renderSpellsList();
                persistCurrentCharacter();
            });
            badges.add(prep);
        }
        if (tech && sp.isRitual()) badges.add(spellBadge("Rituel", 0xFFE0F2FE, 0xFF075985));
        if (tech && sp.isConcentration()) badges.add(spellBadge("Concentration", 0xFFFEF3C7, 0xFF92400E));
        SpellCasting.Components comp = tech ? SpellCasting.componentsOf(sp) : new SpellCasting.Components();
        if (!comp.isEmpty()) {
            TextView cb = spellBadge(comp.badge(), comp.costGp > 0 ? 0xFFFFF7ED : 0xFFF4F4F5, comp.costGp > 0 ? 0xFF9A3412 : R20UiFactory.COLOR_MUTED);
            cb.setContentDescription("Composantes " + comp.code() + (comp.costGp > 0 ? ", coût " + comp.costGp + " pièces d'or" : ""));
            cb.setOnClickListener(v -> ExtensionDialogs.showComponentsInfo(this, sp));
            badges.add(cb);
        }
        for (TextView b : badges) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = R20UiFactory.dp(this, 4);
            row.addView(b, lp);
        }
        row.setVisibility(badges.isEmpty() ? View.GONE : View.VISIBLE);
        return row;
    }

    void duplicateCurrentCharacter() {
        if (currentCharacter == null) return;
        persistCurrentCharacter();
        CharacterSheet copy = currentCharacter.duplicate("char_" + System.currentTimeMillis());
        loadCharacterIntoUI(copy);
        persistCurrentCharacter();
        Toast.makeText(this, "Fiche dupliquée : " + copy.name, Toast.LENGTH_SHORT).show();
    }

    void refreshAfterSession() {
        if (currentCharacter == null) return;
        isBindingUI = true;
        try {
            etHpCurrent.setText(String.valueOf(currentCharacter.hpCurrent));
            etHpTemp.setText(String.valueOf(currentCharacter.hpTemp));
            etHitDiceCurrent.setText(currentCharacter.hitDiceCurrent);
            for (int i = 0; i < 3; i++) {
                deathSuccessBoxes[i].setChecked(currentCharacter.deathSuccess[i]);
                deathFailBoxes[i].setChecked(currentCharacter.deathFail[i]);
            }
            for (int i = 0; i < 9; i++) {
                slotUsedInputs[i].setText(String.valueOf(currentCharacter.spellSlotsUsed[i]));
                slotMaxInputs[i].setText(String.valueOf(currentCharacter.spellSlotsMax[i]));
            }
            for (Map.Entry<String, EditText> entry : coinInputs.entrySet()) {
                Integer val = currentCharacter.coins.get(entry.getKey());
                String v = String.valueOf(val != null ? val : 0);
                if (!v.equals(entry.getValue().getText().toString())) entry.getValue().setText(v);
            }
            if (etAc != null && !String.valueOf(currentCharacter.ac).equals(etAc.getText().toString())) {
                etAc.setText(String.valueOf(currentCharacter.ac));
            }
        } finally {
            isBindingUI = false;
        }
        refreshInventorySummaries();
        updateHpBar();
        refreshStatusBand();
        refreshPactSlots();
        renderFeaturesList();
        renderResources();
        refreshPreparedCounter();
        persistCurrentCharacter();
    }

    /**
     * Lecture + décodage JSON du cache compendium hors du thread UI (≈ 150-250 ms sur appareil),
     * puis indexation dans l'onglet et lancement de la synchronisation Open5e. L'onglet Compendium
     * n'étant pas visible au démarrage, rien n'est retardé pour l'utilisateur.
     */
    private void loadCompendiumCacheInBackground() {
        final android.content.Context app = getApplicationContext();
        try {
            backgroundExecutor.execute(() -> {
                final OnlineCompendiumSync.CompendiumBundle loaded = OnlineCompendiumSync.loadCachedOrFallback(app);
                final CompendiumTabView.PreparedBundle prepared = CompendiumTabView.prepareBundle(loaded);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (compendiumBundle == null) {
                        compendiumBundle = loaded;
                        if (sectionCompendium != null) sectionCompendium.applyPreparedBundle(loaded, prepared);
                    }
                    startCompendiumSync(false);
                });
            });
        } catch (java.util.concurrent.RejectedExecutionException e) {
            // Activité en cours de destruction : rien à charger.
        }
    }

    /** Prépare les entrées du paquet en arrière-plan puis les fusionne dans l'onglet (thread UI). */
    private void applyBundleOffUiThread(OnlineCompendiumSync.CompendiumBundle bundle) {
        if (sectionCompendium == null || bundle == null) return;
        try {
            backgroundExecutor.execute(() -> {
                final CompendiumTabView.PreparedBundle prepared = CompendiumTabView.prepareBundle(bundle);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || compendiumBundle != bundle) return; // réponse périmée
                    sectionCompendium.applyPreparedBundle(bundle, prepared);
                });
            });
        } catch (java.util.concurrent.RejectedExecutionException e) {
            // Activité détruite.
        }
    }

    void startCompendiumSync(boolean userInitiated) {
        OnlineCompendiumSync.syncFromOpen5e(this, new OnlineCompendiumSync.SyncCallback() {
            @Override
            public void onSuccess(OnlineCompendiumSync.CompendiumBundle bundle) {
                if (isFinishing() || isDestroyed()) return;
                compendiumBundle = bundle;
                applyBundleOffUiThread(bundle);
                if (userInitiated) {
                    Toast.makeText(MainActivity.this,
                            "Synchronisé : " + bundle.classNames.size() + " classes, "
                                    + bundle.races.size() + " races, " + bundle.spells.size() + " sorts",
                            Toast.LENGTH_LONG
                    ).show();
                }
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                // Conserve le cache local ou la base de secours hors ligne.
                if (sectionCompendium != null) sectionCompendium.refreshFreshness();
                if (userInitiated) {
                    Toast.makeText(MainActivity.this,
                            "Sync impossible (" + message + ") — cache conservé", Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    void confirmUndoLevelUp() {
        if (currentCharacter == null || !currentCharacter.hasLevelSnapshot()) {
            Toast.makeText(this, "Aucune montée de niveau à annuler", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("↩️ Annuler la dernière montée de niveau ?")
                .setMessage("La fiche revient exactement à son état d'avant la montée de niveau "
                        + "(classe, PV, capacités, sorts, caractéristiques).")
                .setPositiveButton("Annuler la montée", (d, w) -> {
                    CharacterSheet restored = currentCharacter.restoreLevelSnapshot();
                    if (restored == null) {
                        Toast.makeText(this, "Instantané illisible : annulation impossible", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    loadCharacterIntoUI(restored);
                    Toast.makeText(this, "Retour au niveau " + restored.getTotalLevel(), Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Garder", null)
                .show();
    }

    private void toggleEditMode() {
        isEditMode = !isEditMode;
        btnEditMode.setText(isEditMode ? "Édition : ON" : "Édition : OFF");
        btnEditMode.setBackground(R20UiFactory.roundedBox(
                this,
                isEditMode ? 0xFF451A03 : 0xFF27272A,
                isEditMode ? 0xFFB45309 : 0xFF3F3F46,
                1,
                999
        ));
        btnEditMode.setTextColor(isEditMode ? 0xFFFCD34D : 0xFFA1A1AA);
        applyEditModeToSheet();
        renderAttacksList();
        renderEquipmentList();
        renderFeaturesList();
        renderSpellsList();
    }

    private void applyEditModeToSheet() {
        if (sheetContainer != null) {
            applyEditModeRecursive(sheetContainer, isEditMode);
        }
        int addVisibility = isEditMode ? View.VISIBLE : View.GONE;
        if (btnAddAttack != null) btnAddAttack.setVisibility(addVisibility);
        if (btnAddEquipment != null) btnAddEquipment.setVisibility(addVisibility);
        if (btnAddFeature != null) btnAddFeature.setVisibility(addVisibility);
        if (btnAddSpell != null) btnAddSpell.setVisibility(addVisibility);
        if (spinnerSpellAbility != null) spinnerSpellAbility.setEnabled(isEditMode);
        for (Button rb : skillRankButtons.values()) {
            rb.setEnabled(isEditMode);
        }
    }

    private void applyEditModeRecursive(View v, boolean enabled) {
        if (v instanceof EditText || v instanceof CheckBox) {
            v.setEnabled(enabled);
        } else if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                applyEditModeRecursive(vg.getChildAt(i), enabled);
            }
        }
    }

    private int parseIntSafe(String raw, int fallback) {
        if (raw == null) return fallback;
        String cleaned = raw.replaceAll("[^\\d-]", "").trim();
        if (cleaned.isEmpty() || "-".equals(cleaned)) return fallback;
        try {
            return Integer.parseInt(cleaned);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private int parseCurrentXp(CharacterSheet character) {
        if (character == null || character.xp == null) return 0;
        return Math.max(0, parseIntSafe(character.xp.replaceAll("\\D", ""), 0));
    }

    void performLongRest() {
        if (currentCharacter == null) return;

        String restSummary = currentCharacter.applyLongRest();
        diceTray.record(restSummary);
        loadCharacterIntoUI(currentCharacter);

        int currentTotal = currentCharacter.getTotalLevel();
        if (currentTotal >= 20) {
            Toast.makeText(this, "Repos long terminé ! (Niveau max 20/20 atteint)", Toast.LENGTH_SHORT).show();
            return;
        }

        int currentXp = parseCurrentXp(currentCharacter);
        int nextLevel = currentTotal + 1;
        int xpNeededForNext = CharacterSheet.XP_TABLE[nextLevel];

        if (currentXp < xpNeededForNext) {
            Toast.makeText(
                    this,
                    "Repos long terminé ! XP insuffisant pour le niveau " + nextLevel
                            + " (" + currentXp + " / " + xpNeededForNext + " XP).",
                    Toast.LENGTH_LONG
            ).show();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("🏕️ Repos Long — Montée de niveau disponible")
                .setMessage(
                        "Repos long terminé ! Vous avez " + currentXp + " / " + xpNeededForNext
                                + " XP. Voulez-vous passer au niveau global " + nextLevel + "/20 ?"
                )
                .setPositiveButton("Monter de niveau", (dialog, which) ->
                        new LevelUpDialog(
                                this,
                                currentCharacter,
                                compendiumBundle,
                                () -> loadCharacterIntoUI(currentCharacter)
                        ).show()
                )
                .setNegativeButton("Plus tard", null)
                .show();
    }

    /** Menu ⋮ par rubriques (voir {@link MainMenuController}). */
    private void showQuickActionsDialog() {
        MainMenuController.show(this);
    }

    void openUiOptions() {
        EffectsDialogs.showUiOptions(this, this::flushPendingSave, () -> {
            uiOptions = UiOptions.load(this);
            applyUiOptions();
        });
    }

    /** Applique les options d'affichage (visibilité des éléments optionnels) sans recréer l'écran. */
    private void applyUiOptions() {
        if (uiOptions == null) uiOptions = new UiOptions();
        View init = headerActionButtons.get("init");
        if (init != null) init.setVisibility(EffectsDialogs.visibleIf(uiOptions.isEnabled(UiOptions.Flag.INITIATIVE)));
        View quick = headerActionButtons.get("quick");
        if (quick != null) quick.setVisibility(EffectsDialogs.visibleIf(uiOptions.isEnabled(UiOptions.Flag.QUICK_VIEW)));
        boolean purse = uiOptions.isEnabled(UiOptions.Flag.DETAILED_PURSE);
        if (purseRow != null) purseRow.setVisibility(EffectsDialogs.visibleIf(purse));
        for (Map.Entry<String, View> e : coinCells.entrySet()) {
            e.getValue().setVisibility(EffectsDialogs.visibleIf(purse || "gp".equals(e.getKey())));
        }
        refreshStatusBand();
        if (currentCharacter != null) renderSpellsList();
    }

    void confirmDeleteCurrentCharacter() {
        if (currentCharacter == null) return;
        new AlertDialog.Builder(this)
                .setTitle("Supprimer le personnage ?")
                .setMessage("Voulez-vous supprimer définitivement \"" + currentCharacter.name + "\" ?")
                .setPositiveButton("Supprimer", (dialog, which) -> {
                    if (currentCharacter.id != null && currentCharacter.id.startsWith("preset_")) {
                        // Un préréglage supprimé ne doit pas réapparaître au prochain démarrage.
                        SharedPreferences sp = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
                        Set<String> del = new HashSet<>(sp.getStringSet(KEY_DELETED_PRESETS, java.util.Collections.emptySet()));
                        del.add(currentCharacter.id);
                        sp.edit().putStringSet(KEY_DELETED_PRESETS, del).apply();
                    }
                    sheetJsonCache.remove(currentCharacter.id);
                    savedCharacters.remove(currentCharacter);
                    if (savedCharacters.isEmpty()) {
                        savedCharacters.add(new CharacterSheet("char_" + System.currentTimeMillis()));
                    }
                    loadCharacterIntoUI(savedCharacters.get(0));
                    Toast.makeText(this, "Personnage supprimé", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    void triggerImportPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "application/pdf",
                "application/json",
                "text/plain"
        });
        importLauncher.launch(Intent.createChooser(intent, "Importer une fiche PDF, JSON ou texte"));
    }

    void triggerExportPicker() {
        if (currentCharacter == null) return;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        String safeTitle = currentCharacter.name != null && !currentCharacter.name.trim().isEmpty()
                ? currentCharacter.name.trim().replaceAll("\\s+", "_")
                : "personnage";
        intent.putExtra(Intent.EXTRA_TITLE, safeTitle + ".json");
        exportLauncher.launch(intent);
    }

    private void importFileFromUri(Uri uri) {
        String mimeType = getContentResolver().getType(uri);
        String pathLower = uri.toString().toLowerCase(Locale.ROOT);
        boolean isPdf = "application/pdf".equalsIgnoreCase(mimeType) || pathLower.endsWith(".pdf");
        snapshotSheetsAsync(isPdf ? "avant import PDF" : "avant import fichier");

        if (isPdf) {
            Toast.makeText(this, "Lecture du fichier PDF en cours...", Toast.LENGTH_SHORT).show();
            backgroundExecutor.execute(() -> {
                try {
                    PdfCharacterImporter.ImportResult res = PdfCharacterImporter.importFromPdfUri(this, uri);
                    mainHandler.post(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        // Équivalent de CharacterSheet.fromJson(res.jsonPayload) : fiche déjà construite par l'import.
                        CharacterSheet importedSheet = res.sheet != null
                                ? res.sheet
                                : PdfCharacterImporter.buildSheetFromJson(res.jsonPayload, null);
                        if (sectionCompendium != null) {
                            // La nouvelle fiche hérite des filtres actifs (pas de réinitialisation).
                            sectionCompendium.exportStateToSheet(importedSheet);
                        }
                        loadCharacterIntoUI(importedSheet);
                        AppDiagnostics.recordPdfImport(this, importedSheet.name, res.pageCount,
                                res.warnings.size(), res.usedOcr);
                        Toast.makeText(
                                this,
                                "PDF \"" + importedSheet.name + "\" importé (" + res.pageCount + " p.)"
                                        + (res.usedOcr ? " par OCR." : "."),
                                Toast.LENGTH_LONG
                        ).show();
                        // Revue : points à vérifier + choix de ce qui part dans le Compendium.
                        SessionDialogs.showImportReview(this, res, sectionCompendium, () -> {
                            loadCharacterIntoUI(currentCharacter);
                            persistCurrentCharacter();
                        });
                    });
                } catch (IOException | RuntimeException | OutOfMemoryError e) {
                    mainHandler.post(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(
                                    this,
                                    "Erreur de lecture PDF : " + e.getMessage(),
                                    Toast.LENGTH_LONG
                            ).show();
                        }
                    });
                }
            });
            return;
        }

        // Lecture (bornée) et décodage hors du thread UI ; la fiche est liée à l'écran ensuite.
        backgroundExecutor.execute(() -> {
            String raw;
            JSONObject json = null;
            CharacterSheet parsed = null;
            String error = null;
            try (InputStream is = getContentResolver().openInputStream(uri)) {
                if (is == null) return;
                raw = NetIO.readBounded(is, NetIO.MAX_RESPONSE_CHARS).trim();
                if (raw.startsWith("{")) {
                    json = new JSONObject(raw);
                    parsed = CharacterSheet.fromJson(json);
                } else {
                    parsed = new CharacterSheet("import_" + System.currentTimeMillis());
                    parsed.backstory = raw.substring(0, Math.min(raw.length(), 4000));
                }
            } catch (IOException | JSONException | RuntimeException e) {
                error = e.getMessage();
            }
            final JSONObject fJson = json;
            final CharacterSheet fSheet = parsed;
            final String fError = error;
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (fSheet == null) {
                    Toast.makeText(this, "Erreur d'importation" + (fError != null ? " : " + fError : ""), Toast.LENGTH_SHORT).show();
                    return;
                }
                if (fJson == null) {
                    loadCharacterIntoUI(fSheet);
                    Toast.makeText(this, "Texte importé dans l'historique", Toast.LENGTH_SHORT).show();
                    return;
                }
                fSheet.id = "import_" + System.currentTimeMillis();
                if (sectionCompendium != null && !fJson.has("compendiumState")) {
                    // Fiche sans état de compendium : elle hérite des filtres actifs.
                    sectionCompendium.exportStateToSheet(fSheet);
                }
                loadCharacterIntoUI(fSheet);
                if (sectionCompendium != null) {
                    sectionCompendium.appendFromCharacterSheet(fSheet);
                }
                Toast.makeText(this, "Fiche \"" + fSheet.name + "\" importée et ajoutée au Compendium", Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void writeTextToUri(Uri uri, String content) {
        // Écriture hors du thread UI (le JSON est déjà sérialisé par l'appelant).
        backgroundExecutor.execute(() -> {
            boolean ok = false;
            try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                if (os != null) {
                    os.write(content.getBytes(StandardCharsets.UTF_8));
                    ok = true;
                }
            } catch (IOException e) {
                ok = false;
            }
            final boolean fOk = ok;
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(this, fOk ? "Fiche exportée en JSON" : "Erreur d'exportation", Toast.LENGTH_SHORT).show();
            });
        });
    }

    private CharacterSheet findCharacterById(String id) {
        if (id == null) return null;
        for (CharacterSheet c : savedCharacters) {
            if (id.equals(c.id)) return c;
        }
        return null;
    }

    private void loadCharactersFromStorage() {
        savedCharacters.clear();
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String raw = prefs.getString(KEY_CHARS, null);
        corruptedSheetsRaw = null;
        skippedSheetEntries = 0;
        SheetStorage.ParseResult parsed = SheetStorage.parseSheets(raw);
        savedCharacters.addAll(parsed.sheets);
        skippedSheetEntries = parsed.skipped; // une fiche illisible ne fait pas perdre les autres
        if (parsed.hasLoss()) corruptedSheetsRaw = raw;
        // Préréglages construits seulement s'ils manquent (évite 3 constructions complètes à chaque démarrage).
        Set<String> deletedPresets = prefs.getStringSet(KEY_DELETED_PRESETS, java.util.Collections.emptySet());
        if (findCharacterById("preset_esy") == null && !deletedPresets.contains("preset_esy")) savedCharacters.add(CharacterSheet.createEsyPreset());
        if (findCharacterById("preset_zurvek") == null && !deletedPresets.contains("preset_zurvek")) savedCharacters.add(CharacterSheet.createZurvekPreset());
        if (findCharacterById("preset_maelor") == null && !deletedPresets.contains("preset_maelor")) savedCharacters.add(CharacterSheet.createMaelorPreset());
    }

    /** Sous-classe verrouillée ou multiclasse : champ en lecture seule, édition via l'éditeur dédié. */
    private void applySubclassLockUi(CharacterSheet c) {
        if (etSubclass == null || c == null) return;
        boolean locked = false;
        for (CharacterSheet.ClassLevelEntry e : c.classLevels) {
            if (e != null && e.subclassLocked) locked = true;
        }
        boolean readOnly = locked || c.classLevels.size() > 1;
        etSubclass.setFocusable(!readOnly);
        etSubclass.setFocusableInTouchMode(!readOnly);
        etSubclass.setCursorVisible(!readOnly);
        etSubclass.setHint(readOnly ? "🔒 Sous-classe (toucher pour corriger)" : "Sous-classe / Archétype...");
        etSubclass.setOnClickListener(readOnly ? v -> openSubclassEditor() : null);
        etSubclass.setOnLongClickListener(v -> {
            openSubclassEditor();
            return true;
        });
    }

    void openSubclassEditor() {
        if (currentCharacter == null) return;
        SessionDialogs.showSubclassEditor(this, currentCharacter, () -> {
            loadCharacterIntoUI(currentCharacter);
            persistCurrentCharacter();
        });
    }

    void persistCurrentCharacter() {
        if (currentCharacter == null) return;
        int idx = -1;
        for (int i = 0; i < savedCharacters.size(); i++) {
            if (savedCharacters.get(i).id.equals(currentCharacter.id)) {
                idx = i;
                break;
            }
        }
        if (idx >= 0) savedCharacters.set(idx, currentCharacter);
        else savedCharacters.add(currentCharacter);

        // Sauvegarde regroupée : une rafale de modifications (frappe, liaison de la fiche, repos…)
        // ne produit qu'une sérialisation, PERSIST_DEBOUNCE_MS après la dernière modification.
        // flushPendingSave() force l'écriture (onPause / onStop, changement de fiche).
        dirtySheetIds.add(currentCharacter.id);
        persistHandler.removeCallbacks(persistRunnable);
        persistHandler.postDelayed(persistRunnable, PERSIST_DEBOUNCE_MS);
    }

    /** JSON de toutes les fiches tel qu'enregistré (après écriture des modifications en attente). */
    private String currentSheetsJson() {
        flushPendingSave();
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(KEY_CHARS, null);
    }

    /** Instantané horodaté de toutes les fiches, écrit hors du thread UI. */
    private void snapshotSheetsAsync(String reason) {
        String json = currentSheetsJson();
        if (json == null) return;
        final android.content.Context app = getApplicationContext();
        backgroundExecutor.execute(() -> BackupStore.snapshot(app, json, reason));
    }

    /** Remplace toutes les fiches par un instantané (l'état courant est sauvegardé avant). */
    void restoreSheetsFromJson(String json) {
        SheetStorage.ParseResult parsed = SheetStorage.parseSheets(json);
        List<CharacterSheet> restored = parsed.sheets;
        if (parsed.corrupted) {
            Toast.makeText(this, "Instantané illisible", Toast.LENGTH_SHORT).show();
            return;
        }
        if (restored.isEmpty()) {
            Toast.makeText(this, "Instantané vide", Toast.LENGTH_SHORT).show();
            return;
        }
        if (corruptedSheetsRaw == null) snapshotSheetsAsync("avant restauration");
        corruptedSheetsRaw = null;
        String activeId = currentCharacter != null ? currentCharacter.id : null;
        savedCharacters.clear();
        savedCharacters.addAll(restored);
        sheetJsonCache.clear();
        for (CharacterSheet c : savedCharacters) dirtySheetIds.add(c.id);
        CharacterSheet next = findCharacterById(activeId);
        loadCharacterIntoUI(next != null ? next : savedCharacters.get(0));
        persistCurrentCharacter();
        flushPendingSave();
        Toast.makeText(this, restored.size() + " fiche(s) restaurée(s)", Toast.LENGTH_LONG).show();
    }

    /** Sauvegarde illisible au démarrage : copie brute conservée, restauration proposée. */
    private void handleCorruptedSheets() {
        final String raw = corruptedSheetsRaw;
        final int skipped = skippedSheetEntries;
        final android.content.Context app = getApplicationContext();
        backgroundExecutor.execute(() -> {
            if (raw != null) BackupStore.keepCorrupted(app, raw);
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                new AlertDialog.Builder(this)
                        .setTitle("⚠️ Sauvegarde endommagée")
                        .setMessage((skipped > 0 ? skipped + " fiche(s) illisible(s) ignorée(s)." : "Les fiches enregistrées sont illisibles.")
                                + "\nUne copie brute a été conservée. Restaurer un instantané automatique ?")
                        .setPositiveButton("Restaurer…", (d, w) -> ExtensionDialogs.showBackups(this, backgroundExecutor, this::restoreSheetsFromJson))
                        .setNegativeButton("Ignorer", null)
                        .show();
            });
        });
    }

    /** Résumés de la bourse et de la CA calculée sous l'inventaire. */
    private void refreshInventorySummaries() {
        if (currentCharacter == null) return;
        if (tvCoinSummary != null) tvCoinSummary.setText(CoinPurse.summary(currentCharacter.coins));
        if (tvArmorSummary != null) {
            InventoryRules.ArmorClassResult r = InventoryRules.computeArmorClass(currentCharacter);
            tvArmorSummary.setText("CA calculée " + r.total + (r.total != currentCharacter.ac ? " (fiche : " + currentCharacter.ac + ")" : " ✓")
                    + " • Harmonisation " + InventoryRules.countAttuned(currentCharacter.equipment) + "/" + InventoryRules.MAX_ATTUNED
                    + " • Poids " + InventoryRules.formatWeight(InventoryRules.totalWeight(currentCharacter.equipment) + CoinPurse.weightPounds(currentCharacter.coins)));
        }
    }

    private static final long PERSIST_DEBOUNCE_MS = 400L;
    private final Handler persistHandler = new Handler(Looper.getMainLooper());
    private final Runnable persistRunnable = this::flushPendingSave;
    /** JSON déjà sérialisé par fiche (id -> JSON) : seules les fiches modifiées sont resérialisées. */
    private final Map<String, String> sheetJsonCache = new HashMap<>();
    private final Set<String> dirtySheetIds = new HashSet<>();

    /** Écrit immédiatement les fiches modifiées (thread UI ; écriture disque asynchrone via apply()). */
    void flushPendingSave() {
        persistHandler.removeCallbacks(persistRunnable);
        if (dirtySheetIds.isEmpty()) return; // rien de modifié depuis la dernière écriture
        String all = SheetStorage.serializeSheets(savedCharacters, sheetJsonCache, dirtySheetIds);
        dirtySheetIds.clear();
        SharedPreferences.Editor ed = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                .putString(KEY_CHARS, all);
        if (currentCharacter != null) ed.putString(KEY_ACTIVE, currentCharacter.id);
        ed.apply();
    }

    /**
     * Build debug uniquement : StrictMode signale dans logcat (tag « StrictMode ») toute lecture ou
     * écriture disque, tout accès réseau et toute fuite sur le thread principal. Journalisation
     * seulement : jamais de plantage.
     */
    private void enableStrictModeInDebug() {
        if ((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0) return;
        android.os.StrictMode.setThreadPolicy(new android.os.StrictMode.ThreadPolicy.Builder()
                .detectNetwork()
                .detectCustomSlowCalls()
                .penaltyLog()
                .build());
        android.os.StrictMode.setVmPolicy(new android.os.StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .detectActivityLeaks()
                .penaltyLog()
                .build());
    }

    @Override
    protected void onPause() {
        flushPendingSave();
        super.onPause();
    }

    @Override
    protected void onStop() {
        flushPendingSave();
        super.onStop();
    }

    private void refreshSpinner() {
        boolean previousBinding = isBindingUI;
        isBindingUI = true;
        List<String> labels = new ArrayList<>();
        int sel = 0;
        for (int i = 0; i < savedCharacters.size(); i++) {
            CharacterSheet c = savedCharacters.get(i);
            labels.add(c.name + " (Niv. " + c.getTotalLevel() + ")");
            if (currentCharacter != null && c.id.equals(currentCharacter.id)) sel = i;
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_dropdown_item, labels
        );
        spinnerCharacters.setAdapter(adapter);
        if (!labels.isEmpty()) spinnerCharacters.setSelection(sel, false);
        isBindingUI = previousBinding;
    }
}