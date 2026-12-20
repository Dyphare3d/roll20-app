package com.roll20app.vttvault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Branche design (« Parchemin moderne ») : textes du Résumé et petits helpers d'en-tête / navigation. */
public class ParchmentSummaryTest {

    private static CharacterSheet sheet(String race, String clazz, String subclass, int level) {
        CharacterSheet c = new CharacterSheet("char_parchment_test");
        c.classLevels.clear();
        c.race = race;
        c.clazz = clazz;
        c.subclass = subclass;
        c.level = level;
        return c;
    }

    @Test
    public void identityLine_joinsRaceClassLevel() {
        assertEquals("Demi-Elfe • Clerc • Niv. 6", SheetSummary.identityLine(sheet("Demi-Elfe", "Clerc", "", 6)));
    }

    @Test
    public void identityLine_skipsEmptyAndPlaceholderClass() {
        assertEquals("Niv. 1", SheetSummary.identityLine(sheet("", "Classe", "", 1)));
        assertEquals("Nain • Niv. 3", SheetSummary.identityLine(sheet(" Nain ", null, "", 3)));
    }

    @Test
    public void subclassLine_emptyWithoutSubclass() {
        assertEquals("", SheetSummary.subclassLine(sheet("Elfe", "Clerc", "  ", 3)));
        assertEquals("Sous-classe : Domaine de la Vie", SheetSummary.subclassLine(sheet("Elfe", "Clerc", "Domaine de la Vie", 3)));
    }

    @Test
    public void slotBoxes_marksUsedAndClamps() {
        assertEquals("☒ ☐ ☐", SheetSummary.slotBoxes(1, 3));
        assertEquals("☒ ☒", SheetSummary.slotBoxes(5, 2));
        assertEquals("", SheetSummary.slotBoxes(0, 0));
        assertEquals(17, SheetSummary.slotBoxes(0, 12).length()); // 9 cases max + 8 espaces
    }

    @Test
    public void toggleSlot_checksUpToTouchedBoxOrReleases() {
        assertEquals(3, SheetSummary.toggleSlot(1, 4, 2)); // case libre : coche jusqu'à elle
        assertEquals(1, SheetSummary.toggleSlot(2, 4, 1)); // dernière cochée : libérée
        assertEquals(0, SheetSummary.toggleSlot(2, 4, 0));
        assertEquals(2, SheetSummary.toggleSlot(2, 4, 7)); // hors limites : inchangé
        assertEquals(2, SheetSummary.toggleSlot(2, 4, -1));
    }

    @Test
    public void resourceLine_pluralizes() {
        CharacterSheet.ResourcePool r = new CharacterSheet.ResourcePool("cd", "Canalisation d'énergie", 2, "SHORT_REST", "Clerc", false);
        assertEquals("2 / 2 restants", SheetSummary.resourceLine(r));
        r.current = 1;
        assertEquals("1 / 2 restant", SheetSummary.resourceLine(r));
    }

    @Test
    public void armorSubtitle_describesEquipment() {
        InventoryRules.ArmorClassResult r = new InventoryRules.ArmorClassResult();
        assertEquals("Sans armure", SheetSummary.armorSubtitle(r));
        r.shield = new CharacterSheet.EquipmentItem("Bouclier", 1);
        assertEquals("Bouclier", SheetSummary.armorSubtitle(r));
        r.armor = new CharacterSheet.EquipmentItem("Cotte de mailles", 1);
        assertEquals("Cotte de mailles + Bouclier", SheetSummary.armorSubtitle(r));
        assertEquals("", SheetSummary.armorSubtitle(null));
    }

    @Test
    public void headerInitials() {
        assertEquals("EA", HeaderController.initials("Esy Allah Lekalbar"));
        assertEquals("M", HeaderController.initials("maelor"));
        assertEquals("?", HeaderController.initials("  "));
        assertEquals("?", HeaderController.initials(null));
    }

    @Test
    public void navigationHelpers() {
        assertEquals("Sorts (11)", NavigationController.navCountLabel("Sorts", 11));
        assertTrue(NavigationController.isFicheTab("stats"));
        assertTrue(NavigationController.isFicheTab("combat"));
        assertTrue(NavigationController.isFicheTab("traits"));
        assertFalse(NavigationController.isFicheTab("spells"));
        assertFalse(NavigationController.isFicheTab("compendium"));
    }

    @Test
    public void abilityAbbreviations() {
        assertEquals("FOR", R20UiFactory.abilityAbbreviation("Force"));
        assertEquals("DEX", R20UiFactory.abilityAbbreviation("DEXTÉRITÉ"));
        assertEquals("SAG", R20UiFactory.abilityAbbreviation("sagesse"));
        assertEquals("CHA", R20UiFactory.abilityAbbreviation("Charisme"));
        assertEquals("", R20UiFactory.abilityAbbreviation(null));
    }

    @Test
    public void modifierColors() {
        assertEquals(Parchment.GREEN, Parchment.modifierColor(2));
        assertEquals(Parchment.ACCENT, Parchment.modifierColor(-1));
    }
}
