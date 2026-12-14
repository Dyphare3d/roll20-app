package com.roll20app.vttvault;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "vtt_vault_java_prefs";
    private static final String KEY_SAVED_CHARS = "saved_characters_json";
    private static final String KEY_ACTIVE_ID = "active_character_id";

    private static final String[] ABILITY_KEYS = {"str", "dex", "con", "int", "wis", "cha"};
    private static final String[] ABILITY_LABELS = {
        "FORCE", "DEXTÉRITÉ", "CONSTITUTION", "INTELLIGENCE", "SAGESSE", "CHARISME"
    };

    private static final String[][] SKILLS_META = {
        {"acrobatics", "Acrobaties", "dex"},
        {"arcana", "Arcanes", "int"},
        {"athletics", "Athlétisme", "str"},
        {"stealth", "Discrétion", "dex"},
        {"animalHandling", "Dressage", "wis"},
        {"sleightOfHand", "Escamotage", "dex"},
        {"history", "Histoire", "int"},
        {"intimidation", "Intimidation", "cha"},
        {"investigation", "Investigation", "int"},
        {"medicine", "Médecine", "wis"},
        {"nature", "Nature", "int"},
        {"perception", "Perception", "wis"},
        {"insight", "Perspicacité", "wis"},
        {"persuasion", "Persuasion", "cha"},
        {"religion", "Religion", "int"},
        {"performance", "Représentation", "cha"},
        {"survival", "Survie", "wis"},
        {"deception", "Tromperie", "cha"}
    };

    private static final int[] XP_TABLE = {
        0, 0, 300, 900, 2700, 6500, 14000, 23000, 34000, 48000, 64000,
        85000, 100000, 120000, 140000, 165000, 195000, 225000, 265000, 305000, 355000
    };

    private static final Map<String, ClassMeta> CLASSES_META = new LinkedHashMap<>();
    static {
        CLASSES_META.put("Thanatomancer Artificer", new ClassMeta("d8", Arrays.asList("con", "int"), "int", "half"));
        CLASSES_META.put("Pugiliste", new ClassMeta("d8", Arrays.asList("str", "con"), "none", "none"));
        CLASSES_META.put("Domaine de la Relique vivante", new ClassMeta("d8", Arrays.asList("wis", "cha", "con"), "wis", "full"));
        CLASSES_META.put("Guerrier", new ClassMeta("d10", Arrays.asList("str", "con"), "none", "none"));
        CLASSES_META.put("Magicien", new ClassMeta("d6", Arrays.asList("int", "wis"), "int", "full"));
        CLASSES_META.put("Rôdeur", new ClassMeta("d10", Arrays.asList("str", "dex"), "wis", "half"));
    }

    private ActivityResultLauncher<Intent> fileChooserLauncher;
    private ActivityResultLauncher<Intent> exportJsonLauncher;

    private final List<CharacterSheet> savedCharacters = new ArrayList<>();
    private CharacterSheet currentCharacter;
    private boolean isEditMode = true;
    private String rollMode = "normal";
    private final Random random = new Random();

    private Spinner spinnerCharacters;
    private TextView tvProfBadge;
    private TextView tvXpNext;
    private TextView tvInitiative;
    private TextView tvPassivePerception;
    private TextView tvSpellStats;
    private TextView tvDiceLog;
    private EditText etName, etClass, etSubclass, etLevel, etBackground, etPlayerName, etRace, etAlignment, etXp;
    private EditText etAc, etSpeed, etHpMax, etHpCurrent, etHpTemp, etHitDiceTotal, etHitDiceCurrent, etProficiencies;
    private EditText etTraits, etIdeals, etBonds, etFlaws, etAppearance, etBackstory, etSpellClass;
    private Spinner spinnerSpellAbility;
    private final Map<String, EditText> abilityInputs = new HashMap<>();
    private final Map<String, TextView> abilityModViews = new HashMap<>();
    private final Map<String, CheckBox> saveCheckBoxes = new HashMap<>();
    private final Map<String, TextView> saveTotalViews = new HashMap<>();
    private final Map<String, Button> skillRankButtons = new HashMap<>();
    private final Map<String, TextView> skillTotalViews = new HashMap<>();
    private final Map<String, EditText> coinInputs = new HashMap<>();
    private final CheckBox[] deathSuccessBoxes = new CheckBox[3];
    private final CheckBox[] deathFailBoxes = new CheckBox[3];
    private LinearLayout attacksContainer;
    private LinearLayout equipmentContainer;
    private LinearLayout featuresContainer;
    private LinearLayout spellsContainer;
    private Button btnEditMode;
    private boolean isBindingUI = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Window window = getWindow();
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.setStatusBarColor(0xFF141417);

        setupLaunchers();
        buildUI();
        loadSavedCharactersFromPrefs();

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String activeId = prefs.getString(KEY_ACTIVE_ID, null);
        CharacterSheet initial = null;
        if (activeId != null) {
            for (CharacterSheet c : savedCharacters) {
                if (activeId.equals(c.id)) {
                    initial = c;
                    break;
                }
            }
        }
        if (initial == null && !savedCharacters.isEmpty()) {
            initial = savedCharacters.get(0);
        }
        if (initial == null) {
            initial = createEsyPreset();
        }
        loadCharacterIntoUI(initial);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                finish();
            }
        });
    }

    private void setupLaunchers() {
        fileChooserLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    Uri uri = result.getData().getData();
                    if (uri != null) {
                        importFromUri(uri);
                    }
                }
            }
        );

        exportJsonLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    Uri uri = result.getData().getData();
                    if (uri != null && currentCharacter != null) {
                        try {
                            writeJsonToUri(uri, currentCharacter.toJson().toString(2));
                        } catch (JSONException e) {
                            Toast.makeText(this, "Erreur lors de la génération du JSON", Toast.LENGTH_SHORT).show();
                        }
                    }
                }
            }
        );
    }

    private void openFileImporter() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        String[] mimeTypes = {"application/json", "application/pdf", "text/plain"};
        intent.putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes);
        try {
            fileChooserLauncher.launch(Intent.createChooser(intent, "Importer une fiche Roll20 App"));
        } catch (Exception e) {
            Toast.makeText(this, "Impossible d'ouvrir le sélecteur de fichiers", Toast.LENGTH_SHORT).show();
        }
    }

    private void exportCurrentJson() {
        if (currentCharacter == null) return;
        String safeName = (currentCharacter.name == null || currentCharacter.name.trim().isEmpty())
            ? "personnage"
            : currentCharacter.name.trim().replaceAll("\\s+", "_");
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, safeName + ".json");
        try {
            exportJsonLauncher.launch(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Export impossible sur cet appareil", Toast.LENGTH_SHORT).show();
        }
    }

    private void writeJsonToUri(Uri uri, String jsonContent) {
        try (OutputStream os = getContentResolver().openOutputStream(uri)) {
            if (os != null) {
                os.write(jsonContent.getBytes(StandardCharsets.UTF_8));
                Toast.makeText(this, "Fiche exportée en JSON", Toast.LENGTH_SHORT).show();
            }
        } catch (IOException e) {
            Toast.makeText(this, "Erreur lors de l'export JSON", Toast.LENGTH_SHORT).show();
        }
    }

    private void importFromUri(Uri uri) {
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            if (is == null) return;
            BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
            parseAndLoadRawText(sb.toString(), uri.getLastPathSegment() != null ? uri.getLastPathSegment() : "import");
        } catch (IOException e) {
            Toast.makeText(this, "Lecture du fichier impossible", Toast.LENGTH_SHORT).show();
        }
    }

    private void parseAndLoadRawText(String text, String sourceName) {
        String trimmed = text.trim();
        if (trimmed.startsWith("{")) {
            try {
                JSONObject json = new JSONObject(trimmed);
                if (json.has("pages") && trimmed.contains("Maelor")) {
                    loadCharacterIntoUI(createMaelorPreset());
                    Toast.makeText(this, "Fiche de Maelor chargée", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (json.has("name") || json.has("abilities")) {
                    CharacterSheet imported = CharacterSheet.fromJson(json);
                    imported.id = "import_" + System.currentTimeMillis();
                    loadCharacterIntoUI(imported);
                    Toast.makeText(this, "Personnage \"" + imported.name + "\" importé", Toast.LENGTH_SHORT).show();
                    return;
                }
            } catch (JSONException ignored) {
            }
        }
        CharacterSheet blank = createBlankPreset();
        blank.name = sourceName.replaceAll("\\.[^/.]+$", "");
        blank.backstory = trimmed.substring(0, Math.min(trimmed.length(), 4000));
        loadCharacterIntoUI(blank);
        Toast.makeText(this, "Texte importé dans l'historique", Toast.LENGTH_SHORT).show();
    }

    private void buildUI() {
        ScrollView rootScroll = new ScrollView(this);
        rootScroll.setBackgroundColor(Color.parseColor("#141417"));
        rootScroll.setFillViewport(true);

        LinearLayout mainCol = new LinearLayout(this);
        mainCol.setOrientation(LinearLayout.VERTICAL);
        mainCol.setPadding(dp(12), dp(12), dp(12), dp(28));
        rootScroll.addView(mainCol);

        mainCol.addView(buildTopBar());
        mainCol.addView(buildIdentityCard());

        mainCol.addView(buildSectionTitle("CARACTÉRISTIQUES"));
        mainCol.addView(buildAbilitiesGrid());

        mainCol.addView(buildSectionTitle("JETS DE SAUVEGARDE & COMPÉTENCES"));
        mainCol.addView(buildSavesAndSkillsCard());

        mainCol.addView(buildSectionTitle("COMBAT, PV & DÉFENSE"));
        mainCol.addView(buildCombatCard());

        mainCol.addView(buildSectionTitle("ATTAQUES & INVENTAIRE"));
        mainCol.addView(buildAttacksCard());
        mainCol.addView(buildCoinsAndEquipmentCard());

        mainCol.addView(buildSectionTitle("TRAITS, CAPACITÉS & SORTS"));
        mainCol.addView(buildRoleplayCard());
        mainCol.addView(buildFeaturesCard());
        mainCol.addView(buildSpellsCard());

        mainCol.addView(buildSectionTitle("LANCEUR DE DÉS"));
        mainCol.addView(buildDiceTray());

        setContentView(rootScroll);
    }

    private View buildTopBar() {
        LinearLayout box = createCardContainer("#1E1E24", "#3F3F46");

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("VTT VAULT — D&D 5e");
        title.setTextColor(Color.WHITE);
        title.setTextSize(17);
        title.setTypeface(Typeface.SERIF, Typeface.BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row1.addView(title, titleLp);

        btnEditMode = createActionButton("Édition : ON", "#B45309", Color.WHITE);
        btnEditMode.setOnClickListener(v -> toggleEditMode());
        row1.addView(btnEditMode);

        box.addView(row1);

        spinnerCharacters = new Spinner(this);
        spinnerCharacters.setBackgroundColor(Color.parseColor("#27272A"));
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        spLp.topMargin = dp(8);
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
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        box.addView(spinnerCharacters, spLp);

        GridLayout actions = new GridLayout(this);
        actions.setColumnCount(3);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actLp.topMargin = dp(8);

        actions.addView(createGridButton("Importer", "#991B1B", v -> openFileImporter()));
        actions.addView(createGridButton("Exporter JSON", "#27272A", v -> exportCurrentJson()));
        actions.addView(createGridButton("+ Vierge", "#27272A", v -> {
            loadCharacterIntoUI(createBlankPreset());
            Toast.makeText(this, "Nouvelle fiche vierge", Toast.LENGTH_SHORT).show();
        }));

        actions.addView(createGridButton("Esy (PDF)", "#27272A", v -> {
            loadCharacterIntoUI(createEsyPreset());
            Toast.makeText(this, "Esy Allah Lekalbar chargé", Toast.LENGTH_SHORT).show();
        }));
        actions.addView(createGridButton("Zurvek (PDF)", "#27272A", v -> {
            loadCharacterIntoUI(createZurvekPreset());
            Toast.makeText(this, "Zurvek Voidcarve chargé", Toast.LENGTH_SHORT).show();
        }));
        actions.addView(createGridButton("Maelor (PDF)", "#27272A", v -> {
            loadCharacterIntoUI(createMaelorPreset());
            Toast.makeText(this, "Maelor chargé", Toast.LENGTH_SHORT).show();
        }));

        actions.addView(createGridButton("Repos Court", "#3F3F46", v -> takeShortRest()));
        Button btnLongRest = createGridButton("Repos Long", "#7F1D1D", v -> takeLongRest());
        GridLayout.LayoutParams span2 = new GridLayout.LayoutParams();
        span2.columnSpec = GridLayout.spec(1, 2);
        span2.width = 0;
        span2.setMargins(dp(4), dp(4), dp(4), dp(4));
        actions.addView(btnLongRest, span2);

        box.addView(actions, actLp);
        return box;
    }

    private View buildIdentityCard() {
        LinearLayout card = createCardContainer("#FAF9F6", "#27272A");

        tvProfBadge = new TextView(this);
        tvProfBadge.setTextColor(Color.parseColor("#991B1B"));
        tvProfBadge.setTypeface(null, Typeface.BOLD);
        tvProfBadge.setTextSize(12);
        card.addView(tvProfBadge);

        etName = addLabeledEdit(card, "Nom du personnage", InputType.TYPE_CLASS_TEXT, s -> {
            currentCharacter.name = s;
            refreshSpinnerEntries();
            persistCurrentCharacter();
        });
        etClass = addLabeledEdit(card, "Classe", InputType.TYPE_CLASS_TEXT, s -> {
            currentCharacter.clazz = s;
            ClassMeta meta = CLASSES_META.get(s);
            if (meta != null) {
                currentCharacter.hitDiceTotal = currentCharacter.level + meta.hitDie;
                currentCharacter.spellAbility = meta.spellAbility;
                if (!"none".equals(meta.spellAbility)) {
                    currentCharacter.spellcastingClass = s;
                }
            }
            refreshAllComputedViews();
            persistCurrentCharacter();
        });
        etSubclass = addLabeledEdit(card, "Sous-classe / Archétype", InputType.TYPE_CLASS_TEXT, s -> {
            currentCharacter.subclass = s;
            persistCurrentCharacter();
        });
        etLevel = addLabeledEdit(card, "Niveau (1 - 20)", InputType.TYPE_CLASS_NUMBER, s -> {
            int lvl = clamp(parseIntOr(s, 1), 1, 20);
            currentCharacter.level = lvl;
            ClassMeta meta = CLASSES_META.get(currentCharacter.clazz);
            if (meta != null) {
                currentCharacter.hitDiceTotal = lvl + meta.hitDie;
            }
            refreshAllComputedViews();
            persistCurrentCharacter();
        });
        etBackground = addLabeledEdit(card, "Historique", InputType.TYPE_CLASS_TEXT, s -> {
            currentCharacter.background = s;
            persistCurrentCharacter();
        });
        etPlayerName = addLabeledEdit(card, "Nom du joueur", InputType.TYPE_CLASS_TEXT, s -> {
            currentCharacter.playerName = s;
            persistCurrentCharacter();
        });
        etRace = addLabeledEdit(card, "Race / Espèce", InputType.TYPE_CLASS_TEXT, s -> {
            currentCharacter.race = s;
            persistCurrentCharacter();
        });
        etAlignment = addLabeledEdit(card, "Alignement", InputType.TYPE_CLASS_TEXT, s -> {
            currentCharacter.alignment = s;
            persistCurrentCharacter();
        });

        tvXpNext = new TextView(this);
        tvXpNext.setTextSize(11);
        tvXpNext.setTextColor(Color.parseColor("#7F1D1D"));
        etXp = addLabeledEdit(card, "Points d'expérience (XP)", InputType.TYPE_CLASS_NUMBER, s -> {
            currentCharacter.xp = s;
            int xpVal = parseIntOr(s.replaceAll("\\D", ""), 0);
            int reached = 1;
            for (int l = 20; l >= 1; l--) {
                if (xpVal >= XP_TABLE[l]) {
                    reached = l;
                    break;
                }
            }
            if (reached > currentCharacter.level) {
                currentCharacter.level = reached;
                etLevel.setText(String.valueOf(reached));
                Toast.makeText(this, "Niveau " + reached + " atteint !", Toast.LENGTH_SHORT).show();
            }
            updateXpLabel();
            refreshAllComputedViews();
            persistCurrentCharacter();
        });
        card.addView(tvXpNext);

        return card;
    }

    private View buildAbilitiesGrid() {
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(2);

        for (int i = 0; i < ABILITY_KEYS.length; i++) {
            final String key = ABILITY_KEYS[i];
            final String label = ABILITY_LABELS[i];

            LinearLayout box = createCardContainer("#FFFFFF", "#27272A");
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            lp.width = 0;
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));

            Button btnRollLabel = new Button(this);
            btnRollLabel.setText(label + " 🎲");
            btnRollLabel.setTextSize(11);
            btnRollLabel.setTypeface(null, Typeface.BOLD);
            btnRollLabel.setBackgroundColor(Color.TRANSPARENT);
            btnRollLabel.setTextColor(Color.parseColor("#18181B"));
            btnRollLabel.setOnClickListener(v ->
                rollD20WithMod("Test " + label, getAbilityMod(currentCharacter.getAbility(key)))
            );
            box.addView(btnRollLabel);

            EditText scoreInput = new EditText(this);
            scoreInput.setInputType(InputType.TYPE_CLASS_NUMBER);
            scoreInput.setGravity(Gravity.CENTER);
            scoreInput.setTextSize(18);
            scoreInput.setTypeface(null, Typeface.BOLD);
            scoreInput.setTextColor(Color.parseColor("#18181B"));
            scoreInput.addTextChangedListener(new SimpleWatcher(s -> {
                currentCharacter.setAbility(key, clamp(parseIntOr(s, 10), 1, 30));
                refreshAllComputedViews();
                persistCurrentCharacter();
            }));
            box.addView(scoreInput);
            abilityInputs.put(key, scoreInput);

            TextView modView = new TextView(this);
            modView.setGravity(Gravity.CENTER);
            modView.setTextSize(14);
            modView.setTypeface(null, Typeface.BOLD);
            modView.setTextColor(Color.parseColor("#991B1B"));
            modView.setOnClickListener(v ->
                rollD20WithMod("Test " + label, getAbilityMod(currentCharacter.getAbility(key)))
            );
            box.addView(modView);
            abilityModViews.put(key, modView);

            grid.addView(box, lp);
        }
        return grid;
    }

    private View buildSavesAndSkillsCard() {
        LinearLayout card = createCardContainer("#FAF9F6", "#27272A");

        tvPassivePerception = new TextView(this);
        tvPassivePerception.setTextSize(13);
        tvPassivePerception.setTypeface(null, Typeface.BOLD);
        tvPassivePerception.setTextColor(Color.parseColor("#18181B"));
        card.addView(tvPassivePerception);

        TextView savesHeader = new TextView(this);
        savesHeader.setText("Jets de sauvegarde");
        savesHeader.setTypeface(null, Typeface.BOLD);
        savesHeader.setTextColor(Color.parseColor("#27272A"));
        savesHeader.setPadding(0, dp(10), 0, dp(4));
        card.addView(savesHeader);

        for (int i = 0; i < ABILITY_KEYS.length; i++) {
            final String key = ABILITY_KEYS[i];
            final String label = ABILITY_LABELS[i];

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(2), 0, dp(2));

            CheckBox cb = new CheckBox(this);
            cb.setText(label);
            cb.setTextColor(Color.parseColor("#18181B"));
            cb.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isBindingUI) return;
                currentCharacter.saveProfs.put(key, isChecked);
                refreshAllComputedViews();
                persistCurrentCharacter();
            });
            row.addView(cb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            saveCheckBoxes.put(key, cb);

            TextView totalTv = new TextView(this);
            totalTv.setTextSize(14);
            totalTv.setTypeface(null, Typeface.BOLD);
            totalTv.setTextColor(Color.parseColor("#991B1B"));
            totalTv.setPadding(dp(8), 0, dp(4), 0);
            totalTv.setOnClickListener(v -> {
                int mod = getAbilityMod(currentCharacter.getAbility(key));
                int prof = Boolean.TRUE.equals(currentCharacter.saveProfs.get(key))
                    ? getProficiencyBonus(currentCharacter.level) : 0;
                rollD20WithMod("Sauvegarde " + label, mod + prof);
            });
            row.addView(totalTv);
            saveTotalViews.put(key, totalTv);

            card.addView(row);
        }

        TextView skillsHeader = new TextView(this);
        skillsHeader.setText("Compétences (touchez le rang pour ○ / ● / ★★)");
        skillsHeader.setTypeface(null, Typeface.BOLD);
        skillsHeader.setTextColor(Color.parseColor("#27272A"));
        skillsHeader.setPadding(0, dp(12), 0, dp(4));
        card.addView(skillsHeader);

        for (String[] sk : SKILLS_META) {
            final String skKey = sk[0];
            final String skLabel = sk[1];
            final String abKey = sk[2];

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(2), 0, dp(2));

            Button rankBtn = new Button(this);
            rankBtn.setTextSize(11);
            rankBtn.setMinimumWidth(dp(40));
            rankBtn.setOnClickListener(v -> {
                int cur = currentCharacter.getSkillRank(skKey);
                currentCharacter.skillProfs.put(skKey, (cur + 1) % 3);
                refreshAllComputedViews();
                persistCurrentCharacter();
            });
            row.addView(rankBtn);
            skillRankButtons.put(skKey, rankBtn);

            TextView nameTv = new TextView(this);
            nameTv.setText(" " + skLabel + " (" + abKey.toUpperCase() + ")");
            nameTv.setTextColor(Color.parseColor("#18181B"));
            nameTv.setTextSize(13);
            nameTv.setOnClickListener(v -> rollSkill(skKey, skLabel, abKey));
            row.addView(nameTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView valTv = new TextView(this);
            valTv.setTextSize(14);
            valTv.setTypeface(null, Typeface.BOLD);
            valTv.setTextColor(Color.parseColor("#18181B"));
            valTv.setOnClickListener(v -> rollSkill(skKey, skLabel, abKey));
            row.addView(valTv);
            skillTotalViews.put(skKey, valTv);

            card.addView(row);
        }

        etProficiencies = addLabeledEdit(card, "Autres maîtrises et langues", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE, s -> {
            currentCharacter.proficiencies = s;
            persistCurrentCharacter();
        });
        etProficiencies.setMinLines(3);

        return card;
    }

    private void rollSkill(String skKey, String skLabel, String abKey) {
        int rank = currentCharacter.getSkillRank(skKey);
        int mod = getAbilityMod(currentCharacter.getAbility(abKey)) + rank * getProficiencyBonus(currentCharacter.level);
        rollD20WithMod(skLabel, mod);
    }

    private View buildCombatCard() {
        LinearLayout card = createCardContainer("#FAF9F6", "#27272A");

        etAc = addLabeledEdit(card, "Classe d'armure (CA)", InputType.TYPE_CLASS_NUMBER, s -> {
            currentCharacter.ac = parseIntOr(s, 10);
            persistCurrentCharacter();
        });

        tvInitiative = new TextView(this);
        tvInitiative.setTextSize(15);
        tvInitiative.setTypeface(null, Typeface.BOLD);
        tvInitiative.setTextColor(Color.parseColor("#991B1B"));
        tvInitiative.setPadding(0, dp(6), 0, dp(6));
        tvInitiative.setOnClickListener(v ->
            rollD20WithMod("Initiative", getAbilityMod(currentCharacter.getAbility("dex")))
        );
        card.addView(tvInitiative);

        etSpeed = addLabeledEdit(card, "Vitesse", InputType.TYPE_CLASS_TEXT, s -> {
            currentCharacter.speed = s;
            persistCurrentCharacter();
        });

        etHpMax = addLabeledEdit(card, "Points de vie max", InputType.TYPE_CLASS_NUMBER, s -> {
            currentCharacter.hpMax = parseIntOr(s, 10);
            persistCurrentCharacter();
        });

        LinearLayout hpRow = new LinearLayout(this);
        hpRow.setOrientation(LinearLayout.HORIZONTAL);
        hpRow.setGravity(Gravity.CENTER_VERTICAL);

        Button btnMinus = createActionButton("-1", "#FEE2E2", Color.parseColor("#7F1D1D"));
        btnMinus.setOnClickListener(v -> adjustHp(-1));
        hpRow.addView(btnMinus);

        etHpCurrent = new EditText(this);
        etHpCurrent.setInputType(InputType.TYPE_CLASS_NUMBER);
        etHpCurrent.setGravity(Gravity.CENTER);
        etHpCurrent.setTextSize(20);
        etHpCurrent.setTypeface(null, Typeface.BOLD);
        etHpCurrent.setTextColor(Color.parseColor("#18181B"));
        etHpCurrent.addTextChangedListener(new SimpleWatcher(s -> {
            currentCharacter.hpCurrent = parseIntOr(s, 0);
            persistCurrentCharacter();
        }));
        hpRow.addView(etHpCurrent, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button btnPlus = createActionButton("+1", "#DCFCE7", Color.parseColor("#14532D"));
        btnPlus.setOnClickListener(v -> adjustHp(1));
        hpRow.addView(btnPlus);
        card.addView(hpRow);

        etHpTemp = addLabeledEdit(card, "Points de vie temporaires", InputType.TYPE_CLASS_NUMBER, s -> {
            currentCharacter.hpTemp = parseIntOr(s, 0);
            persistCurrentCharacter();
        });
        etHitDiceTotal = addLabeledEdit(card, "Dés de vie (Total)", InputType.TYPE_CLASS_TEXT, s -> {
            currentCharacter.hitDiceTotal = s;
            persistCurrentCharacter();
        });
        etHitDiceCurrent = addLabeledEdit(card, "Dés de vie (Restants)", InputType.TYPE_CLASS_TEXT, s -> {
            currentCharacter.hitDiceCurrent = s;
            persistCurrentCharacter();
        });

        TextView dsTitle = new TextView(this);
        dsTitle.setText("Sauvegardes contre la mort (Succès / Échecs)");
        dsTitle.setTypeface(null, Typeface.BOLD);
        dsTitle.setTextColor(Color.parseColor("#27272A"));
        dsTitle.setPadding(0, dp(8), 0, dp(2));
        card.addView(dsTitle);

        LinearLayout dsRow = new LinearLayout(this);
        dsRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            CheckBox scb = new CheckBox(this);
            scb.setText("S" + (i + 1));
            scb.setTextColor(Color.parseColor("#15803D"));
            scb.setOnCheckedChangeListener((bv, checked) -> {
                if (!isBindingUI) {
                    currentCharacter.deathSuccess[idx] = checked;
                    persistCurrentCharacter();
                }
            });
            deathSuccessBoxes[i] = scb;
            dsRow.addView(scb);

            CheckBox fcb = new CheckBox(this);
            fcb.setText("É" + (i + 1));
            fcb.setTextColor(Color.parseColor("#B91C1C"));
            fcb.setOnCheckedChangeListener((bv, checked) -> {
                if (!isBindingUI) {
                    currentCharacter.deathFail[idx] = checked;
                    persistCurrentCharacter();
                }
            });
            deathFailBoxes[i] = fcb;
            dsRow.addView(fcb);
        }
        card.addView(dsRow);

        return card;
    }

    private View buildAttacksCard() {
        LinearLayout card = createCardContainer("#FAF9F6", "#27272A");
        attacksContainer = new LinearLayout(this);
        attacksContainer.setOrientation(LinearLayout.VERTICAL);
        card.addView(attacksContainer);

        Button btnAdd = createActionButton("+ Ajouter une attaque", "#991B1B", Color.WHITE);
        btnAdd.setOnClickListener(v -> {
            currentCharacter.attacks.add(new AttackItem("Nouvelle attaque", "+2", "1d6"));
            renderAttacksList();
            persistCurrentCharacter();
        });
        card.addView(btnAdd);
        return card;
    }

    private View buildCoinsAndEquipmentCard() {
        LinearLayout card = createCardContainer("#FAF9F6", "#27272A");

        GridLayout coinsGrid = new GridLayout(this);
        coinsGrid.setColumnCount(5);
        String[] coins = {"cp", "sp", "ep", "gp", "pp"};
        for (String coin : coins) {
            EditText ce = new EditText(this);
            ce.setHint(coin.toUpperCase());
            ce.setInputType(InputType.TYPE_CLASS_NUMBER);
            ce.setGravity(Gravity.CENTER);
            ce.setTextColor(Color.parseColor("#18181B"));
            ce.setTextSize(12);
            ce.addTextChangedListener(new SimpleWatcher(s -> {
                currentCharacter.coins.put(coin, parseIntOr(s, 0));
                persistCurrentCharacter();
            }));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            lp.width = 0;
            coinsGrid.addView(ce, lp);
            coinInputs.put(coin, ce);
        }
        card.addView(coinsGrid);

        equipmentContainer = new LinearLayout(this);
        equipmentContainer.setOrientation(LinearLayout.VERTICAL);
        card.addView(equipmentContainer);

        Button btnAddEq = createActionButton("+ Ajouter un objet", "#3F3F46", Color.WHITE);
        btnAddEq.setOnClickListener(v -> {
            currentCharacter.equipment.add(new EquipmentItem("Nouvel objet", 1));
            renderEquipmentList();
            persistCurrentCharacter();
        });
        card.addView(btnAddEq);

        return card;
    }

    private View buildRoleplayCard() {
        LinearLayout card = createCardContainer("#FAF9F6", "#27272A");
        etTraits = addLabeledEdit(card, "Traits de personnalité", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE, s -> {
            currentCharacter.traits = s;
            persistCurrentCharacter();
        });
        etIdeals = addLabeledEdit(card, "Idéaux", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE, s -> {
            currentCharacter.ideals = s;
            persistCurrentCharacter();
        });
        etBonds = addLabeledEdit(card, "Liens", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE, s -> {
            currentCharacter.bonds = s;
            persistCurrentCharacter();
        });
        etFlaws = addLabeledEdit(card, "Défauts", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE, s -> {
            currentCharacter.flaws = s;
            persistCurrentCharacter();
        });
        etAppearance = addLabeledEdit(card, "Apparence", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE, s -> {
            currentCharacter.appearance = s;
            persistCurrentCharacter();
        });
        etBackstory = addLabeledEdit(card, "Histoire & Notes", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE, s -> {
            currentCharacter.backstory = s;
            persistCurrentCharacter();
        });
        return card;
    }

    private View buildFeaturesCard() {
        LinearLayout card = createCardContainer("#FAF9F6", "#27272A");
        featuresContainer = new LinearLayout(this);
        featuresContainer.setOrientation(LinearLayout.VERTICAL);
        card.addView(featuresContainer);

        Button btnAddFeat = createActionButton("+ Ajouter une capacité / trait", "#991B1B", Color.WHITE);
        btnAddFeat.setOnClickListener(v -> {
            currentCharacter.features.add(new FeatureItem("Nouvelle capacité", "Classe", ""));
            renderFeaturesList();
            persistCurrentCharacter();
        });
        card.addView(btnAddFeat);
        return card;
    }

    private View buildSpellsCard() {
        LinearLayout card = createCardContainer("#FAF9F6", "#27272A");

        etSpellClass = addLabeledEdit(card, "Classe d'incantation", InputType.TYPE_CLASS_TEXT, s -> {
            currentCharacter.spellcastingClass = s;
            persistCurrentCharacter();
        });

        spinnerSpellAbility = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
            this, android.R.layout.simple_spinner_dropdown_item,
            new String[]{"none", "int", "wis", "cha"}
        );
        spinnerSpellAbility.setAdapter(adapter);
        spinnerSpellAbility.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (isBindingUI) return;
                currentCharacter.spellAbility = (String) parent.getItemAtPosition(position);
                refreshAllComputedViews();
                persistCurrentCharacter();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        card.addView(spinnerSpellAbility);

        tvSpellStats = new TextView(this);
        tvSpellStats.setTextSize(13);
        tvSpellStats.setTypeface(null, Typeface.BOLD);
        tvSpellStats.setTextColor(Color.parseColor("#991B1B"));
        tvSpellStats.setPadding(0, dp(6), 0, dp(6));
        card.addView(tvSpellStats);

        spellsContainer = new LinearLayout(this);
        spellsContainer.setOrientation(LinearLayout.VERTICAL);
        card.addView(spellsContainer);

        Button btnAddSpell = createActionButton("+ Ajouter un sort", "#991B1B", Color.WHITE);
        btnAddSpell.setOnClickListener(v -> {
            currentCharacter.spells.add(new SpellItem(1, "Nouveau sort", "Évocation", ""));
            renderSpellsList();
            persistCurrentCharacter();
        });
        card.addView(btnAddSpell);

        return card;
    }

    private View buildDiceTray() {
        LinearLayout card = createCardContainer("#18181B", "#3F3F46");

        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        Button btnNorm = createActionButton("Normal", "#991B1B", Color.WHITE);
        Button btnAdv = createActionButton("Avantage", "#27272A", Color.WHITE);
        Button btnDis = createActionButton("Désavantage", "#27272A", Color.WHITE);
        btnNorm.setOnClickListener(v -> setRollMode("normal", btnNorm, btnAdv, btnDis));
        btnAdv.setOnClickListener(v -> setRollMode("adv", btnNorm, btnAdv, btnDis));
        btnDis.setOnClickListener(v -> setRollMode("dis", btnNorm, btnAdv, btnDis));
        modeRow.addView(btnNorm);
        modeRow.addView(btnAdv);
        modeRow.addView(btnDis);
        card.addView(modeRow);

        GridLayout diceGrid = new GridLayout(this);
        diceGrid.setColumnCount(4);
        int[] sides = {20, 12, 10, 8, 6, 4, 100};
        for (int s : sides) {
            Button db = createGridButton("d" + s, "#27272A", v -> quickRoll(s));
            diceGrid.addView(db);
        }
        card.addView(diceGrid);

        tvDiceLog = new TextView(this);
        tvDiceLog.setText("Touchez une carac, compétence, sauvegarde ou attaque pour lancer.");
        tvDiceLog.setTextColor(Color.parseColor("#E4E4E7"));
        tvDiceLog.setTextSize(12);
        tvDiceLog.setPadding(0, dp(8), 0, 0);
        card.addView(tvDiceLog);

        return card;
    }

    private void setRollMode(String mode, Button bNorm, Button bAdv, Button bDis) {
        rollMode = mode;
        bNorm.setBackgroundColor(Color.parseColor("normal".equals(mode) ? "#991B1B" : "#27272A"));
        bAdv.setBackgroundColor(Color.parseColor("adv".equals(mode) ? "#991B1B" : "#27272A"));
        bDis.setBackgroundColor(Color.parseColor("dis".equals(mode) ? "#991B1B" : "#27272A"));
    }

    private void quickRoll(int sides) {
        int val = random.nextInt(sides) + 1;
        appendDiceLog("d" + sides + " : " + val);
    }

    private void rollD20WithMod(String label, int mod) {
        int r1 = random.nextInt(20) + 1;
        int r2 = random.nextInt(20) + 1;
        int chosen = r1;
        String detail = String.valueOf(r1);
        if ("adv".equals(rollMode)) {
            chosen = Math.max(r1, r2);
            detail = "max(" + r1 + ", " + r2 + ")";
        } else if ("dis".equals(rollMode)) {
            chosen = Math.min(r1, r2);
            detail = "min(" + r1 + ", " + r2 + ")";
        }
        int total = chosen + mod;
        String crit = chosen == 20 ? " — CRITIQUE !" : (chosen == 1 ? " — ÉCHEC CRITIQUE" : "");
        appendDiceLog(label + " : " + total + " (" + detail + " " + formatSigned(mod) + ")" + crit);
    }

    private void appendDiceLog(String entry) {
        String prev = tvDiceLog.getText().toString();
        if (prev.startsWith("Touchez une carac")) {
            prev = "";
        }
        String updated = "• " + entry + (prev.isEmpty() ? "" : "\n" + prev);
        String[] lines = updated.split("\n");
        if (lines.length > 8) {
            updated = String.join("\n", Arrays.copyOfRange(lines, 0, 8));
        }
        tvDiceLog.setText(updated);
    }

    private void loadCharacterIntoUI(CharacterSheet sheet) {
        isBindingUI = true;
        currentCharacter = sheet;

        etName.setText(sheet.name);
        etClass.setText(sheet.clazz);
        etSubclass.setText(sheet.subclass);
        etLevel.setText(String.valueOf(sheet.level));
        etBackground.setText(sheet.background);
        etPlayerName.setText(sheet.playerName);
        etRace.setText(sheet.race);
        etAlignment.setText(sheet.alignment);
        etXp.setText(sheet.xp);

        for (String key : ABILITY_KEYS) {
            EditText inp = abilityInputs.get(key);
            if (inp != null) inp.setText(String.valueOf(sheet.getAbility(key)));
            CheckBox cb = saveCheckBoxes.get(key);
            if (cb != null) cb.setChecked(Boolean.TRUE.equals(sheet.saveProfs.get(key)));
        }

        etAc.setText(String.valueOf(sheet.ac));
        etSpeed.setText(sheet.speed);
        etHpMax.setText(String.valueOf(sheet.hpMax));
        etHpCurrent.setText(String.valueOf(sheet.hpCurrent));
        etHpTemp.setText(String.valueOf(sheet.hpTemp));
        etHitDiceTotal.setText(sheet.hitDiceTotal);
        etHitDiceCurrent.setText(sheet.hitDiceCurrent);
        etProficiencies.setText(sheet.proficiencies);

        for (int i = 0; i < 3; i++) {
            deathSuccessBoxes[i].setChecked(sheet.deathSuccess[i]);
            deathFailBoxes[i].setChecked(sheet.deathFail[i]);
        }

        for (Map.Entry<String, EditText> entry : coinInputs.entrySet()) {
            Integer val = sheet.coins.get(entry.getKey());
            entry.getValue().setText(String.valueOf(val != null ? val : 0));
        }

        etTraits.setText(sheet.traits);
        etIdeals.setText(sheet.ideals);
        etBonds.setText(sheet.bonds);
        etFlaws.setText(sheet.flaws);
        etAppearance.setText(sheet.appearance);
        etBackstory.setText(sheet.backstory);

        etSpellClass.setText(sheet.spellcastingClass);
        int spIdx = 0;
        if ("int".equals(sheet.spellAbility)) spIdx = 1;
        else if ("wis".equals(sheet.spellAbility)) spIdx = 2;
        else if ("cha".equals(sheet.spellAbility)) spIdx = 3;
        spinnerSpellAbility.setSelection(spIdx);

        renderAttacksList();
        renderEquipmentList();
        renderFeaturesList();
        renderSpellsList();
        refreshAllComputedViews();
        updateXpLabel();
        refreshSpinnerEntries();

        isBindingUI = false;
        persistCurrentCharacter();
    }

    private void refreshAllComputedViews() {
        if (currentCharacter == null) return;
        int prof = getProficiencyBonus(currentCharacter.level);
        tvProfBadge.setText("Niveau " + currentCharacter.level + " • Bonus de maîtrise " + formatSigned(prof));
        tvInitiative.setText("Initiative : " + formatSigned(getAbilityMod(currentCharacter.getAbility("dex"))) + " 🎲");

        for (int i = 0; i < ABILITY_KEYS.length; i++) {
            String key = ABILITY_KEYS[i];
            int mod = getAbilityMod(currentCharacter.getAbility(key));
            TextView modTv = abilityModViews.get(key);
            if (modTv != null) modTv.setText("Mod. " + formatSigned(mod) + " 🎲");

            boolean isProf = Boolean.TRUE.equals(currentCharacter.saveProfs.get(key));
            TextView saveTv = saveTotalViews.get(key);
            if (saveTv != null) saveTv.setText(formatSigned(mod + (isProf ? prof : 0)));
        }

        for (String[] sk : SKILLS_META) {
            String skKey = sk[0];
            String abKey = sk[2];
            int rank = currentCharacter.getSkillRank(skKey);
            int total = getAbilityMod(currentCharacter.getAbility(abKey)) + rank * prof;

            Button rankBtn = skillRankButtons.get(skKey);
            if (rankBtn != null) {
                rankBtn.setText(rank == 2 ? "★★" : (rank == 1 ? "●" : "○"));
            }
            TextView valTv = skillTotalViews.get(skKey);
            if (valTv != null) {
                valTv.setText(formatSigned(total));
            }
        }

        int percRank = currentCharacter.getSkillRank("perception");
        int passivePerc = 10 + getAbilityMod(currentCharacter.getAbility("wis")) + percRank * prof;
        tvPassivePerception.setText("Sagesse passive (Perception) : " + passivePerc);

        if (currentCharacter.spellAbility != null && !"none".equals(currentCharacter.spellAbility)) {
            int spMod = getAbilityMod(currentCharacter.getAbility(currentCharacter.spellAbility));
            tvSpellStats.setText("DD sauvegarde : " + (8 + prof + spMod) + " • Bonus d'attaque : " + formatSigned(prof + spMod));
        } else {
            tvSpellStats.setText("Incantation : Aucune");
        }
    }

    private void updateXpLabel() {
        int lvl = currentCharacter.level;
        int xp = parseIntOr(currentCharacter.xp.replaceAll("\\D", ""), 0);
        if (lvl >= 20) {
            tvXpNext.setText("XP : " + xp + " (Niveau maximum)");
        } else {
            tvXpNext.setText("XP : " + xp + " / " + XP_TABLE[lvl + 1]);
        }
    }

    private void renderAttacksList() {
        attacksContainer.removeAllViews();
        for (int i = 0; i < currentCharacter.attacks.size(); i++) {
            final int idx = i;
            AttackItem atk = currentCharacter.attacks.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            EditText nameEd = new EditText(this);
            nameEd.setText(atk.name);
            nameEd.setTextSize(12);
            nameEd.setTextColor(Color.parseColor("#18181B"));
            nameEd.addTextChangedListener(new SimpleWatcher(s -> {
                atk.name = s;
                persistCurrentCharacter();
            }));
            row.addView(nameEd, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));

            Button bonusBtn = new Button(this);
            bonusBtn.setText(atk.bonus);
            bonusBtn.setTextSize(12);
            bonusBtn.setOnClickListener(v -> {
                int b = parseIntOr(atk.bonus.replaceAll("[^\\d-]", ""), 0);
                rollD20WithMod("Attaque : " + atk.name, b);
            });
            row.addView(bonusBtn);

            EditText dmgEd = new EditText(this);
            dmgEd.setText(atk.damage);
            dmgEd.setTextSize(12);
            dmgEd.setTextColor(Color.parseColor("#3F3F46"));
            dmgEd.addTextChangedListener(new SimpleWatcher(s -> {
                atk.damage = s;
                persistCurrentCharacter();
            }));
            row.addView(dmgEd, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button delBtn = new Button(this);
            delBtn.setText("✕");
            delBtn.setOnClickListener(v -> {
                currentCharacter.attacks.remove(idx);
                renderAttacksList();
                persistCurrentCharacter();
            });
            row.addView(delBtn);

            attacksContainer.addView(row);
        }
    }

    private void renderEquipmentList() {
        equipmentContainer.removeAllViews();
        for (int i = 0; i < currentCharacter.equipment.size(); i++) {
            final int idx = i;
            EquipmentItem item = currentCharacter.equipment.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);

            EditText qtyEd = new EditText(this);
            qtyEd.setText(String.valueOf(item.qty));
            qtyEd.setInputType(InputType.TYPE_CLASS_NUMBER);
            qtyEd.setTextColor(Color.parseColor("#18181B"));
            qtyEd.addTextChangedListener(new SimpleWatcher(s -> {
                item.qty = parseIntOr(s, 1);
                persistCurrentCharacter();
            }));
            row.addView(qtyEd);

            EditText nameEd = new EditText(this);
            nameEd.setText(item.name);
            nameEd.setTextColor(Color.parseColor("#18181B"));
            nameEd.addTextChangedListener(new SimpleWatcher(s -> {
                item.name = s;
                persistCurrentCharacter();
            }));
            row.addView(nameEd, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button delBtn = new Button(this);
            delBtn.setText("✕");
            delBtn.setOnClickListener(v -> {
                currentCharacter.equipment.remove(idx);
                renderEquipmentList();
                persistCurrentCharacter();
            });
            row.addView(delBtn);

            equipmentContainer.addView(row);
        }
    }

    private void renderFeaturesList() {
        featuresContainer.removeAllViews();
        for (int i = 0; i < currentCharacter.features.size(); i++) {
            final int idx = i;
            FeatureItem feat = currentCharacter.features.get(i);
            LinearLayout box = createCardContainer("#FFFFFF", "#D4D4D8");

            EditText titleEd = new EditText(this);
            titleEd.setText(feat.name + (feat.source != null && !feat.source.isEmpty() ? " [" + feat.source + "]" : ""));
            titleEd.setTypeface(null, Typeface.BOLD);
            titleEd.setTextColor(Color.parseColor("#18181B"));
            titleEd.addTextChangedListener(new SimpleWatcher(s -> {
                feat.name = s;
                persistCurrentCharacter();
            }));
            box.addView(titleEd);

            EditText descEd = new EditText(this);
            descEd.setText(feat.desc);
            descEd.setTextSize(12);
            descEd.setTextColor(Color.parseColor("#3F3F46"));
            descEd.addTextChangedListener(new SimpleWatcher(s -> {
                feat.desc = s;
                persistCurrentCharacter();
            }));
            box.addView(descEd);

            Button delBtn = new Button(this);
            delBtn.setText("Supprimer");
            delBtn.setOnClickListener(v -> {
                currentCharacter.features.remove(idx);
                renderFeaturesList();
                persistCurrentCharacter();
            });
            box.addView(delBtn);

            featuresContainer.addView(box);
        }
    }

    private void renderSpellsList() {
        spellsContainer.removeAllViews();
        for (int i = 0; i < currentCharacter.spells.size(); i++) {
            final int idx = i;
            SpellItem sp = currentCharacter.spells.get(i);
            LinearLayout box = createCardContainer("#FFFFFF", "#D4D4D8");

            EditText nameEd = new EditText(this);
            String lvlLabel = sp.level == 0 ? "Tour" : "Niv. " + sp.level;
            String schoolLabel = (sp.school != null && !sp.school.isEmpty()) ? " • " + sp.school : "";
            nameEd.setText("[" + lvlLabel + schoolLabel + "] " + sp.name);
            nameEd.setTypeface(null, Typeface.BOLD);
            nameEd.setTextColor(Color.parseColor("#18181B"));
            nameEd.addTextChangedListener(new SimpleWatcher(s -> {
                sp.name = s.replaceFirst("^\\[[^\\]]+\\]\\s*", "");
                persistCurrentCharacter();
            }));
            box.addView(nameEd);

            EditText notesEd = new EditText(this);
            notesEd.setText(sp.notes);
            notesEd.setTextSize(12);
            notesEd.setTextColor(Color.parseColor("#3F3F46"));
            notesEd.addTextChangedListener(new SimpleWatcher(s -> {
                sp.notes = s;
                persistCurrentCharacter();
            }));
            box.addView(notesEd);

            Button delBtn = new Button(this);
            delBtn.setText("Supprimer");
            delBtn.setOnClickListener(v -> {
                currentCharacter.spells.remove(idx);
                renderSpellsList();
                persistCurrentCharacter();
            });
            box.addView(delBtn);

            spellsContainer.addView(box);
        }
    }

    private void adjustHp(int delta) {
        currentCharacter.hpCurrent = Math.max(0, Math.min(currentCharacter.hpMax, currentCharacter.hpCurrent + delta));
        etHpCurrent.setText(String.valueOf(currentCharacter.hpCurrent));
        persistCurrentCharacter();
    }

    private void takeShortRest() {
        Toast.makeText(this, "Repos court : dépensez vos dés de vie pour récupérer des PV.", Toast.LENGTH_SHORT).show();
    }

    private void takeLongRest() {
        currentCharacter.hpCurrent = currentCharacter.hpMax;
        currentCharacter.hitDiceCurrent = currentCharacter.hitDiceTotal;
        Arrays.fill(currentCharacter.deathSuccess, false);
        Arrays.fill(currentCharacter.deathFail, false);
        loadCharacterIntoUI(currentCharacter);
        Toast.makeText(this, "Repos long terminé : PV et dés de vie restaurés !", Toast.LENGTH_SHORT).show();
    }

    private void toggleEditMode() {
        isEditMode = !isEditMode;
        btnEditMode.setText(isEditMode ? "Édition : ON" : "Édition : OFF");
        setAllEditTextsEnabled(getWindow().getDecorView().getRootView(), isEditMode);
    }

    private void setAllEditTextsEnabled(View view, boolean enabled) {
        if (view instanceof EditText) {
            view.setEnabled(enabled);
        } else if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                setAllEditTextsEnabled(vg.getChildAt(i), enabled);
            }
        }
    }

    private void loadSavedCharactersFromPrefs() {
        savedCharacters.clear();
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String raw = prefs.getString(KEY_SAVED_CHARS, null);
        if (raw == null) return;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                savedCharacters.add(CharacterSheet.fromJson(arr.getJSONObject(i)));
            }
        } catch (JSONException ignored) {
        }
    }

    private void persistCurrentCharacter() {
        if (currentCharacter == null) return;
        int foundIdx = -1;
        for (int i = 0; i < savedCharacters.size(); i++) {
            if (savedCharacters.get(i).id.equals(currentCharacter.id)) {
                foundIdx = i;
                break;
            }
        }
        if (foundIdx >= 0) savedCharacters.set(foundIdx, currentCharacter);
        else savedCharacters.add(currentCharacter);

        JSONArray arr = new JSONArray();
        for (CharacterSheet c : savedCharacters) {
            arr.put(c.toJson());
        }
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putString(KEY_SAVED_CHARS, arr.toString())
            .putString(KEY_ACTIVE_ID, currentCharacter.id)
            .apply();
    }

    private void refreshSpinnerEntries() {
        List<String> labels = new ArrayList<>();
        int selectedIndex = 0;
        for (int i = 0; i < savedCharacters.size(); i++) {
            CharacterSheet c = savedCharacters.get(i);
            labels.add(c.name + " (Niv. " + c.level + ")");
            if (currentCharacter != null && c.id.equals(currentCharacter.id)) {
                selectedIndex = i;
            }
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels);
        spinnerCharacters.setAdapter(adapter);
        if (!labels.isEmpty()) {
            spinnerCharacters.setSelection(selectedIndex, false);
        }
    }

    // 1. ESY ALLAH LEKALBAR (Esy Allah Lekalbar.pdf)
    private CharacterSheet createEsyPreset() {
        CharacterSheet c = createBlankPreset();
        c.id = "pdf_esy_lekalbar";
        c.name = "Esy Allah Lekalbar";
        c.clazz = "Thanatomancer Artificer";
        c.subclass = "Thanatomancer";
        c.level = 3;
        c.background = "Criminel (Tueur à gages)";
        c.playerName = "";
        c.race = "Lié à l'ombre";
        c.alignment = "Chaotique mauvais";
        c.xp = "882";

        c.abilities.put("str", 8);
        c.abilities.put("dex", 14);
        c.abilities.put("con", 16);
        c.abilities.put("int", 16);
        c.abilities.put("wis", 12);
        c.abilities.put("cha", 10);

        c.saveProfs.put("str", false);
        c.saveProfs.put("dex", false);
        c.saveProfs.put("con", true);
        c.saveProfs.put("int", true);
        c.saveProfs.put("wis", false);
        c.saveProfs.put("cha", false);

        c.skillProfs.put("arcana", 1);
        c.skillProfs.put("stealth", 1);
        c.skillProfs.put("investigation", 1);
        c.skillProfs.put("nature", 1);
        c.skillProfs.put("religion", 1);

        c.ac = 18;
        c.speed = "9 m";
        c.hpMax = 41;
        c.hpCurrent = 41;
        c.hpTemp = 0;
        c.hitDiceTotal = "3d8";
        c.hitDiceCurrent = "3";

        c.coins.put("cp", 100);
        c.coins.put("sp", 45);
        c.coins.put("ep", 0);
        c.coins.put("gp", 95);
        c.coins.put("pp", 0);

        c.attacks.add(new AttackItem("Trait de feu", "+4", "1d10 feu"));
        c.attacks.add(new AttackItem("Scalpel", "+4", "1d4+2 perforant"));
        c.attacks.add(new AttackItem("Catapulte", "DC12", "3d8 contondant"));
        c.attacks.add(new AttackItem("Arbalète légère", "+4", "1d8+2 perforant"));
        c.attacks.add(new AttackItem("Dague +1", "+5", "1d4+3"));

        c.equipment.add(new EquipmentItem("Sac à dos", 1));
        c.equipment.add(new EquipmentItem("Kit d'empoisonneur", 1));
        c.equipment.add(new EquipmentItem("Thieves' Tools", 1));
        c.equipment.add(new EquipmentItem("Tinker's Tools", 1));
        c.equipment.add(new EquipmentItem("Alchemist's Supplies", 1));
        c.equipment.add(new EquipmentItem("Torche", 10));
        c.equipment.add(new EquipmentItem("Scalpel", 2));
        c.equipment.add(new EquipmentItem("Vêtements communs sombres avec une capuche", 1));
        c.equipment.add(new EquipmentItem("Carreaux d'arbalète", 180));
        c.equipment.add(new EquipmentItem("Rations", 11));
        c.equipment.add(new EquipmentItem("Boîte d'allume-feu", 1));
        c.equipment.add(new EquipmentItem("Bouclier", 1));
        c.equipment.add(new EquipmentItem("Arbalète légère", 6));
        c.equipment.add(new EquipmentItem("Armure d'écailles", 1));
        c.equipment.add(new EquipmentItem("Corde en chanvre (15 m)", 1));
        c.equipment.add(new EquipmentItem("Fiole", 3));
        c.equipment.add(new EquipmentItem("Gourde", 1));
        c.equipment.add(new EquipmentItem("Cruche alchimique", 1));
        c.equipment.add(new EquipmentItem("Sac sans fond", 1));
        c.equipment.add(new EquipmentItem("Cimeterres", 4));
        c.equipment.add(new EquipmentItem("Armure de cuir cloutée", 1));
        c.equipment.add(new EquipmentItem("Lance", 12));
        c.equipment.add(new EquipmentItem("Épée courte", 6));
        c.equipment.add(new EquipmentItem("Épée longue", 4));
        c.equipment.add(new EquipmentItem("Dague +1", 1));

        c.proficiencies = "OUTIL : Alchemist's Supplies, Thieves' Tools, Tinker's Tools\n"
            + "ARMURE : Armures légères, Armures intermédiaires, Boucliers\n"
            + "ARME : Simple weapons";

        c.traits = "« Une mort propre exige la même précision qu'une greffe réussie. »";
        c.ideals = "Pragmatisme. « La morale est un luxe de ceux qui ont encore un cœur qui bat. L'efficacité et le contrat sont les seules vraies lois. »";
        c.bonds = "Le Maître de l'Ombre. « Je retrouverai ceux qui m'ont transformé. Que ce soit pour les remercier ou pour disséquer leurs créations. »";
        c.flaws = "Perfectionnisme Macabre. « Je refuse de laisser un corps rare intact sur un champ de bataille s'il contient des composants d'exception, même si cela me ralentit ou choque mes soi-disant alliés. »";
        c.appearance = "Lié à l'ombre vêtu de vêtements communs sombres avec une capuche et d'une armure d'écailles, portant scalpels et dague +1.";
        c.backstory = "Thanatomancer Artificer niveau 3, ancien tueur à gages lié à l'ombre. Points Mortis : 2 (DD 12). Imprégnations : Sac sans fond, Baguette des secrets, Baguette de détection de la magie, Cruche alchimique.";

        c.features.add(new FeatureItem("Voile d'ombre", "Lié à l'ombre", "En lumière faible ou obscurité, action bonus pour devenir invisible jusqu'à attaque, sort ou lumière vive (1/repos long)."));
        c.features.add(new FeatureItem("Fantôme dans la machine", "Lié à l'ombre", "Maîtrise de la compétence Discrétion."));
        c.features.add(new FeatureItem("Amélioration mécanique", "Lié à l'ombre", "Options : Robustesse améliorée (+1 PV/niv), Force augmentée (+2 FOR), Mobilité améliorée (+1,50 m vitesse, +1 DEX), Sens étendus (vision dans le noir 18 m, ténèbres magiques 3 m)."));
        c.features.add(new FeatureItem("Accointances avec la pègre", "Criminel", "Contact fiable servant d'agent de liaison avec un réseau criminel pour envoyer/recevoir des messages."));
        c.features.add(new FeatureItem("Wraith's Reflex (1 Mortis, réaction)", "Thanatomancer", "Quand touché en mêlée par un attaquant visible, réaction + 1 Mortis : téléportation de 4,50 m sans attaque d'opportunité."));
        c.features.add(new FeatureItem("Artificiel vivant", "Artificier", "Avantage JDS poison, résistance poison, immunité maladies, pas besoin de manger/boire/respirer, repos long en 4h éveillé."));
        c.features.add(new FeatureItem("Veil Techniques (Mortis)", "Thanatomancer", "Points Mortis : 2 max (+1/niv Thanatomancer dès niv. 3), récupérés au repos long, 1/tour, DD de sort (12)."));
        c.features.add(new FeatureItem("Bricolage magique", "Artificier", "Action sur un objet TP non magique : lumière, message (6 s), odeur/son (3 m) ou effet visuel/texte (25 mots). Max objets = mod. INT."));
        c.features.add(new FeatureItem("Corrupting Essence (1 Mortis)", "Thanatomancer", "Sur touche arme ou sort monocible : +3 dégâts nécrotiques (mod. INT) et +2 dégâts nécrotiques (bonus maîtrise) au prochain dégât avant la fin du prochain tour."));
        c.features.add(new FeatureItem("Précision du prédateur", "Espèce/Trait", "1/tour contre créature surprise ou n'ayant pas encore agi au round 1 : +mod. DEX + bonus maîtrise dégâts nécrotiques et pas de réactions."));

        c.spellcastingClass = "Thanatomancer Artificer";
        c.spellAbility = "int";
        c.spells.add(new SpellItem(0, "Réparation", "Transmutation", "1 min • Contact • VSM • Répare fissure/déchirure <= 30 cm."));
        c.spells.add(new SpellItem(0, "Malcorith's Grim Gaze", "Divination", "1 min • VS • JDS Sag DD 12 : pensées ou état émotionnel + avantage prochain test/attaque."));
        c.spells.add(new SpellItem(0, "Trait de feu", "Évocation", "1 action • 36 m • VS • Attaque sort : 1d10 feu."));
        c.spells.add(new SpellItem(0, "Toll the Dead", "Nécromancie", "18 m • VS • JDS Sag DD 12 : 1d8 nécrotique (ou 1d12 si cible blessée)."));
        c.spells.add(new SpellItem(0, "Soul Scythe", "Nécromancie", "1 action • 9 m • VS • JDS Cha DD 12 : 1d8 nécrotique et -3 m vitesse."));
        c.spells.add(new SpellItem(1, "Identification", "Divination", "1 min • Contact • VSM • Révèle propriétés magiques, charges, lien et sorts actifs."));
        c.spells.add(new SpellItem(1, "Catapulte", "Transmutation", "1 action • 60 ft • S • Objet 500 g à 2,5 kg lancé sur 27 m : 3d8 contondant."));
        c.spells.add(new SpellItem(1, "Alarme", "Abjuration", "1 min • 9 m • VSM • 8 h • Alerte mentale (1,5 km) ou audible (18 m)."));
        c.spells.add(new SpellItem(1, "Graisse", "Conjuration", "1 action • 60 ft • VSM • 1 min • Zone 3x3 m terrain difficile + JDS Dex ou à terre."));
        c.spells.add(new SpellItem(1, "False Life", "Nécromancie", "1 action • VSM • 1 h • +1d4+4 PV temporaires."));
        c.spells.add(new SpellItem(1, "Inflict Wounds", "Nécromancie", "1 action • VS • Attaque mêlée sort (+4) : 3d10 nécrotiques."));

        return c;
    }

    // 2. ZURVEK VOIDCARVE (test.pdf)
    private CharacterSheet createZurvekPreset() {
        CharacterSheet c = createBlankPreset();
        c.id = "pdf_zurvek_voidcarve";
        c.name = "Zurvek Voidcarve (copy)";
        c.clazz = "Pugiliste";
        c.subclass = "";
        c.level = 3;
        c.background = "Chasseur de primes urbain";
        c.playerName = "";
        c.race = "Greffé";
        c.alignment = "Neutre";
        c.xp = "882";

        c.abilities.put("str", 16);
        c.abilities.put("dex", 12);
        c.abilities.put("con", 16);
        c.abilities.put("int", 10);
        c.abilities.put("wis", 10);
        c.abilities.put("cha", 8);

        c.saveProfs.put("str", true);
        c.saveProfs.put("dex", false);
        c.saveProfs.put("con", true);
        c.saveProfs.put("int", false);
        c.saveProfs.put("wis", false);
        c.saveProfs.put("cha", false);

        c.skillProfs.put("athletics", 1);
        c.skillProfs.put("insight", 2);

        c.ac = 16;
        c.speed = "9 m";
        c.hpMax = 28;
        c.hpCurrent = 28;
        c.hpTemp = 0;
        c.hitDiceTotal = "3d8";
        c.hitDiceCurrent = "3";

        c.coins.put("cp", 100);
        c.coins.put("sp", 94);
        c.coins.put("ep", 44);
        c.coins.put("gp", 47);
        c.coins.put("pp", 0);

        c.attacks.add(new AttackItem("Frappe à main nue", "+5", "1d6+3 contondant"));
        c.attacks.add(new AttackItem("Queue de scorpion", "+5", "1d4 perforant + poison"));
        c.attacks.add(new AttackItem("Enchaînement", "+5", "1d6+3 contondant"));

        c.equipment.add(new EquipmentItem("Armure de cuir", 1));
        c.equipment.add(new EquipmentItem("Outils de forgeron", 1));
        c.equipment.add(new EquipmentItem("Sac de couchage", 1));
        c.equipment.add(new EquipmentItem("Torches", 10));
        c.equipment.add(new EquipmentItem("Outre d'eau", 1));
        c.equipment.add(new EquipmentItem("Boîte à amadou", 1));
        c.equipment.add(new EquipmentItem("Vêtements de chasseur de primes", 1));
        c.equipment.add(new EquipmentItem("Bandages de combat", 1));
        c.equipment.add(new EquipmentItem("Ration", 10));
        c.equipment.add(new EquipmentItem("Gamelle", 1));
        c.equipment.add(new EquipmentItem("Corde de chanvres (15 m)", 1));
        c.equipment.add(new EquipmentItem("Sac à dos", 1));
        c.equipment.add(new EquipmentItem("Potion de soin", 0));

        c.proficiencies = "OUTIL : Cornemuse, Smith's Tools, Trousse de déguisement, Échecs draconiques\n"
            + "LANGUE : Commun, Orc\n"
            + "ARMURE : Armures légères\n"
            + "ARME : Arbalète de poing, Armes courantes, Armes improvisées, Fouet";

        c.traits = "« Je résous la plupart de mes problèmes en frappant très fort dessus. Si ça ne marche pas, c'est juste que je n'ai pas frappé assez fort. »";
        c.ideals = "Loyauté envers la meute. « La vraie force ne se mesure pas à ce que l'on peut détruire, mais à ceux que l'on est capable de garder en vie. »";
        c.bonds = "Les compagnons d'armes. « Mes alliés sont ma seule vraie famille; je raserais une ville entière si l'un d'eux était en danger. »";
        c.flaws = "Impulsivité brutale. « La réflexion m'est étrangère: face à un choix, une énigme ou une insulte, mon premier réflexe est toujours la violence. »";
        c.appearance = "Posture imposante et voûtée vers l'avant, épaules larges, torse nu balaffré de cicatrices, bandages de combat autour des mains et poignets, pantalon de toile renforcée.";
        c.backstory = "Greffé Pugiliste niveau 3, chasseur de primes urbain jovial hors combat mais féroce dès l'affrontement.";

        c.features.add(new FeatureItem("Résilience cousue dans la chair", "Greffé", "Résistance poison, immunité maladies. Sans armure : CA = 13 + mod. CON (16)."));
        c.features.add(new FeatureItem("Type de créature (Créature artificielle)", "Greffé", "Considéré comme Créature artificielle (Construct) pour les effets ciblant ce type."));
        c.features.add(new FeatureItem("Tête Dure (Iron Chin)", "Pugiliste", "En armure légère ou sans armure sans bouclier : CA = 12 + mod. CON (15 ; 16 via Résilience)."));
        c.features.add(new FeatureItem("Reconstruction adaptative", "Greffé", "Remplace un membre par celui d'une créature de même taille jusqu'à la fin d'un repos long."));
        c.features.add(new FeatureItem("Harmonisation symbiotique", "Greffé", "Détache une greffe magique sans rituel ; max greffes/objets harmonisés réduit de 1 pendant 30 jours."));
        c.features.add(new FeatureItem("Intention masquée", "Greffé", "Maîtrise kit de déguisement + 1 compétence parmi Tromperie, Intuition, Intimidation ou Persuasion."));
        c.features.add(new FeatureItem("Origines disparates", "Greffé", "Queue de scorpion en action bonus à 1,5 m (1d4 perforant + JDS CON ou 1d4 poison ; utilisations = mod. FOR/repos long)."));
        c.features.add(new FeatureItem("Pugilat", "Pugiliste", "Frappes à mains nues / armes de pugiliste : 1d6+3 contondant + frappe/lutte en action bonus."));
        c.features.add(new FeatureItem("Connexion", "Historique", "Contact dans chaque ville pour obtenir des informations sur la pègre, la rue ou la haute société."));
        c.features.add(new FeatureItem("Connaissance des rue", "Pugiliste (Niv. 2)", "Faire la fête/s'entraîner compte comme activité légère ; après 8h de fête en ville, ne s'y perd plus."));
        c.features.add(new FeatureItem("Amoché mais debout", "Pugiliste", "Si dégâts réduisent sous la moitié des PV max : PV temp = niveau + mod. CON et récupère les points Cran (1/repos court ou long)."));

        c.spellcastingClass = "";
        c.spellAbility = "none";
        return c;
    }

    // 3. MAELOR (Maelor_fiche_perso.pdf)
    private CharacterSheet createMaelorPreset() {
        CharacterSheet c = createBlankPreset();
        c.id = "pdf_maelor_relique";
        c.name = "Maelor";
        c.clazz = "Domaine de la Relique vivante";
        c.subclass = "Domaine de la Relique vivante";
        c.level = 3;
        c.background = "Sage (Bibliothécaire)";
        c.playerName = "";
        c.race = "Éthérien Lumineux";
        c.alignment = "Loyal bon";
        c.xp = "882";

        c.abilities.put("str", 8);
        c.abilities.put("dex", 8);
        c.abilities.put("con", 14);
        c.abilities.put("int", 14);
        c.abilities.put("wis", 16);
        c.abilities.put("cha", 14);

        c.saveProfs.put("str", false);
        c.saveProfs.put("dex", false);
        c.saveProfs.put("con", true);
        c.saveProfs.put("int", false);
        c.saveProfs.put("wis", true);
        c.saveProfs.put("cha", true);

        c.skillProfs.put("arcana", 1);
        c.skillProfs.put("history", 1);
        c.skillProfs.put("insight", 1);
        c.skillProfs.put("medicine", 1);
        c.skillProfs.put("perception", 1);
        c.skillProfs.put("religion", 1);

        c.ac = 15;
        c.speed = "9 m";
        c.hpMax = 20;
        c.hpCurrent = 20;
        c.hpTemp = 0;
        c.hitDiceTotal = "3d8";
        c.hitDiceCurrent = "3";

        c.coins.put("cp", 100);
        c.coins.put("sp", 44);
        c.coins.put("ep", 37);
        c.coins.put("gp", 13);
        c.coins.put("pp", 0);

        c.attacks.add(new AttackItem("Blessure", "+5", "3d10 nécrotique"));
        c.attacks.add(new AttackItem("Flamme sacrée", "DC13", "1d8 radiant"));
        c.attacks.add(new AttackItem("Trait de décomposition", "DC13", "1d8 nécrotique"));
        c.attacks.add(new AttackItem("Soins", "+5", "1d8+3 soins"));
        c.attacks.add(new AttackItem("Éclair traçant", "+5", "4d6 radiant"));
        c.attacks.add(new AttackItem("Flamme lugubre", "+5", "2d8 nécrotique"));
        c.attacks.add(new AttackItem("Prayer of Healing", "+5", "2d8+3 Healing"));
        c.attacks.add(new AttackItem("Mot de guérison", "+5", "1d4+3 soins"));
        c.attacks.add(new AttackItem("Masse d'armes", "+3", "1d6+1 contondant"));
        c.attacks.add(new AttackItem("Dague", "+3", "1d4+1 perforant"));
        c.attacks.add(new AttackItem("Arbalète légère", "+3", "1d8+1"));

        c.equipment.add(new EquipmentItem("Petit couteau", 1));
        c.equipment.add(new EquipmentItem("Boîte d'allume-feu", 1));
        c.equipment.add(new EquipmentItem("Dague", 1));
        c.equipment.add(new EquipmentItem("Habits de cérémonie", 1));
        c.equipment.add(new EquipmentItem("Gourde", 1));
        c.equipment.add(new EquipmentItem("Carreaux", 20));
        c.equipment.add(new EquipmentItem("Encensoir", 1));
        c.equipment.add(new EquipmentItem("Sac d'ecclésiastique", 1));
        c.equipment.add(new EquipmentItem("Bouteille d'encre noire", 1));
        c.equipment.add(new EquipmentItem("Symbole sacré", 1));
        c.equipment.add(new EquipmentItem("Plume d'écriture", 1));
        c.equipment.add(new EquipmentItem("Lettre d'un collègue mort", 1));
        c.equipment.add(new EquipmentItem("Bouclier", 1));
        c.equipment.add(new EquipmentItem("Couverture", 1));
        c.equipment.add(new EquipmentItem("Boîte pour l'aumône", 1));
        c.equipment.add(new EquipmentItem("Bâtonnet d'encens", 2));
        c.equipment.add(new EquipmentItem("Vêtements communs", 1));
        c.equipment.add(new EquipmentItem("Armure d'écailles", 1));
        c.equipment.add(new EquipmentItem("Bourse", 1));
        c.equipment.add(new EquipmentItem("Sac à dos", 1));
        c.equipment.add(new EquipmentItem("Rations", 2));
        c.equipment.add(new EquipmentItem("Bougie", 10));
        c.equipment.add(new EquipmentItem("Masse d'armes", 1));
        c.equipment.add(new EquipmentItem("Arbalète légère", 1));

        c.proficiencies = "OUTIL : Matériel de calligraphe, Outils de potier\n"
            + "LANGUE : Commun, Draconique, Elfique, Sylvestre\n"
            + "ARMURE : Armures intermédiaires, Armures légères, Boucliers\n"
            + "ARME : Armes courantes";

        c.traits = "J'ai lu tous les livres des plus grandes bibliothèques du monde, ou du moins je me vante de l'avoir fait. Je suis habitué à aider ceux qui ne sont pas aussi intelligents que moi, et j'explique patiemment tout et n'importe quoi aux autres.";
        c.ideals = "Beauté. Ce qui est beau nous montre au-delà de cela ce qui est vrai (Bon).";
        c.bonds = "J'ai cherché toute ma vie la réponse à une question.";
        c.flaws = "La plupart des gens crient et courent quand ils voient un démon. Moi je m'arrête et je prends des notes sur son anatomie.";
        c.appearance = "Éthérien Lumineux en armure d'écailles et habits de cérémonie, portant symbole sacré, encensoir et plume d'écriture.";
        c.backstory = "Sage bibliothécaire du Domaine de la Relique vivante (niveau 3), cherchant la réponse à la question posée dans la lettre d'un collègue défunt.";

        c.features.add(new FeatureItem("Vision dans le noir", "Éthérien Lumineux", "Vision dans le noir à 36 m (nuances de gris)."));
        c.features.add(new FeatureItem("Ouïe éthérée", "Éthérien Lumineux", "Entend ce qui se passe sur le plan Éthéré dans un rayon de 9 m."));
        c.features.add(new FeatureItem("Résilience lunaire", "Éthérien Lumineux", "Maîtrise Arcanes et avantage JDS contre l'état charmé."));
        c.features.add(new FeatureItem("Rayonnement lunaire", "Éthérien Lumineux (Niv. 3)", "Lance rayon de lune (carac. d'incantation : Charisme) 1/repos long ou via emplacement de sort."));
        c.features.add(new FeatureItem("Réapprovisionnement divin", "Domaine", "Action bonus + Conduit divin : récupère un emplacement dépensé de niveau <= moitié bonus maîtrise arrondi sup. (1/repos long)."));
        c.features.add(new FeatureItem("Héritage sacré", "Domaine", "Maîtrise JDS Constitution + 2 outils d'artisan."));
        c.features.add(new FeatureItem("Conduit divin : vague de pureté", "Domaine", "Action + symbole sacré sur jusqu'à 3 créatures à <= 9 m : met fin à aveuglé, assourdi, paralysé, pétrifié, empoisonné, charmé, maladie ou malédiction."));
        c.features.add(new FeatureItem("Affinité avec l'énergie négative", "Domaine", "Avantage JDS contre les effets de vieillissement."));
        c.features.add(new FeatureItem("Conduit divin : renvoi des morts-vivants", "Clerc", "Action + symbole sacré à <= 9 m : JDS Sagesse ou mort-vivant renvoyé 1 min."));
        c.features.add(new FeatureItem("Chercheur", "Sage", "Sait où/auprès de qui trouver des informations ou connaissances."));
        c.features.add(new FeatureItem("Conduit divin", "Clerc (Niv. 2)", "Récupéré sur repos court ou long ; DD égal au DD de sorts."));
        c.features.add(new FeatureItem("Rituel", "Clerc", "Peut lancer un sort préparé portant l'étiquette rituel en tant que rituel."));
        c.features.add(new FeatureItem("Incarnation divine", "Domaine", "Corps comme symbole sacré/focaliseur et avantage Charisme (Persuasion) avec les dévots."));
        c.features.add(new FeatureItem("Incorporel", "Éthérien Lumineux", "Action : incorporel jusqu'à la fin du tour, traverse créatures et objets (1/repos long)."));

        c.spellcastingClass = "Clerc (Domaine de la Relique vivante)";
        c.spellAbility = "wis";
        c.spells.add(new SpellItem(0, "Thaumaturgie", "Transmutation", "1 action • 9 m • V • Jusqu'à 1 min (3 effets actifs max)."));
        c.spells.add(new SpellItem(0, "Flamme sacrée", "Évocation", "Action • 18 m • VS • JDS Dex : 1d8 radiant (ignore abris)."));
        c.spells.add(new SpellItem(0, "Assistance", "Divination", "1 action • Contact • VS • Concentration 1 min • +1d4 à un test de caractéristique."));
        c.spells.add(new SpellItem(1, "Bénédiction", "Enchantement", "Action • 9 m • VSM • Concentration 1 min • Jusqu'à 3 créatures : +1d4 attaques/sauvegardes."));
        c.spells.add(new SpellItem(1, "Mot de guérison", "Évocation", "Action bonus • 18 m • V • 1d4 + mod. incantation PV."));
        c.spells.add(new SpellItem(1, "Flamme lugubre", "Nécromancie", "1 action • 9 m • VS • Attaque sort : 2d8 + mod. nécrotique (ou soigne 1d8 + mod. mort-vivant consentant)."));
        c.spells.add(new SpellItem(1, "Fléau", "Enchantement", "Action • 9 m • VSM • Concentration 1 min • JDS Cha : -1d4 attaques/sauvegardes."));
        c.spells.add(new SpellItem(1, "Soins", "Évocation", "Action • Contact • VS • 1d8 + mod. incantation PV."));
        c.spells.add(new SpellItem(1, "Cérémonie", "Abjuration", "1 h • Contact • VSM • Expiation, Eau bénite, Passage à l'âge adulte, Dévouement, Rite funéraire ou Mariage."));
        c.spells.add(new SpellItem(1, "Sanctuaire", "Abjuration", "Action bonus • 9 m • VSM • 1 min • JDS Sag pour attaquer/cibler la créature protégée."));
        c.spells.add(new SpellItem(1, "Purify Food and Drink", "Transmutation", "Action • 10 ft • VS • Purifie nourriture/boisson dans un rayon de 5 ft."));
        c.spells.add(new SpellItem(1, "Bouclier de la foi", "Abjuration", "Action bonus • 18 m • VSM • Concentration 10 min • +2 CA."));
        c.spells.add(new SpellItem(1, "Trait de décomposition", "Évocation", "1 action • 36 m • VSM • Concentration 1 min • Attaque sort : 1d8 nécrotique + 1d4/tour, désavantage FOR."));
        c.spells.add(new SpellItem(1, "Detect Evil and Good", "Divination", "1 action • Self • VS • Concentration 10 min • Détecte types de créatures/consécration à 30 ft."));
        c.spells.add(new SpellItem(1, "Détection de la magie", "Divination", "1 action • Personnelle • VS • Concentration 10 min • Détecte magie à 9 m."));
        c.spells.add(new SpellItem(1, "Blessure", "Nécromancie", "Action • Contact • VS • Attaque mêlée sort : 3d10 nécrotique."));
        c.spells.add(new SpellItem(1, "Éclair traçant", "Évocation", "1 action • 120 ft • VS • Attaque sort : 4d6 radiant + avantage prochaine attaque."));
        c.spells.add(new SpellItem(2, "Calm Emotions", "Enchantement", "Action • 60 ft • VS • Concentration 1 min • JDS Cha (sphère 20 ft) : supprime charmé/effrayé ou rend indifférent."));
        c.spells.add(new SpellItem(2, "Silence", "Illusion", "1 action • 120 ft • VS • Concentration 10 min • Sphère 20 ft sans son ni composantes verbales."));
        c.spells.add(new SpellItem(2, "Hold Person", "Enchantement", "1 action • 60 ft • VSM • Concentration 1 min • JDS Sag : humanoïde paralysé."));
        c.spells.add(new SpellItem(2, "Prayer of Healing", "Évocation", "10 min • 30 ft • V • Jusqu'à 6 créatures récupèrent 2d8 + mod. incantation PV."));

        return c;
    }

    private CharacterSheet createBlankPreset() {
        return new CharacterSheet("char_" + System.currentTimeMillis());
    }

    private int getProficiencyBonus(int level) {
        return (clamp(level, 1, 20) - 1) / 4 + 2;
    }

    private int getAbilityMod(int score) {
        return (int) Math.floor((score - 10) / 2.0);
    }

    private String formatSigned(int n) {
        return n >= 0 ? "+" + n : String.valueOf(n);
    }

    private int parseIntOr(String s, int def) {
        if (s == null || s.trim().isEmpty()) return def;
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private int clamp(int val, int min, int max) {
        return Math.max(min, Math.min(max, val));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private TextView buildSectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#F87171"));
        tv.setTextSize(12);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(dp(4), dp(14), dp(4), dp(4));
        return tv;
    }

    private LinearLayout createCardContainer(String bgHex, String borderHex) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(bgHex));
        gd.setStroke(dp(1), Color.parseColor(borderHex));
        gd.setCornerRadius(dp(10));
        box.setBackground(gd);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        lp.bottomMargin = dp(4);
        box.setLayoutParams(lp);
        return box;
    }

    private EditText addLabeledEdit(LinearLayout parent, String hint, int inputType, java.util.function.Consumer<String> onChanged) {
        TextView lbl = new TextView(this);
        lbl.setText(hint);
        lbl.setTextSize(10);
        lbl.setTextColor(Color.parseColor("#52525B"));
        lbl.setPadding(0, dp(4), 0, 0);
        parent.addView(lbl);

        EditText ed = new EditText(this);
        ed.setHint(hint);
        ed.setInputType(inputType);
        ed.setTextColor(Color.parseColor("#18181B"));
        ed.setTextSize(14);
        ed.addTextChangedListener(new SimpleWatcher(s -> {
            if (!isBindingUI) onChanged.accept(s);
        }));
        parent.addView(ed);
        return ed;
    }

    private Button createActionButton(String label, String bgHex, int textColor) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setTextSize(12);
        btn.setTextColor(textColor);
        btn.setBackgroundColor(Color.parseColor(bgHex));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(3), dp(3), dp(3), dp(3));
        btn.setLayoutParams(lp);
        return btn;
    }

    private Button createGridButton(String label, String bgHex, View.OnClickListener listener) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setTextSize(11);
        btn.setTextColor(Color.WHITE);
        btn.setBackgroundColor(Color.parseColor(bgHex));
        btn.setOnClickListener(listener);
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        lp.width = 0;
        lp.setMargins(dp(3), dp(3), dp(3), dp(3));
        btn.setLayoutParams(lp);
        return btn;
    }

    private static class SimpleWatcher implements TextWatcher {
        private final java.util.function.Consumer<String> callback;

        SimpleWatcher(java.util.function.Consumer<String> callback) {
            this.callback = callback;
        }

        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
            callback.accept(s.toString());
        }

        @Override
        public void afterTextChanged(Editable s) {
        }
    }

    private static class ClassMeta {
        final String hitDie;
        final List<String> saves;
        final String spellAbility;
        final String casterType;

        ClassMeta(String hitDie, List<String> saves, String spellAbility, String casterType) {
            this.hitDie = hitDie;
            this.saves = saves;
            this.spellAbility = spellAbility;
            this.casterType = casterType;
        }
    }

    private static class AttackItem {
        String name, bonus, damage;

        AttackItem(String name, String bonus, String damage) {
            this.name = name;
            this.bonus = bonus;
            this.damage = damage;
        }
    }

    private static class EquipmentItem {
        String name;
        int qty;

        EquipmentItem(String name, int qty) {
            this.name = name;
            this.qty = qty;
        }
    }

    private static class FeatureItem {
        String name, source, desc;

        FeatureItem(String name, String source, String desc) {
            this.name = name;
            this.source = source;
            this.desc = desc;
        }
    }

    private static class SpellItem {
        int level;
        String name, school, notes;

        SpellItem(int level, String name, String school, String notes) {
            this.level = level;
            this.name = name;
            this.school = school;
            this.notes = notes;
        }
    }

    private static class CharacterSheet {
        String id;
        String name = "Nouveau Personnage";
        String clazz = "Guerrier";
        String subclass = "";
        int level = 1;
        String background = "";
        String playerName = "";
        String race = "";
        String alignment = "";
        String xp = "0";
        final Map<String, Integer> abilities = new HashMap<>();
        final Map<String, Boolean> saveProfs = new HashMap<>();
        final Map<String, Integer> skillProfs = new HashMap<>();
        int ac = 10;
        String speed = "9 m";
        int hpMax = 10;
        int hpCurrent = 10;
        int hpTemp = 0;
        String hitDiceTotal = "1d10";
        String hitDiceCurrent = "1";
        final boolean[] deathSuccess = new boolean[3];
        final boolean[] deathFail = new boolean[3];
        final Map<String, Integer> coins = new HashMap<>();
        final List<AttackItem> attacks = new ArrayList<>();
        final List<EquipmentItem> equipment = new ArrayList<>();
        String proficiencies = "";
        String traits = "", ideals = "", bonds = "", flaws = "", appearance = "", backstory = "";
        final List<FeatureItem> features = new ArrayList<>();
        String spellcastingClass = "";
        String spellAbility = "none";
        final List<SpellItem> spells = new ArrayList<>();

        CharacterSheet(String id) {
            this.id = id;
            for (String k : ABILITY_KEYS) {
                abilities.put(k, 10);
                saveProfs.put(k, false);
            }
            saveProfs.put("str", true);
            saveProfs.put("con", true);
            for (String c : Arrays.asList("cp", "sp", "ep", "gp", "pp")) {
                coins.put(c, 0);
            }
        }

        int getAbility(String key) {
            Integer v = abilities.get(key);
            return v != null ? v : 10;
        }

        void setAbility(String key, int val) {
            abilities.put(key, val);
        }

        int getSkillRank(String key) {
            Integer v = skillProfs.get(key);
            return v != null ? v : 0;
        }

        JSONObject toJson() {
            JSONObject obj = new JSONObject();
            try {
                obj.put("id", id);
                obj.put("name", name);
                obj.put("class", clazz);
                obj.put("subclass", subclass);
                obj.put("level", level);
                obj.put("background", background);
                obj.put("playerName", playerName);
                obj.put("race", race);
                obj.put("alignment", alignment);
                obj.put("xp", xp);
                obj.put("abilities", new JSONObject(abilities));
                obj.put("saveProfs", new JSONObject(saveProfs));
                obj.put("skillProfs", new JSONObject(skillProfs));
                obj.put("ac", ac);
                obj.put("speed", speed);
                obj.put("hp", new JSONObject().put("max", hpMax).put("current", hpCurrent).put("temp", hpTemp));
                obj.put("hitDiceTotal", hitDiceTotal);
                obj.put("hitDiceCurrent", hitDiceCurrent);
                obj.put("coins", new JSONObject(coins));
                obj.put("proficiencies", proficiencies);
                obj.put("rp", new JSONObject()
                    .put("traits", traits).put("ideals", ideals).put("bonds", bonds).put("flaws", flaws));
                obj.put("appearance", appearance);
                obj.put("backstory", backstory);
                obj.put("spellcastingClass", spellcastingClass);
                obj.put("spellAbility", spellAbility);

                JSONArray atkArr = new JSONArray();
                for (AttackItem a : attacks) {
                    atkArr.put(new JSONObject().put("name", a.name).put("bonus", a.bonus).put("damage", a.damage));
                }
                obj.put("attacks", atkArr);

                JSONArray eqArr = new JSONArray();
                for (EquipmentItem e : equipment) {
                    eqArr.put(new JSONObject().put("name", e.name).put("qty", e.qty));
                }
                obj.put("equipment", eqArr);

                JSONArray featArr = new JSONArray();
                for (FeatureItem f : features) {
                    featArr.put(new JSONObject().put("name", f.name).put("source", f.source).put("desc", f.desc));
                }
                obj.put("features", featArr);

                JSONArray spArr = new JSONArray();
                for (SpellItem s : spells) {
                    spArr.put(new JSONObject().put("level", s.level).put("name", s.name).put("school", s.school).put("notes", s.notes));
                }
                obj.put("spells", spArr);
            } catch (JSONException ignored) {
            }
            return obj;
        }

        static CharacterSheet fromJson(JSONObject obj) {
            CharacterSheet c = new CharacterSheet(obj.optString("id", "char_" + System.currentTimeMillis()));
            c.name = obj.optString("name", "Personnage");
            c.clazz = obj.optString("class", "Guerrier");
            c.subclass = obj.optString("subclass", "");
            c.level = obj.optInt("level", 1);
            c.background = obj.optString("background", "");
            c.playerName = obj.optString("playerName", "");
            c.race = obj.optString("race", "");
            c.alignment = obj.optString("alignment", "");
            c.xp = obj.optString("xp", "0");
            c.ac = obj.optInt("ac", 10);
            c.speed = obj.optString("speed", "9 m");
            c.hitDiceTotal = obj.optString("hitDiceTotal", "1d10");
            c.hitDiceCurrent = obj.optString("hitDiceCurrent", "1");
            c.proficiencies = obj.optString("proficiencies", "");
            c.appearance = obj.optString("appearance", "");
            c.backstory = obj.optString("backstory", "");
            c.spellcastingClass = obj.optString("spellcastingClass", "");
            c.spellAbility = obj.optString("spellAbility", "none");

            JSONObject hpObj = obj.optJSONObject("hp");
            if (hpObj != null) {
                c.hpMax = hpObj.optInt("max", 10);
                c.hpCurrent = hpObj.optInt("current", 10);
                c.hpTemp = hpObj.optInt("temp", 0);
            }

            JSONObject abObj = obj.optJSONObject("abilities");
            if (abObj != null) {
                for (String k : ABILITY_KEYS) c.abilities.put(k, abObj.optInt(k, 10));
            }

            JSONObject spObj = obj.optJSONObject("saveProfs");
            if (spObj != null) {
                for (String k : ABILITY_KEYS) c.saveProfs.put(k, spObj.optBoolean(k, false));
            }

            JSONObject skObj = obj.optJSONObject("skillProfs");
            if (skObj != null) {
                for (String[] sk : SKILLS_META) c.skillProfs.put(sk[0], skObj.optInt(sk[0], 0));
            }

            JSONObject rpObj = obj.optJSONObject("rp");
            if (rpObj != null) {
                c.traits = rpObj.optString("traits", "");
                c.ideals = rpObj.optString("ideals", "");
                c.bonds = rpObj.optString("bonds", "");
                c.flaws = rpObj.optString("flaws", "");
            }

            JSONArray atkArr = obj.optJSONArray("attacks");
            if (atkArr != null) {
                for (int i = 0; i < atkArr.length(); i++) {
                    JSONObject a = atkArr.optJSONObject(i);
                    if (a != null) c.attacks.add(new AttackItem(a.optString("name", ""), a.optString("bonus", "+0"), a.optString("damage", "")));
                }
            }

            JSONArray eqArr = obj.optJSONArray("equipment");
            if (eqArr != null) {
                for (int i = 0; i < eqArr.length(); i++) {
                    JSONObject e = eqArr.optJSONObject(i);
                    if (e != null) c.equipment.add(new EquipmentItem(e.optString("name", ""), e.optInt("qty", 1)));
                }
            }

            JSONArray featArr = obj.optJSONArray("features");
            if (featArr != null) {
                for (int i = 0; i < featArr.length(); i++) {
                    JSONObject f = featArr.optJSONObject(i);
                    if (f != null) c.features.add(new FeatureItem(f.optString("name", ""), f.optString("source", ""), f.optString("desc", "")));
                }
            }

            JSONArray spellsArr = obj.optJSONArray("spells");
            if (spellsArr != null) {
                for (int i = 0; i < spellsArr.length(); i++) {
                    JSONObject s = spellsArr.optJSONObject(i);
                    if (s != null) c.spells.add(new SpellItem(s.optInt("level", 1), s.optString("name", ""), s.optString("school", ""), s.optString("notes", "")));
                }
            }
            return c;
        }
    }
}
