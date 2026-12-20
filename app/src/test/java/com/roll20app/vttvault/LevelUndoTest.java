package com.roll20app.vttvault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

/** Lot 7 : instantané avant montée de niveau, annulation exacte, fiches sans historique. */
public class LevelUndoTest {

    /** JSON comparable : sans journal, historique d'annulation ni marqueurs de version. */
    private static String comparable(CharacterSheet c) {
        JSONObject o = c.toJson();
        o.remove("sessionLog");
        o.remove("levelSnapshotHistory");
        o.remove("previousLevelSnapshot");
        return o.toString();
    }

    @Test
    public void levelUpThenUndo_restoresExactState() {
        CharacterSheet c = CharacterSheet.createEsyPreset();
        String before = comparable(c);
        int levelBefore = c.getTotalLevel();

        c.captureLevelSnapshot();
        // Simulation d'une montée de niveau complète (ce que fait applyLevelUp).
        CharacterSheet.ClassLevelEntry e = c.classLevels.get(0);
        e.level += 1;
        e.subclassLocked = true;
        c.syncSummaryFromClassLevels();
        c.hpMax += 7;
        c.hpCurrent += 7;
        c.hitDiceCurrent = String.valueOf(c.getAvailableHitDice() + 1);
        c.spellSlotsMax[1] += 1;
        c.spellSlotsUsed[0] = Math.min(c.spellSlotsMax[0], 1);
        c.features.add(new CharacterSheet.FeatureItem("Capacité test", "Niveau " + c.getTotalLevel(), "desc"));
        c.spells.add(new CharacterSheet.SpellItem(2, "Sort test", "Évocation", ""));
        c.syncClassResources();

        assertEquals(levelBefore + 1, c.getTotalLevel());
        CharacterSheet restored = c.restoreLevelSnapshot();
        assertNotNull(restored);
        assertEquals(levelBefore, restored.getTotalLevel());
        assertEquals(before, comparable(restored));
        assertEquals(c.id, restored.id);
        assertTrue(restored.sessionLog.get(0).contains("annulée"));
    }

    @Test
    public void sheetsWithoutHistory_areUntouched() throws Exception {
        CharacterSheet c = new CharacterSheet("vierge");
        assertFalse(c.hasLevelSnapshot());
        assertEquals(0, c.getLevelSnapshotCount());
        assertNull(c.restoreLevelSnapshot());
        // Sauvegarde ancienne sans aucun champ d'historique.
        JSONObject raw = new JSONObject().put("id", "old").put("name", "Ancienne").put("level", 4);
        CharacterSheet old = CharacterSheet.fromJson(raw);
        assertFalse(old.hasLevelSnapshot());
        assertNull(old.restoreLevelSnapshot());
        // Ancien format à instantané unique (« previousLevelSnapshot ») : toujours annulable une fois.
        CharacterSheet base = new CharacterSheet("legacy");
        base.name = "Avant";
        JSONObject legacy = base.toJson();
        legacy.remove("levelSnapshotHistory");
        JSONObject snap = new CharacterSheet("legacy").toJson();
        snap.put("name", "Instantané");
        legacy.put("previousLevelSnapshot", snap.toString());
        CharacterSheet l = CharacterSheet.fromJson(legacy);
        assertEquals(1, l.getLevelSnapshotCount());
        assertEquals("Instantané", l.restoreLevelSnapshot().name);
    }

    @Test
    public void snapshotsDoNotNest() {
        CharacterSheet c = new CharacterSheet("t");
        c.classLevels.add(new CharacterSheet.ClassLevelEntry("Guerrier", "", 1));
        c.syncSummaryFromClassLevels();
        c.captureLevelSnapshot();
        c.captureLevelSnapshot();
        for (String s : c.levelSnapshotHistory) {
            assertFalse("pas d'instantané imbriqué", s.contains("levelSnapshotHistory"));
            assertFalse(s.contains("previousLevelSnapshot"));
        }
    }
}
