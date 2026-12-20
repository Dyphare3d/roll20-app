package com.roll20app.vttvault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Lot 2 : les optimisations (caches, lecture bornée, préparation hors UI) ne changent pas les résultats. */
public class PerformanceInvariantsTest {

    private static CompendiumRepository.Entry spell(String name, int lvl, String sub, String... tags) {
        return new CompendiumRepository.Entry("id_" + name, CompendiumRepository.Category.SPELLS, name, sub, lvl,
                "résumé de " + name, "", Arrays.asList(tags));
    }

    @Test
    public void readBounded_readsUtf8AndRejectsOversizedBodies() throws Exception {
        String body = "{\"name\":\"Boule de feu — évocation\"}";
        assertEquals(body, NetIO.readBounded(new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)), 1000));
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 20000; i++) big.append('x');
        try {
            NetIO.readBounded(new ByteArrayInputStream(big.toString().getBytes(StandardCharsets.UTF_8)), 10000);
            fail("réponse trop volumineuse attendue");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("volumineuse"));
        }
        try {
            NetIO.readBounded(null, 10);
            fail();
        } catch (IOException expected) {
            // flux nul refusé
        }
        assertEquals("a b", NetIO.snippet(" a \n b "));
        assertTrue(NetIO.snippet(big.toString()).length() <= NetIO.MAX_ERROR_SNIPPET + 1);
    }

    @Test
    public void search_isAccentAndSpaceInsensitive_andCachesAreStable() {
        List<CompendiumRepository.Entry> src = new ArrayList<>(Arrays.asList(
                spell("Boule de feu", 3, "Évocation • Niv. 3"),
                spell("Projectile magique", 1, "Évocation • Niv. 1"),
                spell("Détection de la magie", 1, "Divination • Niv. 1", "rituel")));
        assertEquals(2, CompendiumRepository.filter(src, CompendiumRepository.Category.ALL, "evocation").size());
        assertEquals(1, CompendiumRepository.filter(src, null, "  BOULE   DE  feu ").size());
        assertEquals(1, CompendiumRepository.filter(src, null, "detection").size());
        assertEquals(3, CompendiumRepository.filter(src, null, "").size());
        assertEquals(0, CompendiumRepository.filter(src, CompendiumRepository.Category.RACES, "").size());

        CompendiumRepository.Entry e = src.get(2);
        assertSame(e.searchText(), e.searchText());
        assertSame(e.canonicalKey(), e.canonicalKey());
        assertEquals(CompendiumRepository.buildCanonicalKey(e.category, e.name, e.level), e.canonicalKey());
        // Drapeaux mis en cache : même réponse à chaque appel.
        assertTrue(CompendiumRepository.isRitual(e));
        assertTrue(CompendiumRepository.isRitual(e));
        assertFalse(CompendiumRepository.isConcentration(e));
        assertFalse(CompendiumRepository.isConcentration(e));
    }

    @Test
    public void filterAdvanced_favoritesUseCachedKey() {
        List<CompendiumRepository.Entry> src = Arrays.asList(spell("Bouclier", 1, "Abjuration"), spell("Sommeil", 1, "Enchantement"));
        CharacterSheet.CompendiumBrowserState st = new CharacterSheet.CompendiumBrowserState();
        List<CompendiumRepository.Entry> out = CompendiumRepository.filterAdvanced(src, null, "",
                st, Collections.singleton(src.get(1).canonicalKey()), Collections.<String>emptyList());
        assertEquals("Sommeil", out.get(0).name); // favori en tête
        st.favoritesOnly = true;
        out = CompendiumRepository.filterAdvanced(src, null, "", st,
                Collections.singleton(CompendiumRepository.buildCanonicalKey(CompendiumRepository.Category.SPELLS, "SOMMEIL", 1)),
                Collections.<String>emptyList());
        assertEquals(1, out.size());
    }

    @Test
    public void prepareBundle_isPureAndCoversSpellsClassesRaces() {
        OnlineCompendiumSync.CompendiumBundle b = new OnlineCompendiumSync.CompendiumBundle();
        b.classNames.add("Magicien");
        b.classHitDice.put("Magicien", 6);
        b.spells.add(new OnlineCompendiumSync.RemoteSpell("Boule de feu", 3, "Évocation", "8d6", Arrays.asList("Magicien")));
        b.spells.add(new OnlineCompendiumSync.RemoteSpell("  ", 1, "", "", Collections.<String>emptyList()));
        b.races.add(new OnlineCompendiumSync.RemoteRace("Elfe", "Vision dans le noir"));
        CompendiumTabView.PreparedBundle p = CompendiumTabView.prepareBundle(b);
        assertEquals(1, p.spells.size());
        assertEquals("sync_spell_boule_de_feu_3", p.spells.get(0).id);
        assertEquals(2, p.rest.size());
        assertEquals(0, CompendiumTabView.prepareBundle(null).spells.size());
        assertEquals("a_b_c", CompendiumTabView.slugify("A b-C"));
    }
}
