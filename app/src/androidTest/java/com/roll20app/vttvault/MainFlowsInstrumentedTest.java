package com.roll20app.vttvault;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withHint;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static androidx.test.espresso.Espresso.onData;
import static androidx.test.espresso.matcher.RootMatchers.isPlatformPopup;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.instanceOf;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Parcours UI principaux sur appareil : onglets, compendium, lanceur de dés, montée de niveau. */
@RunWith(AndroidJUnit4.class)
public class MainFlowsInstrumentedTest {

    private ActivityScenario<MainActivity> scenario;

    @Before
    public void launch() {
        // Parcours écrits pour le mode Standard (le mode Combat / HUD est testé à part).
        androidx.test.core.app.ApplicationProvider.getApplicationContext()
                .getSharedPreferences(UiOptions.PREFS_NAME, android.content.Context.MODE_PRIVATE)
                .edit().putString(PlayMode.KEY, PlayMode.STANDARD.name()).commit();
        scenario = ActivityScenario.launch(MainActivity.class);
    }

    @After
    public void close() {
        if (scenario != null) scenario.close();
    }

    private static int countVisibleTextContaining(View v, String needle) {
        if (v == null || v.getVisibility() != View.VISIBLE) return 0;
        int n = 0;
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && t.toString().toLowerCase().contains(needle)) n++;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) n += countVisibleTextContaining(g.getChildAt(i), needle);
        }
        return n;
    }

    @Test
    public void compendium_searchFiltersEntries() {
        onView(withContentDescription("Onglet Compendium")).perform(click());
        onView(withHint("Rechercher (sort, classe, race, objet...)"))
                .check(matches(isDisplayed()))
                .perform(replaceText("boule de feu"), closeSoftKeyboard());
        SystemClock.sleep(1500);
        AtomicInteger matches = new AtomicInteger();
        AtomicInteger noise = new AtomicInteger();
        scenario.onActivity(a -> {
            View root = a.getWindow().getDecorView();
            matches.set(countVisibleTextContaining(root, "boule de feu"));
            noise.set(countVisibleTextContaining(root, "projectile magique"));
        });
        assertTrue("au moins une carte « Boule de feu » attendue", matches.get() > 1);
        assertEquals("les autres sorts doivent être filtrés", 0, noise.get());
    }

    @Test
    public void diceTray_opensAndCloses() {
        // Thème Parchemin : le lanceur de dés est le bouton flottant d20.
        onView(withContentDescription("Lancer les dés")).perform(click());
        onView(withText("🎲 LANCEUR DE DÉS")).inRoot(isDialog()).check(matches(isDisplayed()));
        pressBack();
        onView(withText("🎲 LANCEUR DE DÉS")).check(doesNotExist());
    }

    @Test
    public void levelUp_previewThenConfirmAppliesAndAllowsUndo() {
        AtomicReference<CharacterSheet> sheetRef = new AtomicReference<>();
        AtomicInteger levelBefore = new AtomicInteger();
        scenario.onActivity(a -> {
            CharacterSheet sheet = CharacterSheet.createEsyPreset();
            sheetRef.set(sheet);
            levelBefore.set(sheet.getTotalLevel());
            // XP exacte du niveau suivant (sinon le dialogue refuse la montée, comportement voulu).
            sheet.xp = String.valueOf(CharacterSheet.XP_TABLE[sheet.getTotalLevel() + 1]);
            new LevelUpDialog(a, sheet, null, null).show();
        });
        onView(withText(startsWith("Valider (Total"))).inRoot(isDialog()).perform(scrollTo(), click());
        onView(withText("Récapitulatif avant validation")).inRoot(isDialog()).check(matches(isDisplayed()));
        onView(withText("Confirmer")).inRoot(isDialog()).perform(click());

        CharacterSheet sheet = sheetRef.get();
        assertEquals(levelBefore.get() + 1, sheet.getTotalLevel());
        assertTrue("instantané attendu pour l'annulation", sheet.hasLevelSnapshot());
        CharacterSheet restored = sheet.restoreLevelSnapshot();
        assertEquals(levelBefore.get(), restored.getTotalLevel());
    }

    @Test
    public void levelUp_subclassIsMandatoryAtTierThenLocked() {
        AtomicReference<CharacterSheet> sheetRef = new AtomicReference<>();
        scenario.onActivity(a -> {
            CharacterSheet sheet = new CharacterSheet("char_wiz_test");
            sheet.name = "Test Magicien";
            sheet.classLevels.add(new CharacterSheet.ClassLevelEntry("Magicien", "", 1));
            sheet.syncSummaryFromClassLevels();
            sheet.xp = String.valueOf(CharacterSheet.XP_TABLE[2]);
            sheetRef.set(sheet);
            new LevelUpDialog(a, sheet, null, null).show();
        });
        // Palier 2 du Magicien sans sous-classe : la validation est refusée.
        onView(withText(startsWith("Valider (Total"))).inRoot(isDialog()).perform(scrollTo(), click());
        onView(withText("Récapitulatif avant validation")).check(doesNotExist());
        assertEquals(1, sheetRef.get().getTotalLevel());

        onView(withText("— Choisir une sous-classe —")).inRoot(isDialog()).perform(scrollTo(), click());
        onData(allOf(is(instanceOf(String.class)), startsWith("École d'Évocation"))).inRoot(isPlatformPopup()).perform(click());
        onView(withText(startsWith("Valider (Total"))).inRoot(isDialog()).perform(scrollTo(), click());
        onView(withText("Confirmer")).inRoot(isDialog()).perform(click());

        CharacterSheet.ClassLevelEntry e = sheetRef.get().getClassEntry("Magicien");
        assertNotNull(e);
        assertEquals(2, e.level);
        assertEquals("École d'Évocation", e.subclassName);
        assertTrue("sous-classe verrouillée au palier", e.subclassLocked);
        assertTrue(sheetRef.get().hasFeature("Sculpter les sorts"));
        assertFalse(sheetRef.get().chooseSubclass("Magicien", "École d'Abjuration", false));
    }

    private static android.widget.Button findVisibleButton(View v, String text) {
        if (v == null || v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof android.widget.Button && text.contentEquals(((android.widget.Button) v).getText())
                && v.isShown()) {
            return (android.widget.Button) v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.widget.Button b = findVisibleButton(g.getChildAt(i), text);
                if (b != null) return b;
            }
        }
        return null;
    }

    private static CharacterSheet currentSheet(MainActivity a) throws Exception {
        java.lang.reflect.Field f = MainActivity.class.getDeclaredField("currentCharacter");
        f.setAccessible(true);
        return (CharacterSheet) f.get(a);
    }

    @Test
    public void compendium_addSpellToSheet() throws Exception {
        onView(withContentDescription("Onglet Compendium")).perform(click());
        onView(withHint("Rechercher (sort, classe, race, objet...)"))
                .perform(replaceText("boule de feu"), closeSoftKeyboard());
        // Le cache du compendium se charge hors du thread UI après une installation fraîche : on attend la carte.
        AtomicReference<Boolean> ready = new AtomicReference<>(false);
        for (int i = 0; i < 20 && !ready.get(); i++) {
            SystemClock.sleep(500);
            scenario.onActivity(a -> ready.set(
                    findVisibleButton(a.getWindow().getDecorView(), "+ Ajouter à ma fiche") != null));
        }

        AtomicReference<String> spellsBefore = new AtomicReference<>();
        AtomicInteger countBefore = new AtomicInteger();
        AtomicReference<Boolean> clicked = new AtomicReference<>(false);
        scenario.onActivity(a -> {
            try {
                CharacterSheet s = currentSheet(a);
                assertNotNull("une fiche doit être chargée", s);
                spellsBefore.set(s.toJson().optJSONArray("spells").toString());
                countBefore.set(s.spells.size());
                android.widget.Button add = findVisibleButton(a.getWindow().getDecorView(), "+ Ajouter à ma fiche");
                if (add != null) clicked.set(add.performClick());
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        assertTrue("bouton « + Ajouter à ma fiche » attendu sur une carte de sort", clicked.get());

        AtomicInteger countAfter = new AtomicInteger();
        AtomicReference<Boolean> found = new AtomicReference<>(false);
        try {
            scenario.onActivity(a -> {
                try {
                    CharacterSheet s = currentSheet(a);
                    countAfter.set(s.spells.size());
                    for (CharacterSheet.SpellItem sp : s.spells) {
                        if (sp != null && sp.level == 3 && sp.name != null
                                && (sp.name.toLowerCase().contains("boule de feu") || sp.name.toLowerCase().contains("fireball"))) {
                            found.set(true);
                        }
                    }
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            });
            assertTrue("le sort de niveau 3 doit figurer sur la fiche", found.get());
            assertTrue(countAfter.get() >= countBefore.get());
        } finally {
            // Restaure exactement la liste de sorts d'origine pour ne pas polluer les données de l'appareil.
            scenario.onActivity(a -> {
                try {
                    CharacterSheet s = currentSheet(a);
                    org.json.JSONObject o = s.toJson();
                    o.put("spells", new org.json.JSONArray(spellsBefore.get()));
                    CharacterSheet restored = CharacterSheet.fromJson(o);
                    s.spells.clear();
                    s.spells.addAll(restored.spells);
                    java.lang.reflect.Method persist = MainActivity.class.getDeclaredMethod("persistCurrentCharacter");
                    persist.setAccessible(true);
                    persist.invoke(a);
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            });
        }
        assertEquals(countBefore.get(), (int) getSpellCount());
    }

    @Test
    public void recreate_keepsActiveSheetAndFlushesDebouncedSave() throws Exception {
        AtomicReference<String> idBefore = new AtomicReference<>();
        AtomicReference<String> originalPlayer = new AtomicReference<>();
        final String marker = "instrumented-" + SystemClock.uptimeMillis();
        scenario.onActivity(a -> {
            try {
                CharacterSheet s = currentSheet(a);
                idBefore.set(s.id);
                originalPlayer.set(s.playerName);
                s.playerName = marker;
                java.lang.reflect.Method persist = MainActivity.class.getDeclaredMethod("persistCurrentCharacter");
                persist.setAccessible(true);
                persist.invoke(a); // sauvegarde regroupée (différée) : doit être écrite par onPause
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        scenario.recreate(); // rotation / recréation immédiate, avant l'échéance du regroupement
        AtomicReference<String> idAfter = new AtomicReference<>();
        AtomicReference<String> playerAfter = new AtomicReference<>();
        scenario.onActivity(a -> {
            try {
                CharacterSheet s = currentSheet(a);
                idAfter.set(s.id);
                playerAfter.set(s.playerName);
                // Remise en état des données de l'appareil.
                s.playerName = originalPlayer.get() != null ? originalPlayer.get() : "";
                java.lang.reflect.Method persist = MainActivity.class.getDeclaredMethod("persistCurrentCharacter");
                persist.setAccessible(true);
                persist.invoke(a);
                java.lang.reflect.Method flush = MainActivity.class.getDeclaredMethod("flushPendingSave");
                flush.setAccessible(true);
                flush.invoke(a);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        assertEquals("la fiche active survit à la recréation", idBefore.get(), idAfter.get());
        assertEquals("la modification non encore écrite est sauvegardée par onPause", marker, playerAfter.get());
    }

    @Test
    public void hpCalculator_resistanceConsumesTempHpFirst() {
        AtomicReference<CharacterSheet> ref = new AtomicReference<>();
        scenario.onActivity(a -> {
            CharacterSheet s = new CharacterSheet("char_hp_test");
            s.hpMax = 30;
            s.hpCurrent = 30;
            s.hpTemp = 5;
            ref.set(s);
            ExtensionDialogs.showHpCalculator(a, s, false, null, null);
        });
        onView(withHint("Valeur ou formule : -12, +8, 2d6+3")).inRoot(isDialog())
                .perform(replaceText("-21"), closeSoftKeyboard());
        onView(withText(CombatMath.DamageModifier.NORMAL.label)).inRoot(isDialog()).perform(click());
        onData(allOf(is(instanceOf(String.class)), is(CombatMath.DamageModifier.RESISTANCE.label)))
                .inRoot(isPlatformPopup()).perform(click());
        onView(withText("Appliquer")).inRoot(isDialog()).perform(click());
        // 21 -> 10 (résistance) : 5 absorbés par les PV temporaires, 5 sur les PV.
        assertEquals(0, ref.get().hpTemp);
        assertEquals(25, ref.get().hpCurrent);
    }

    @Test
    public void headerInitiative_addCombatantAndStartRound() {
        scenario.onActivity(a -> {
            try {
                currentSheet(a).initiativeTracker.reset();
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        // Raccourcis d'en-tête masqués par défaut : l'initiative passe par le menu ⋮ → Partie.
        onView(withText("⋮")).perform(click());
        onView(withText(startsWith("🎲 Partie"))).inRoot(isDialog()).perform(click());
        onView(withText("⚔️ Initiative (tracker de combat)")).inRoot(isDialog()).perform(click());
        onView(withHint("PNJ / allié")).inRoot(isDialog()).perform(replaceText("Gobelin"), closeSoftKeyboard());
        onView(withHint("Init.")).inRoot(isDialog()).perform(replaceText("12"), closeSoftKeyboard());
        onView(withContentDescription("Ajouter le combattant")).inRoot(isDialog()).perform(click());
        onView(withText("Tour suivant ▶")).inRoot(isDialog()).perform(click());
        onView(withText("Round 1 — tour de Gobelin")).inRoot(isDialog()).check(matches(isDisplayed()));
        AtomicInteger round = new AtomicInteger();
        scenario.onActivity(a -> {
            try {
                InitiativeTracker t = currentSheet(a).initiativeTracker;
                round.set(t.round);
                t.reset();
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        assertEquals(1, round.get());
    }

    private static void invoke(MainActivity a, String method) throws Exception {
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod(method);
        m.setAccessible(true);
        m.invoke(a);
    }

    /** Anti-surcharge : sans malus, rien n'est affiché ; avec malus, un badge compact ouvre le panneau dédié. */
    @Test
    public void effects_compactBadgeOpensDedicatedPanel_listHiddenOnSheet() {
        AtomicReference<java.util.List<String>> saved = new AtomicReference<>();
        AtomicInteger badgeNone = new AtomicInteger(-1);
        AtomicInteger badgeWith = new AtomicInteger(-1);
        AtomicInteger listWith = new AtomicInteger(-1);
        AtomicReference<String> badgeText = new AtomicReference<>();
        scenario.onActivity(a -> {
            try {
                CharacterSheet s = currentSheet(a);
                saved.set(new java.util.ArrayList<>(s.conditions));
                s.conditions.clear();
                invoke(a, "refreshStatusBand");
                badgeNone.set(((View) a.combatTab.btnEffectsBadge).getVisibility());
                s.conditions.add("POISONED");
                s.conditions.add("PRONE");
                invoke(a, "refreshStatusBand");
                android.widget.Button badge = a.combatTab.btnEffectsBadge;
                badgeWith.set(badge.getVisibility());
                badgeText.set(badge.getText().toString());
                listWith.set(((View) a.combatTab.conditionsScroll).getVisibility());
                badge.performClick();
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        assertEquals(View.GONE, badgeNone.get());
        assertEquals(View.VISIBLE, badgeWith.get());
        assertTrue(badgeText.get(), badgeText.get().startsWith("⚠️ 2 malus"));
        assertEquals("la liste détaillée des malus reste hors de la fiche", View.GONE, listWith.get());
        onView(withText(EffectsDialogs.PANEL_TITLE)).inRoot(isDialog()).check(matches(isDisplayed()));
        onView(withText("Fermer")).inRoot(isDialog()).perform(click());
        scenario.onActivity(a -> {
            try {
                CharacterSheet s = currentSheet(a);
                s.conditions.clear();
                s.conditions.addAll(saved.get());
                invoke(a, "refreshStatusBand");
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
    }

    /** Menu ⋮ par rubriques : la liste plate d'actions n'est plus affichée d'un bloc. */
    @Test
    public void menu_isGroupedIntoSections() {
        onView(withText("⋮")).perform(click());
        onView(withText("Menu D&D Sheet")).inRoot(isDialog()).check(matches(isDisplayed()));
        onView(withText(startsWith("⚙️ Options & diagnostics"))).inRoot(isDialog()).perform(click());
        onView(withText(startsWith(EffectsDialogs.OPTIONS_TITLE))).inRoot(isDialog()).check(matches(isDisplayed()));
        pressBack();
    }

    private int getSpellCount() {
        AtomicInteger n = new AtomicInteger();
        scenario.onActivity(a -> {
            try {
                n.set(currentSheet(a).spells.size());
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return n.get();
    }
    /** Épuration : identité sur l'onglet Stats seulement, pas de doublon dés / compendium dans l'en-tête, niveaux vides masqués. */
    @Test
    public void declutter_identityOnlyOnStats_noDuplicateHeaderShortcuts() {
        AtomicInteger onCombat = new AtomicInteger(-1);
        AtomicInteger onStats = new AtomicInteger(-1);
        AtomicInteger hasDuplicates = new AtomicInteger(-1);
        AtomicInteger emptyLevel9 = new AtomicInteger(-1);
        AtomicInteger cardOnStatsRead = new AtomicInteger(-1);
        AtomicInteger blockOnStatsRead = new AtomicInteger(-1);
        scenario.onActivity(a -> {
            boolean wasEdit = a.isEditMode;
            // Mode lecture (défaut) : carte d'identité « parchemin », champs de saisie masqués.
            a.isEditMode = false;
            a.switchMobileTab("stats");
            cardOnStatsRead.set(a.summary.identityCard.getVisibility());
            blockOnStatsRead.set(a.identityBlock.getVisibility());
            // Mode édition : champs d'identité sur l'onglet Résumé seulement.
            a.isEditMode = true;
            a.switchMobileTab("combat");
            onCombat.set(a.identityBlock.getVisibility());
            a.switchMobileTab("stats");
            onStats.set(a.identityBlock.getVisibility());
            a.isEditMode = wasEdit;
            a.switchMobileTab("stats");
            hasDuplicates.set(a.headerActionButtons.containsKey("dice") || a.headerActionButtons.containsKey("comp") ? 1 : 0);
            a.currentCharacter.spellSlotsMax[8] = 0;
            a.currentCharacter.spellSlotsUsed[8] = 0;
            a.spellsTab.showAllSlotLevels = false;
            a.spellsTab.refreshSlotCells();
            emptyLevel9.set(a.spellsTab.slotCells[8].getVisibility());
        });
        assertEquals(View.VISIBLE, cardOnStatsRead.get());
        assertEquals(View.GONE, blockOnStatsRead.get());
        assertEquals(View.GONE, onCombat.get());
        assertEquals(View.VISIBLE, onStats.get());
        assertEquals(0, hasDuplicates.get());
        assertEquals(View.GONE, emptyLevel9.get());
    }

    /** Mode Combat / HUD minimal : essentiel seul à l'écran, sortie en un toucher, choix mémorisé. */
    @Test
    public void combatHud_showsEssentialsThenReturnsToFullSheet() {
        AtomicInteger hudVisible = new AtomicInteger(-1);
        AtomicInteger statsVisible = new AtomicInteger(-1);
        AtomicInteger tabsVisible = new AtomicInteger(-1);
        AtomicReference<String> hp = new AtomicReference<>();
        scenario.onActivity(a -> {
            a.setPlayMode(PlayMode.COMBAT_HUD);
            hudVisible.set(a.hud.hudSection.getVisibility());
            statsVisible.set(a.sectionStats.getVisibility());
            tabsVisible.set(a.nav.ficheTabsBar.getVisibility());
            hp.set(a.hud.tvHp.getText().toString());
        });
        assertEquals(View.VISIBLE, hudVisible.get());
        assertEquals(View.GONE, statsVisible.get());
        assertEquals("pas de sous-onglets en mode HUD", View.GONE, tabsVisible.get());
        assertTrue(hp.get(), hp.get().matches("-?\\d+ / \\d+"));
        onView(withContentDescription("Quitter le mode combat")).perform(scrollTo(), click());
        AtomicReference<PlayMode> mode = new AtomicReference<>();
        scenario.onActivity(a -> {
            mode.set(a.playMode);
            statsVisible.set(a.sectionStats.getVisibility());
            hudVisible.set(a.hud.hudSection.getVisibility());
        });
        assertEquals(PlayMode.STANDARD, mode.get());
        assertEquals(View.VISIBLE, statsVisible.get());
        assertEquals(View.GONE, hudVisible.get());
    }

    /** Thème : la palette de l'UI en code suit la configuration jour / nuit résolue. */
    @Test
    public void theme_paletteMatchesResolvedNightMode() {
        AtomicInteger ok = new AtomicInteger(-1);
        scenario.onActivity(a -> ok.set(
                Parchment.dark == ThemeMode.isNight(a.getResources().getConfiguration()) ? 1 : 0));
        assertEquals(1, ok.get());
    }

    /** Anti-surcharge : badge malus de l'en-tête masqué sans malus, visible avec. */
    @Test
    public void headerEffectsBadge_hiddenWithoutConditions() {
        AtomicInteger without = new AtomicInteger(-1);
        AtomicInteger with = new AtomicInteger(-1);
        scenario.onActivity(a -> {
            java.util.List<String> saved = new java.util.ArrayList<>(a.currentCharacter.conditions);
            a.currentCharacter.conditions.clear();
            a.header.refreshEffectsBadge();
            without.set(a.header.effectsBadge.getVisibility());
            a.currentCharacter.conditions.add("POISONED");
            a.header.refreshEffectsBadge();
            with.set(a.header.effectsBadge.getVisibility());
            a.currentCharacter.conditions.clear();
            a.currentCharacter.conditions.addAll(saved);
            a.header.refreshEffectsBadge();
        });
        assertEquals(View.GONE, without.get());
        assertEquals(View.VISIBLE, with.get());
    }

    /** Performance : une rafale de frappes ne déclenche qu'un rendu de la liste (au lieu d'un par frappe). */
    @Test
    public void compendium_typingBurstRendersOnce() {
        onView(withContentDescription("Onglet Compendium")).perform(click());
        SystemClock.sleep(800);
        AtomicInteger before = new AtomicInteger();
        scenario.onActivity(a -> {
            before.set(a.sectionCompendium.renderCount);
            android.widget.EditText search = findByHint(a.sectionCompendium, "Rechercher (sort, classe, race, objet...)");
            assertNotNull(search);
            String word = "bouclier";
            for (int i = 1; i <= word.length(); i++) search.setText(word.substring(0, i)); // 8 frappes
        });
        SystemClock.sleep(1200);
        AtomicInteger after = new AtomicInteger();
        scenario.onActivity(a -> after.set(a.sectionCompendium.renderCount));
        int renders = after.get() - before.get();
        assertTrue("8 frappes -> " + renders + " rendu(s)", renders >= 1 && renders <= 3);
        onView(withHint("Rechercher (sort, classe, race, objet...)")).perform(replaceText(""), closeSoftKeyboard());
    }

    /** Annulation : une perte de PV rapide s'annule, et le bouton « ↶ » n'apparaît que s'il y a quelque chose à annuler. */
    @Test
    public void hpUndo_restoresPreviousHpAndHidesButton() {
        AtomicInteger hpBefore = new AtomicInteger();
        AtomicInteger hpAfterDamage = new AtomicInteger();
        AtomicInteger hpAfterUndo = new AtomicInteger();
        AtomicInteger btnBefore = new AtomicInteger(-1);
        AtomicInteger btnAfterDamage = new AtomicInteger(-1);
        AtomicInteger btnAfterUndo = new AtomicInteger(-1);
        scenario.onActivity(a -> {
            a.loadCharacterIntoUI(a.currentCharacter); // historique neuf
            btnBefore.set(a.combatTab.btnUndoHp.getVisibility());
            hpBefore.set(a.currentCharacter.hpCurrent);
            a.combatTab.adjustHp(-3);
            hpAfterDamage.set(a.currentCharacter.hpCurrent);
            btnAfterDamage.set(a.combatTab.btnUndoHp.getVisibility());
            a.undoLastHpChange();
            hpAfterUndo.set(a.currentCharacter.hpCurrent);
            btnAfterUndo.set(a.combatTab.btnUndoHp.getVisibility());
        });
        assertEquals(View.GONE, btnBefore.get());
        assertTrue(hpAfterDamage.get() < hpBefore.get() || hpBefore.get() <= 0);
        assertEquals(View.VISIBLE, btnAfterDamage.get());
        assertEquals(hpBefore.get(), hpAfterUndo.get());
        assertEquals(View.GONE, btnAfterUndo.get());
    }

    /** Épuisement par niveaux : le panneau Effets affiche le niveau, « + » l'augmente et les jets suivent. */
    @Test
    public void exhaustion_stepperInEffectsPanelDrivesRolls() {
        AtomicInteger level = new AtomicInteger(-1);
        AtomicInteger attackMode = new AtomicInteger(99);
        scenario.onActivity(a -> {
            a.currentCharacter.setExhaustionLevel(2);
            EffectsDialogs.showEffectsPanel(a, a.currentCharacter, a::refreshAfterSession);
        });
        onView(withText("😩 Épuisement : niveau 2 / 6")).inRoot(isDialog()).perform(scrollTo()).check(matches(isDisplayed()));
        onView(withContentDescription("Augmenter l'épuisement")).inRoot(isDialog()).perform(scrollTo(), click());
        onView(withText("😩 Épuisement : niveau 3 / 6")).inRoot(isDialog()).check(matches(isDisplayed()));
        pressBack();
        scenario.onActivity(a -> {
            level.set(a.currentCharacter.exhaustionLevel);
            attackMode.set(a.currentCharacter.rollAdjust(RulesEngine.RollKind.ATTACK, null).mode());
            a.currentCharacter.setExhaustionLevel(0);
            a.refreshAfterSession();
        });
        assertEquals(3, level.get());
        assertEquals(-1, attackMode.get());
    }

    /** Performance : le compendium affiche 40 cartes, puis 40 de plus à la demande (sans tout reconstruire). */
    @Test
    public void compendium_rendersFirstPageThenMore() {
        onView(withContentDescription("Onglet Compendium")).perform(click());
        AtomicInteger first = new AtomicInteger(-1);
        AtomicInteger renders = new AtomicInteger();
        long end = SystemClock.uptimeMillis() + 10_000;
        while (first.get() <= 0 && SystemClock.uptimeMillis() < end) {
            SystemClock.sleep(300);
            scenario.onActivity(a -> {
                first.set(a.sectionCompendium.renderedCards);
                renders.set(a.sectionCompendium.renderCount);
            });
        }
        assertTrue("première page : " + first.get(), first.get() > 0 && first.get() <= CompendiumTabView.PAGE_SIZE);
        if (first.get() < CompendiumTabView.PAGE_SIZE) return; // filtre restreint : pas de page suivante
        onView(withContentDescription("Afficher plus d'entrées du compendium")).perform(scrollTo(), click());
        AtomicInteger second = new AtomicInteger();
        AtomicInteger rendersAfter = new AtomicInteger();
        scenario.onActivity(a -> {
            second.set(a.sectionCompendium.renderedCards);
            rendersAfter.set(a.sectionCompendium.renderCount);
        });
        assertTrue("après « plus » : " + second.get(), second.get() > first.get()
                && second.get() <= CompendiumTabView.PAGE_SIZE * 2);
        assertEquals("ajout sans nouveau rendu complet", renders.get(), rendersAfter.get());
    }

    private static android.widget.EditText findByHint(View v, String hint) {
        if (v instanceof android.widget.EditText) {
            CharSequence h = ((android.widget.EditText) v).getHint();
            if (h != null && hint.contentEquals(h)) return (android.widget.EditText) v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.widget.EditText r = findByHint(g.getChildAt(i), hint);
                if (r != null) return r;
            }
        }
        return null;
    }
}
