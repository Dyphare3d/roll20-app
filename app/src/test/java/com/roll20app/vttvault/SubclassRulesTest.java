package com.roll20app.vttvault;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Sous-classes D&D 5e (2014) : paliers, multiclasse, verrouillage, rétrocompatibilité, anti-doublon. */
public class SubclassRulesTest {

    @After
    public void clearExternal() {
        Dnd5eCompendium.setExternalSubclasses("homebrew", null);
        Dnd5eCompendium.setExternalSubclasses("open5e", null);
    }

    private static CharacterSheet.ClassLevelEntry cl(String cls, String sub, int lvl) {
        return new CharacterSheet.ClassLevelEntry(cls, sub, lvl);
    }

    private static CharacterSheet sheetWith(CharacterSheet.ClassLevelEntry... entries) {
        CharacterSheet c = new CharacterSheet("t");
        c.classLevels.addAll(Arrays.asList(entries));
        c.syncSummaryFromClassLevels();
        return c;
    }

    // ---- 1.1 Paliers ----

    @Test
    public void unlockLevels_followOfficialTiers() {
        for (String c : new String[]{"Clerc", "Ensorceleur", "Occultiste", "Cleric", "warlock"}) {
            assertEquals(c, 1, Dnd5eCompendium.getSubclassUnlockLevel(c));
        }
        for (String c : new String[]{"Druide", "Magicien", "Wizard"}) {
            assertEquals(c, 2, Dnd5eCompendium.getSubclassUnlockLevel(c));
        }
        for (String c : new String[]{"Barbare", "Barde", "Guerrier", "Moine", "Paladin", "Rôdeur", "Roublard", "Rogue"}) {
            assertEquals(c, 3, Dnd5eCompendium.getSubclassUnlockLevel(c));
        }
        // Homebrew : valeur déclarée par la classe, sinon 3.
        assertEquals(3, Dnd5eCompendium.getSubclassUnlockLevel("Pugiliste"));
        assertEquals(3, Dnd5eCompendium.getSubclassUnlockLevel("Classe inventée"));
        assertFalse(Dnd5eCompendium.isOfficialClass("Pugiliste"));
        assertTrue(Dnd5eCompendium.isOfficialClass("Fighter"));
    }

    @Test
    public void homebrewSubclass_canDeclareItsOwnUnlockLevel() {
        CompendiumRepository.Entry e = new CompendiumRepository.Entry("hb_1", CompendiumRepository.Category.CLASSES,
                CompendiumRepository.subclassDisplayName("Classe inventée", "Voie maison"), "", 1, "Résumé", "",
                Arrays.asList(CompendiumRepository.TAG_HOMEBREW, CompendiumRepository.TAG_SUBCLASS,
                        CompendiumRepository.TAG_PARENT_PREFIX + "Classe inventée"));
        List<Dnd5eCompendium.SubclassDefinition> defs = CompendiumRepository.subclassDefsFromEntries(Collections.singletonList(e));
        assertEquals(1, defs.size());
        assertEquals("Voie maison", defs.get(0).name);
        assertTrue(defs.get(0).isHomebrew());
        Dnd5eCompendium.setExternalSubclasses("homebrew", defs);
        assertEquals(1, Dnd5eCompendium.getSubclassUnlockLevel("Classe inventée"));
        assertNotNull(Dnd5eCompendium.getSubclassDef("Classe inventée", "Voie maison"));
        assertEquals("CLASSES::classe inventee — voie maison::1", // clé normalisée (sans accents)
                CompendiumRepository.buildSubclassKey("Classe inventée", "Voie maison", 1));
    }

    @Test
    public void subclassLookup_acceptsAliasesAndKeepsOneDefinitionPerName() {
        assertEquals("Domaine de la Vie", Dnd5eCompendium.getSubclassDef("Cleric", "Life Domain").name);
        assertEquals("Escroc arcanique", Dnd5eCompendium.getSubclassDef("Roublard", "Arnaqueur arcanique").name);
        List<Dnd5eCompendium.SubclassDefinition> rogue = Dnd5eCompendium.getSubclassesForClass("Roublard");
        assertEquals(3, rogue.size()); // Voleur, Assassin, Escroc arcanique (pas de doublon « Arnaqueur »)
        // Un archétype Open5e de même nom ne remplace jamais la table locale.
        OnlineCompendiumSync.CompendiumBundle b = new OnlineCompendiumSync.CompendiumBundle();
        b.classArchetypes.put("Cleric", Arrays.asList("Life Domain", "Storm Domain"));
        OnlineCompendiumSync.registerArchetypes(b);
        List<Dnd5eCompendium.SubclassDefinition> clerc = Dnd5eCompendium.getSubclassesForClass("Clerc");
        int life = 0;
        boolean storm = false;
        for (Dnd5eCompendium.SubclassDefinition d : clerc) {
            if (d.matches("Domaine de la Vie")) life++;
            if (d.name.equals("Storm Domain")) storm = true;
        }
        assertEquals(1, life);
        assertTrue(storm);
        assertTrue(Dnd5eCompendium.getSubclassDef("Clerc", "Domaine de la Vie").isSrd());
    }

    // ---- 1.2 Emplacements : tiers-lanceurs et pacte ----

    @Test
    public void thirdCaster_singleClassUsesThirdCasterTable() {
        assertArrayEquals(new int[]{4, 2, 0, 0, 0, 0, 0, 0, 0},
                RulesEngine.computeSpellSlots(Collections.singletonList(cl("Guerrier", "Chevalier occulte", 7))));
        assertArrayEquals(new int[]{2, 0, 0, 0, 0, 0, 0, 0, 0},
                RulesEngine.computeSpellSlots(Collections.singletonList(cl("Roublard", "Escroc arcanique", 3))));
        // Sans sous-classe (ou avant le palier) : aucun lanceur -> emplacements inchangés.
        assertNull(RulesEngine.computeSpellSlots(Collections.singletonList(cl("Guerrier", "", 7))));
        assertNull(RulesEngine.computeSpellSlots(Collections.singletonList(cl("Guerrier", "Champion", 7))));
        assertEquals("third", RulesEngine.effectiveCasterType(cl("Guerrier", "Eldritch Knight", 3)));
        assertEquals("int", RulesEngine.effectiveSpellAbility(cl("Guerrier", "Chevalier occulte", 3)));
    }

    @Test
    public void multiclass_thirdCasterCountsForOneThird() {
        // Magicien 5 (5) + Guerrier Chevalier occulte 6 (6/3 = 2) -> niveau de lanceur 7.
        List<CharacterSheet.ClassLevelEntry> a = Arrays.asList(cl("Magicien", "École d'Évocation", 5), cl("Guerrier", "Chevalier occulte", 6));
        assertEquals(7, RulesEngine.computeCasterLevel(a));
        assertArrayEquals(new int[]{4, 3, 3, 1, 0, 0, 0, 0, 0}, RulesEngine.computeSpellSlots(a));
        // Clerc 1 + Roublard Escroc arcanique 8 (8/3 = 2) -> 3. Arrondi inférieur.
        List<CharacterSheet.ClassLevelEntry> b = Arrays.asList(cl("Clerc", "Domaine de la Vie", 1), cl("Roublard", "Escroc arcanique", 8));
        assertEquals(3, RulesEngine.computeCasterLevel(b));
        // Paladin 5 -> 5/2 = 2 (arrondi inférieur) ; + Barde 1 -> 3.
        assertEquals(3, RulesEngine.computeCasterLevel(Arrays.asList(cl("Paladin", "", 5), cl("Barde", "", 1))));
    }

    @Test
    public void pactMagic_staysSeparateFromThirdCasterSlots() {
        List<CharacterSheet.ClassLevelEntry> a = Arrays.asList(cl("Occultiste", "Le Fiélon", 3), cl("Guerrier", "Chevalier occulte", 3));
        assertArrayEquals(new int[]{2, 0, 0, 0, 0, 0, 0, 0, 0}, RulesEngine.computeSpellSlots(a));
        assertArrayEquals(new int[]{2, 2}, RulesEngine.computePactMagic(a));
        assertEquals(1, RulesEngine.computeCasterLevel(a)); // l'Occultiste n'y entre pas
    }

    // ---- Prérequis de multiclassage (non bloquants) ----

    @Test
    public void multiclassPrerequisites_checkEntryAndExit() {
        CharacterSheet c = sheetWith(cl("Paladin", "", 2));
        c.setAbility("str", 15);
        c.setAbility("cha", 10);
        c.setAbility("int", 10);
        List<String> w = RulesEngine.checkMulticlassPrerequisites(c, "Magicien");
        assertEquals(2, w.size());
        assertTrue(w.get(0).startsWith("Entrée en Magicien"));
        assertTrue(w.get(1).startsWith("Sortie de Paladin"));
        c.setAbility("cha", 13);
        c.setAbility("int", 13);
        assertTrue(RulesEngine.checkMulticlassPrerequisites(c, "Magicien").isEmpty());
        // Guerrier : FOR 13 OU DEX 13 (entrée OK via DEX) ; mais la sortie du Paladin exige FOR 13 ET CHA 13.
        c.setAbility("str", 8);
        c.setAbility("dex", 14);
        List<String> g = RulesEngine.checkMulticlassPrerequisites(c, "Guerrier");
        assertEquals(1, g.size());
        assertTrue(g.get(0).startsWith("Sortie de Paladin"));
        // Classe déjà présente : rien à vérifier.
        assertTrue(RulesEngine.checkMulticlassPrerequisites(c, "Paladin").isEmpty());
        assertEquals(Arrays.asList("armures légères", "armures intermédiaires", "boucliers"),
                Dnd5eCompendium.getMulticlassProficiencies("Clerc"));
    }

    // ---- Rétrocompatibilité JSON ----

    @Test
    public void fromJson_withoutSubclassIdMigratesAndLocksReachedTier() throws Exception {
        JSONObject old = new JSONObject()
                .put("id", "legacy")
                .put("name", "Ancien")
                .put("classLevels", new JSONArray()
                        .put(new JSONObject().put("className", "Clerc").put("subclassName", "Domaine de la Vie").put("level", 3))
                        .put(new JSONObject().put("className", "Magicien").put("subclassName", "École d'Évocation").put("level", 1))
                        .put(new JSONObject().put("className", "Guerrier").put("subclassName", JSONObject.NULL).put("level", 1)));
        CharacterSheet c = CharacterSheet.fromJson(old);
        CharacterSheet.ClassLevelEntry clerc = c.getClassEntry("Clerc");
        assertEquals(Dnd5eCompendium.getSubclassDef("Clerc", "Domaine de la Vie").id, clerc.subclassId);
        assertTrue(clerc.subclassLocked);
        CharacterSheet.ClassLevelEntry wiz = c.getClassEntry("Magicien");
        assertFalse("Magicien 1 < palier 2 : pas de verrouillage", wiz.subclassLocked);
        CharacterSheet.ClassLevelEntry fighter = c.getClassEntry("Guerrier");
        assertEquals("", fighter.subclassName);
        assertEquals("", fighter.subclassId);

        CharacterSheet back = CharacterSheet.fromJson(new JSONObject(c.toJson().toString()));
        assertTrue(back.getClassEntry("Clerc").subclassLocked);
        assertEquals(clerc.subclassId, back.getClassEntry("Clerc").subclassId);
    }

    // ---- 1.3 Verrouillage ----

    @Test
    public void lockedSubclass_requiresExplicitCorrection() {
        CharacterSheet c = sheetWith(cl("Clerc", "", 1));
        assertTrue(c.chooseSubclass("Clerc", "Domaine de la Vie", false));
        CharacterSheet.ClassLevelEntry e = c.getClassEntry("Clerc");
        assertTrue(e.subclassLocked);
        assertFalse(c.chooseSubclass("Clerc", "Domaine de la Lumière", false));
        assertEquals("Domaine de la Vie", e.subclassName);
        // La montée de niveau ne peut pas écraser une sous-classe verrouillée.
        c.addOrIncrementClassLevel("Clerc", "Domaine de la Lumière");
        assertEquals("Domaine de la Vie", e.subclassName);
        assertEquals(2, e.level);
        // Correction explicite.
        assertTrue(c.chooseSubclass("Clerc", "Domaine de la Lumière", true));
        assertEquals("Domaine de la Lumière", e.subclassName);
        assertTrue(e.subclassLocked);
        // Avant le palier : choix possible mais non verrouillé.
        CharacterSheet w = sheetWith(cl("Magicien", "", 1));
        assertTrue(w.chooseSubclass("Magicien", "École d'Évocation", false));
        assertFalse(w.getClassEntry("Magicien").subclassLocked);
    }

    @Test
    public void snapshotUndo_restoresUnlockedState() {
        CharacterSheet c = sheetWith(cl("Clerc", "", 1));
        c.captureLevelSnapshot();
        c.chooseSubclass("Clerc", "Domaine de la Vie", false);
        CharacterSheet restored = c.restoreLevelSnapshot();
        assertFalse(restored.getClassEntry("Clerc").hasSubclass());
        assertFalse(restored.getClassEntry("Clerc").subclassLocked);
    }

    // ---- Sorts bonus et capacités sans doublon ----

    @Test
    public void bonusSpells_alwaysPreparedWithoutDuplicates() {
        CharacterSheet c = sheetWith(cl("Clerc", "Domaine de la Vie", 3));
        c.spells.add(new CharacterSheet.SpellItem(1, "Soins", "Évocation", ""));
        assertEquals(3, c.addSubclassBonusSpells(c.getClassEntry("Clerc"))); // Bénédiction, Restauration partielle, Arme spirituelle
        assertEquals(0, c.addSubclassBonusSpells(c.getClassEntry("Clerc")));
        assertEquals(4, c.spells.size());
        assertTrue(c.findSpell("Soins").alwaysPrepared);
        assertEquals(2, c.findSpell("Restauration partielle").level);
        assertEquals(0, c.countPreparedAgainstLimit());
        // Occultiste : liste étendue, jamais ajoutée d'office.
        CharacterSheet w = sheetWith(cl("Occultiste", "Le Fiélon", 5));
        assertEquals(0, w.addSubclassBonusSpells(w.getClassEntry("Occultiste")));
        // Paladin 3 : sorts de serment de niveau 1 uniquement.
        CharacterSheet p = sheetWith(cl("Paladin", "Serment de Dévotion", 3));
        assertEquals(2, p.addSubclassBonusSpells(p.getClassEntry("Paladin")));
    }

    @Test
    public void subclassFeaturesAndProficiencies_noDuplicates() {
        CharacterSheet c = sheetWith(cl("Clerc", "Domaine de la Vie", 2));
        assertEquals(3, c.addSubclassFeatures(c.getClassEntry("Clerc"), 1, 2));
        assertEquals(0, c.addSubclassFeatures(c.getClassEntry("Clerc"), 1, 2));
        assertTrue(c.addSubclassProficiencies(c.getClassEntry("Clerc")));
        assertFalse(c.addSubclassProficiencies(c.getClassEntry("Clerc")));
        assertTrue(c.proficiencies.contains("armures lourdes"));
        // getFeaturesForLevel : capacité de sous-classe une seule fois (déjà listée dans la classe).
        List<Dnd5eCompendium.LevelFeature> f = Dnd5eCompendium.getClassDef("Barbare").getFeaturesForLevel(3, "Voie du Berserker");
        int frenzy = 0;
        for (Dnd5eCompendium.LevelFeature lf : f) if (lf.name.equals("Frénésie")) frenzy++;
        assertEquals(1, frenzy);
        assertFalse(Dnd5eCompendium.getClassDef("Clerc").getFeaturesForLevel(1, "Domaine de la Vie").isEmpty());
    }

    // ---- Open5e (référence secondaire, null-safe) ----

    @Test
    public void open5eClassData_readsV1ArchetypesAndV2SubclassesNullSafely() throws Exception {
        JSONArray arr = new JSONArray()
                .put(new JSONObject().put("name", "Cleric").put("hit_dice", "1d8")
                        .put("archetypes", new JSONArray().put(new JSONObject().put("name", "Life Domain")).put(JSONObject.NULL)))
                .put(new JSONObject().put("name", "Fighter").put("subclass_of", JSONObject.NULL).put("archetypes", JSONObject.NULL))
                .put(new JSONObject().put("name", "Champion").put("subclass_of", "https://api.open5e.com/v2/classes/srd_fighter/"))
                .put(new JSONObject().put("name", JSONObject.NULL))
                .put(JSONObject.NULL);
        Set<String> classes = new LinkedHashSet<>();
        Map<String, Integer> hd = new LinkedHashMap<>();
        Map<String, List<String>> arch = new LinkedHashMap<>();
        OnlineCompendiumSync.collectClassData(arr, classes, hd, arch);
        assertEquals(new LinkedHashSet<>(Arrays.asList("Cleric", "Fighter")), classes);
        assertEquals(Integer.valueOf(8), hd.get("Cleric"));
        assertEquals(Collections.singletonList("Life Domain"), arch.get("Cleric"));
        assertEquals(Collections.singletonList("Champion"), arch.get("fighter"));
        assertEquals("Guerrier", Dnd5eCompendium.canonicalClassName("fighter"));
    }

    @Test
    public void compendiumEntries_showParentAndUnlockLevel() {
        Dnd5eCompendium.SubclassDefinition d = Dnd5eCompendium.getSubclassDef("Guerrier", "Chevalier occulte");
        CompendiumRepository.Entry e = CompendiumRepository.subclassToEntry(d);
        assertEquals("Guerrier — Chevalier occulte", e.name);
        assertEquals(3, e.level);
        assertTrue(e.subtitle.contains("Sous-classe de Guerrier"));
        assertTrue(e.subtitle.contains("déblocage niv. 3"));
        assertEquals("Guerrier", CompendiumRepository.parentClassOf(e));
        assertEquals("Chevalier occulte", CompendiumRepository.subclassNameOf(e));
        assertTrue(CompendiumRepository.isSubclassEntry(e));
    }
}
