package com.roll20app.vttvault;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lecture / écriture pure (sans Android) du tableau JSON des fiches enregistrées, extraite de
 * {@link MainActivity}. Format inchangé : un tableau JSON d'objets {@link CharacterSheet#toJson()}.
 */
final class SheetStorage {

    private SheetStorage() {
    }

    /** Résultat d'une lecture : fiches lisibles, entrées ignorées, tableau entier illisible. */
    static final class ParseResult {
        final List<CharacterSheet> sheets = new ArrayList<>();
        int skipped;
        boolean corrupted;

        /** Une partie au moins de la sauvegarde a été perdue (à conserver en copie brute). */
        boolean hasLoss() {
            return corrupted || skipped > 0;
        }
    }

    /** Lit le tableau JSON ; une fiche illisible est ignorée sans faire perdre les autres. */
    static ParseResult parseSheets(String raw) {
        ParseResult r = new ParseResult();
        if (raw == null) return r;
        JSONArray arr;
        try {
            arr = new JSONArray(raw);
        } catch (JSONException e) {
            r.corrupted = true;
            return r;
        }
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) {
                r.skipped++;
                continue;
            }
            try {
                r.sheets.add(CharacterSheet.fromJson(o));
            } catch (RuntimeException e) {
                r.skipped++;
            }
        }
        return r;
    }

    /**
     * Sérialise les fiches ; seules les fiches de {@code dirty} (ou absentes du cache) sont
     * resérialisées, les autres réutilisent {@code cache} (mis à jour).
     */
    static String serializeSheets(Collection<CharacterSheet> sheets, Map<String, String> cache, Set<String> dirty) {
        StringBuilder sb = new StringBuilder(4096).append('[');
        boolean first = true;
        for (CharacterSheet c : sheets) {
            if (c == null) continue;
            String json = dirty.contains(c.id) ? null : cache.get(c.id);
            if (json == null) {
                json = c.toJson().toString();
                cache.put(c.id, json);
            }
            if (!first) sb.append(',');
            sb.append(json);
            first = false;
        }
        return sb.append(']').toString();
    }
}
