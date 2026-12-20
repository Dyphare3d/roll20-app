package com.roll20app.vttvault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/** Ressources, repos, PV temporaires, sorts préparés, migration v1 → v2, jets de dés, annulations. */
public class SessionFeaturesTest {

    private static CharacterSheet sheet(CharacterSheet.ClassLevelEntry... entries) {
        CharacterSheet c = new CharacterSheet("t");
        c.classLevels.addAll(Arrays.asList(entries));
        c.syncSummaryFromClassLevels();
        return c;
    }

    private static CharacterSheet.ClassLevelEntry cl(String cls, String sub, int lvl) {
        return new CharacterSheet.ClassLevelEntry(cls, sub, lvl);
    }

    private static CharacterSheet.CompendiumEntry entry(CharacterSheet.CompendiumCategory cat, String name, int level) {
        return new CharacterSheet.CompendiumEntry("id_" + name, cat, name, "", level,
                Collections.<String>emptyList(), "résumé", "détails");
    }

    // --- Ressources -----------------------------------------------------------------------

    @Test
    public void classResources_areComputedAndKeepSpentUsesOnLevelChange() {
        CharacterSheet c = sheet(cl("Barbare", "", 5));
        c.syncClassResources();
        CharacterSheet.ResourcePool rage = c.findResource("res_rage");
        assertNotNull(rage);
        assertEquals(3, rage.max);
        assertEquals(CharacterSheet.ResourcePool.LONG_REST, rage.resetOn);
        rage.current = 1; // 2 rages dépensées
        c.classLevels.get(0).level = 6;
        c.syncSummaryFromClassLevels();
        c.syncClassResources();
        assertEquals(4, rage.max);
        assertEquals(2, rage.current);
    }

    @Test
    public void classResources_customPoolsAreKept_obsoleteAutoPoolsRemoved() {
        CharacterSheet c = sheet(cl("Moine", "", 4));
        c.resources.add(new CharacterSheet.ResourcePool("res_custom", "Potion", 2, "MANUAL", "", false));
        c.syncClassResources();
        assertNotNull(c.findResource("res_ki"));
        c.classLevels.clear();
        c.classLevels.add(cl("Guerrier", "", 1));
        c.syncSummaryFromClassLevels();
        c.syncClassResources();
        assertNull(c.findResource("res_ki"));
        assertNotNull(c.findResource("res_custom"));
        assertNotNull(c.findResource("res_second_wind"));
    }

    @Test
    public void channelDivinity_isASinglePoolInClericPaladinMulticlass() {
        CharacterSheet c = sheet(cl("Clerc", "", 6), cl("Paladin", "", 3));
        c.syncClassResources();
        int count = 0;
        for (CharacterSheet.ResourcePool p : c.resources) if (p.id.startsWith("res_channel_divinity")) count++;
        assertEquals(1, count);
        assertEquals(2, c.findResource("res_channel_divinity").max);
    }

    @Test
    public void rests_rechargeResourcesByResetType() {
        CharacterSheet c = sheet(cl("Moine", "", 5));
        c.syncClassResources();
        c.resources.add(new CharacterSheet.ResourcePool("res_dawn", "Bâton", 3, "DAWN", "", false));
        c.resources.add(new CharacterSheet.ResourcePool("res_manual", "Manuel", 3, "MANUAL", "", false));
        c.resources.add(new CharacterSheet.ResourcePool("res_long", "Long", 3, "LONG_REST", "", false));
        for (CharacterSheet.ResourcePool p : c.resources) p.current = 0;
        c.pactSlotsMax = 2;
        c.pactSlotsUsed = 2;

        c.finishShortRest();
        assertEquals(5, c.findResource("res_ki").current);
        assertEquals(0, c.findResource("res_long").current);
        assertEquals(0, c.findResource("res_dawn").current);
        assertEquals(0, c.pactSlotsUsed);

        c.applyLongRest();
        assertEquals(3, c.findResource("res_long").current);
        assertEquals(3, c.findResource("res_dawn").current);
        assertEquals(0, c.findResource("res_manual").current);
    }

    @Test
    public void resourcePool_jsonRoundTripAndResetNormalization() throws Exception {
        CharacterSheet.ResourcePool p = new CharacterSheet.ResourcePool("r1", "Ki", 5, "nimporte", "Moine", true);
        assertEquals(CharacterSheet.ResourcePool.MANUAL, p.resetOn);
        p.current = 2;
        CharacterSheet.ResourcePool back = CharacterSheet.ResourcePool.fromJson(p.toJson());
        assertEquals("Ki", back.label);
        assertEquals(2, back.current);
        assertEquals(5, back.max);
        assertTrue(back.autoManaged);
    }

    // --- Repos / PV temporaires / concentration --------------------------------------------

    @Test
    public void longRest_restoresHpEndsConcentrationAndRecoversHalfHitDice() {
        CharacterSheet c = sheet(cl("Guerrier", "", 6));
        c.hpMax = 50;
        c.hpCurrent = 10;
        c.hpTemp = 7;
        c.hitDiceCurrent = "0";
        c.concentrationSpell = "Bénédiction";
        Arrays.fill(c.spellSlotsUsed, 1);
        c.applyLongRest();
        assertEquals(50, c.hpCurrent);
        assertEquals(0, c.hpTemp);
        assertEquals("", c.concentrationSpell);
        assertEquals(3, c.getAvailableHitDice());
        for (int u : c.spellSlotsUsed) assertEquals(0, u);
        assertFalse(c.sessionLog.isEmpty());
    }

    @Test
    public void tempHp_notCumulativeAndAbsorbedFirst() {
        CharacterSheet c = sheet(cl("Guerrier", "", 1));
        c.gainTempHp(5);
        c.gainTempHp(3);
        assertEquals(5, c.hpTemp);
        c.gainTempHp(8);
        assertEquals(8, c.hpTemp);
        int[] r = RulesEngine.applyDamage(20, 8, 10);
        assertEquals(18, r[0]);
        assertEquals(0, r[1]);
        assertEquals(0, RulesEngine.gainTempHp(-4, -2));
    }

    @Test
    public void concentrationDc_isMax10OrHalfDamage() {
        assertEquals(10, RulesEngine.concentrationDc(1));
        assertEquals(10, RulesEngine.concentrationDc(21));
        assertEquals(11, RulesEngine.concentrationDc(22));
        assertEquals(25, RulesEngine.concentrationDc(50));
    }

    @Test
    public void sessionLog_isBoundedTo50() {
        CharacterSheet c = new CharacterSheet("t");
        for (int i = 0; i < 80; i++) c.addLog("entrée " + i);
        assertEquals(50, c.sessionLog.size());
    }

    // --- Sorts préparés -----------------------------------------------------------------

    @Test
    public void preparedLimit_followsClassFormulas() {
        CharacterSheet cleric = sheet(cl("Clerc", "", 5));
        cleric.setAbility("wis", 16);
        assertEquals(8, cleric.getPreparedSpellLimit());

        CharacterSheet pal = sheet(cl("Paladin", "", 1));
        assertEquals(-1, pal.getPreparedSpellLimit());
        pal.classLevels.get(0).level = 5;
        pal.setAbility("cha", 14);
        assertEquals(4, pal.getPreparedSpellLimit());

        CharacterSheet wiz = sheet(cl("Magicien", "", 1));
        wiz.setAbility("int", 6);
        assertEquals(1, wiz.getPreparedSpellLimit()); // minimum 1

        assertEquals(-1, sheet(cl("Ensorceleur", "", 5)).getPreparedSpellLimit());
        CharacterSheet multi = sheet(cl("Clerc", "", 3), cl("Magicien", "", 2));
        multi.setAbility("wis", 14);
        multi.setAbility("int", 12);
        assertEquals((2 + 3) + (1 + 2), multi.getPreparedSpellLimit());
    }

    @Test
    public void preparedCounter_excludesCantripsAndAlwaysPrepared() {
        CharacterSheet c = sheet(cl("Clerc", "", 3));
        c.spells.add(new CharacterSheet.SpellItem(0, "Flamme sacrée", "", ""));
        c.spells.add(new CharacterSheet.SpellItem(1, "Bénédiction", "", ""));
        CharacterSheet.SpellItem notPrepared = new CharacterSheet.SpellItem(1, "Injonction", "", "");
        notPrepared.prepared = false;
        c.spells.add(notPrepared);
        CharacterSheet.SpellItem always = new CharacterSheet.SpellItem(1, "Soins", "", "");
        always.alwaysPrepared = true;
        c.spells.add(always);
        assertEquals(1, c.countPreparedAgainstLimit());
        assertFalse(c.isSpellUsable(notPrepared));
        assertTrue(c.isSpellUsable(always));
        assertTrue(c.isSpellUsable(c.spells.get(0)));
        // Lanceur à sorts connus : tous utilisables.
        CharacterSheet sorc = sheet(cl("Ensorceleur", "", 3));
        sorc.spells.add(notPrepared);
        assertTrue(sorc.isSpellUsable(notPrepared));
    }

    @Test
    public void spellFlags_surviveJsonRoundTrip() throws Exception {
        CharacterSheet c = sheet(cl("Clerc", "", 3));
        CharacterSheet.SpellItem s = new CharacterSheet.SpellItem(1, "Détection de la magie", "Divination", "");
        s.ritual = true;
        s.concentration = true;
        s.prepared = false;
        c.spells.add(s);
        CharacterSheet back = CharacterSheet.fromJson(c.toJson());
        CharacterSheet.SpellItem b = back.findSpell("Détection de la magie");
        assertNotNull(b);
        assertTrue(b.isRitual());
        assertTrue(b.isConcentration());
        assertFalse(b.prepared);
    }

    // --- Migration v1 → v2 ---------------------------------------------------------------

    @Test
    public void migration_v1ToV2_fillsDefaultsAndAliases() throws Exception {
        JSONObject v1 = new JSONObject();
        v1.put("id", "old");
        v1.put("name", "Ancien");
        v1.put("tempHp", 6);
        v1.put("concentratingSpellName", "Bouclier de la foi");
        JSONArray spells = new JSONArray();
        spells.put(new JSONObject().put("level", 1).put("name", "Soins").put("school", "").put("notes", "")
                .put("sourceSubclass", "Domaine de la Vie"));
        v1.put("spells", spells);
        v1.put("classLevels", new JSONArray().put(new JSONObject()
                .put("className", "Clerc").put("subclassName", "Domaine de la Vie").put("level", 3)));

        JSONObject migrated = CharacterSheet.migrateFromJson(v1);
        assertEquals(CharacterSheet.SCHEMA_VERSION, migrated.getInt("schemaVersion"));
        assertEquals(6, migrated.getInt("hpTemp"));
        assertEquals("Bouclier de la foi", migrated.getString("concentrationSpell"));
        assertTrue(migrated.getJSONArray("spells").getJSONObject(0).getBoolean("prepared"));
        assertFalse(v1.has("schemaVersion")); // l'original n'est pas modifié

        CharacterSheet c = CharacterSheet.fromJson(v1);
        assertEquals(6, c.hpTemp);
        assertEquals("Bouclier de la foi", c.concentrationSpell);
        CharacterSheet.SpellItem s = c.findSpell("Soins");
        assertNotNull(s);
        assertTrue(s.prepared);
        assertEquals("Domaine de la Vie", s.getSourceSubclass());
        assertEquals(CharacterSheet.SCHEMA_VERSION, c.toJson().getInt("schemaVersion"));
    }

    @Test
    public void migration_toleratesNullAndGarbage() throws Exception {
        assertEquals(CharacterSheet.SCHEMA_VERSION, CharacterSheet.migrateFromJson(null).getInt("schemaVersion"));
        JSONObject bad = new JSONObject().put("tempHp", JSONObject.NULL).put("concentratingSpellName", JSONObject.NULL)
                .put("spells", new JSONArray().put(JSONObject.NULL));
        CharacterSheet c = CharacterSheet.fromJson(bad);
        assertNotNull(c);
        assertEquals(0, c.hpTemp);
        assertEquals("", c.concentrationSpell);
    }

    // --- Annulation de montée de niveau --------------------------------------------------

    @Test
    public void levelSnapshots_areBoundedTo3AndPopInOrder() {
        CharacterSheet c = sheet(cl("Guerrier", "", 1));
        for (int lvl = 2; lvl <= 5; lvl++) {
            c.captureLevelSnapshot();
            c.classLevels.get(0).level = lvl;
            c.syncSummaryFromClassLevels();
        }
        assertEquals(CharacterSheet.LEVEL_SNAPSHOT_MAX, c.getLevelSnapshotCount());
        CharacterSheet r1 = c.restoreLevelSnapshot();
        assertEquals(4, r1.getTotalLevel());
        assertEquals(2, r1.getLevelSnapshotCount());
        CharacterSheet r2 = r1.restoreLevelSnapshot();
        assertEquals(3, r2.getTotalLevel());
        CharacterSheet r3 = r2.restoreLevelSnapshot();
        assertEquals(2, r3.getTotalLevel());
        assertFalse(r3.hasLevelSnapshot());
        assertNull(r3.restoreLevelSnapshot());
        assertEquals(c.id, r3.id);
    }

    // --- Dés / critiques -----------------------------------------------------------------

    @Test
    public void diceExpression_parsesAndRejects() {
        RulesEngine.DiceExpression e = RulesEngine.parseDiceExpression("2d6 + 1d4 - 1");
        assertNotNull(e);
        assertEquals(2, e.groups.size());
        assertEquals(-1, e.flat);
        assertFalse(e.hasD20());
        RulesEngine.DiceExpression d = RulesEngine.parseDiceExpression("d20+5");
        assertNotNull(d);
        assertTrue(d.hasD20());
        assertEquals(5, d.flat);
        assertNull(RulesEngine.parseDiceExpression("bonjour"));
        assertNull(RulesEngine.parseDiceExpression("500d6"));
        assertNull(RulesEngine.parseDiceExpression(null));
        String extracted = RulesEngine.extractDiceExpression("Épée longue : 1d8 + 3 tranchant");
        assertNotNull(extracted);
        assertEquals("1d8+3", extracted.replace(" ", ""));
        assertNull(RulesEngine.extractDiceExpression("aucun dé ici"));
    }

    @Test
    public void critThreshold_championOnly() {
        assertEquals(20, RulesEngine.critThreshold(sheet(cl("Guerrier", "Maître de guerre", 10))));
        assertEquals(20, RulesEngine.critThreshold(sheet(cl("Guerrier", "Champion", 2))));
        assertEquals(19, RulesEngine.critThreshold(sheet(cl("Guerrier", "Champion", 3))));
        assertEquals(18, RulesEngine.critThreshold(sheet(cl("Guerrier", "Champion", 15))));
        assertEquals(20, RulesEngine.critThreshold(null));
    }

    // --- Compendium → fiche / emplacements -----------------------------------------------

    @Test
    public void addCompendiumEntry_dedupesSpellsAndFeaturesAndStacksEquipment() {
        CharacterSheet c = new CharacterSheet("t");
        c.addCompendiumEntryToSheet(entry(CharacterSheet.CompendiumCategory.SPELLS, "Boule de feu", 3));
        c.addCompendiumEntryToSheet(entry(CharacterSheet.CompendiumCategory.SPELLS, "  boule de FEU ", 3));
        c.addCompendiumEntryToSheet(entry(CharacterSheet.CompendiumCategory.FEATURES, "Vision dans le noir", 0));
        c.addCompendiumEntryToSheet(entry(CharacterSheet.CompendiumCategory.FEATURES, "vision dans le noir", 0));
        c.addCompendiumEntryToSheet(entry(CharacterSheet.CompendiumCategory.EQUIPMENT, "Torche", 0));
        c.addCompendiumEntryToSheet(entry(CharacterSheet.CompendiumCategory.EQUIPMENT, "Torche", 0));
        c.addCompendiumEntryToSheet(null);
        assertEquals(1, c.spells.size());
        assertEquals(1, c.features.size());
        assertEquals(1, c.equipment.size());
        assertEquals(2, c.equipment.get(0).qty);
        // Niveau borné 0..9.
        c.addCompendiumEntryToSheet(entry(CharacterSheet.CompendiumCategory.SPELLS, "Souhait", 12));
        assertEquals(9, c.findSpell("Souhait").level);
    }

    @Test
    public void spellSlots_areCappedByTheMulticlassTable() {
        int[] slots = RulesEngine.computeSpellSlots(Arrays.asList(cl("Magicien", "", 10), cl("Clerc", "", 10)));
        assertNotNull(slots);
        assertEquals(4, slots[0]);
        assertEquals(1, slots[8]);
        assertEquals(Arrays.toString(Dnd5eCompendium.getFullCasterSlots(20)),
                Arrays.toString(Dnd5eCompendium.getFullCasterSlots(25)));
        int[] pal1 = RulesEngine.computeSpellSlots(Collections.singletonList(cl("Paladin", "", 1)));
        assertNotNull(pal1);
        for (int s : pal1) assertEquals(0, s);
    }
}
