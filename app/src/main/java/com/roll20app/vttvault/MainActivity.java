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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "vtt_vault_native_prefs";
    private static final String KEY_CHARS = "saved_characters_v2";
    private static final String KEY_ACTIVE = "active_character_id_v2";
    private static final String[] SPELL_ABILITIES = {"none", "int", "wis", "cha"};

    private final List<CharacterSheet> savedCharacters = new ArrayList<>();
    private CharacterSheet currentCharacter;
    private OnlineCompendiumSync.CompendiumBundle compendiumBundle;
    private boolean isEditMode = true;
    private String activeMobileTab = "stats";
    private boolean isBindingUI = false;

    private final ExecutorService backgroundExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private DiceTrayDialog diceTray;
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
    private LinearLayout featuresListContainer;
    private LinearLayout spellsListContainer;

    private LinearLayout sectionStats;
    private LinearLayout sectionCombat;
    private LinearLayout sectionTraits;
    private LinearLayout sectionSpells;
    private final Map<String, Button> bottomNavButtons = new HashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(
                this,
                SystemBarStyle.dark(R20UiFactory.COLOR_BG_DARK),
                SystemBarStyle.dark(R20UiFactory.COLOR_BG_DARK)
        );
        super.onCreate(savedInstanceState);

        compendiumBundle = OnlineCompendiumSync.loadCachedOrFallback(this);
        diceTray = new DiceTrayDialog(this);
        setupActivityLaunchers();
        buildRootLayout();
        loadCharactersFromStorage();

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
        switchMobileTab(activeMobileTab);

        OnlineCompendiumSync.syncFromOpen5e(this, new OnlineCompendiumSync.SyncCallback() {
            @Override
            public void onSuccess(OnlineCompendiumSync.CompendiumBundle bundle) {
                if (!isFinishing() && !isDestroyed()) {
                    compendiumBundle = bundle;
                }
            }

            @Override
            public void onError(String message) {
                // Conserve le cache local ou la base de secours hors ligne
            }
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                finish();
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        backgroundExecutor.shutdownNow();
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

        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        );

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
        scrollView.addView(paperWrapper);
        root.addView(scrollView, scrollLp);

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

        TextView badgeD20 = new TextView(this);
        badgeD20.setText("⬡");
        badgeD20.setTextColor(Color.WHITE);
        badgeD20.setTextSize(16f);
        badgeD20.setGravity(Gravity.CENTER);
        badgeD20.setBackground(R20UiFactory.roundedBox(this, R20UiFactory.COLOR_R20_RED, 0xFFDC2626, 1, 8));
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(
                R20UiFactory.dp(this, 32), R20UiFactory.dp(this, 32)
        );
        iconLp.rightMargin = R20UiFactory.dp(this, 8);
        row1.addView(badgeD20, iconLp);

        LinearLayout brandCol = new LinearLayout(this);
        brandCol.setOrientation(LinearLayout.VERTICAL);
        TextView brandTitle = new TextView(this);
        brandTitle.setText("VTT Vault");
        brandTitle.setTypeface(Typeface.SERIF, Typeface.BOLD);
        brandTitle.setTextColor(Color.WHITE);
        brandTitle.setTextSize(15f);
        brandCol.addView(brandTitle);

        TextView brandSub = new TextView(this);
        brandSub.setText("ROLL20 D&D 5e");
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
        return header;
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
                currentCharacter.subclass = s;
                if (currentCharacter.classLevels.size() == 1) {
                    currentCharacter.classLevels.get(0).subclassName = s;
                }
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
                            diceTray.rollD20WithMod(
                                    "Test " + label,
                                    CharacterSheet.getAbilityMod(currentCharacter.getAbility(key))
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
                diceTray.rollD20WithMod("Sauvegarde " + label, mod + prof);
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
                diceTray.rollD20WithMod(
                        "Initiative",
                        CharacterSheet.getAbilityMod(currentCharacter.getAbility("dex"))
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
                    persistCurrentCharacter();
                }
            });
            ce.setGravity(Gravity.CENTER);
            ce.setTextSize(11.5f);
            ce.setTypeface(null, Typeface.BOLD);
            cCell.addView(ce);
            coinInputs.put(cd[0], ce);

            GridLayout.LayoutParams cLp = new GridLayout.LayoutParams();
            cLp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            cLp.width = 0;
            cLp.setMargins(R20UiFactory.dp(this, 2), 0, R20UiFactory.dp(this, 2), R20UiFactory.dp(this, 6));
            coinsGrid.addView(cCell, cLp);
        }
        eqBox.addView(coinsGrid);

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

        LinearLayout grimoireBox = R20UiFactory.createR20Box(this);
        spellsListContainer = new LinearLayout(this);
        spellsListContainer.setOrientation(LinearLayout.VERTICAL);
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

    private View buildBottomNavBar() {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(R20UiFactory.COLOR_BG_DARK);
        nav.setPadding(
                R20UiFactory.dp(this, 4), R20UiFactory.dp(this, 6),
                R20UiFactory.dp(this, 4), R20UiFactory.dp(this, 6)
        );

        String[][] tabs = {
                {"stats", "📊\nStats"},
                {"combat", "⚔️\nCombat"},
                {"traits", "📜\nBio & Traits"},
                {"spells", "✨\nGrimoire"}
        };
        for (String[] t : tabs) {
            final String key = t[0];
            Button btn = new Button(this);
            btn.setText(t[1]);
            btn.setAllCaps(false);
            btn.setTextSize(10.5f);
            btn.setTypeface(null, Typeface.BOLD);
            btn.setOnClickListener(v -> switchMobileTab(key));
            bottomNavButtons.put(key, btn);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(R20UiFactory.dp(this, 2), 0, R20UiFactory.dp(this, 2), 0);
            nav.addView(btn, lp);
        }

        Button diceBtn = R20UiFactory.createPillButton(this, "🎲\nDés", 0xFF27272A, 0xFFFCD34D, 0xFFB45309);
        diceBtn.setTextSize(10.5f);
        diceBtn.setOnClickListener(v -> diceTray.show());
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        dLp.setMargins(R20UiFactory.dp(this, 2), 0, R20UiFactory.dp(this, 2), 0);
        nav.addView(diceBtn, dLp);

        return nav;
    }

    private void switchMobileTab(String tab) {
        activeMobileTab = tab;
        sectionStats.setVisibility("stats".equals(tab) ? View.VISIBLE : View.GONE);
        sectionCombat.setVisibility("combat".equals(tab) ? View.VISIBLE : View.GONE);
        sectionTraits.setVisibility("traits".equals(tab) ? View.VISIBLE : View.GONE);
        sectionSpells.setVisibility("spells".equals(tab) ? View.VISIBLE : View.GONE);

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

    private void loadCharacterIntoUI(CharacterSheet c) {
        isBindingUI = true;
        currentCharacter = c;

        etName.setText(c.name);
        etClass.setText(c.clazz);
        etSubclass.setText(c.subclass);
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
                diceTray.rollD20WithMod("Attaque : " + atk.name, b);
            });
            row.addView(bonusBtn);

            EditText dmgEd = R20UiFactory.createR20Input(this, "Dégâts", InputType.TYPE_CLASS_TEXT, isEditMode, s -> {
                atk.damage = s;
                persistCurrentCharacter();
            });
            dmgEd.setText(atk.damage);
            row.addView(dmgEd, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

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
        for (int i = 0; i < currentCharacter.equipment.size(); i++) {
            final int idx = i;
            CharacterSheet.EquipmentItem item = currentCharacter.equipment.get(i);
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

            Button del = R20UiFactory.createPillButton(this, "✕", Color.TRANSPARENT, R20UiFactory.COLOR_MUTED, Color.TRANSPARENT);
            del.setVisibility(isEditMode ? View.VISIBLE : View.GONE);
            del.setOnClickListener(v -> {
                currentCharacter.equipment.remove(idx);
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

            featuresListContainer.addView(card, lp);
        }
    }

    private void renderSpellsList() {
        spellsListContainer.removeAllViews();
        if (currentCharacter == null) return;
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

            Button del = R20UiFactory.createPillButton(this, "✕", Color.TRANSPARENT, R20UiFactory.COLOR_MUTED, Color.TRANSPARENT);
            del.setVisibility(isEditMode ? View.VISIBLE : View.GONE);
            del.setOnClickListener(v -> {
                currentCharacter.spells.remove(idx);
                renderSpellsList();
                persistCurrentCharacter();
            });
            top.addView(del);
            card.addView(top);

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
        diceTray.rollD20WithMod(skLabel, mod);
    }

    private void adjustHp(int delta) {
        if (currentCharacter == null) return;
        currentCharacter.hpCurrent = Math.max(0, Math.min(currentCharacter.hpMax, currentCharacter.hpCurrent + delta));
        etHpCurrent.setText(String.valueOf(currentCharacter.hpCurrent));
        updateHpBar();
        persistCurrentCharacter();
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

    private void performLongRest() {
        if (currentCharacter == null) return;

        currentCharacter.hpCurrent = currentCharacter.hpMax;
        currentCharacter.hitDiceCurrent = String.valueOf(currentCharacter.getTotalLevel());
        Arrays.fill(currentCharacter.deathSuccess, false);
        Arrays.fill(currentCharacter.deathFail, false);
        Arrays.fill(currentCharacter.spellSlotsUsed, 0);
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

    private void showCompendiumDialog() {
        List<String> classes = compendiumBundle != null && !compendiumBundle.classNames.isEmpty()
                ? compendiumBundle.classNames
                : Dnd5eCompendium.getAllClassNames();
        String[] classArr = classes.toArray(new String[0]);

        new AlertDialog.Builder(this)
                .setTitle("📚 Base de connaissances D&D 5e")
                .setItems(classArr, (dialog, index) -> {
                    String chosen = classArr[index];
                    new AlertDialog.Builder(this)
                            .setTitle(chosen + " — Règles & Progression")
                            .setMessage(Dnd5eCompendium.buildCompendiumSummary(chosen))
                            .setPositiveButton("Fermer", null)
                            .setNeutralButton("Appliquer cette classe", (d2, w2) -> {
                                if (currentCharacter == null) return;
                                currentCharacter.clazz = chosen;
                                currentCharacter.classLevels.clear();
                                currentCharacter.classLevels.add(
                                        new CharacterSheet.ClassLevelEntry(chosen, "", currentCharacter.getTotalLevel())
                                );
                                Dnd5eCompendium.ClassDefinition def = Dnd5eCompendium.getClassDef(chosen);
                                if (def != null) {
                                    currentCharacter.hitDiceTotal = currentCharacter.getTotalLevel() + "d" + def.hitDieSides;
                                    currentCharacter.spellAbility = def.spellAbility;
                                    currentCharacter.spellcastingClass = "none".equals(def.spellAbility) ? "" : chosen;
                                    int[] slots = Dnd5eCompendium.getSpellSlotsForClass(chosen, currentCharacter.getTotalLevel());
                                    System.arraycopy(slots, 0, currentCharacter.spellSlotsMax, 0, 9);
                                }
                                loadCharacterIntoUI(currentCharacter);
                            })
                            .show();
                })
                .show();
    }

    private void showQuickActionsDialog() {
        String[] options = {
                "📚 Compendium D&D 5e (Classes & Capacités)",
                "🌐 Synchroniser Open5e (Classes, Races & Sorts)",
                "🔮 Charger Esy Allah Lekalbar (PDF)",
                "⚔️ Charger Zurvek Voidcarve (PDF)",
                "✨ Charger Maelor (PDF)",
                "📄 Nouvelle fiche vierge",
                "💾 Exporter la fiche en JSON",
                "☕ Repos Court",
                "🏕️ Repos Long (avec Montée de niveau)",
                "🗑️ Supprimer ce personnage"
        };
        new AlertDialog.Builder(this)
                .setTitle("Actions VTT Vault")
                .setItems(options, (d, which) -> {
                    switch (which) {
                        case 0:
                            showCompendiumDialog();
                            break;
                        case 1:
                            OnlineCompendiumSync.syncFromOpen5e(this, new OnlineCompendiumSync.SyncCallback() {
                                @Override
                                public void onSuccess(OnlineCompendiumSync.CompendiumBundle bundle) {
                                    if (isFinishing() || isDestroyed()) return;
                                    compendiumBundle = bundle;
                                    Toast.makeText(
                                            MainActivity.this,
                                            "Synchronisé : " + bundle.classNames.size() + " classes, "
                                                    + bundle.races.size() + " races, " + bundle.spells.size() + " sorts",
                                            Toast.LENGTH_LONG
                                    ).show();
                                }

                                @Override
                                public void onError(String message) {
                                    if (isFinishing() || isDestroyed()) return;
                                    Toast.makeText(
                                            MainActivity.this,
                                            "Sync impossible (" + message + ") — cache conservé",
                                            Toast.LENGTH_SHORT
                                    ).show();
                                }
                            });
                            break;
                        case 2:
                            loadCharacterIntoUI(CharacterSheet.createEsyPreset());
                            break;
                        case 3:
                            loadCharacterIntoUI(CharacterSheet.createZurvekPreset());
                            break;
                        case 4:
                            loadCharacterIntoUI(CharacterSheet.createMaelorPreset());
                            break;
                        case 5:
                            loadCharacterIntoUI(new CharacterSheet("char_" + System.currentTimeMillis()));
                            break;
                        case 6:
                            triggerExportPicker();
                            break;
                        case 7:
                            Toast.makeText(this, "Repos court : dépensez vos dés de vie.", Toast.LENGTH_SHORT).show();
                            break;
                        case 8:
                            performLongRest();
                            break;
                        case 9:
                            confirmDeleteCurrentCharacter();
                            break;
                    }
                })
                .show();
    }

    private void confirmDeleteCurrentCharacter() {
        if (currentCharacter == null) return;
        new AlertDialog.Builder(this)
                .setTitle("Supprimer le personnage ?")
                .setMessage("Voulez-vous supprimer définitivement \"" + currentCharacter.name + "\" ?")
                .setPositiveButton("Supprimer", (dialog, which) -> {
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

    private void triggerImportPicker() {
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

    private void triggerExportPicker() {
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

        if (isPdf) {
            Toast.makeText(this, "Lecture du fichier PDF en cours...", Toast.LENGTH_SHORT).show();
            backgroundExecutor.execute(() -> {
                try {
                    PdfCharacterImporter.ImportResult res = PdfCharacterImporter.importFromPdfUri(this, uri);
                    mainHandler.post(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        loadCharacterIntoUI(res.sheet);
                        Toast.makeText(
                                this,
                                "PDF \"" + res.sheet.name + "\" importé (" + res.pageCount + " p.)"
                                        + (res.usedOcr ? " par OCR." : "."),
                                Toast.LENGTH_LONG
                        ).show();
                        if (!res.warnings.isEmpty()) {
                            StringBuilder msg = new StringBuilder();
                            for (String w : res.warnings) msg.append("• ").append(w).append("\n\n");
                            new AlertDialog.Builder(this)
                                    .setTitle("Import : " + res.warnings.size() + " point(s) à vérifier")
                                    .setMessage(msg.toString().trim())
                                    .setPositiveButton("Compris", null)
                                    .show();
                        }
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

        try (InputStream is = getContentResolver().openInputStream(uri)) {
            if (is == null) return;
            BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line).append('\n');
            String raw = sb.toString().trim();
            if (raw.startsWith("{")) {
                JSONObject json = new JSONObject(raw);
                CharacterSheet imported = CharacterSheet.fromJson(json);
                imported.id = "import_" + System.currentTimeMillis();
                loadCharacterIntoUI(imported);
                Toast.makeText(this, "Fiche \"" + imported.name + "\" importée", Toast.LENGTH_SHORT).show();
            } else {
                CharacterSheet blank = new CharacterSheet("import_" + System.currentTimeMillis());
                blank.backstory = raw.substring(0, Math.min(raw.length(), 4000));
                loadCharacterIntoUI(blank);
                Toast.makeText(this, "Texte importé dans l'historique", Toast.LENGTH_SHORT).show();
            }
        } catch (IOException | JSONException e) {
            Toast.makeText(this, "Erreur d'importation", Toast.LENGTH_SHORT).show();
        }
    }

    private void writeTextToUri(Uri uri, String content) {
        try (OutputStream os = getContentResolver().openOutputStream(uri)) {
            if (os != null) {
                os.write(content.getBytes(StandardCharsets.UTF_8));
                Toast.makeText(this, "Fiche exportée en JSON", Toast.LENGTH_SHORT).show();
            }
        } catch (IOException e) {
            Toast.makeText(this, "Erreur d'exportation", Toast.LENGTH_SHORT).show();
        }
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
        if (raw != null) {
            try {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    savedCharacters.add(CharacterSheet.fromJson(arr.getJSONObject(i)));
                }
            } catch (JSONException ignored) {}
        }
        List<CharacterSheet> presets = Arrays.asList(
                CharacterSheet.createEsyPreset(),
                CharacterSheet.createZurvekPreset(),
                CharacterSheet.createMaelorPreset()
        );
        for (CharacterSheet p : presets) {
            if (findCharacterById(p.id) == null) {
                savedCharacters.add(p);
            }
        }
    }

    private void persistCurrentCharacter() {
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

        JSONArray arr = new JSONArray();
        for (CharacterSheet c : savedCharacters) arr.put(c.toJson());
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                .putString(KEY_CHARS, arr.toString())
                .putString(KEY_ACTIVE, currentCharacter.id)
                .apply();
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