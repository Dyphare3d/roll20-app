package com.roll20app.vttvault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Collections;
import java.util.List;

/** Épuisement par niveaux, encombrement, annulation des PV et rendu paginé du compendium. */
public class FreeHandFeaturesTest {

    // --- Épuisement ---------------------------------------------------------------------------

    @Test
    public void exhaustion_levelsAreClampedAndSyncTheCondition() {
        CharacterSheet c = CharacterSheet.createEsyPreset();
        c.conditions.clear();
        c.setExhaustionLevel(3);
        assertEquals(3, c.exhaustionLevel);
        assertTrue(c.hasCondition("EXHAUSTION"));
        c.setExhaustionLevel(42);
        assertEquals(RulesEngine.EXHAUSTION_MAX, c.exhaustionLevel);
        c.setExhaustionLevel(-5);
        assertEquals(0, c.exhaustionLevel);
        assertFalse(c.hasCondition("EXHAUSTION"));
    }

    @Test
    public void exhaustion_rollEffectsDependOnLevel() {
        List<String> conds = Collections.singletonList("EXHAUSTION");
        // Niveau 1 : tests seulement.
        assertEquals(-1, RulesEngine.conditionAdjust(conds, RulesEngine.RollKind.SKILL, "dex", 1).mode());
        assertEquals(0, RulesEngine.conditionAdjust(conds, RulesEngine.RollKind.ATTACK, null, 2).mode());
        assertEquals(0, RulesEngine.conditionAdjust(conds, RulesEngine.RollKind.SAVE, "con", 2).mode());
        // Niveau 3 : attaques et sauvegardes aussi.
        assertEquals(-1, RulesEngine.conditionAdjust(conds, RulesEngine.RollKind.ATTACK, null, 3).mode());
        assertEquals(-1, RulesEngine.conditionAdjust(conds, RulesEngine.RollKind.SAVE, "con", 3).mode());
        // Ancien appel sans niveau : comportement historique (niveau 1).
        assertEquals(0, RulesEngine.conditionAdjust(conds, RulesEngine.RollKind.ATTACK, null).mode());
        assertEquals(-1, RulesEngine.conditionAdjust(conds, RulesEngine.RollKind.ABILITY_CHECK, "str").mode());
    }

    @Test
    public void exhaustion_sheetRollAdjustUsesLevel() {
        CharacterSheet c = CharacterSheet.createEsyPreset();
        c.conditions.clear();
        assertEquals(0, c.rollAdjust(RulesEngine.RollKind.ATTACK, null).mode());
        c.setExhaustionLevel(4);
        RulesEngine.RollAdjust adj = c.rollAdjust(RulesEngine.RollKind.ATTACK, null);
        assertEquals(-1, adj.mode());
        assertTrue(adj.reasons.get(0).contains("niv. 4"));
    }

    @Test
    public void exhaustion_effectsAreCumulative() {
        assertTrue(RulesEngine.exhaustionEffects(0).isEmpty());
        assertEquals(3, RulesEngine.exhaustionEffects(3).size());
        assertTrue(RulesEngine.exhaustionEffects(6).get(5).contains("Mort"));
        assertEquals(6, RulesEngine.exhaustionEffects(99).size());
        assertEquals("😩 Épuisement : aucun", EffectsDialogs.exhaustionTitle(0));
        assertEquals("😩 Épuisement : niveau 2 / 6", EffectsDialogs.exhaustionTitle(2));
    }

    @Test
    public void exhaustion_speedIsHalvedThenZero() {
        assertEquals("30 ft", RulesEngine.speedWithExhaustion("30 ft", 1));
        assertEquals("15 ft (÷2)", RulesEngine.speedWithExhaustion("30 ft", 2));
        assertEquals("Marche 4,5 m (÷2)", RulesEngine.speedWithExhaustion("Marche 9 m", 3));
        assertEquals("0 (épuisement)", RulesEngine.speedWithExhaustion("30 ft", 5));
        assertEquals("", RulesEngine.speedWithExhaustion(null, 2));
    }

    @Test
    public void exhaustion_longRestRemovesOneLevel() {
        CharacterSheet c = CharacterSheet.createEsyPreset();
        c.conditions.clear();
        c.setExhaustionLevel(2);
        String summary = c.applyLongRest();
        assertEquals(1, c.exhaustionLevel);
        assertTrue(summary.contains("épuisement niv. 1"));
        assertTrue(c.applyLongRest().contains("épuisement dissipé"));
        assertEquals(0, c.exhaustionLevel);
        assertFalse(c.hasCondition("EXHAUSTION"));
        assertFalse(c.applyLongRest().contains("puisement"));
    }

    @Test
    public void exhaustion_jsonRoundTripAndLegacyMigration() throws Exception {
        CharacterSheet c = CharacterSheet.createEsyPreset();
        c.conditions.clear();
        c.setExhaustionLevel(4);
        CharacterSheet back = CharacterSheet.fromJson(c.toJson());
        assertEquals(4, back.exhaustionLevel);
        assertTrue(back.hasCondition("EXHAUSTION"));

        // Ancienne sauvegarde : condition cochée, pas de niveau → niveau 1.
        JSONObject legacy = c.toJson();
        legacy.remove("exhaustionLevel");
        assertEquals(1, CharacterSheet.fromJson(legacy).exhaustionLevel);

        // Valeur JSON null : niveau 0, puis 1 grâce à la condition.
        JSONObject nul = c.toJson();
        nul.put("exhaustionLevel", JSONObject.NULL);
        assertEquals(1, CharacterSheet.fromJson(nul).exhaustionLevel);

        // Niveau sans condition (incohérent) : la condition fait foi.
        JSONObject orphan = c.toJson();
        orphan.put("conditions", new org.json.JSONArray());
        assertEquals(0, CharacterSheet.fromJson(orphan).exhaustionLevel);

        // Fiche sans épuisement : aucune condition ajoutée.
        JSONObject none = CharacterSheet.createZurvekPreset().toJson();
        none.remove("exhaustionLevel");
        CharacterSheet z = CharacterSheet.fromJson(none);
        assertEquals(0, z.exhaustionLevel);
        assertFalse(z.hasCondition("EXHAUSTION"));
    }

    @Test
    public void exhaustion_impactLinesIncludeAttacksFromLevel3() {
        List<String> conds = Collections.singletonList("EXHAUSTION");
        assertEquals(1, EffectsDialogs.rollImpactLines(conds).size());
        assertEquals(4, EffectsDialogs.rollImpactLines(conds, 3).size());
    }

    // --- Encombrement -------------------------------------------------------------------------

    @Test
    public void encumbrance_capacityAndSuffix() {
        assertEquals(150, InventoryRules.carryCapacity(10));
        assertEquals(0, InventoryRules.carryCapacity(-3));
        assertEquals(" / 150 lb", InventoryRules.encumbranceSuffix(40, 10));
        assertTrue(InventoryRules.encumbranceSuffix(151, 10).contains("surchargé"));
        assertTrue(InventoryRules.encumbranceSuffix(301, 10).contains("immobilisé"));
        assertEquals("", InventoryRules.encumbranceSuffix(10, 0));
    }

    @Test
    public void encumbrance_carriedSummaryIncludesCoinsAndCapacity() {
        CharacterSheet c = CharacterSheet.createEsyPreset();
        String s = CombatTabController.carriedSummary(c);
        assertTrue(s, s.contains(" / " + (c.getAbility("str") * 15) + " lb"));
    }

    // --- Annulation des PV --------------------------------------------------------------------

    private static HpHistory.State st(int hp, int temp) {
        return new HpHistory.State(hp, temp, new boolean[3], new boolean[3], "");
    }

    @Test
    public void hpHistory_undoesStepByStep() {
        HpHistory h = new HpHistory();
        h.reset(st(20, 0));
        assertFalse(h.canUndo());
        h.observe(st(20, 0)); // inchangé : rien empilé
        assertFalse(h.canUndo());
        h.observe(st(12, 0));
        h.observe(st(12, 5));
        assertEquals(2, h.size());
        assertEquals("PV temp. 5 → 0", h.undoLabel(st(12, 5)));
        assertEquals(st(12, 0), h.undo());
        assertEquals("PV 12 → 20", h.undoLabel(st(12, 0)));
        assertEquals(st(20, 0), h.undo());
        assertNull(h.undo());
        // Après une annulation, observer l'état restauré n'empile rien.
        h.observe(st(20, 0));
        assertFalse(h.canUndo());
    }

    @Test
    public void hpHistory_isBoundedAndResetPerSheet() {
        HpHistory h = new HpHistory();
        h.reset(st(50, 0));
        for (int i = 49; i > 20; i--) h.observe(st(i, 0));
        assertEquals(HpHistory.MAX, h.size());
        h.reset(st(7, 0));
        assertFalse(h.canUndo());
    }

    @Test
    public void hpHistory_restoresDeathSavesAndConcentration() {
        CharacterSheet c = CharacterSheet.createEsyPreset();
        c.concentrationSpell = "Bénédiction";
        HpHistory h = new HpHistory();
        h.reset(HpHistory.State.of(c));
        c.hpCurrent = 0;
        c.deathFail[0] = true;
        c.concentrationSpell = "";
        h.observe(HpHistory.State.of(c));
        HpHistory.State prev = h.undo();
        prev.applyTo(c);
        assertFalse(c.deathFail[0]);
        assertEquals("Bénédiction", c.concentrationSpell);
        assertTrue(c.hpCurrent > 0);
        // L'instantané est une copie : modifier la fiche ne l'altère pas.
        c.deathSuccess[1] = true;
        assertFalse(prev.success[1]);
    }

    // --- Compendium paginé --------------------------------------------------------------------

    @Test
    public void compendium_pagesAreBounded() {
        assertEquals(40, CompendiumTabView.PAGE_SIZE);
        assertEquals(40, CompendiumTabView.nextPageEnd(0, 500));
        assertEquals(80, CompendiumTabView.nextPageEnd(40, 500));
        assertEquals(55, CompendiumTabView.nextPageEnd(40, 55));
        assertEquals(CompendiumTabView.MAX_RENDERED, CompendiumTabView.nextPageEnd(120, 500));
        assertEquals(0, CompendiumTabView.nextPageEnd(0, 0));
    }
}
