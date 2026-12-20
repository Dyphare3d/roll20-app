package com.roll20app.vttvault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Random;

/** Lot 6 : évaluation des expressions, avantage / désavantage, seuil critique (Random contrôlé). */
public class DiceRollsTest {

    /** Random qui rend une suite fixe de faces (1-indexées). */
    private static final class Seq extends Random {
        private final int[] faces;
        private int i = 0;
        Seq(int... faces) { this.faces = faces; }
        @Override public int nextInt(int bound) {
            int f = faces[i++ % faces.length];
            return Math.max(0, Math.min(bound - 1, f - 1));
        }
    }

    private static RulesEngine.ExpressionRoll roll(String expr, int mode, int crit, int... faces) {
        return RulesEngine.rollExpression(RulesEngine.parseDiceExpression(expr), mode, crit, new Seq(faces));
    }

    @Test
    public void normalAdvantageDisadvantage_onSingleD20() {
        assertEquals(12, roll("1d20+5", 0, 20, 7, 15).total);
        assertEquals(20, roll("1d20+5", 1, 20, 7, 15).total);   // avantage : max(7, 15)
        assertEquals(12, roll("1d20+5", -1, 20, 7, 15).total);  // désavantage : min(7, 15)
        assertEquals(15, roll("1d20+5", 1, 20, 7, 15).naturalD20);
    }

    @Test
    public void advantageIgnoredOnMultipleDice_andSignedGroups() {
        RulesEngine.ExpressionRoll r = roll("2d6 + 1d4 - 1", 1, 20, 3, 5, 2);
        assertEquals(3 + 5 + 2 - 1, r.total);
        assertEquals(3, r.parts.size());
        assertEquals(0, r.naturalD20);
        assertEquals(10 - 4, roll("1d10 - 1d4", 0, 20, 10, 4).total);
    }

    @Test
    public void criticalThreshold_andFumble() {
        assertTrue(roll("1d20", 0, 20, 20).critical);
        assertFalse(roll("1d20", 0, 20, 19).critical);
        assertTrue("Champion : 19-20", roll("1d20", 0, 19, 19).critical);
        assertTrue(roll("1d20", 0, 18, 18).critical);
        RulesEngine.ExpressionRoll f = roll("1d20+3", 0, 20, 1);
        assertTrue(f.fumble);
        assertFalse(f.critical);
        assertTrue("seuil borné à 2..20", roll("1d20", 0, -5, 2).critical);
        assertEquals(0, RulesEngine.rollExpression(null, 0, 20, new Random()).total);
    }

    @Test
    public void bigGroupsKeepTotalButNotDetail() {
        int[] faces = new int[20];
        java.util.Arrays.fill(faces, 2);
        RulesEngine.ExpressionRoll r = roll("20d6", 0, 20, faces);
        assertEquals(40, r.total);
        assertTrue(r.parts.isEmpty());
    }

    @Test
    public void upcast_scalesSpellDice() {
        RulesEngine.DiceSpec base = RulesEngine.parseFirstDice("8d6 feu");
        assertEquals(8, base.count);
        RulesEngine.DiceSpec up = RulesEngine.scaleSpellDice(base, 3, 5, 9); // emplacement niv. 5 : +2d6
        assertEquals(10, up.count);
        assertEquals(6, up.sides);
        assertEquals(8, RulesEngine.scaleSpellDice(base, 3, 2, 9).count);    // emplacement inférieur : pas de bonus
        RulesEngine.DiceSpec cantrip = RulesEngine.parseFirstDice("1d10");
        assertEquals(2, RulesEngine.scaleSpellDice(cantrip, 0, 0, 5).count); // tour de magie niv. 5 : x2
        assertEquals(4, RulesEngine.scaleSpellDice(cantrip, 0, 0, 17).count);
    }

    @Test
    public void modeResolution_cancelsOut() {
        assertEquals(0, RulesEngine.resolveMode(true, true));
        assertEquals(1, RulesEngine.resolveMode(true, false));
        assertEquals(-1, RulesEngine.resolveMode(false, true));
        assertEquals(0, RulesEngine.resolveMode(false, false));
    }
}
