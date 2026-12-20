package com.roll20app.vttvault;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Stockage local du compendium utilisateur (hors ligne) : favoris / épinglés (copie complète de
 * l'entrée, consultable sans réseau) et entrées « homebrew ». Versionné via {@link #SCHEMA_VERSION}.
 * Toutes les opérations sont synchrones et légères (SharedPreferences) : appel depuis le thread UI.
 */
public final class CompendiumStore {

    public static final int SCHEMA_VERSION = 3;
    private static final String PREFS = "compendium_user_store";
    private static final String KEY_ROOT = "store_v3";

    private CompendiumStore() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static JSONObject readRoot(Context ctx) {
        String raw = prefs(ctx).getString(KEY_ROOT, null);
        JSONObject root = null;
        if (raw != null) {
            try {
                root = new JSONObject(raw);
            } catch (JSONException ignored) {}
        }
        if (root == null) root = new JSONObject();
        try {
            if (!root.has("schemaVersion")) root.put("schemaVersion", SCHEMA_VERSION);
            if (root.optJSONObject("favorites") == null) root.put("favorites", new JSONObject());
            else rekeyFavorites(root.getJSONObject("favorites"));
            if (root.optJSONArray("homebrew") == null) root.put("homebrew", new JSONArray());
        } catch (JSONException ignored) {}
        return root;
    }

    /**
     * Migration douce : les favoris enregistrés avec une ancienne forme de clé (avant la
     * normalisation accents / alias) sont ré-indexés sous la clé canonique actuelle.
     */
    static void rekeyFavorites(JSONObject fav) throws JSONException {
        List<String> keys = new ArrayList<>();
        Iterator<String> it = fav.keys();
        while (it.hasNext()) keys.add(it.next());
        for (String k : keys) {
            JSONObject raw = fav.optJSONObject(k);
            CompendiumRepository.Entry e = CompendiumRepository.entryFromJson(raw);
            if (e == null) continue;
            String canon = CompendiumRepository.buildCanonicalKey(e.category, e.name, e.level);
            if (canon.equals(k)) continue;
            fav.remove(k);
            if (!fav.has(canon)) fav.put(canon, raw);
        }
    }

    private static void writeRoot(Context ctx, JSONObject root) {
        try {
            root.put("schemaVersion", SCHEMA_VERSION);
        } catch (JSONException ignored) {}
        prefs(ctx).edit().putString(KEY_ROOT, root.toString()).apply();
    }

    // ---- Favoris / épinglés ----

    /** Favoris : clé canonique -> copie de l'entrée. */
    public static Map<String, CompendiumRepository.Entry> loadFavorites(Context ctx) {
        Map<String, CompendiumRepository.Entry> out = new LinkedHashMap<>();
        JSONObject fav = readRoot(ctx).optJSONObject("favorites");
        if (fav == null) return out;
        Iterator<String> keys = fav.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            CompendiumRepository.Entry e = CompendiumRepository.entryFromJson(fav.optJSONObject(k));
            if (e != null) out.put(k, e);
        }
        return out;
    }

    public static Set<String> loadFavoriteKeys(Context ctx) {
        return new LinkedHashSet<>(loadFavorites(ctx).keySet());
    }

    /** Ajoute ou retire l'entrée des favoris ; retourne vrai si elle est désormais favorite. */
    public static boolean toggleFavorite(Context ctx, CompendiumRepository.Entry e) {
        if (e == null) return false;
        String key = CompendiumRepository.buildCanonicalKey(e.category, e.name, e.level);
        JSONObject root = readRoot(ctx);
        JSONObject fav = root.optJSONObject("favorites");
        boolean nowFavorite;
        try {
            if (fav.has(key)) {
                fav.remove(key);
                nowFavorite = false;
            } else {
                fav.put(key, CompendiumRepository.entryToJson(e));
                nowFavorite = true;
            }
        } catch (JSONException ex) {
            return fav.has(key);
        }
        writeRoot(ctx, root);
        return nowFavorite;
    }

    /** Met à jour la copie hors ligne d'un favori (données enrichies depuis Open5e, etc.). */
    public static void refreshFavoriteCopy(Context ctx, CompendiumRepository.Entry e) {
        if (e == null) return;
        String key = CompendiumRepository.buildCanonicalKey(e.category, e.name, e.level);
        JSONObject root = readRoot(ctx);
        JSONObject fav = root.optJSONObject("favorites");
        if (fav == null || !fav.has(key)) return;
        try {
            fav.put(key, CompendiumRepository.entryToJson(e));
            writeRoot(ctx, root);
        } catch (JSONException ignored) {}
    }

    // ---- Homebrew ----

    /** Déclare les sous-classes homebrew de l'appareil au registre des sous-classes (source « homebrew »). */
    public static void registerHomebrewSubclasses(Context ctx) {
        if (ctx == null) return;
        Dnd5eCompendium.setExternalSubclasses("homebrew",
                CompendiumRepository.subclassDefsFromEntries(loadHomebrew(ctx)));
    }

    public static List<CompendiumRepository.Entry> loadHomebrew(Context ctx) {
        List<CompendiumRepository.Entry> out = new ArrayList<>();
        JSONArray arr = readRoot(ctx).optJSONArray("homebrew");
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            CompendiumRepository.Entry e = CompendiumRepository.entryFromJson(arr.optJSONObject(i));
            if (e != null) out.add(e);
        }
        return out;
    }

    /** Crée ou remplace (même id) une entrée homebrew. */
    public static void saveHomebrew(Context ctx, CompendiumRepository.Entry e) {
        if (e == null || e.id.isEmpty()) return;
        JSONObject root = readRoot(ctx);
        JSONArray arr = root.optJSONArray("homebrew");
        JSONArray next = new JSONArray();
        boolean replaced = false;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            if (e.id.equals(o.optString("id", ""))) {
                next.put(CompendiumRepository.entryToJson(e));
                replaced = true;
            } else {
                next.put(o);
            }
        }
        if (!replaced) next.put(CompendiumRepository.entryToJson(e));
        try {
            root.put("homebrew", next);
        } catch (JSONException ignored) {}
        writeRoot(ctx, root);
    }

    public static void deleteHomebrew(Context ctx, String id) {
        if (id == null || id.isEmpty()) return;
        JSONObject root = readRoot(ctx);
        JSONArray arr = root.optJSONArray("homebrew");
        JSONArray next = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && !id.equals(o.optString("id", ""))) next.put(o);
        }
        try {
            root.put("homebrew", next);
        } catch (JSONException ignored) {}
        writeRoot(ctx, root);
    }

    // ---- Réseau ----

    /** Vrai si une connexion Internet validée semble disponible (indicatif, sans appel réseau). */
    public static boolean isOnline(Context ctx) {
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            // minSdk 24 : l'API NetworkCapabilities (API 23) est toujours disponible.
            NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** « il y a 3 min », « il y a 2 h », « il y a 4 j », ou « jamais ». */
    public static String formatAge(long timestampMs, long nowMs) {
        if (timestampMs <= 0) return "jamais";
        long diff = Math.max(0, nowMs - timestampMs) / 1000L;
        if (diff < 60) return "à l'instant";
        if (diff < 3600) return "il y a " + (diff / 60) + " min";
        if (diff < 86400) return "il y a " + (diff / 3600) + " h";
        return "il y a " + (diff / 86400) + " j";
    }
}
