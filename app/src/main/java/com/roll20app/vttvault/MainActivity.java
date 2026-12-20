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
import android.view.View;
import android.view.ViewGroup;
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

import org.json.JSONException;
import org.json.JSONObject;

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

    static final String PREFS_NAME = "vtt_vault_native_prefs";
    static final String KEY_CHARS = "saved_characters_v2";
    static final String KEY_ACTIVE = "active_character_id_v2";
    static final String[] SPELL_ABILITIES = {"none", "int", "wis", "cha"};

    final List<CharacterSheet> savedCharacters = new ArrayList<>();
    CharacterSheet currentCharacter;
    OnlineCompendiumSync.CompendiumBundle compendiumBundle;
    boolean isEditMode = true;
    String activeMobileTab = "stats";
    boolean isBindingUI = false;
    /** Annulation des modifications de PV (mémoire seule, réinitialisée à chaque fiche). */
    final HpHistory hpHistory = new HpHistory();

    final ExecutorService backgroundExecutor = Executors.newSingleThreadExecutor();
    final Handler mainHandler = new Handler(Looper.getMainLooper());

    DiceTrayDialog diceTray;
    ActivityResultLauncher<Intent> importLauncher;
    ActivityResultLauncher<Intent> exportLauncher;

    Spinner spinnerCharacters;
    Button btnEditMode;
    Button btnInspiration;
    TextView tvTierBadge;
    TextView tvProfBox;
    TextView tvPassivePerception;
    TextView tvInitiative;
    TextView tvXpNext;
    ProgressBar xpProgressBar;
    TextView tvSpellDc;
    TextView tvSpellAtk;

    EditText etName, etClass, etSubclass, etLevel, etBackground, etPlayerName, etRace, etAlignment, etXp;
    EditText etProficiencies, etAc, etSpeed, etHpMax, etHpCurrent, etHpTemp, etHitDiceTotal, etHitDiceCurrent;
    EditText etTraits, etIdeals, etBonds, etFlaws, etAppearance, etBackstory, etSpellClass;
    Spinner spinnerSpellAbility;

    Button btnAddAttack, btnAddEquipment, btnAddFeature, btnAddSpell;

    final Map<String, EditText> abilityInputs = new HashMap<>();
    final Map<String, TextView> abilityModOvals = new HashMap<>();
    final Map<String, CheckBox> saveCheckboxes = new HashMap<>();
    final Map<String, TextView> saveTotals = new HashMap<>();
    final Map<String, Button> skillRankButtons = new HashMap<>();
    final Map<String, TextView> skillTotals = new HashMap<>();
    final Map<String, EditText> coinInputs = new HashMap<>();
    final CheckBox[] deathSuccessBoxes = new CheckBox[3];
    final CheckBox[] deathFailBoxes = new CheckBox[3];
    final EditText[] slotUsedInputs = new EditText[9];
    final EditText[] slotMaxInputs = new EditText[9];

    LinearLayout sheetContainer;
    /** JSON des fiches illisible au démarrage (conservé pour la restauration), sinon null. */
    String corruptedSheetsRaw = null;
    int skippedSheetEntries = 0;

    ScrollView playerScrollView;
    LinearLayout sectionStats;
    LinearLayout sectionCombat;
    LinearLayout sectionTraits;
    LinearLayout sectionSpells;
    CompendiumTabView sectionCompendium;
    /** Options d'affichage (anti-surcharge). */
    UiOptions uiOptions = new UiOptions();
    /** Contrôleurs par zone (code extrait de l'activité). */
    final SpellsTabController spellsTab = new SpellsTabController(this);
    final SummaryController summary = new SummaryController(this);
    /** Mode Combat / HUD minimal (onglet « hud » de la Fiche). */
    final CombatHudController hud = new CombatHudController(this);
    PlayMode playMode = PlayMode.STANDARD;
    final NavigationController nav = new NavigationController(this);
    final CombatTabController combatTab = new CombatTabController(this);
    final SheetFileController sheetFiles = new SheetFileController(this);
    final HeaderController header = new HeaderController(this);
    final BioTabController bioTab = new BioTabController(this);
    final StatsTabController statsTab = new StatsTabController(this);
    View purseRow;
    final Map<String, View> coinCells = new HashMap<>();
    final Map<String, View> headerActionButtons = new HashMap<>();
    /** Barre de raccourcis de l'en-tête (masquable). */
    View headerActionBar;
    /** Bloc nom / classe / XP : onglet Stats seulement (sauf option), le sélecteur affiche déjà nom et niveau. */
    View identityBlock;
    static final String KEY_EDIT_MODE = "edit_mode";
    static final String KEY_DELETED_PRESETS = "deleted_presets";

    @Override
    protected void attachBaseContext(android.content.Context newBase) {
        // Thème (Sombre / Clair / Système) : ressources values-night via AppCompat, avant la création.
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(ThemeMode.load(newBase).nightMode);
        // Profil d'affichage (Compact / Confort / Texte agrandi) : échelle de texte.
        super.attachBaseContext(DisplayProfile.load(newBase).wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Palette de l'UI construite en code, alignée sur la configuration jour / nuit résolue.
        boolean darkTheme = ThemeMode.isNight(getResources().getConfiguration());
        Parchment.apply(darkTheme);
        EdgeToEdge.enable(
                this,
                darkTheme ? SystemBarStyle.dark(Parchment.BG) : SystemBarStyle.light(Parchment.BG, Parchment.INK),
                darkTheme ? SystemBarStyle.dark(Parchment.CARD) : SystemBarStyle.light(Parchment.CARD, Parchment.INK)
        );
        super.onCreate(savedInstanceState);
        AppDiagnostics.startupBegin();
        enableStrictModeInDebug();

        diceTray = new DiceTrayDialog(this);
        setupActivityLaunchers();
        uiOptions = UiOptions.load(this);
        playMode = PlayMode.load(this);
        isEditMode = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(KEY_EDIT_MODE, false); // lecture par défaut (maquette)
        DisplayProfile displayProfile = DisplayProfile.load(this);
        R20UiFactory.minTouchTargetDp = displayProfile.minTouchDp;
        // Décodage JSON des fiches en parallèle de la construction de l'UI (chemin critique raccourci).
        java.util.concurrent.Future<PreloadedSheets> sheetsPreload = null;
        final android.content.Context appCtx = getApplicationContext();
        try {
            sheetsPreload = backgroundExecutor.submit(() -> readSheets(appCtx));
        } catch (java.util.concurrent.RejectedExecutionException ignored) {
            // exécuteur arrêté : lecture synchrone plus bas
        }
        buildRootLayout();
        styleEditModeButton();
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
        PreloadedSheets preloaded = null;
        if (sheetsPreload != null) {
            try {
                preloaded = sheetsPreload.get();
            } catch (Exception e) {
                if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            }
        }
        if (preloaded != null) applyLoadedSheets(preloaded); else loadCharactersFromStorage();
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
        // Options appliquées avant la liaison : les listes (sorts, équipement) ne sont rendues qu'une fois.
        applyUiOptions();
        loadCharacterIntoUI(initial);
        applyEditModeToSheet();
        if (playMode == PlayMode.COMBAT_HUD) activeMobileTab = CombatHudController.TAB;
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

    void setupActivityLaunchers() {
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

    void buildRootLayout() {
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
        int margin = R20UiFactory.dp(this, ResponsiveLayout.sideMarginDp(getResources().getConfiguration().screenWidthDp));
        paperWrapper.setPadding(margin, R20UiFactory.dp(this, 12), margin, 0);
        paperWrapper.addView(nav.buildFicheTabs());

        sheetContainer = R20UiFactory.createR20SheetContainer(this);
        identityBlock = buildIdentityHeaderBlock();
        sheetContainer.addView(identityBlock);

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

        tabContentContainer.addView(nav.buildDiceFab());
        root.addView(tabContentContainer, contentLp);
        root.addView(nav.buildBottomNav());
        setContentView(root);
    }

    View buildTopHeader() {
        return header.buildTopHeader();
    }



    View buildIdentityHeaderBlock() {
        return header.buildIdentityHeaderBlock();
    }


    LinearLayout buildStatsSection() {
        return statsTab.buildStatsSection();
    }

    LinearLayout buildCombatSection() {
        return combatTab.buildCombatSection();
    }

    LinearLayout buildTraitsAndBioSection() {
        return bioTab.buildTraitsAndBioSection();
    }


    LinearLayout buildSpellsSection() {
        return spellsTab.buildSpellsSection();
    }

    CompendiumTabView buildCompendiumSection() {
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
            boolean onHud = CombatHudController.TAB.equals(tab);
            // HUD de combat construit à la première ouverture seulement (démarrage plus léger).
            if (onHud && hud.hudSection == null && sheetContainer != null) {
                sheetContainer.addView(hud.buildHudSection());
                applyEditModeRecursive(hud.hudSection, isEditMode);
            }
            if (hud.hudSection != null) {
                hud.hudSection.setVisibility(onHud ? View.VISIBLE : View.GONE);
                if (onHud) hud.refresh();
            }
            if (identityBlock != null) {
                // Champs d'identité détaillés : en mode édition seulement (la carte du Résumé les affiche).
                boolean everywhere = uiOptions != null && uiOptions.isEnabled(UiOptions.Flag.IDENTITY_ON_ALL_TABS);
                boolean onTab = everywhere ? NavigationController.isFicheTab(tab) : "stats".equals(tab);
                identityBlock.setVisibility(EffectsDialogs.visibleIf(isEditMode && onTab));
            }
            // Carte d'identité du Résumé en lecture ; en édition, les champs la remplacent.
            if (summary.identityCard != null) {
                summary.identityCard.setVisibility(EffectsDialogs.visibleIf(!isEditMode && "stats".equals(tab)));
            }
        }

        nav.updateSelection(tab);
    }

    void loadCharacterIntoUI(CharacterSheet c) {
        isBindingUI = true;
        currentCharacter = c;
        hpHistory.reset(HpHistory.State.of(c));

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
        spellsTab.refreshSlotCells();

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

    void refreshComputedStats() {
        if (currentCharacter == null) return;
        int totalLvl = currentCharacter.getTotalLevel();
        int prof = CharacterSheet.getProficiencyBonus(totalLvl);
        tvProfBox.setText(CharacterSheet.formatSigned(prof));
        tvTierBadge.setText(CharacterSheet.getTierLabel(totalLvl) + " • Maîtrise " + CharacterSheet.formatSigned(prof));
        tvInitiative.setText(CharacterSheet.formatSigned(CharacterSheet.getAbilityMod(currentCharacter.getAbility("dex"))));

        for (String k : CharacterSheet.ABILITY_KEYS) {
            int mod = CharacterSheet.getAbilityMod(currentCharacter.getAbility(k));
            TextView oval = abilityModOvals.get(k);
            if (oval != null) {
                oval.setText(CharacterSheet.formatSigned(mod));
                oval.setTextColor(Parchment.modifierColor(mod));
            }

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
        summary.refresh();
    }

    void updateInspirationButton() {
        boolean active = currentCharacter != null && currentCharacter.inspiration;
        btnInspiration.setBackground(R20UiFactory.roundedBox(
                this,
                active ? Parchment.GOLD_TINT : Parchment.SURFACE,
                active ? Parchment.GOLD_BORDER : Parchment.HINT,
                2,
                999
        ));
        btnInspiration.setTextColor(active ? Parchment.GOLD_INK : Parchment.HINT);
    }

    void updateXpBar() {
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

    void updateHpBar() {
        combatTab.updateHpBar();
        summary.refresh();
    }

    void renderAttacksList() {
        combatTab.renderAttacksList();
    }

    void renderEquipmentList() {
        combatTab.renderEquipmentList();
    }

    void renderFeaturesList() {
        bioTab.renderFeaturesList();
    }

    void renderSpellsList() {
        spellsTab.renderSpellsList();
        summary.refresh();
    }



    void rollCheck(String label, int mod, RulesEngine.RollKind kind, String abilityKey) {
        statsTab.rollCheck(label, mod, kind, abilityKey);
    }


    void refreshStatusBand() {
        combatTab.refreshStatusBand();
        summary.refresh();
    }

    void refreshPactSlots() {
        spellsTab.refreshPactSlots();
    }

    /** Rafraîchit les champs touchés par les actions de partie (repos, dégâts, sorts…) et sauvegarde. */
    // ------------------------------------------------------------------------------------------
    // Ressources de classe, sorts préparés, duplication
    // ------------------------------------------------------------------------------------------


    void renderResources() {
        combatTab.renderResources();
        summary.refresh();
    }

    void refreshPreparedCounter() {
        spellsTab.refreshPreparedCounter();
    }



    void duplicateCurrentCharacter() {
        if (currentCharacter == null) return;
        persistCurrentCharacter();
        CharacterSheet copy = currentCharacter.duplicate("char_" + System.currentTimeMillis());
        loadCharacterIntoUI(copy);
        persistCurrentCharacter();
        Toast.makeText(this, "Fiche dupliquée : " + copy.name, Toast.LENGTH_SHORT).show();
    }

    /** Note l'état vital courant (avant une action de PV) pour que l'annulation y revienne. */
    void markHpBaseline() {
        if (currentCharacter != null) hpHistory.observe(HpHistory.State.of(currentCharacter));
    }

    /** Annule la dernière modification de PV / PV temporaires / jets contre la mort / concentration. */
    void undoLastHpChange() {
        if (currentCharacter == null || !hpHistory.canUndo()) return;
        String label = hpHistory.undoLabel(HpHistory.State.of(currentCharacter));
        HpHistory.State prev = hpHistory.undo();
        if (prev == null) return;
        prev.applyTo(currentCharacter);
        currentCharacter.addLog("Annulation : " + label);
        Toast.makeText(this, "↶ Annulé : " + label, Toast.LENGTH_SHORT).show();
        refreshAfterSession();
    }

    void refreshAfterSession() {
        if (currentCharacter == null) return;
        hpHistory.observe(HpHistory.State.of(currentCharacter));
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
            spellsTab.refreshSlotCells();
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
    void loadCompendiumCacheInBackground() {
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
    void applyBundleOffUiThread(OnlineCompendiumSync.CompendiumBundle bundle) {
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

    void toggleEditMode() {
        isEditMode = !isEditMode;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(KEY_EDIT_MODE, isEditMode).apply();
        styleEditModeButton();
        applyEditModeToSheet();
        if (activeMobileTab != null) switchMobileTab(activeMobileTab);
        renderAttacksList();
        renderEquipmentList();
        renderFeaturesList();
        renderSpellsList();
    }

    /** Icône du mode : ✏️ (édition) / 🔒 (lecture : fiche verrouillée, boutons d'ajout et ✕ masqués). */
    void styleEditModeButton() {
        if (btnEditMode == null) return;
        btnEditMode.setText(isEditMode ? "✏️" : "🔒");
        btnEditMode.setContentDescription(isEditMode ? "Mode édition (toucher pour verrouiller)" : "Mode lecture (toucher pour modifier)");
        btnEditMode.setBackground(R20UiFactory.roundedBox(
                this,
                isEditMode ? Parchment.ACCENT_TINT : Parchment.CARD,
                isEditMode ? Parchment.ACCENT_SOFT : Parchment.BORDER,
                1,
                999
        ));
        btnEditMode.setTextColor(Parchment.INK);
    }

    void applyEditModeToSheet() {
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

    void applyEditModeRecursive(View v, boolean enabled) {
        if (v instanceof EditText) {
            R20UiFactory.styleInputForMode(this, (EditText) v, enabled);
        } else if (v instanceof CheckBox) {
            if (v.isEnabled() != enabled) v.setEnabled(enabled);
        } else if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                applyEditModeRecursive(vg.getChildAt(i), enabled);
            }
        }
    }

    int parseIntSafe(String raw, int fallback) {
        if (raw == null) return fallback;
        String cleaned = raw.replaceAll("[^\\d-]", "").trim();
        if (cleaned.isEmpty() || "-".equals(cleaned)) return fallback;
        try {
            return Integer.parseInt(cleaned);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    int parseCurrentXp(CharacterSheet character) {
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
    void showQuickActionsDialog() {
        MainMenuController.show(this);
    }

    void openUiOptions() {
        EffectsDialogs.showUiOptions(this, this::flushPendingSave, () -> {
            uiOptions = UiOptions.load(this);
            applyUiOptions();
        });
    }

    /** Applique les options d'affichage (visibilité des éléments optionnels) sans recréer l'écran. */
    /** Bascule Standard / Combat (HUD minimal) ; mémorisé dans les préférences. */
    void setPlayMode(PlayMode mode) {
        playMode = mode != null ? mode : PlayMode.STANDARD;
        PlayMode.save(this, playMode);
        switchMobileTab(playMode == PlayMode.COMBAT_HUD ? CombatHudController.TAB : nav.lastFicheTab);
    }

    void applyUiOptions() {
        if (uiOptions == null) uiOptions = new UiOptions();
        nav.applyOptions(uiOptions);
        if (headerActionBar != null) {
            headerActionBar.setVisibility(EffectsDialogs.visibleIf(uiOptions.isEnabled(UiOptions.Flag.HEADER_ACTIONS)));
        }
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
        if (currentCharacter != null) {
            renderSpellsList();
            renderEquipmentList();
        }
        if (activeMobileTab != null && playerScrollView != null) switchMobileTab(activeMobileTab);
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

    void importFileFromUri(Uri uri) {
        sheetFiles.importFileFromUri(uri);
    }

    void writeTextToUri(Uri uri, String content) {
        sheetFiles.writeTextToUri(uri, content);
    }

    CharacterSheet findCharacterById(String id) {
        if (id == null) return null;
        for (CharacterSheet c : savedCharacters) {
            if (id.equals(c.id)) return c;
        }
        return null;
    }

    /** Fiches lues et décodées (JSON) : produit hors du thread UI au démarrage. */
    static final class PreloadedSheets {
        String raw;
        SheetStorage.ParseResult parsed;
        Set<String> deletedPresets;
    }

    /** Lecture + décodage JSON des fiches (sans toucher à l'UI : appelable depuis un exécuteur). */
    static PreloadedSheets readSheets(android.content.Context ctx) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        PreloadedSheets p = new PreloadedSheets();
        p.raw = prefs.getString(KEY_CHARS, null);
        p.parsed = SheetStorage.parseSheets(p.raw);
        p.deletedPresets = new java.util.HashSet<>(prefs.getStringSet(KEY_DELETED_PRESETS, java.util.Collections.emptySet()));
        return p;
    }

    void loadCharactersFromStorage() {
        applyLoadedSheets(readSheets(this));
    }

    void applyLoadedSheets(PreloadedSheets pre) {
        savedCharacters.clear();
        String raw = pre.raw;
        corruptedSheetsRaw = null;
        skippedSheetEntries = 0;
        SheetStorage.ParseResult parsed = pre.parsed;
        savedCharacters.addAll(parsed.sheets);
        skippedSheetEntries = parsed.skipped; // une fiche illisible ne fait pas perdre les autres
        if (parsed.hasLoss()) corruptedSheetsRaw = raw;
        // Préréglages construits seulement s'ils manquent (évite 3 constructions complètes à chaque démarrage).
        Set<String> deletedPresets = pre.deletedPresets;
        if (findCharacterById("preset_esy") == null && !deletedPresets.contains("preset_esy")) savedCharacters.add(CharacterSheet.createEsyPreset());
        if (findCharacterById("preset_zurvek") == null && !deletedPresets.contains("preset_zurvek")) savedCharacters.add(CharacterSheet.createZurvekPreset());
        if (findCharacterById("preset_maelor") == null && !deletedPresets.contains("preset_maelor")) savedCharacters.add(CharacterSheet.createMaelorPreset());
    }

    /** Sous-classe verrouillée ou multiclasse : champ en lecture seule, édition via l'éditeur dédié. */
    void applySubclassLockUi(CharacterSheet c) {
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
    String currentSheetsJson() {
        flushPendingSave();
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(KEY_CHARS, null);
    }

    /** Instantané horodaté de toutes les fiches, écrit hors du thread UI. */
    void snapshotSheetsAsync(String reason) {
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
    void handleCorruptedSheets() {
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

    void refreshInventorySummaries() {
        combatTab.refreshInventorySummaries();
    }

    static final long PERSIST_DEBOUNCE_MS = 400L;
    final Handler persistHandler = new Handler(Looper.getMainLooper());
    final Runnable persistRunnable = this::flushPendingSave;
    /** JSON déjà sérialisé par fiche (id -> JSON) : seules les fiches modifiées sont resérialisées. */
    final Map<String, String> sheetJsonCache = new HashMap<>();
    final Set<String> dirtySheetIds = new HashSet<>();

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
    void enableStrictModeInDebug() {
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

    void refreshSpinner() {
        boolean previousBinding = isBindingUI;
        isBindingUI = true;
        List<String> labels = new ArrayList<>();
        int sel = 0;
        for (int i = 0; i < savedCharacters.size(); i++) {
            CharacterSheet c = savedCharacters.get(i);
            labels.add(c.name + " (Niv. " + c.getTotalLevel() + ")");
            if (currentCharacter != null && c.id.equals(currentCharacter.id)) sel = i;
        }
        // Texte lisible sur l'en-tête sombre (l'adaptateur standard l'affichait en gris pâle).
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(
                this, android.R.layout.simple_spinner_item, labels
        ) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                if (v instanceof TextView) {
                    TextView tv = (TextView) v;
                    tv.setTextColor(Parchment.INK);
                    tv.setTextSize(15f);
                    tv.setTypeface(null, Typeface.BOLD);
                    tv.setSingleLine(true);
                    tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
                }
                return v;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerCharacters.setAdapter(adapter);
        if (!labels.isEmpty()) spinnerCharacters.setSelection(sel, false);
        isBindingUI = previousBinding;
        header.refreshAvatar();
    }
}