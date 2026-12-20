package com.roll20app.vttvault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;

/** Lot 10 : enveloppe indexée du cache Open5e (version, horodatage, source, compteurs). */
public class CacheEnvelopeTest {

    private static OnlineCompendiumSync.CompendiumBundle sample() {
        OnlineCompendiumSync.CompendiumBundle b = new OnlineCompendiumSync.CompendiumBundle();
        b.lastSyncTimestamp = 1_700_000_000_000L;
        b.source = OnlineCompendiumSync.SOURCE_OPEN5E;
        b.classNames.addAll(Arrays.asList("Magicien", "Guerrier"));
        b.classHitDice.put("Magicien", 6);
        b.classArchetypes.put("Guerrier", Arrays.asList("Champion", "Maître de guerre"));
        b.races.add(new OnlineCompendiumSync.RemoteRace("Elfe", "Vision dans le noir"));
        b.spells.add(new OnlineCompendiumSync.RemoteSpell("Boule de feu", 3, "Évocation", "8d6", Arrays.asList("Magicien")));
        return b;
    }

    @Test
    public void envelope_containsIndexedMetadata() throws Exception {
        JSONObject o = OnlineCompendiumSync.toJson(sample());
        assertTrue(o.getInt("schemaVersion") >= 3);
        assertEquals(1_700_000_000_000L, o.getLong("lastSyncTimestamp"));
        assertEquals(OnlineCompendiumSync.SOURCE_OPEN5E, o.getString("source"));
        JSONObject counts = o.getJSONObject("entriesCountByCategory");
        assertEquals(2, counts.getInt("classes"));
        assertEquals(1, counts.getInt("races"));
        assertEquals(1, counts.getInt("spells"));
        assertEquals(2, counts.getInt("archetypes"));
    }

    @Test
    public void envelope_roundTripAndNullTolerance() throws Exception {
        OnlineCompendiumSync.CompendiumBundle back = OnlineCompendiumSync.fromJson(OnlineCompendiumSync.toJson(sample()));
        assertEquals(1_700_000_000_000L, back.lastSyncTimestamp);
        assertEquals(2, back.classNames.size());
        assertEquals(1, back.spells.size());
        assertEquals("Boule de feu", back.spells.get(0).name);
        assertEquals(2, back.entriesCountByCategory().get("archetypes").intValue());

        JSONObject broken = new JSONObject().put("source", JSONObject.NULL).put("lastSyncTimestamp", -5)
                .put("classNames", new org.json.JSONArray().put(JSONObject.NULL).put("  ").put("Clerc"));
        OnlineCompendiumSync.CompendiumBundle b = OnlineCompendiumSync.fromJson(broken);
        assertEquals(0L, b.lastSyncTimestamp);
        assertEquals(1, b.classNames.size());
        assertEquals(OnlineCompendiumSync.SOURCE_OPEN5E, b.source);
    }

    @Test
    public void freshnessLabel() {
        long now = 10_000_000L;
        assertEquals("jamais", CompendiumStore.formatAge(0, now));
        assertEquals("à l'instant", CompendiumStore.formatAge(now - 5_000, now));
        assertEquals("il y a 3 min", CompendiumStore.formatAge(now - 180_000, now));
        assertEquals("il y a 2 h", CompendiumStore.formatAge(now - 7_200_000, now));
    }
}
