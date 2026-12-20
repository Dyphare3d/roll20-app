package com.roll20app.vttvault;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class RulesEngineTest {

    private static List<CharacterSheet.ClassLevelEntry> classes(Object... nameLevelPairs) {
        CharacterSheet.ClassLevelEntry[] out = new CharacterSheet.ClassLevelEntry[nameLevelPairs.length / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = new CharacterSheet.ClassLevelEntry((String) nameLevelPairs[2 * i], "", (Integer) nameLevelPairs[2 * i + 1]);
        }
        return Arrays.asList(out);
    }

    // ---- Dés de vie (hitDiceCurrent) ----

    @Test
    public void countHitDice_readsPlainNumbersAndGroupedPools() {
        assertEquals(3, RulesEngine.countHitDice("3", 0));
        assertEquals(3, RulesEngine.countHitDice("3d8", 0));
        // Régression : l'ancien code concaténait les chiffres ("2d8 + 1d10" -> 28110).
        assertEquals(3, RulesEngine.countHitDice("2d8 + 1d10", 0));
        assertEquals(5, RulesEngine.countHitDice(" ", 5));
        assertEquals(4, RulesEngine.countHitDice(null, 4));
        assertEquals(0, RulesEngine.countHitDice("aucun", -2));
    }

    @Test
    public void parseHitDicePool_groupsBySides() {
        Map<Integer, Integer> pool = RulesEngine.parseHitDicePool("2d8 + 1d10 + 1d8");
        assertEquals(Integer.valueOf(3), pool.get(8));
        assertEquals(Integer.valueOf(1), pool.get(10));
        assertEquals(10, RulesEngine.largestHitDie("2d8 + 1d10", 6));
        assertEquals(6, RulesEngine.largestHitDie("", 6));
    }

    @Test
    public void longRest_recoversHalfTotalMinimumOne() {
        assertEquals(4, RulesEngine.hitDiceAfterLongRest(8, 0));
        assertEquals(1, RulesEngine.hitDiceAfterLongRest(1, 0));
        assertEquals(5, RulesEngine.hitDiceAfterLongRest(5, 4));
        assertEquals(3, RulesEngine.hitDiceAfterLongRest(3, 2));
        assertEquals(6, RulesEngine.hitDiceAfterLongRest(6, 99)); // borné au total
    }

    @Test
    public void shortRestHeal_atLeastOnePerDie() {
        assertEquals(7, RulesEngine.shortRestHeal(5, 2));
        assertEquals(1, RulesEngine.shortRestHeal(1, -3)); // minimum 1 PV par dé
    }

    // ---- PV temporaires, soins, concentration ----

    @Test
    public void applyDamage_tempHpAbsorbFirst() {
        assertArrayEquals(new int[]{20, 2, 3}, RulesEngine.applyDamage(20, 5, 3));
        assertArrayEquals(new int[]{15, 0, 5}, RulesEngine.applyDamage(20, 5, 10));
        assertArrayEquals(new int[]{0, 0, 0}, RulesEngine.applyDamage(4, 0, 50));
        assertArrayEquals(new int[]{10, 3, 0}, RulesEngine.applyDamage(10, 3, -4));
    }

    @Test
    public void applyHealing_cappedAtMax() {
        assertEquals(30, RulesEngine.applyHealing(25, 30, 10));
        assertEquals(12, RulesEngine.applyHealing(0, 30, 12));
    }

    @Test
    public void concentrationDc_isMaxOfTenAndHalfDamage() {
        assertEquals(10, RulesEngine.concentrationDc(5));
        assertEquals(10, RulesEngine.concentrationDc(21));
        assertEquals(11, RulesEngine.concentrationDc(22));
        assertEquals(15, RulesEngine.concentrationDc(30));
    }

    // ---- Emplacements multiclasse & pacte ----

    @Test
    public void spellSlots_singleClassUsesOwnTable() {
        assertArrayEquals(new int[]{4, 3, 2, 0, 0, 0, 0, 0, 0}, RulesEngine.computeSpellSlots(classes("Magicien", 5)));
        // Paladin 3 : table des demi-lanceurs (3 emplacements de niv. 1).
        assertArrayEquals(new int[]{3, 0, 0, 0, 0, 0, 0, 0, 0}, RulesEngine.computeSpellSlots(classes("Paladin", 3)));
    }

    @Test
    public void spellSlots_multiclassUsesCasterLevel() {
        // Paladin 3 (=1) + Magicien 2 (=2) -> niveau de lanceur 3.
        assertEquals(3, RulesEngine.computeCasterLevel(classes("Paladin", 3, "Magicien", 2)));
        assertArrayEquals(new int[]{4, 2, 0, 0, 0, 0, 0, 0, 0},
                RulesEngine.computeSpellSlots(classes("Paladin", 3, "Magicien", 2)));
    }

    @Test
    public void spellSlots_artificerRoundsUp() {
        // Artificier 3 : table complète au niveau ceil(3/2) = 2 -> 3 emplacements de niv. 1.
        assertArrayEquals(new int[]{3, 0, 0, 0, 0, 0, 0, 0, 0},
                RulesEngine.computeSpellSlots(classes("Thanatomancer Artificer", 3)));
    }

    @Test
    public void spellSlots_unknownClassLeavesSlotsUntouched() {
        assertNull(RulesEngine.computeSpellSlots(classes("Classe maison", 4)));
        assertNull(RulesEngine.computeSpellSlots(classes("Guerrier", 4)));
    }

    @Test
    public void pactMagic_isSeparatedFromMulticlassSlots() {
        assertArrayEquals(new int[9], RulesEngine.computeSpellSlots(classes("Occultiste", 3)));
        assertArrayEquals(new int[]{2, 2}, RulesEngine.computePactMagic(classes("Occultiste", 3)));
        // Occultiste 3 + Magicien 2 : emplacements du Magicien seul + pacte à part.
        assertArrayEquals(new int[]{3, 0, 0, 0, 0, 0, 0, 0, 0},
                RulesEngine.computeSpellSlots(classes("Occultiste", 3, "Magicien", 2)));
        assertArrayEquals(new int[]{2, 2}, RulesEngine.computePactMagic(classes("Occultiste", 3, "Magicien", 2)));
        assertArrayEquals(new int[]{4, 5}, Dnd5eCompendium.getPactMagic(17));
        assertArrayEquals(new int[]{0, 0}, Dnd5eCompendium.getPactMagic(0));
    }

    // ---- Dés de sorts ----

    @Test
    public void parseFirstDice_readsCountSidesBonus() {
        RulesEngine.DiceSpec d = RulesEngine.parseFirstDice("Sphère de 6 m : 8d6 dégâts de feu");
        assertNotNull(d);
        assertEquals(8, d.count);
        assertEquals(6, d.sides);
        RulesEngine.DiceSpec h = RulesEngine.parseFirstDice("soigne 1d4 + 4 PV");
        assertEquals(4, h.bonus);
        assertNull(RulesEngine.parseFirstDice("aucun dé"));
        assertNull(RulesEngine.parseFirstDice(null));
    }

    @Test
    public void scaleSpellDice_upcastAndCantrips() {
        RulesEngine.DiceSpec fireball = new RulesEngine.DiceSpec(8, 6, 0);
        assertEquals(10, RulesEngine.scaleSpellDice(fireball, 3, 5, 9).count);
        assertEquals(8, RulesEngine.scaleSpellDice(fireball, 3, 3, 9).count);
        RulesEngine.DiceSpec firebolt = new RulesEngine.DiceSpec(1, 10, 0);
        assertEquals(1, RulesEngine.scaleSpellDice(firebolt, 0, 0, 4).count);
        assertEquals(2, RulesEngine.scaleSpellDice(firebolt, 0, 0, 5).count);
        assertEquals(4, RulesEngine.scaleSpellDice(firebolt, 0, 0, 17).count);
    }

    // ---- Conditions ----

    @Test
    public void conditions_adjustRolls() {
        RulesEngine.RollAdjust poisonedAtk = RulesEngine.conditionAdjust(
                Collections.singletonList("POISONED"), RulesEngine.RollKind.ATTACK, null);
        assertEquals(-1, poisonedAtk.mode());

        RulesEngine.RollAdjust cancel = RulesEngine.conditionAdjust(
                Arrays.asList("POISONED", "INVISIBLE"), RulesEngine.RollKind.ATTACK, null);
        assertEquals(0, cancel.mode());

        assertTrue(RulesEngine.conditionAdjust(Collections.singletonList("PARALYZED"),
                RulesEngine.RollKind.SAVE, "dex").autoFail);
        assertFalse(RulesEngine.conditionAdjust(Collections.singletonList("PARALYZED"),
                RulesEngine.RollKind.SAVE, "con").autoFail);

        assertEquals(-1, RulesEngine.conditionAdjust(Collections.singletonList("RESTRAINED"),
                RulesEngine.RollKind.SAVE, "dex").mode());
        assertEquals(0, RulesEngine.conditionAdjust(Collections.singletonList("RESTRAINED"),
                RulesEngine.RollKind.SAVE, "wis").mode());
        assertEquals(-1, RulesEngine.conditionAdjust(Collections.singletonList("Empoisonné"),
                RulesEngine.RollKind.SKILL, "dex").mode());
        assertEquals(0, RulesEngine.conditionAdjust(Collections.singletonList("inconnue"),
                RulesEngine.RollKind.ATTACK, null).mode());
    }
}
