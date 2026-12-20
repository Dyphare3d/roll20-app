package com.roll20app.vttvault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Map;

/** Lot 5 : repos court (dés de vie), repos long (récupération bornée), pacte et journal. */
public class RestRulesTest {

    private static CharacterSheet sheet(int con, CharacterSheet.ClassLevelEntry... cls) {
        CharacterSheet c = new CharacterSheet("t");
        c.classLevels.addAll(Arrays.asList(cls));
        c.syncSummaryFromClassLevels();
        c.setAbility("con", con);
        return c;
    }

    @Test
    public void spendHitDie_minimumOneHpAndBounds() {
        CharacterSheet c = sheet(4, new CharacterSheet.ClassLevelEntry("Magicien", "", 3)); // CON -3
        c.hpMax = 20;
        c.hpCurrent = 5;
        c.hitDiceCurrent = "3";
        assertEquals(1, c.spendHitDie(1));           // 1 - 3 → minimum 1 PV
        assertEquals(2, c.getAvailableHitDice());
        assertEquals(3, c.spendHitDie(6));           // 6 - 3
        assertEquals(9, c.hpCurrent);
        c.hpCurrent = 19;
        assertEquals(1, c.spendHitDie(6));           // borné au maximum
        assertEquals(20, c.hpCurrent);
        assertEquals(0, c.getAvailableHitDice());
        c.hpCurrent = 10;
        assertEquals(-1, c.spendHitDie(6));          // plus de dés
        CharacterSheet full = sheet(10, new CharacterSheet.ClassLevelEntry("Guerrier", "", 2));
        full.hpMax = 12;
        full.hpCurrent = 12;
        full.hitDiceCurrent = "2";
        assertEquals(-1, full.spendHitDie(5));       // PV déjà au maximum : le dé n'est pas dépensé
        assertEquals(2, full.getAvailableHitDice());
    }

    @Test
    public void longRest_hitDiceRecoveryIsHalfTotalMinOneAndBounded() {
        assertEquals(1, RulesEngine.hitDiceAfterLongRest(1, 0));   // total 1 → minimum 1
        assertEquals(2, RulesEngine.hitDiceAfterLongRest(5, 0));   // moitié de 5 = 2
        assertEquals(5, RulesEngine.hitDiceAfterLongRest(5, 4));   // borné au total
        assertEquals(10, RulesEngine.hitDiceAfterLongRest(20, 0));
        assertEquals(20, RulesEngine.hitDiceAfterLongRest(20, 15));
    }

    @Test
    public void multiclassHitDicePool_isParsedPerDieSize() {
        Map<Integer, Integer> pool = RulesEngine.parseHitDicePool("3d10 + 2d6");
        assertEquals(Integer.valueOf(3), pool.get(10));
        assertEquals(Integer.valueOf(2), pool.get(6));
        assertEquals(5, RulesEngine.countHitDice("3d10 + 2d6", 5));
    }

    @Test
    public void pactSlots_resetOnShortRest_spellSlotsOnlyOnLongRest() {
        CharacterSheet c = sheet(12, new CharacterSheet.ClassLevelEntry("Occultiste", "", 3),
                new CharacterSheet.ClassLevelEntry("Magicien", "", 2));
        c.pactSlotsMax = 2;
        c.pactSlotsUsed = 2;
        c.spellSlotsMax[0] = 3;
        c.spellSlotsUsed[0] = 3;
        c.finishShortRest();
        assertEquals(0, c.pactSlotsUsed);
        assertEquals(3, c.spellSlotsUsed[0]);       // les emplacements normaux restent dépensés
        c.pactSlotsUsed = 1;
        c.applyLongRest();
        assertEquals(0, c.pactSlotsUsed);
        for (int i = 0; i < 9; i++) assertEquals(0, c.spellSlotsUsed[i]);
        assertTrue(c.sessionLog.get(0).startsWith(c.sessionLog.get(0).substring(0, 5)));
        assertTrue(c.sessionLog.get(0).contains("Repos long"));
        assertTrue(c.sessionLog.size() <= CharacterSheet.SESSION_LOG_MAX);
    }
}
