package com.roll20app.vttvault;

import org.json.JSONObject;

/**
 * Lecture JSON sûre : sur Android, {@code optString} renvoie la chaîne « null » pour une valeur
 * {@code JSONObject.NULL} (alors que la bibliothèque de référence renvoie la valeur par défaut).
 * Ces helpers garantissent la même sémantique partout : null / absent → valeur par défaut.
 */
public final class JsonSafe {

    private JsonSafe() {}

    public static String str(JSONObject o, String key, String fallback) {
        if (o == null || key == null || !o.has(key) || o.isNull(key)) return fallback;
        String v = o.optString(key, fallback);
        return v != null ? v : fallback;
    }

    public static String str(JSONObject o, String key) {
        return str(o, key, "");
    }
}
