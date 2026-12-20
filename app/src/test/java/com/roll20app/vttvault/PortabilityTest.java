package com.roll20app.vttvault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

/** Lot 9 : export JSON / Markdown, duplication isolée, renommage. */
public class PortabilityTest {

    @Test
    public void jsonExportImport_roundTripIsLossless() throws Exception {
        CharacterSheet c = CharacterSheet.createZurvekPreset();
        c.syncClassResources();
        c.hpTemp = 3;
        c.concentrationSpell = "Bénédiction";
        c.conditions.add("poisoned");
        String exported = c.toJson().toString(2);
        CharacterSheet back = CharacterSheet.fromJson(new JSONObject(exported));
        assertEquals(c.toJson().toString(), back.toJson().toString());
    }

    @Test
    public void markdown_containsSectionsMarkersAndResources() {
        CharacterSheet c = new CharacterSheet("m");
        c.name = "Lyra";
        c.classLevels.add(new CharacterSheet.ClassLevelEntry("Clerc", "Domaine de la Vie", 3));
        c.syncSummaryFromClassLevels();
        c.setAbility("wis", 14);
        CharacterSheet.SpellItem always = new CharacterSheet.SpellItem(1, "Soins", "", "");
        always.alwaysPrepared = true;
        c.spells.add(always);
        CharacterSheet.SpellItem off = new CharacterSheet.SpellItem(1, "Injonction", "", "");
        off.prepared = false;
        c.spells.add(off);
        CharacterSheet.SpellItem rit = new CharacterSheet.SpellItem(1, "Détection de la magie", "", "");
        rit.ritual = true;
        rit.concentration = true;
        c.spells.add(rit);
        c.syncClassResources();
        String md = SheetMarkdownExporter.toMarkdown(c);
        assertTrue(md.startsWith("## Lyra"));
        assertTrue(md.contains("★ Soins"));
        assertTrue(md.contains("○ Injonction"));
        assertTrue(md.contains("✓ Détection de la magie (R) (C)"));
        assertTrue(md.contains("préparés 1 / 5"));
        assertTrue(md.contains("**Ressources**"));
        assertTrue(md.contains("Conduit divin"));
        assertTrue(md.trim().endsWith("_Exporté depuis D&D Sheet_"));
    }

    @Test
    public void duplicate_isFullyIsolated() {
        CharacterSheet a = CharacterSheet.createEsyPreset();
        a.compendiumState.searchQuery = "feu";
        a.captureLevelSnapshot();
        CharacterSheet b = a.duplicate("char_copy");
        assertEquals("char_copy", b.id);
        assertEquals(a.name + " (copie)", b.name);
        assertFalse(b.hasLevelSnapshot());
        assertTrue(a.hasLevelSnapshot());
        assertEquals("feu", b.compendiumState.searchQuery);
        // Modifier la copie ne touche pas l'original.
        b.compendiumState.searchQuery = "glace";
        b.spells.clear();
        b.classLevels.get(0).level = 9;
        assertEquals("feu", a.compendiumState.searchQuery);
        assertFalse(a.spells.isEmpty());
        assertNotEquals(9, a.classLevels.get(0).level);
        assertNotEquals(a.id, a.duplicate(null).id);
    }

    @Test
    public void rename_trimsAndRejectsEmptyOrSame() {
        CharacterSheet c = new CharacterSheet("r");
        c.name = "Ancien";
        assertFalse(c.rename("   "));
        assertFalse(c.rename(null));
        assertFalse(c.rename("Ancien"));
        assertTrue(c.rename("  Nouveau nom "));
        assertEquals("Nouveau nom", c.name);
        assertTrue(c.sessionLog.get(0).contains("Renommée"));
    }
}
