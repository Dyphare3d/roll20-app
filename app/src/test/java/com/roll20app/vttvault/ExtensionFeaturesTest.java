package com.roll20app.vttvault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Extension fonctionnalités : combat, magie, inventaire, campagne. */
public class ExtensionFeaturesTest {

    private static CharacterSheet sheet() {
        CharacterSheet s = new CharacterSheet("t");
        s.hpMax = 30;
        s.hpCurrent = 30;
        return s;
    }

    // ---------------------------------------------------------------- Combat

    @Test
    public void tempHpAbsorbedBeforeHp_withResistance() {
        CharacterSheet s = sheet();
        s.hpTemp = 5;
        // 21 dégâts, résistance -> 10 ; 5 absorbés par les PV temporaires, 5 sur les PV.
        CombatMath.DamageOutcome o = CombatMath.applyDamage(s, 21, CombatMath.DamageModifier.RESISTANCE, false);
        assertEquals(10, o.effective);
        assertEquals(5, o.absorbedByTemp);
        assertEquals(0, s.hpTemp);
        assertEquals(25, s.hpCurrent);
    }

    @Test
    public void vulnerabilityAndImmunity() {
        CharacterSheet s = sheet();
        s.hpTemp = 3;
        CombatMath.DamageOutcome o = CombatMath.applyDamage(s, 4, CombatMath.DamageModifier.VULNERABILITY, false);
        assertEquals(8, o.effective);
        assertEquals(3, o.absorbedByTemp);
        assertEquals(25, s.hpCurrent);
        CombatMath.DamageOutcome imm = CombatMath.applyDamage(s, 50, CombatMath.DamageModifier.IMMUNITY, false);
        assertEquals(0, imm.effective);
        assertEquals(25, s.hpCurrent);
        assertEquals(7, CombatMath.DamageModifier.RESISTANCE.apply(15)); // arrondi inférieur
    }

    @Test
    public void damageTriggersConcentrationSave_andZeroHpBreaksIt() {
        CharacterSheet s = sheet();
        s.concentrationSpell = "Bénédiction";
        CombatMath.DamageOutcome o = CombatMath.applyDamage(s, 24, CombatMath.DamageModifier.NORMAL, false);
        assertTrue(o.concentrationCheckNeeded);
        assertEquals(12, o.concentrationDc);
        CombatMath.DamageOutcome down = CombatMath.applyDamage(s, 10, CombatMath.DamageModifier.NORMAL, false);
        assertTrue(down.droppedToZero);
        assertFalse(s.isConcentrating());
    }

    @Test
    public void parseHpChange_signsAndDice() {
        CombatMath.HpChange dmg = CombatMath.parseHpChange("-12", true, new Random(1));
        assertNotNull(dmg);
        assertFalse(dmg.heal);
        assertEquals(12, dmg.amount);
        CombatMath.HpChange heal = CombatMath.parseHpChange("+8", false, new Random(1));
        assertTrue(heal.heal);
        assertEquals(8, heal.amount);
        CombatMath.HpChange dice = CombatMath.parseHpChange("2d6+3", false, new Random(42));
        assertFalse(dice.heal);
        assertTrue(dice.amount >= 5 && dice.amount <= 15);
        assertNull(CombatMath.parseHpChange("abc", false, new Random()));
    }

    @Test
    public void deathSaves_rulesAndResetOnHeal() {
        CharacterSheet s = sheet();
        s.hpCurrent = 0;
        assertEquals(CombatMath.DeathSaveResult.SUCCESS, s.recordDeathSave(12));
        assertEquals(CombatMath.DeathSaveResult.DOUBLE_FAILURE, s.recordDeathSave(1));
        assertEquals(2, s.getDeathFailureCount());
        assertEquals(CombatMath.DeathSaveResult.DEAD, s.recordDeathSave(5));
        assertTrue(s.isDead());

        CharacterSheet t = sheet();
        t.hpCurrent = 0;
        t.recordDeathSave(3);
        assertEquals(CombatMath.DeathSaveResult.REVIVED, t.recordDeathSave(20));
        assertEquals(1, t.hpCurrent);
        assertEquals(0, t.getDeathFailureCount());

        CharacterSheet u = sheet();
        u.hpCurrent = 0;
        u.recordDeathSave(4);
        u.heal(5);
        assertEquals(0, u.getDeathFailureCount());

        CharacterSheet v = sheet();
        v.hpCurrent = 0;
        v.recordDeathSave(10);
        v.recordDeathSave(11);
        assertEquals(CombatMath.DeathSaveResult.STABILIZED, v.recordDeathSave(19));
        v.applyLongRest();
        assertEquals(0, v.getDeathSuccessCount());
    }

    @Test
    public void damageAtZeroAddsFailures_massiveDamageKills() {
        CharacterSheet s = sheet();
        s.hpCurrent = 0;
        CombatMath.DamageOutcome o = CombatMath.applyDamage(s, 3, CombatMath.DamageModifier.NORMAL, true);
        assertEquals(2, o.deathFailuresAdded);
        CharacterSheet m = sheet();
        m.hpCurrent = 10;
        CombatMath.DamageOutcome massive = CombatMath.applyDamage(m, 40, CombatMath.DamageModifier.NORMAL, false);
        assertTrue(massive.dead);
    }

    @Test
    public void initiative_sortTurnsAndRounds_roundTrip() throws Exception {
        InitiativeTracker t = new InitiativeTracker();
        t.add("Gobelin", 12, false);
        t.add("Ogre", 5, false);
        t.setPlayer("Esy", 17);
        assertEquals("Esy", t.combatants.get(0).name);
        assertEquals("Esy", t.nextTurn().name);
        assertEquals(1, t.round);
        t.nextTurn();
        assertEquals("Ogre", t.nextTurn().name);
        assertEquals("Esy", t.nextTurn().name);
        assertEquals(2, t.round);
        t.setDescending(false);
        assertEquals("Ogre", t.combatants.get(0).name);
        assertEquals("Esy", t.current().name); // le tour suit le combattant, pas l'index

        CharacterSheet s = sheet();
        s.initiativeTracker.readJson(t.toJson());
        CharacterSheet back = CharacterSheet.fromJson(new JSONObject(s.toJson().toString()));
        assertEquals(3, back.initiativeTracker.combatants.size());
        assertEquals(2, back.initiativeTracker.round);
        assertFalse(back.initiativeTracker.descending);
    }

    // ---------------------------------------------------------------- Magie

    @Test
    public void slotConsumption_standardVersusPact() {
        CharacterSheet s = sheet();
        s.spellSlotsMax[0] = 2;
        s.spellSlotsMax[2] = 1;
        s.pactSlotsMax = 2;
        s.pactSlotLevel = 3;
        assertEquals(1, SpellCasting.consumeSpellSlot(s, 1, 1, false));
        assertEquals(1, s.spellSlotsUsed[0]);
        assertEquals(0, s.pactSlotsUsed);
        // Pacte : lance au niveau du pacte, décrémente uniquement pactSlotsUsed.
        assertEquals(3, SpellCasting.consumeSpellSlot(s, 1, 1, true));
        assertEquals(1, s.pactSlotsUsed);
        assertEquals(1, s.spellSlotsUsed[0]);
        // Surclassement standard au niveau 3.
        assertEquals(3, SpellCasting.consumeSpellSlot(s, 1, 3, false));
        assertEquals(1, s.spellSlotsUsed[2]);
        assertEquals(-1, SpellCasting.consumeSpellSlot(s, 1, 3, false)); // épuisé
        assertEquals(-1, SpellCasting.consumeSpellSlot(s, 2, 1, false)); // niveau trop bas
        // Pacte trop faible pour un sort de niveau 4.
        assertEquals(-1, SpellCasting.consumeSpellSlot(s, 4, 4, true));
        assertEquals(3, SpellCasting.consumeSpellSlot(s, 2, 0, true));
        assertEquals(-1, SpellCasting.consumeSpellSlot(s, 1, 0, true)); // plus de pacte
        assertEquals(2, s.pactSlotsUsed);

        List<SpellCasting.SlotOption> opts = SpellCasting.slotOptions(s, 2);
        assertEquals(2, opts.size()); // niv. 3 standard + pacte niv. 3
        assertTrue(opts.get(1).pact);
    }

    @Test
    public void componentsParsed_costAndConsumed() {
        SpellCasting.Components c = SpellCasting.parseComponents(
                "Temps d'incantation : 1 heure. Composantes : V, S, M (un diamant valant au moins 300 po, que le sort consomme)");
        assertTrue(c.verbal && c.somatic && c.material);
        assertEquals(300, c.costGp);
        assertTrue(c.consumed);
        assertEquals("V, S, M", c.code());
        SpellCasting.Components en = SpellCasting.parseComponents("Components: V, S");
        assertFalse(en.material);
        assertEquals("V, S", en.code());
        assertTrue(SpellCasting.parseComponents("Aucune info").isEmpty());
    }

    @Test
    public void rituals_listedAndUpcastReminder() {
        CharacterSheet s = sheet();
        s.clazz = "Magicien";
        CharacterSheet.SpellItem det = new CharacterSheet.SpellItem(1, "Détection de la magie", "Divination (rituel)", "");
        CharacterSheet.SpellItem mis = new CharacterSheet.SpellItem(1, "Projectile magique", "Évocation", "3 fléchettes de 1d4 + 1. Aux niveaux supérieurs : une fléchette de plus par niveau.");
        s.spells.addAll(Arrays.asList(det, mis));
        List<CharacterSheet.SpellItem> r = SpellCasting.ritualSpells(s);
        assertEquals(1, r.size());
        assertTrue(SpellCasting.canCastAsRitual(s, det));
        String rem = SpellCasting.upcastReminder(mis, 3, 5);
        assertTrue(rem.contains("+2"));
        assertTrue(rem.contains("fléchette de plus"));
        assertEquals("", SpellCasting.upcastReminder(mis, 1, 5));
    }

    // ---------------------------------------------------------------- Inventaire

    @Test
    public void coins_conversionAndWeight() {
        CharacterSheet s = sheet();
        s.coins.put("sp", 25);
        assertEquals(2, CoinPurse.convert(s.coins, "sp", "gp", 25));
        assertEquals(5, (int) s.coins.get("sp"));
        assertEquals(2, (int) s.coins.get("gp"));
        assertEquals(20, CoinPurse.convert(s.coins, "gp", "sp", 3)); // 3 PO demandées, 2 disponibles -> 20 PA
        s.coins.put("cp", 123);
        s.coins.put("sp", 7);
        s.coins.put("gp", 0);
        int saved = CoinPurse.consolidate(s.coins);
        assertEquals(3, (int) s.coins.get("cp"));
        assertEquals(9, (int) s.coins.get("sp"));
        assertTrue(saved > 0);
        assertEquals(1, (int) s.coins.get("gp")); // 19 PA -> 9 PA + 1 PO
        s.coins.put("pp", 37);
        // 3 + 9 + 1 + 37 = 50 pièces = 1 lb.
        assertEquals(1.0, CoinPurse.weightPounds(s.coins), 1e-9);
        assertEquals(371.93, CoinPurse.totalGold(s.coins), 1e-9);
    }

    @Test
    public void coins_payWithChange() {
        CharacterSheet s = sheet();
        s.coins.put("gp", 1);
        assertTrue(CoinPurse.add(s.coins, "sp", -3)); // paie 1 PO, reçoit 7 PA
        assertEquals(0, (int) s.coins.get("gp"));
        assertEquals(7, (int) s.coins.get("sp"));
        assertFalse(CoinPurse.add(s.coins, "gp", -5));
        assertEquals(7, (int) s.coins.get("sp"));
    }

    @Test
    public void attunementCappedAtThree() {
        CharacterSheet s = sheet();
        for (int i = 0; i < 4; i++) {
            CharacterSheet.EquipmentItem it = new CharacterSheet.EquipmentItem("Objet " + i, 1);
            it.requiresAttunement = true;
            s.equipment.add(it);
        }
        for (int i = 0; i < 3; i++) assertTrue(InventoryRules.setAttuned(s.equipment, s.equipment.get(i), true));
        assertFalse(InventoryRules.setAttuned(s.equipment, s.equipment.get(3), true));
        assertFalse(s.equipment.get(3).attuned);
        assertEquals(3, InventoryRules.countAttuned(s.equipment));
        assertTrue(InventoryRules.setAttuned(s.equipment, s.equipment.get(0), false));
        assertTrue(InventoryRules.setAttuned(s.equipment, s.equipment.get(3), true));
    }

    @Test
    public void armorClass_lightMediumHeavyShieldUnarmored() {
        CharacterSheet s = sheet();
        s.setAbility("dex", 18); // +4
        s.setAbility("con", 14); // +2
        assertEquals(14, InventoryRules.computeArmorClass(s).total);
        CharacterSheet.EquipmentItem scale = new CharacterSheet.EquipmentItem("Armure d'écailles", 1);
        InventoryRules.autoFill(scale);
        assertEquals(InventoryRules.ARMOR_MEDIUM, scale.armorType);
        scale.equipped = true;
        s.equipment.add(scale);
        assertEquals(16, InventoryRules.computeArmorClass(s).total); // 14 + DEX max 2
        CharacterSheet.EquipmentItem shield = new CharacterSheet.EquipmentItem("Bouclier +1", 1);
        InventoryRules.autoFill(shield);
        shield.equipped = true;
        s.equipment.add(shield);
        assertEquals(19, InventoryRules.computeArmorClass(s).total);
        scale.equipped = false;
        CharacterSheet.EquipmentItem plate = new CharacterSheet.EquipmentItem("Harnois", 1);
        InventoryRules.autoFill(plate);
        plate.equipped = true;
        s.equipment.add(plate);
        InventoryRules.ArmorClassResult heavy = InventoryRules.computeArmorClass(s);
        assertEquals(21, heavy.total);
        assertTrue(heavy.stealthDisadvantage);

        CharacterSheet barb = sheet();
        barb.clazz = "Barbare";
        barb.setAbility("dex", 14);
        barb.setAbility("con", 16);
        assertEquals(15, InventoryRules.computeArmorClass(barb).total);
    }

    @Test
    public void equipment_jsonBackwardCompatibleAndSearch() throws Exception {
        JSONObject legacy = new JSONObject(new CharacterSheet("old").toJson().toString());
        legacy.put("equipment", new org.json.JSONArray("[{\"name\":\"Cotte de mailles\",\"qty\":1},{\"name\":\"Corde\",\"qty\":2}]"));
        CharacterSheet s = CharacterSheet.fromJson(legacy);
        // Détection paresseuse : rien n'est écrit dans l'objet (aller-retour JSON sans perte).
        assertEquals("", s.equipment.get(0).armorType);
        assertEquals(InventoryRules.ARMOR_HEAVY, InventoryRules.effectiveArmorType(s.equipment.get(0)));
        assertEquals(16, InventoryRules.effectiveAcBase(s.equipment.get(0)));
        assertFalse(s.equipment.get(0).equipped);
        s.equipment.get(1).weight = 10;
        s.equipment.get(1).category = "Aventure";
        s.equipment.get(1).attuned = true;
        CharacterSheet back = CharacterSheet.fromJson(new JSONObject(s.toJson().toString()));
        assertEquals(10.0, back.equipment.get(1).weight, 1e-9);
        assertTrue(back.equipment.get(1).attuned);
        assertEquals(20.0, InventoryRules.totalWeight(back.equipment), 1e-9);
        List<CharacterSheet.EquipmentItem> found = InventoryRules.filterAndSort(back.equipment, "aventure", InventoryRules.SORT_NAME);
        assertEquals(1, found.size());
        List<CharacterSheet.EquipmentItem> byWeight = InventoryRules.filterAndSort(back.equipment, "", InventoryRules.SORT_WEIGHT);
        assertEquals("Corde", byWeight.get(0).name);
    }

    // ---------------------------------------------------------------- Campagne

    @Test
    public void campaignNotebook_recapAndRoundTrip() throws Exception {
        CharacterSheet s = sheet();
        s.name = "Esy";
        CampaignNotebook nb = s.campaign;
        nb.addNote("Ancienne note", 1000L);
        nb.startNewSession(5000L);
        nb.addNote("Rencontre avec le baron", 6000L);
        nb.addPin(CampaignNotebook.PIN_NPC, "Baron Vrask", "suspect");
        nb.addPin(CampaignNotebook.PIN_PLACE, "Tour d'Ivoire", "");
        nb.addQuest("Retrouver l'amulette", "");
        CampaignNotebook.Quest done = nb.addQuest("Escorter la caravane", "");
        done.done = true;
        String md = nb.buildRecapMarkdown(s, 7000L);
        assertTrue(md.contains("séance 2"));
        assertTrue(md.contains("Rencontre avec le baron"));
        assertFalse(md.contains("Ancienne note"));
        assertTrue(md.contains("- [ ] **Retrouver l'amulette**"));
        assertTrue(md.contains("- [x] Escorter la caravane"));
        assertTrue(md.contains("Baron Vrask"));

        CharacterSheet back = CharacterSheet.fromJson(new JSONObject(s.toJson().toString()));
        assertEquals(2, back.campaign.notes.size());
        assertEquals(2, back.campaign.sessionNumber);
        assertEquals(1, back.campaign.activeQuests().size());
        assertTrue(back.getUnknownFields().length() == 0);
    }

    @Test
    public void passivePerception() {
        CharacterSheet s = sheet();
        s.setAbility("wis", 14);
        s.skillProfs.put("perception", 1);
        assertEquals(10 + 2 + 2, s.getPassivePerception());
    }

    @Test
    public void homebrewPack_roundTrip() throws Exception {
        CompendiumRepository.Entry e = new CompendiumRepository.Entry("hb_1", CompendiumRepository.Category.SPELLS, "Éclair maison",
                "Évocation", 2, "résumé", "détails", Arrays.asList("homebrew"));
        String json = ExtensionDialogs.buildHomebrewPack(Arrays.asList(e));
        List<CompendiumRepository.Entry> back = ExtensionDialogs.parseHomebrewPack(json);
        assertEquals(1, back.size());
        assertEquals("Éclair maison", back.get(0).name);
        assertEquals(2, back.get(0).level);
    }
}
