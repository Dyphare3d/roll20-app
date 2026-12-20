package com.roll20app.vttvault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class SheetStorageTest {

    @Test
    public void nullRaw_isEmptyWithoutLoss() {
        SheetStorage.ParseResult r = SheetStorage.parseSheets(null);
        assertTrue(r.sheets.isEmpty());
        assertFalse(r.hasLoss());
    }

    @Test
    public void invalidJson_isFlaggedCorrupted() {
        SheetStorage.ParseResult r = SheetStorage.parseSheets("{pas du json");
        assertTrue(r.corrupted);
        assertTrue(r.hasLoss());
        assertTrue(r.sheets.isEmpty());
    }

    @Test
    public void nonObjectEntries_areSkippedButOthersKept() {
        CharacterSheet a = new CharacterSheet("char_a");
        a.name = "Alpha";
        String raw = "[" + a.toJson() + ",42,null]";
        SheetStorage.ParseResult r = SheetStorage.parseSheets(raw);
        assertEquals(1, r.sheets.size());
        assertEquals("Alpha", r.sheets.get(0).name);
        assertEquals(2, r.skipped);
        assertFalse(r.corrupted);
        assertTrue(r.hasLoss());
    }

    @Test
    public void serializeThenParse_roundTrips_andUsesCacheForCleanSheets() {
        CharacterSheet a = new CharacterSheet("char_a");
        a.name = "Alpha";
        CharacterSheet b = new CharacterSheet("char_b");
        b.name = "Beta";
        List<CharacterSheet> list = new ArrayList<>();
        list.add(a);
        list.add(null);
        list.add(b);
        Map<String, String> cache = new HashMap<>();
        Set<String> dirty = new HashSet<>();
        String json = SheetStorage.serializeSheets(list, cache, dirty);
        assertEquals(2, cache.size());

        SheetStorage.ParseResult r = SheetStorage.parseSheets(json);
        assertEquals(2, r.sheets.size());
        assertEquals("Beta", r.sheets.get(1).name);
        assertFalse(r.hasLoss());

        // Fiche propre : le cache est réutilisé tel quel ; fiche modifiée : resérialisée.
        a.name = "Alpha modifié";
        b.name = "Beta modifié";
        dirty.add("char_b");
        String again = SheetStorage.serializeSheets(list, cache, dirty);
        assertTrue(again.contains("\"Alpha\""));
        assertTrue(again.contains("Beta modifié"));
    }
}
