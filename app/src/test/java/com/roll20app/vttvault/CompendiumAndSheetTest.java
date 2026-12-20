package com.roll20app.vttvault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

/** Clé canonique, fusion, filtres, JSON et repos de la fiche (JVM pure, vraie lib org.json). */
public class CompendiumAndSheetTest {

    private static CompendiumRepository.Entry spell(String id, String name, int level, String details, String... tags) {
        return new CompendiumRepository.Entry(id, CompendiumRepository.Category.SPELLS, name, "",
                level, "", details, Arrays.asList(tags));
    }

    // ---- buildCanonicalKey ----

    @Test
    public void canonicalKey_isCaseAndSpaceInsensitive() {
        assertEquals(
                CompendiumRepository.buildCanonicalKey(CompendiumRepository.Category.SPELLS, "Boule de feu", 3),
                CompendiumRepository.buildCanonicalKey(CompendiumRepository.Category.SPELLS, "  BOULE DE FEU ", 3));
        assertFalse(CompendiumRepository.buildCanonicalKey(CompendiumRepository.Category.SPELLS, "X", 1)
                .equals(CompendiumRepository.buildCanonicalKey(CompendiumRepository.Category.FEATURES, "X", 1)));
        assertEquals("SPELLS::::0", CompendiumRepository.buildCanonicalKey(null, null, 0));
    }

    // ---- merge ----

    @Test
    public void merge_keepsIdentityAndUnionsTags() {
        CompendiumRepository.Entry local = spell("local_1", "Bouclier", 1, "court", "abjuration");
        CompendiumRepository.Entry online = new CompendiumRepository.Entry("open5e_shield",
                CompendiumRepository.Category.SPELLS, "Shield", "Réaction", 1, "Résumé",
                "description beaucoup plus longue", Arrays.asList("abjuration", "open5e"));
        CompendiumRepository.Entry m = CompendiumRepository.merge(local, online);
        assertEquals("local_1", m.id);
        assertEquals("Bouclier", m.name);
        assertEquals("Réaction", m.subtitle);
        assertEquals("Résumé", m.summary);
        assertEquals("description beaucoup plus longue", m.details);
        assertEquals(Arrays.asList("abjuration", "open5e"), m.tags);
        assertEquals(local, CompendiumRepository.merge(local, null));
        assertEquals(online, CompendiumRepository.merge(null, online));
    }

    // ---- filtres avancés ----

    @Test
    public void filterAdvanced_combinesFiltersAndPutsFavoritesFirst() {
        List<CompendiumRepository.Entry> src = new ArrayList<>();
        src.add(spell("a", "Détection de la magie", 1, "École : Divination. Durée : concentration, jusqu'à 10 min. Rituel", "rituel"));
        src.add(spell("b", "Boule de feu", 3, "École : Évocation", "evocation"));
        src.add(spell("hb_1", "Éclair maison", 3, "Évocation", "homebrew"));
        src.add(new CompendiumRepository.Entry("f", CompendiumRepository.Category.FEATURES, "Rage", "",
                1, "", "", Collections.emptyList()));

        CharacterSheet.CompendiumBrowserState st = new CharacterSheet.CompendiumBrowserState();
        // Aucun filtre : tout est visible.
        assertEquals(4, CompendiumRepository.filterAdvanced(src, CompendiumRepository.Category.ALL, "", st, null, null).size());

        st.levelFilter = 3;
        List<CompendiumRepository.Entry> lvl3 = CompendiumRepository.filterAdvanced(
                src, CompendiumRepository.Category.ALL, "", st, null, null);
        assertEquals(2, lvl3.size()); // la capacité "Rage" est exclue par le filtre de sort

        st.originFilters.add(CompendiumRepository.Origin.HOMEBREW.name());
        List<CompendiumRepository.Entry> hb = CompendiumRepository.filterAdvanced(
                src, CompendiumRepository.Category.ALL, "", st, null, null);
        assertEquals(1, hb.size());
        assertEquals("hb_1", hb.get(0).id);

        st.levelFilter = -1;
        st.originFilters.clear();
        st.ritualOnly = true;
        st.concentrationOnly = true;
        List<CompendiumRepository.Entry> rc = CompendiumRepository.filterAdvanced(
                src, CompendiumRepository.Category.ALL, "", st, null, null);
        assertEquals(1, rc.size());
        assertEquals("a", rc.get(0).id);

        st.ritualOnly = false;
        st.concentrationOnly = false;
        HashSet<String> favs = new HashSet<>(Collections.singletonList(
                CompendiumRepository.buildCanonicalKey(CompendiumRepository.Category.SPELLS, "Boule de feu", 3)));
        List<CompendiumRepository.Entry> ordered = CompendiumRepository.filterAdvanced(
                src, CompendiumRepository.Category.ALL, "", st, favs, null);
        assertEquals("b", ordered.get(0).id);
        st.favoritesOnly = true;
        assertEquals(1, CompendiumRepository.filterAdvanced(
                src, CompendiumRepository.Category.ALL, "", st, favs, null).size());
    }

    @Test
    public void origin_isDerivedFromIdAndTags() {
        assertEquals(CompendiumRepository.Origin.HOMEBREW, CompendiumRepository.originOf(spell("hb_x", "x", 0, "")));
        assertEquals(CompendiumRepository.Origin.OPEN5E, CompendiumRepository.originOf(spell("open5e_x", "x", 0, "")));
        assertEquals(CompendiumRepository.Origin.LOCAL, CompendiumRepository.originOf(spell("x", "x", 0, "")));
        assertEquals("evocation", CompendiumRepository.fold("Évocation"));
    }

    // ---- JSON des entrées ----

    @Test
    public void entryJson_roundTripAndValidation() throws Exception {
        CompendiumRepository.Entry e = spell("hb_2", "Sort maison", 12, "texte", "homebrew", "homebrew");
        CompendiumRepository.Entry back = CompendiumRepository.entryFromJson(CompendiumRepository.entryToJson(e));
        assertNotNull(back);
        assertEquals("Sort maison", back.name);
        assertEquals(9, back.level); // borné 0..9 pour un sort
        assertEquals(Collections.singletonList("homebrew"), back.tags);
        assertNull(CompendiumRepository.entryFromJson(new JSONObject("{\"name\":\"  \"}")));
        assertNull(CompendiumRepository.entryFromJson(null));
    }

    // ---- safeOptString / isValidSpell ----

    @Test
    public void safeOptString_handlesMissingNullAndTrims() throws Exception {
        JSONObject o = new JSONObject("{\"a\":\"  val \",\"b\":null}");
        assertEquals("val", OnlineCompendiumSync.safeOptString(o, "a", "x"));
        assertEquals("x", OnlineCompendiumSync.safeOptString(o, "b", "x"));
        assertEquals("x", OnlineCompendiumSync.safeOptString(o, "zz", "x"));
        assertEquals("x", OnlineCompendiumSync.safeOptString(null, "a", "x"));
        assertEquals("val", Open5eSpellImporter.safeOptString(o, "a", ""));
        assertEquals("", Open5eSpellImporter.safeOptString(o, "b", ""));
    }

    private static Open5eSpellImporter.SpellEntry spellEntry(String name) {
        return new Open5eSpellImporter.SpellEntry("slug", name, 1, "", "", "", "", "", "", "",
                false, false, "", "", "", "", "", "", "", "", null, "");
    }

    @Test
    public void isValidSpell_rejectsNullAndBlankNames() {
        assertFalse(Open5eSpellImporter.isValidSpell(null));
        assertFalse(Open5eSpellImporter.isValidSpell(spellEntry(null)));
        assertFalse(Open5eSpellImporter.isValidSpell(spellEntry("   ")));
        assertTrue(Open5eSpellImporter.isValidSpell(spellEntry("Projectile magique")));
    }

    // ---- Fiche : JSON, instantané, repos ----

    private static CharacterSheet sampleSheet() {
        CharacterSheet c = new CharacterSheet("char_test");
        c.name = "Testeur";
        c.classLevels.add(new CharacterSheet.ClassLevelEntry("Occultiste", "", 3));
        c.classLevels.add(new CharacterSheet.ClassLevelEntry("Magicien", "", 2));
        c.hpMax = 30;
        c.hpCurrent = 12;
        c.hpTemp = 4;
        c.hitDiceCurrent = "1";
        c.concentrationSpell = "Hâte";
        c.conditions.add("POISONED");
        c.pactSlotsMax = 2;
        c.pactSlotsUsed = 2;
        c.pactSlotLevel = 2;
        c.spellSlotsUsed[0] = 2;
        CharacterSheet.FeatureItem f = new CharacterSheet.FeatureItem("Second souffle", "Test", "");
        f.usesMax = 1;
        f.usesCurrent = 0;
        f.recharge = CharacterSheet.FeatureItem.RECHARGE_SHORT;
        c.features.add(f);
        c.compendiumState.levelFilter = 2;
        c.compendiumState.ritualOnly = true;
        c.compendiumState.originFilters.add("HOMEBREW");
        return c;
    }

    @Test
    public void sheetJson_roundTripKeepsSessionStateAndCompendiumFilters() throws Exception {
        CharacterSheet c = sampleSheet();
        CharacterSheet back = CharacterSheet.fromJson(new JSONObject(c.toJson().toString()));
        assertEquals("Hâte", back.concentrationSpell);
        assertTrue(back.hasCondition("poisoned"));
        assertEquals(2, back.pactSlotsUsed);
        assertEquals(2, back.pactSlotLevel);
        assertEquals(1, back.features.get(back.features.size() - 1).usesMax);
        assertEquals(CharacterSheet.FeatureItem.RECHARGE_SHORT, back.features.get(back.features.size() - 1).recharge);
        assertEquals(2, back.compendiumState.levelFilter);
        assertTrue(back.compendiumState.ritualOnly);
        assertTrue(back.compendiumState.originFilters.contains("HOMEBREW"));
    }

    @Test
    public void levelSnapshot_restoresPreviousState() {
        CharacterSheet c = sampleSheet();
        c.captureLevelSnapshot();
        assertTrue(c.hasLevelSnapshot());
        c.classLevels.get(1).level = 3;
        c.hpMax = 36;
        CharacterSheet restored = c.restoreLevelSnapshot();
        assertNotNull(restored);
        assertEquals("char_test", restored.id);
        assertEquals(5, restored.getTotalLevel());
        assertEquals(30, restored.hpMax);
        assertFalse(restored.hasLevelSnapshot());
    }

    @Test
    public void rests_followRules() {
        CharacterSheet c = sampleSheet();
        assertEquals(5, c.getTotalHitDice());
        assertEquals(1, c.getAvailableHitDice());
        assertEquals(1, c.finishShortRest());
        assertEquals(0, c.pactSlotsUsed);

        c.features.get(c.features.size() - 1).usesCurrent = 0;
        c.pactSlotsUsed = 1;
        String summary = c.applyLongRest();
        assertNotNull(summary);
        assertEquals(30, c.hpCurrent);
        assertEquals(0, c.hpTemp);
        assertEquals(3, c.getAvailableHitDice()); // 1 + min(4 dépensés, 5/2 = 2)
        assertEquals(0, c.spellSlotsUsed[0]);
        assertEquals(0, c.pactSlotsUsed);
        assertEquals("", c.concentrationSpell);
        assertEquals(1, c.features.get(c.features.size() - 1).usesCurrent);
        assertFalse(c.sessionLog.isEmpty());
    }

    @Test
    public void markdownExport_containsKeySections() {
        String md = SheetMarkdownExporter.toMarkdown(sampleSheet());
        assertTrue(md.contains("Testeur"));
        assertTrue(md.contains("Hâte"));
        assertTrue(md.contains("pacte") || md.contains("Pacte"));
    }
}
