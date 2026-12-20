package com.roll20app.vttvault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Lot 8 : fusion sans doublon (local / Open5e / homebrew), filtres combinés, requêtes périmées. */
public class CompendiumAdvancedTest {

    private static CompendiumRepository.Entry e(String id, String name, int lvl, String sub, String... tags) {
        return new CompendiumRepository.Entry(id, CompendiumRepository.Category.SPELLS, name, sub, lvl, "", "", Arrays.asList(tags));
    }

    @Test
    public void mergeInto_neverDuplicatesAcrossSources() {
        Map<String, CompendiumRepository.Entry> index = new LinkedHashMap<>();
        CompendiumRepository.mergeInto(index, e("local_fb", "Boule de feu", 3, "Évocation"));
        CompendiumRepository.mergeInto(index, e("open5e_fireball", "BOULE DE FÉU", 3, "Évocation • Niv. 3", "open5e"));
        CompendiumRepository.mergeInto(index, e("imp_spell_boule", " boule  de feu ", 3, "", "import"));
        assertEquals(1, index.size());
        CompendiumRepository.Entry merged = index.values().iterator().next();
        assertEquals("local_fb", merged.id);          // identité de la première source conservée
        assertTrue(merged.hasTag("open5e"));
        assertTrue(merged.hasTag("import"));
        CompendiumRepository.mergeInto(index, e("x", "Boule de feu", 4, "")); // autre niveau = autre entrée
        assertEquals(2, index.size());
        assertNull(CompendiumRepository.mergeInto(index, e("vide", "   ", 1, "")));
        assertNull(CompendiumRepository.mergeInto(null, e("a", "a", 1, "")));
    }

    @Test
    public void homebrew_overridesSameKeyWithoutDuplicate() {
        Map<String, CompendiumRepository.Entry> base = new LinkedHashMap<>();
        CompendiumRepository.mergeInto(base, e("open5e_fb", "Boule de feu", 3, "Évocation", "open5e"));
        CompendiumRepository.mergeInto(base, e("open5e_mm", "Projectile magique", 1, "Évocation", "open5e"));
        Map<String, CompendiumRepository.Entry> hb = new LinkedHashMap<>();
        CompendiumRepository.Entry mine = e("hb_fb", "Boule de Feu", 3, "Version maison", "homebrew");
        hb.put(mine.canonicalKey(), mine);
        List<CompendiumRepository.Entry> all = CompendiumRepository.combineWithHomebrew(base, hb);
        assertEquals(2, all.size());
        assertEquals("hb_fb", all.get(0).id);
        assertEquals(CompendiumRepository.Origin.HOMEBREW, CompendiumRepository.originOf(all.get(0)));
    }

    @Test
    public void filters_combineLevelSchoolRitualOrigin() {
        List<CompendiumRepository.Entry> src = Arrays.asList(
                e("open5e_a", "Détection de la magie", 1, "Divination", "open5e", "rituel"),
                e("local_b", "Identification", 1, "Divination", "rituel"),
                e("open5e_c", "Bouclier", 1, "Abjuration", "open5e"),
                e("open5e_d", "Clairvoyance", 3, "Divination", "open5e", "concentration"));
        CharacterSheet.CompendiumBrowserState st = new CharacterSheet.CompendiumBrowserState();
        st.levelFilter = 1;
        st.schoolFilter = "Divination";
        st.ritualOnly = true;
        assertEquals(2, CompendiumRepository.filterAdvanced(src, null, "", st, Collections.<String>emptySet(), null).size());
        st.originFilters.add(CompendiumRepository.Origin.OPEN5E.name());
        List<CompendiumRepository.Entry> out = CompendiumRepository.filterAdvanced(src, null, "", st, Collections.<String>emptySet(), null);
        assertEquals(1, out.size());
        assertEquals("open5e_a", out.get(0).id);
        CharacterSheet.CompendiumBrowserState c = new CharacterSheet.CompendiumBrowserState();
        c.concentrationOnly = true;
        assertEquals("Clairvoyance", CompendiumRepository.filterAdvanced(src, null, "", c, null, null).get(0).name);
    }

    @Test
    public void requestGate_ignoresStaleResponses() {
        RequestGate gate = new RequestGate();
        gate.next();
        int first = gate.current();
        assertTrue(gate.isCurrent(first));
        gate.next();                      // nouvelle frappe : la première requête devient périmée
        int second = gate.current();
        assertFalse(gate.isCurrent(first));
        assertTrue(gate.isCurrent(second));
        gate.next();                      // annulation (onDetachedFromWindow)
        assertFalse(gate.isCurrent(second));
    }

    @Test
    public void browserState_persistsInSheetJson() throws Exception {
        CharacterSheet s = new CharacterSheet("t");
        s.compendiumState.levelFilter = 2;
        s.compendiumState.schoolFilter = "Évocation";
        s.compendiumState.ritualOnly = true;
        s.compendiumState.favoritesOnly = true;
        s.compendiumState.originFilters.add("HOMEBREW");
        CharacterSheet back = CharacterSheet.fromJson(s.toJson());
        assertEquals(2, back.compendiumState.levelFilter);
        assertEquals("Évocation", back.compendiumState.schoolFilter);
        assertTrue(back.compendiumState.ritualOnly);
        assertTrue(back.compendiumState.favoritesOnly);
        assertTrue(back.compendiumState.originFilters.contains("HOMEBREW"));
    }
}
