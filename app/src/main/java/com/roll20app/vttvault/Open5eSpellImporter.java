package com.roll20app.vttvault;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Open5eSpellImporter {

    private static final String SPELLS_ENDPOINT = "https://api.open5e.com/v1/spells/";
    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 12_000;
    private static final int MAX_PAGES = 3;
    private static final ExecutorService NETWORK_EXECUTOR = Executors.newCachedThreadPool();
    /** Créé à la demande : la classe reste chargeable hors Android (tests JVM). */
    private static volatile Handler mainHandler;

    private static Handler mainHandler() {
        Handler h = mainHandler;
        if (h == null) {
            synchronized (Open5eSpellImporter.class) {
                if (mainHandler == null) mainHandler = new Handler(Looper.getMainLooper());
                h = mainHandler;
            }
        }
        return h;
    }

    public static final class SpellEntry {
        public final String slug;
        public final String name;
        public final int level;
        public final String levelLabel;
        public final String school;
        public final String castingTime;
        public final String range;
        public final String components;
        public final String material;
        public final String duration;
        public final boolean concentration;
        public final boolean ritual;
        public final String classes;
        public final String archetype;
        public final String circles;
        public final String savingThrowAbility;
        public final String damageType;
        public final String sourceBook;
        public final String higherLevel;
        public final String description;
        public final Map<String, String> allApiFields;
        /** Conservé pour compatibilité ; vide depuis le lot 2 (non affiché, coûteux en mémoire). */
        public final String rawJson;

        public SpellEntry(
                String slug,
                String name,
                int level,
                String levelLabel,
                String school,
                String castingTime,
                String range,
                String components,
                String material,
                String duration,
                boolean concentration,
                boolean ritual,
                String classes,
                String archetype,
                String circles,
                String savingThrowAbility,
                String damageType,
                String sourceBook,
                String higherLevel,
                String description,
                Map<String, String> allApiFields,
                String rawJson
        ) {
            this.slug = slug != null ? slug.trim() : "";
            this.name = name != null ? name.trim() : "";
            this.level = Math.max(0, Math.min(9, level));
            this.levelLabel = levelLabel != null ? levelLabel.trim() : "";
            this.school = school != null ? school.trim() : "";
            this.castingTime = castingTime != null ? castingTime.trim() : "";
            this.range = range != null ? range.trim() : "";
            this.components = components != null ? components.trim() : "";
            this.material = material != null ? material.trim() : "";
            this.duration = duration != null ? duration.trim() : "";
            this.concentration = concentration;
            this.ritual = ritual;
            this.classes = classes != null ? classes.trim() : "";
            this.archetype = archetype != null ? archetype.trim() : "";
            this.circles = circles != null ? circles.trim() : "";
            this.savingThrowAbility = savingThrowAbility != null ? savingThrowAbility.trim() : "";
            this.damageType = damageType != null ? damageType.trim() : "";
            this.sourceBook = sourceBook != null ? sourceBook.trim() : "";
            this.higherLevel = higherLevel != null ? higherLevel.trim() : "";
            this.description = description != null ? description.trim() : "";
            this.allApiFields = allApiFields != null ? allApiFields : new LinkedHashMap<>();
            this.rawJson = rawJson != null ? rawJson : "";
        }

        public String buildMetaSummary() {
            List<String> parts = new ArrayList<>();
            if (!levelLabel.isEmpty()) parts.add("Niveau : " + levelLabel);
            if (!castingTime.isEmpty()) parts.add("Incantation : " + castingTime);
            if (!range.isEmpty()) parts.add("Portée : " + range);
            if (!components.isEmpty()) {
                String comp = material.isEmpty() ? components : components + " (" + material + ")";
                parts.add("Composantes : " + comp);
            }
            if (!duration.isEmpty()) {
                parts.add("Durée : " + (concentration ? "Concentration, " : "") + duration);
            }
            if (ritual) parts.add("Rituel");
            if (!savingThrowAbility.isEmpty()) parts.add("Sauvegarde : " + savingThrowAbility);
            if (!damageType.isEmpty()) parts.add("Dégâts : " + damageType);
            if (!classes.isEmpty()) parts.add("Classes : " + classes);
            if (!archetype.isEmpty()) parts.add("Archétypes : " + archetype);
            if (!circles.isEmpty()) parts.add("Cercles : " + circles);
            if (!sourceBook.isEmpty()) parts.add("Source : " + sourceBook);
            return String.join(" • ", parts);
        }

        public String buildFullDetails() {
            StringBuilder sb = new StringBuilder();
            if (!description.isEmpty()) {
                sb.append(description.trim());
            }
            if (!higherLevel.isEmpty()) {
                if (sb.length() > 0) sb.append("\n\n");
                sb.append("Aux niveaux supérieurs : ").append(higherLevel.trim());
            }
            StringBuilder raw = new StringBuilder();
            for (Map.Entry<String, String> entry : allApiFields.entrySet()) {
                String k = entry.getKey();
                String v = entry.getValue();
                if (k == null || v == null || v.trim().isEmpty()) continue;
                if ("desc".equals(k) || "description".equals(k) || "higher_level".equals(k)) {
                    continue;
                }
                raw.append(k).append(" : ").append(v.trim()).append("\n");
            }
            if (raw.length() > 0) {
                if (sb.length() > 0) sb.append("\n\n");
                sb.append("--- Données brutes API Open5e ---\n").append(raw);
            }
            return sb.toString().trim();
        }
    }

    public interface ImportCallback {
        void onSuccess(List<SpellEntry> spells);
        void onError(String message);
    }

    private Open5eSpellImporter() {}

    public static boolean isValidSpell(SpellEntry sp) {
        return sp != null && sp.name != null && !sp.name.trim().isEmpty();
    }

    public static void searchSpellsAsync(String query, ImportCallback callback) {
        searchSpellsCancellable(query, callback);
    }

    /**
     * Recherche en arrière-plan, résultat livré sur le thread principal. Le {@link Future} permet
     * d'annuler une recherche devenue obsolète ({@code cancel(true)}) : le rappel n'est alors pas appelé.
     */
    public static Future<?> searchSpellsCancellable(String query, ImportCallback callback) {
        final Future<?>[] self = new Future<?>[1];
        Runnable task = () -> {
            try {
                List<SpellEntry> results = searchSpells(query);
                if (Thread.currentThread().isInterrupted()) return;
                if (callback != null) {
                    mainHandler().post(() -> {
                        Future<?> f = self[0];
                        if (f == null || !f.isCancelled()) callback.onSuccess(results);
                    });
                }
            } catch (Exception e) {
                if (Thread.currentThread().isInterrupted()) return;
                String msg = (e.getMessage() != null && !e.getMessage().trim().isEmpty())
                        ? e.getMessage().trim()
                        : "Erreur de connexion à Open5e";
                AppDiagnostics.recordNetworkError("Recherche Open5e", msg);
                if (callback != null) {
                    mainHandler().post(() -> {
                        Future<?> f = self[0];
                        if (f == null || !f.isCancelled()) callback.onError(msg);
                    });
                }
            }
        };
        self[0] = NETWORK_EXECUTOR.submit(task);
        return self[0];
    }

    public static List<SpellEntry> searchSpells(String query) throws IOException, JSONException {
        String trimmed = query != null ? query.trim() : "";
        String encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name());
        String nextUrl = trimmed.isEmpty()
                ? SPELLS_ENDPOINT + "?limit=50"
                : SPELLS_ENDPOINT + "?search=" + encoded + "&limit=50";

        List<SpellEntry> spells = new ArrayList<>();
        int pages = 0;

        while (nextUrl != null && !nextUrl.trim().isEmpty() && pages < MAX_PAGES) {
            String rawJson = httpGet(nextUrl);
            JSONObject root = new JSONObject(rawJson);
            JSONArray results = root.optJSONArray("results");

            if (results != null) {
                for (int i = 0; i < results.length(); i++) {
                    JSONObject item = results.optJSONObject(i);
                    if (item == null) continue;

                    String name = safeOptString(item, "name", "");
                    if (name.isEmpty()) continue;

                    Map<String, String> flattened = flattenJsonObject(item);
                    int level = parseSpellLevel(item);
                    String levelLabel = firstNonEmpty(
                            safeOptString(item, "level", ""),
                            safeOptString(item, "spell_level", "")
                    );
                    String slug = safeOptString(item, "slug", "");
                    String school = safeOptString(item, "school", "");
                    String castingTime = firstNonEmpty(
                            safeOptString(item, "casting_time", ""),
                            safeOptString(item, "castingTime", "")
                    );
                    String range = safeOptString(item, "range", "");
                    String components = safeOptString(item, "components", "");
                    String material = safeOptString(item, "material", "");
                    String duration = safeOptString(item, "duration", "");
                    boolean concentration = parseBooleanFlag(item, "concentration");
                    boolean ritual = parseBooleanFlag(item, "ritual");
                    String classes = firstNonEmpty(
                            safeOptString(item, "dnd_class", ""),
                            safeOptString(item, "classes", "")
                    );
                    String archetype = safeOptString(item, "archetype", "");
                    String circles = safeOptString(item, "circles", "");
                    String savingThrowAbility = firstNonEmpty(
                            safeOptString(item, "saving_throw_ability", ""),
                            safeOptString(item, "spell_save_ability", "")
                    );
                    String damageType = safeOptString(item, "damage_type", "");
                    String sourceBook = firstNonEmpty(
                            safeOptString(item, "document__title", ""),
                            safeOptString(item, "document__slug", "")
                    );
                    String higherLevel = cleanMarkdown(firstNonEmpty(
                            safeOptString(item, "higher_level", ""),
                            safeOptString(item, "higherLevel", "")
                    ));
                    String description = cleanMarkdown(firstNonEmpty(
                            safeOptString(item, "desc", ""),
                            safeOptString(item, "description", "")
                    ));

                    SpellEntry entry = new SpellEntry(
                            slug,
                            name,
                            level,
                            levelLabel,
                            school,
                            castingTime,
                            range,
                            components,
                            material,
                            duration,
                            concentration,
                            ritual,
                            classes,
                            archetype,
                            circles,
                            savingThrowAbility,
                            damageType,
                            sourceBook,
                            higherLevel,
                            description,
                            flattened,
                            "" // rawJson non conservé : jamais affiché, doublait la mémoire de chaque sort
                    );
                    if (isValidSpell(entry)) {
                        spells.add(entry);
                    }
                }
            }

            String next = safeOptString(root, "next", "");
            nextUrl = (next.isEmpty() || "null".equalsIgnoreCase(next)) ? null : next;
            pages++;
        }

        return spells;
    }

    static String safeOptString(JSONObject obj, String key, String fallback) {
        if (obj == null || !obj.has(key) || obj.isNull(key)) return fallback;
        String v = obj.optString(key, fallback);
        return v == null ? fallback : v.trim();
    }

    private static Map<String, String> flattenJsonObject(JSONObject obj) {
        Map<String, String> map = new LinkedHashMap<>();
        if (obj == null) return map;
        Iterator<String> keys = obj.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object val = obj.opt(key);
            if (val == null || val == JSONObject.NULL) continue;
            String strVal = String.valueOf(val).trim();
            if (!strVal.isEmpty()) {
                map.put(key, strVal);
            }
        }
        return map;
    }

    private static boolean parseBooleanFlag(JSONObject item, String key) {
        if (!item.has(key) || item.isNull(key)) return false;
        Object val = item.opt(key);
        if (val instanceof Boolean) return (Boolean) val;
        String s = String.valueOf(val).trim().toLowerCase(Locale.ROOT);
        return "yes".equals(s) || "true".equals(s) || "1".equals(s);
    }

    private static int parseSpellLevel(JSONObject item) {
        for (String key : new String[]{"spell_level", "level_int", "level"}) {
            if (item.has(key) && !item.isNull(key)) {
                Object raw = item.opt(key);
                if (raw instanceof Number) {
                    return Math.max(0, Math.min(9, ((Number) raw).intValue()));
                }
                String text = String.valueOf(raw).trim().toLowerCase(Locale.ROOT);
                if (text.contains("cantrip") || text.contains("tour")) {
                    return 0;
                }
                int parsed = parseLevelFromText(text);
                if (parsed >= 0) return Math.min(9, parsed);
            }
        }
        return 0;
    }

    private static int parseLevelFromText(String text) {
        if (text == null || text.isEmpty()) return -1;
        Matcher m = Pattern.compile("(\\d+)").matcher(text);
        if (m.find()) {
            try {
                return Integer.parseInt(m.group(1));
            } catch (NumberFormatException ignored) {}
        }
        return -1;
    }

    private static String cleanMarkdown(String text) {
        if (text == null || text.isEmpty()) return "";
        return text
                .replace("**", "")
                .replace("__", "")
                .replaceAll("\\s*\\n{3,}\\s*", "\n\n")
                .trim();
    }

    private static String firstNonEmpty(String primary, String fallback) {
        if (primary != null && !primary.trim().isEmpty()) {
            return primary.trim();
        }
        return fallback != null ? fallback.trim() : "";
    }

    private static String httpGet(String urlStr) throws IOException {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", "DnDSheetAndroid/1.0");

            int code = conn.getResponseCode();
            InputStream stream = (code >= 200 && code < 300)
                    ? conn.getInputStream()
                    : conn.getErrorStream();

            if (stream == null) {
                throw new IOException("Code HTTP " + code);
            }

            String body = NetIO.readBounded(stream, NetIO.MAX_RESPONSE_CHARS);
            if (code < 200 || code >= 300) {
                throw new IOException("HTTP " + code + " : " + NetIO.snippet(body));
            }
            return body;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }
}