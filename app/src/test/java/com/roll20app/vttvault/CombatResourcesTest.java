package com.roll20app.vttvault;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Lot 4 : PV temporaires, DD et résolution de la concentration, ressources pré-mappées. */
public class CombatResourcesTest {

    @Test
    public void concentrationDc_edgeCases() {
        assertEquals(10, RulesEngine.concentrationDc(0));
        assertEquals(10, RulesEngine.concentrationDc(1));
        assertEquals(10, RulesEngine.concentrationDc(19));
        assertEquals(10, RulesEngine.concentrationDc(20));
        assertEquals(10, RulesEngine.concentrationDc(21));
        assertEquals(11, RulesEngine.concentrationDc(23));
        assertEquals(25, RulesEngine.concentrationDc(50));
        assertEquals(10, RulesEngine.concentrationDc(-5));
    }

    @Test
    public void tempHp_absorption_allCases() {
        assertArrayEquals(new int[]{20, 2, 3}, RulesEngine.applyDamage(20, 5, 3));   // entièrement absorbé
        assertArrayEquals(new int[]{15, 0, 5}, RulesEngine.applyDamage(20, 5, 10));  // débordement sur les PV
        assertArrayEquals(new int[]{0, 0, 0}, RulesEngine.applyDamage(4, 0, 50));    // plancher à 0
        assertArrayEquals(new int[]{20, 5, 0}, RulesEngine.applyDamage(20, 5, -3));  // dégâts négatifs ignorés
        assertEquals(7, RulesEngine.gainTempHp(7, 4));
        assertEquals(9, RulesEngine.gainTempHp(7, 9));
    }

    @Test
    public void concentration_resolveAndBreak() {
        CharacterSheet c = new CharacterSheet("t");
        assertFalse(c.isConcentrating());
        assertFalse(c.resolveConcentrationSave(30, false, 10)); // rien à maintenir
        c.concentrationSpell = "Bénédiction";
        assertTrue(c.resolveConcentrationSave(10, false, 10));   // égalité = réussite
        assertTrue(c.isConcentrating());
        assertFalse(c.resolveConcentrationSave(25, true, 10));   // échec automatique (inconscient…)
        assertFalse(c.isConcentrating());
        c.concentrationSpell = "Hâte";
        assertFalse(c.resolveConcentrationSave(9, false, 10));
        assertEquals("", c.concentrationSpell);
        c.concentrationSpell = "Toile d'araignée";
        c.breakConcentration("arrêt volontaire");
        assertFalse(c.isConcentrating());
        assertTrue(c.sessionLog.get(0).contains("arrêt volontaire"));
        int logSize = c.sessionLog.size();
        c.breakConcentration("x"); // sans effet
        assertEquals(logSize, c.sessionLog.size());
    }

    @Test
    public void premappedResources_byClass() {
        String[][] expect = {
                {"Barde", "res_bardic_inspiration"}, {"Moine", "res_ki"}, {"Barbare", "res_rage"},
                {"Clerc", "res_channel_divinity"}, {"Ensorceleur", "res_sorcery_points"}, {"Paladin", "res_lay_on_hands"}
        };
        for (String[] row : expect) {
            CharacterSheet c = new CharacterSheet("t");
            c.classLevels.add(new CharacterSheet.ClassLevelEntry(row[0], "", 5));
            c.syncSummaryFromClassLevels();
            c.setAbility("cha", 14);
            c.syncClassResources();
            CharacterSheet.ResourcePool p = c.findResource(row[1]);
            assertNotNull(row[0] + " → " + row[1], p);
            assertTrue(p.max > 0);
            assertEquals(p.max, p.current);
        }
        // Barde niv. 5 : Source d'inspiration → recharge au repos court ; CHA +2 → 2 utilisations.
        CharacterSheet bard = new CharacterSheet("b");
        bard.classLevels.add(new CharacterSheet.ClassLevelEntry("Barde", "", 5));
        bard.syncSummaryFromClassLevels();
        bard.setAbility("cha", 14);
        bard.syncClassResources();
        assertEquals(CharacterSheet.ResourcePool.SHORT_REST, bard.findResource("res_bardic_inspiration").resetOn);
        assertEquals(2, bard.findResource("res_bardic_inspiration").max);
        // Paladin 5 : Imposition des mains = 5 × niveau.
        CharacterSheet pal = new CharacterSheet("p");
        pal.classLevels.add(new CharacterSheet.ClassLevelEntry("Paladin", "", 5));
        pal.syncSummaryFromClassLevels();
        pal.syncClassResources();
        assertEquals(25, pal.findResource("res_lay_on_hands").max);
    }
}
