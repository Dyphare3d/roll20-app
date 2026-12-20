package com.roll20app.vttvault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

/** Lot 3 : sorts préparés (plafond, bascule, sélection de repos long, sérialisation). */
public class PreparedSpellsTest {

    private static CharacterSheet clericLevel1Wis10() {
        CharacterSheet c = new CharacterSheet("t");
        c.classLevels.add(new CharacterSheet.ClassLevelEntry("Clerc", "", 1));
        c.syncSummaryFromClassLevels();
        c.setAbility("wis", 12); // +1 → plafond 2
        c.spells.add(new CharacterSheet.SpellItem(0, "Flamme sacrée", "", ""));
        for (String n : new String[]{"Bénédiction", "Injonction", "Sanctuaire"}) {
            CharacterSheet.SpellItem s = new CharacterSheet.SpellItem(1, n, "", "");
            s.prepared = false;
            c.spells.add(s);
        }
        CharacterSheet.SpellItem always = new CharacterSheet.SpellItem(1, "Soins", "", "");
        always.alwaysPrepared = true;
        always.grantedBy = "Domaine de la Vie";
        c.spells.add(always);
        return c;
    }

    @Test
    public void togglePrepared_respectsCapAndIgnoresCantripsAndAlwaysPrepared() {
        CharacterSheet c = clericLevel1Wis10();
        assertEquals(2, c.getPreparedSpellLimit());
        assertTrue(c.togglePrepared(c.findSpell("Bénédiction")));
        assertTrue(c.togglePrepared(c.findSpell("Injonction")));
        assertFalse("plafond atteint", c.togglePrepared(c.findSpell("Sanctuaire")));
        assertFalse(c.findSpell("Sanctuaire").prepared);
        assertTrue("dépréparer reste possible", c.togglePrepared(c.findSpell("Injonction")));
        assertTrue(c.togglePrepared(c.findSpell("Sanctuaire")));
        assertFalse(c.togglePrepared(c.findSpell("Flamme sacrée")));
        assertFalse(c.togglePrepared(c.findSpell("Soins")));
        assertFalse(c.togglePrepared(null));
        assertEquals(2, c.countPreparedAgainstLimit());
    }

    @Test
    public void applyPreparedSelection_refusesOverCapAndKeepsAlwaysPrepared() {
        CharacterSheet c = clericLevel1Wis10();
        assertFalse(c.applyPreparedSelection(Arrays.asList("Bénédiction", "Injonction", "Sanctuaire")));
        assertEquals(0, c.countPreparedAgainstLimit()); // fiche inchangée
        assertTrue(c.applyPreparedSelection(Arrays.asList("benediction", " SANCTUAIRE ", "Soins")));
        assertTrue(c.findSpell("Bénédiction").prepared);
        assertTrue(c.findSpell("Sanctuaire").prepared);
        assertFalse(c.findSpell("Injonction").prepared);
        assertTrue(c.findSpell("Soins").alwaysPrepared);
        assertEquals(2, c.countPreparedAgainstLimit());
        assertTrue(c.sessionLog.get(c.sessionLog.size() - 1).contains("2 / 2")
                || c.sessionLog.get(0).contains("2 / 2"));
        // Lanceur à sorts connus : aucune préparation.
        CharacterSheet bard = new CharacterSheet("b");
        bard.classLevels.add(new CharacterSheet.ClassLevelEntry("Barde", "", 3));
        bard.syncSummaryFromClassLevels();
        assertFalse(bard.applyPreparedSelection(Arrays.asList("x")));
        assertFalse(bard.togglePrepared(new CharacterSheet.SpellItem(1, "x", "", "")));
    }

    @Test
    public void preparedState_survivesJsonRoundTrip_andSourceSubclassIsKept() throws Exception {
        CharacterSheet c = clericLevel1Wis10();
        c.togglePrepared(c.findSpell("Injonction"));
        CharacterSheet back = CharacterSheet.fromJson(c.toJson());
        assertTrue(back.findSpell("Injonction").prepared);
        assertFalse(back.findSpell("Sanctuaire").prepared);
        assertTrue(back.findSpell("Soins").alwaysPrepared);
        assertEquals("Domaine de la Vie", back.findSpell("Soins").getSourceSubclass());
        assertEquals(c.spells.size(), back.spells.size());
    }
}
