package com.roll20app.vttvault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Audit massif : options anti-surcharge, badge Effets & Malus, traits de dégâts, lecture JSON null-safe. */
public class UxDeclutterAndAuditTest {

    @Test
    public void uiOptions_defaultsKeepSheetUncluttered() {
        UiOptions o = new UiOptions();
        assertFalse("la liste des malus n'est pas empilée sur la fiche par défaut",
                o.isEnabled(UiOptions.Flag.CONDITIONS_ON_SHEET));
        assertTrue(o.isEnabled(UiOptions.Flag.EFFECTS_PANEL));
        assertTrue(o.isEnabled(UiOptions.Flag.ADVANCED_DAMAGE));
        o.set(UiOptions.Flag.INITIATIVE, false);
        assertFalse(o.isEnabled(UiOptions.Flag.INITIATIVE));
        assertTrue(o.isEnabled(UiOptions.Flag.QUICK_VIEW));
    }

    @Test
    public void effectsBadge_compactOrHidden() {
        assertEquals("", UiOptions.effectsBadge(Collections.emptyList(), ""));
        assertEquals("", UiOptions.effectsBadge(null, null));
        assertEquals("⚠️ 2 malus", UiOptions.effectsBadge(Arrays.asList("POISONED", "PRONE"), ""));
        assertEquals("⚠️ 1 malus • 🧠 Concentration", UiOptions.effectsBadge(Arrays.asList("POISONED", " "), "Bénédiction"));
        assertEquals("🧠 Concentration", UiOptions.effectsBadge(Collections.emptyList(), "Bénédiction"));
    }

    @Test
    public void rollImpact_summarizesConditionEffects() {
        List<String> none = EffectsDialogs.rollImpactLines(Collections.emptyList());
        assertTrue(none.isEmpty());
        List<String> lines = EffectsDialogs.rollImpactLines(Arrays.asList("POISONED", "PARALYZED"));
        String all = String.join("\n", lines);
        assertTrue(all.contains("Attaques : désavantage"));
        assertTrue(all.contains("JS Force : échec automatique"));
        assertTrue(all.contains("JS Dextérité : échec automatique"));
    }

    @Test
    public void damageTraits_modifierAndPriorities() {
        CharacterSheet s = new CharacterSheet("t");
        s.resistances.addAll(CombatMath.parseTypeList("feu, Froid ; feu"));
        s.vulnerabilities.add("froid");
        s.immunities.add("poison");
        assertEquals(2, s.resistances.size()); // doublon « feu » ignoré
        assertEquals(CombatMath.DamageModifier.RESISTANCE, CombatMath.modifierFor(s, "Feu"));
        assertEquals(CombatMath.DamageModifier.NORMAL, CombatMath.modifierFor(s, "froid")); // R + V s'annulent
        assertEquals(CombatMath.DamageModifier.IMMUNITY, CombatMath.modifierFor(s, "poison"));
        assertEquals(CombatMath.DamageModifier.NORMAL, CombatMath.modifierFor(s, "tonnerre"));
        s.conditions.add("PETRIFIED");
        assertEquals(CombatMath.DamageModifier.RESISTANCE, CombatMath.modifierFor(s, "tonnerre"));
        assertEquals(CombatMath.DamageModifier.IMMUNITY, CombatMath.modifierFor(s, "poison"));
    }

    @Test
    public void damageTraits_jsonRoundTripAndLegacyLoad() throws Exception {
        CharacterSheet s = new CharacterSheet("t");
        s.resistances.add("nécrotique");
        s.immunities.add("poison");
        CharacterSheet back = CharacterSheet.fromJson(new JSONObject(s.toJson().toString()));
        assertEquals(Collections.singletonList("nécrotique"), back.resistances);
        assertEquals(Collections.singletonList("poison"), back.immunities);
        assertTrue(back.getUnknownFields().length() == 0);

        JSONObject legacy = new JSONObject(new CharacterSheet("old").toJson().toString());
        legacy.remove("resistances");
        legacy.remove("vulnerabilities");
        legacy.remove("immunities");
        legacy.put("resistances", new JSONArray().put(JSONObject.NULL).put("feu"));
        CharacterSheet old = CharacterSheet.fromJson(legacy);
        assertEquals(Collections.singletonList("feu"), old.resistances);
        assertTrue(old.vulnerabilities.isEmpty());
    }

    @Test
    public void jsonSafe_nullValuesFallBack() throws Exception {
        JSONObject o = new JSONObject().put("a", JSONObject.NULL).put("b", "x");
        assertEquals("", JsonSafe.str(o, "a"));
        assertEquals("déf", JsonSafe.str(o, "a", "déf"));
        assertEquals("déf", JsonSafe.str(o, "absent", "déf"));
        assertEquals("x", JsonSafe.str(o, "b"));
        assertEquals("déf", JsonSafe.str(null, "b", "déf"));

        JSONObject sheet = new JSONObject(new CharacterSheet("n").toJson().toString());
        sheet.put("background", JSONObject.NULL);
        JSONArray spells = new JSONArray().put(new JSONObject().put("level", 1).put("name", "Sort")
                .put("school", JSONObject.NULL).put("notes", JSONObject.NULL));
        sheet.put("spells", spells);
        CharacterSheet c = CharacterSheet.fromJson(sheet);
        assertEquals("", c.background);
        assertEquals("", c.spells.get(0).notes);
        assertEquals("", c.spells.get(0).school);
    }
}
