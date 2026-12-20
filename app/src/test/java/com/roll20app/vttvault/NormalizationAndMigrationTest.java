package com.roll20app.vttvault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;

/** Lot 1 : normalisation partagée, alias FR/EN, clés canoniques, migrations et champs inconnus. */
public class NormalizationAndMigrationTest {

    @Test
    public void normalize_foldsAccentsCaseSpacesLigaturesAndApostrophes() {
        assertEquals("evocation majeure", TextNormalizer.normalize("  Évocation \t  Majeure "));
        assertEquals("coeur de l'ombre", TextNormalizer.normalize("Cœur de l’ombre"));
        assertEquals("", TextNormalizer.normalize(null));
        assertEquals("", TextNormalizer.normalize("   "));
        assertEquals("abc", TextNormalizer.fold("ABC"));
    }

    @Test
    public void schoolAndClassAliases_FrEn() {
        assertEquals("Nécromancie", TextNormalizer.canonicalSchool("Necromancy"));
        assertEquals("Invocation", TextNormalizer.canonicalSchool("conjuration"));
        assertEquals("Évocation", TextNormalizer.canonicalSchool("EVOCATION"));
        assertEquals("Inconnue", TextNormalizer.canonicalSchool(" Inconnue "));
        assertEquals("Guerrier", TextNormalizer.canonicalClassOrNull("Fighter"));
        assertEquals("Occultiste", TextNormalizer.canonicalClassOrNull("warlock"));
        assertEquals("Rôdeur", TextNormalizer.canonicalClassOrNull("RODEUR"));
        assertNull(TextNormalizer.canonicalClassOrNull("Thanatomancer Artificer"));
        assertEquals("Magicien", Dnd5eCompendium.canonicalClassName("Wizard"));
        assertEquals("Thanatomancer Artificer", Dnd5eCompendium.canonicalClassName("Thanatomancer Artificer"));
    }

    @Test
    public void canonicalKey_isAccentInsensitiveAndMergesClassAliases() {
        CompendiumRepository.Category S = CompendiumRepository.Category.SPELLS;
        CompendiumRepository.Category C = CompendiumRepository.Category.CLASSES;
        assertEquals(CompendiumRepository.buildCanonicalKey(S, "Boule de feu", 3),
                CompendiumRepository.buildCanonicalKey(S, "  BOULE   dé FEU ", 3));
        assertNotEquals(CompendiumRepository.buildCanonicalKey(S, "Boule de feu", 3),
                CompendiumRepository.buildCanonicalKey(S, "Boule de feu", 4));
        assertEquals(CompendiumRepository.buildCanonicalKey(C, "Guerrier", 1),
                CompendiumRepository.buildCanonicalKey(C, "Fighter", 1));
        assertEquals(CompendiumRepository.buildCanonicalKey(C, "Guerrier — Champion", 3),
                CompendiumRepository.buildCanonicalKey(C, "fighter — champion", 3));
        // Les alias de classe ne s'appliquent pas aux autres catégories.
        assertNotEquals(CompendiumRepository.buildCanonicalKey(S, "Fighter", 0),
                CompendiumRepository.buildCanonicalKey(S, "Guerrier", 0));
    }

    @Test
    public void favorites_withLegacyKeysAreRekeyedWithoutLoss() throws Exception {
        CompendiumRepository.Entry e = new CompendiumRepository.Entry("open5e_fireball",
                CompendiumRepository.Category.SPELLS, "Boule de Feu", "Évocation • Niv. 3", 3,
                "résumé", "détails", Arrays.asList("open5e"));
        JSONObject fav = new JSONObject();
        fav.put("SPELLS::boule de feu ::3", CompendiumRepository.entryToJson(e)); // ancienne forme (espace final)
        fav.put(CompendiumRepository.buildCanonicalKey(e.category, e.name, e.level), CompendiumRepository.entryToJson(e));
        CompendiumStore.rekeyFavorites(fav);
        assertEquals(1, fav.length());
        assertTrue(fav.has(CompendiumRepository.buildCanonicalKey(e.category, e.name, e.level)));
    }

    @Test
    public void unknownFields_arePreservedAcrossLoadSave_legacyAliasesDropped() throws Exception {
        JSONObject raw = CharacterSheet.createEsyPreset().toJson();
        raw.put("futureFeature", new JSONObject().put("x", 1));
        raw.put("campaignNotes", "à garder");
        raw.put("tempHp", 4);
        raw.remove("hpTemp");
        CharacterSheet c = CharacterSheet.fromJson(raw);
        assertEquals(4, c.hpTemp);
        JSONObject out = c.toJson();
        assertEquals(1, out.getJSONObject("futureFeature").getInt("x"));
        assertEquals("à garder", out.getString("campaignNotes"));
        assertFalse(out.has("tempHp"));
        // Deuxième aller-retour : toujours présent, pas dupliqué.
        JSONObject out2 = CharacterSheet.fromJson(out).toJson();
        assertEquals("à garder", out2.getString("campaignNotes"));
        assertEquals(out.length(), out2.length());
    }

    @Test
    public void migration_handlesJsonNullEverywhere() throws Exception {
        JSONObject raw = new JSONObject()
                .put("name", JSONObject.NULL)
                .put("pactSlots", JSONObject.NULL)
                .put("compendiumState", JSONObject.NULL)
                .put("resources", JSONObject.NULL)
                .put("classLevels", new JSONArray().put(new JSONObject()
                        .put("className", "Clerc").put("level", 2).put("subclassId", JSONObject.NULL)));
        JSONObject m = CharacterSheet.migrateFromJson(raw);
        assertEquals(CharacterSheet.SCHEMA_VERSION, m.getInt("schemaVersion"));
        assertTrue(m.getJSONArray("resources").length() == 0);
        assertEquals("", m.getJSONArray("classLevels").getJSONObject(0).getString("subclassId"));
        CharacterSheet c = CharacterSheet.fromJson(raw);
        assertEquals(2, c.getTotalLevel());
        assertEquals(0, c.pactSlotsMax);
    }
}
