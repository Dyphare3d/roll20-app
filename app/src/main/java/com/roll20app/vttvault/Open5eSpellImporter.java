package com.roll20app.vttvault;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Open5eSpellImporter {

    private static final String SPELLS_ENDPOINT = "https://api.open5e.com/v1/spells/";
    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 12_000;
    private static final ExecutorService NETWORK_EXECUTOR = Executors.newCachedThreadPool();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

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
            this.slug = slug != null ? slug : "";
            this.name = name != null ? name : "";
            this.level = Math.max(0, level);
            this.levelLabel = levelLabel != null ? levelLabel : "";
            this.school = school != null ? school : "";
            this.castingTime = castingTime != null ? castingTime : "";
            this.range = range != null ? range : "";
            this.components = components != null ? components : "";
            this.material = material != null ? material : "";
            this.duration = duration != null ? duration : "";
            this.concentration = concentration;
            this.ritual = ritual;
            this.classes = classes != null ? classes : "";
            this.archetype = archetype != null ? archetype : "";
            this.circles = circles != null ? circles : "";
            this.savingThrowAbility = savingThrowAbility != null ? savingThrowAbility : "";
            this.damageType = damageType != null ? damageType : "";
            this.sourceBook = sourceBook != null ? sourceBook : "";
            this.higherLevel = higherLevel != null ? higherLevel : "";
            this.description = description != null ? description : "";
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
            if (!allApiFields.isEmpty()) {
                if (sb.length() > 0) sb.append("\n\n--- Données brutes API Open5e ---\n");
                for (Map.Entry<String, String> entry : allApiFields.entrySet()) {
                    String k = entry.getKey();
                    if ("desc".equals(k) || "description".equals(k) || "higher_level".equals(k)) {
                        continue;
                    }
                    sb.append(k).append(" : ").append(entry.getValue()).append("\n");
                }
            }
            return sb.toString().trim();
        }
    }

    public interface ImportCallback {
        void onSuccess(List<SpellEntry> spells);
        void onError(String message);
    }

    private Open5eSpellImporter() {}

    public static void searchSpellsAsync(String query, ImportCallback callback) {
        NETWORK_EXECUTOR.execute(() -> {
            try {
                List<SpellEntry> results = searchSpells(query);
                if (callback != null) {
                    MAIN_HANDLER.post(() -> callback.onSuccess(results));
                }
            } catch (Exception e) {
                String msg = (e.getMessage() != null && !e.getMessage().trim().isEmpty())
                        ? e.getMessage().trim()
                        : "Erreur de connexion à Open5e";
                if (callback != null) {
                    MAIN_HANDLER.post(() -> callback.onError(msg));
                }
            }
        });
    }

    public static List<SpellEntry> searchSpells(String query) throws IOException, JSONException {
        String trimmed = query != null ? query.trim() : "";
        String encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name());
        String urlStr = trimmed.isEmpty()
                ? SPELLS_ENDPOINT + "?limit=50"
                : SPELLS_ENDPOINT + "?search=" + encoded + "&limit=50";

        String rawJson = httpGet(urlStr);
        JSONObject root = new JSONObject(rawJson);
        JSONArray results = root.optJSONArray("results");
        List<SpellEntry> spells = new ArrayList<>();

        if (results == null) {
            return spells;
        }

        for (int i = 0; i < results.length(); i++) {
            JSONObject item = results.optJSONObject(i);
            if (item == null) continue;

            String name = item.optString("name", "").trim();
            if (name.isEmpty()) continue;

            Map<String, String> flattened = flattenJsonObject(item);
            int level = parseSpellLevel(item);
            String levelLabel = firstNonEmpty(
                    item.optString("level", ""),
                    item.optString("spell_level", "")
            );
            String slug = item.optString("slug", "").trim();
            String school = item.optString("school", "").trim();
            String castingTime = firstNonEmpty(
                    item.optString("casting_time", ""),
                    item.optString("castingTime", "")
            );
            String range = item.optString("range", "").trim();
            String components = item.optString("components", "").trim();
            String material = item.optString("material", "").trim();
            String duration = item.optString("duration", "").trim();
            boolean concentration = parseBooleanFlag(item, "concentration");
            boolean ritual = parseBooleanFlag(item, "ritual");
            String classes = firstNonEmpty(
                    item.optString("dnd_class", ""),
                    item.optString("classes", "")
            );
            String archetype = item.optString("archetype", "").trim();
            String circles = item.optString("circles", "").trim();
            String savingThrowAbility = firstNonEmpty(
                    item.optString("saving_throw_ability", ""),
                    item.optString("spell_save_ability", "")
            );
            String damageType = item.optString("damage_type", "").trim();
            String sourceBook = firstNonEmpty(
                    item.optString("document__title", ""),
                    item.optString("document__slug", "")
            );
            String higherLevel = cleanMarkdown(firstNonEmpty(
                    item.optString("higher_level", ""),
                    item.optString("higherLevel", "")
            ));
            String description = cleanMarkdown(firstNonEmpty(
                    item.optString("desc", ""),
                    item.optString("description", "")
            ));

            spells.add(new SpellEntry(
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
                    item.toString()
            ));
        }

        return spells;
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
                    return Math.max(0, ((Number) raw).intValue());
                }
                String text = String.valueOf(raw).trim().toLowerCase(Locale.ROOT);
                if (text.contains("cantrip") || text.contains("tour")) {
                    return 0;
                }
                int parsed = parseLevelFromText(text);
                if (parsed >= 0) return parsed;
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
            conn.setRequestProperty("User-Agent", "VTTVaultAndroid/1.0");

            int code = conn.getResponseCode();
            InputStream stream = (code >= 200 && code < 300)
                    ? conn.getInputStream()
                    : conn.getErrorStream();

            if (stream == null) {
                throw new IOException("Code HTTP " + code);
            }

            StringBuilder sb = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append('\n');
                }
            }

            if (code < 200 || code >= 300) {
                throw new IOException("HTTP " + code + " : " + sb.toString().trim());
            }
            return sb.toString();
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }
}