package com.roll20app.vttvault;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class OnlineCompendiumSync {

    public static class RemoteSpell {
        public final String name;
        public final int level;
        public final String school;
        public final String summary;
        public final List<String> classes;

        public RemoteSpell(String name, int level, String school, String summary, List<String> classes) {
            this.name = name != null ? name.trim() : "";
            this.level = Math.max(0, Math.min(9, level));
            this.school = school != null ? school.trim() : "";
            this.summary = summary != null ? summary.trim() : "";
            this.classes = classes != null ? classes : Collections.emptyList();
        }
    }

    public static class RemoteRace {
        public final String name;
        public final String summary;

        public RemoteRace(String name, String summary) {
            this.name = name != null ? name.trim() : "";
            this.summary = summary != null ? summary.trim() : "";
        }
    }

    public static class CompendiumBundle {
        /** Version du format de cache (voir {@link #CACHE_SCHEMA_VERSION}). */
        public int schemaVersion = CACHE_SCHEMA_VERSION;
        /** Horodatage (ms) de la dernière synchronisation réussie ; 0 = jamais. */
        public long lastSyncTimestamp = 0L;
        /** "open5e" (synchronisé), "fallback" (données embarquées). */
        public String source = SOURCE_FALLBACK;
        public final List<String> classNames = new ArrayList<>();
        public final Map<String, Integer> classHitDice = new LinkedHashMap<>();
        /** Archétypes / sous-classes Open5e par nom de classe (référence secondaire, jamais destructive). */
        public final Map<String, List<String>> classArchetypes = new LinkedHashMap<>();
        public final List<RemoteRace> races = new ArrayList<>();
        public final List<RemoteSpell> spells = new ArrayList<>();

        /** Nombre d'entrées par catégorie (écrit dans l'enveloppe du cache, affiché par les diagnostics). */
        public Map<String, Integer> entriesCountByCategory() {
            Map<String, Integer> m = new LinkedHashMap<>();
            m.put("classes", classNames.size());
            m.put("races", races.size());
            m.put("spells", spells.size());
            int arch = 0;
            for (List<String> l : classArchetypes.values()) if (l != null) arch += l.size();
            m.put("archetypes", arch);
            return m;
        }
    }

    public interface SyncCallback {
        void onSuccess(CompendiumBundle bundle);
        void onError(String message);
    }

    private static final String PREFS_NAME = "dnd5e_online_cache_prefs";
    private static final String KEY_BUNDLE_JSON_V2 = "compendium_bundle_v2";
    private static final String KEY_BUNDLE_JSON = "compendium_bundle_v3";
    public static final int CACHE_SCHEMA_VERSION = 3;
    public static final String SOURCE_OPEN5E = "open5e";
    public static final String SOURCE_FALLBACK = "fallback";
    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 12_000;
    private static final int MAX_PAGES = 5;
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    /** Créé à la demande : la classe reste chargeable hors Android (tests JVM). */
    private static volatile Handler mainHandler;

    private static Handler mainHandler() {
        Handler h = mainHandler;
        if (h == null) {
            synchronized (OnlineCompendiumSync.class) {
                if (mainHandler == null) mainHandler = new Handler(Looper.getMainLooper());
                h = mainHandler;
            }
        }
        return h;
    }

    private static final List<String> FALLBACK_RACES = Arrays.asList(
            "Humain", "Elfe", "Nain", "Halfelin", "Drakéide", "Gnome", "Demi-Elfe", "Demi-Orc", "Tieffelin",
            "Lié à l'ombre", "Greffé", "Éthérien Lumineux"
    );

    private static final List<RemoteSpell> FALLBACK_SPELLS = Arrays.asList(
            new RemoteSpell("Trait de feu", 0, "Évocation", "1 action • 36 m • 1d10 feu", Arrays.asList("Magicien", "Ensorceleur", "Thanatomancer Artificer", "Artificier", "Thanatomancien")),
            new RemoteSpell("Flamme sacrée", 0, "Évocation", "1 action • 18 m • JDS Dex • 1d8 radiant", Arrays.asList("Clerc", "Domaine de la Relique vivante")),
            new RemoteSpell("Assistance", 0, "Divination", "1 action • Contact • +1d4 test carac.", Arrays.asList("Clerc", "Druide", "Barde", "Domaine de la Relique vivante")),
            new RemoteSpell("Réparation", 0, "Transmutation", "1 min • Contact • Répare objet", Arrays.asList("Magicien", "Clerc", "Druide", "Barde", "Thanatomancer Artificer", "Artificier", "Thanatomancien")),
            new RemoteSpell("Bénédiction", 1, "Enchantement", "1 action • 9 m • +1d4 attaques/JDS", Arrays.asList("Clerc", "Paladin", "Domaine de la Relique vivante")),
            new RemoteSpell("Mot de guérison", 1, "Évocation", "Action bonus • 18 m • 1d4 + mod. soins", Arrays.asList("Clerc", "Druide", "Barde", "Domaine de la Relique vivante")),
            new RemoteSpell("Soins", 1, "Évocation", "1 action • Contact • 1d8 + mod. soins", Arrays.asList("Clerc", "Druide", "Barde", "Paladin", "Rôdeur", "Domaine de la Relique vivante")),
            new RemoteSpell("Bouclier", 1, "Abjuration", "Réaction • +5 CA jusqu'au prochain tour", Arrays.asList("Magicien", "Ensorceleur")),
            new RemoteSpell("Projectile magique", 1, "Évocation", "1 action • 36 m • 3 × (1d4+1) force", Arrays.asList("Magicien", "Ensorceleur")),
            new RemoteSpell("Catapulte", 1, "Transmutation", "1 action • 27 m • 3d8 contondant", Arrays.asList("Magicien", "Ensorceleur", "Thanatomancer Artificer", "Artificier", "Thanatomancien")),
            new RemoteSpell("Simulacre de vie", 1, "Nécromancie", "1 action • Perso • 1d4+4 PV temp.", Arrays.asList("Magicien", "Ensorceleur", "Thanatomancer Artificer", "Thanatomancien")),
            new RemoteSpell("Invisibilité", 2, "Illusion", "1 action • Contact • Cible invisible", Arrays.asList("Magicien", "Ensorceleur", "Barde")),
            new RemoteSpell("Fracassement", 2, "Évocation", "1 action • 18 m • 3d8 tonnerre", Arrays.asList("Magicien", "Ensorceleur", "Barde", "Occultiste")),
            new RemoteSpell("Boule de feu", 3, "Évocation", "1 action • 45 m • Rayon 6 m • 8d6 feu", Arrays.asList("Magicien", "Ensorceleur"))
    );

    private OnlineCompendiumSync() {}

    public static CompendiumBundle loadCachedOrFallback(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_BUNDLE_JSON, null);
        boolean migrated = false;
        if (raw == null) {
            // Migration du cache v2 (bloc JSON sans métadonnées).
            raw = prefs.getString(KEY_BUNDLE_JSON_V2, null);
            migrated = raw != null;
        }
        if (raw != null) {
            try {
                CompendiumBundle parsed = fromJson(new JSONObject(raw));
                if (migrated) {
                    parsed.source = SOURCE_OPEN5E;
                    prefs.edit()
                            .putString(KEY_BUNDLE_JSON, toJson(parsed).toString())
                            .remove(KEY_BUNDLE_JSON_V2)
                            .apply();
                }
                return ensureLocalDataIncluded(parsed);
            } catch (JSONException ignored) {}
        }
        return buildFallbackBundle();
    }

    public static void syncFromOpen5e(Context context, SyncCallback callback) {
        EXECUTOR.execute(() -> {
            CompendiumBundle base = loadCachedOrFallback(context);
            CompendiumBundle bundle = new CompendiumBundle();
            bundle.lastSyncTimestamp = base.lastSyncTimestamp;
            bundle.source = base.source;
            bundle.classNames.addAll(base.classNames);
            bundle.classHitDice.putAll(base.classHitDice);
            bundle.classArchetypes.putAll(base.classArchetypes);
            bundle.races.addAll(base.races);
            bundle.spells.addAll(base.spells);

            int successCount = 0;
            String lastError = null;

            // 1. Classes
            try {
                JSONArray classesArr = fetchFirstAvailable(
                        "https://api.open5e.com/v1/classes/?limit=100",
                        "https://api.open5e.com/v2/classes/?limit=100"
                );
                Set<String> fetchedClasses = new LinkedHashSet<>();
                Map<String, Integer> fetchedHitDice = new LinkedHashMap<>();
                Map<String, List<String>> fetchedArchetypes = new LinkedHashMap<>();
                collectClassData(classesArr, fetchedClasses, fetchedHitDice, fetchedArchetypes);
                if (!fetchedClasses.isEmpty()) {
                    fetchedClasses.addAll(bundle.classNames);
                    bundle.classNames.clear();
                    bundle.classNames.addAll(fetchedClasses);
                    bundle.classHitDice.putAll(fetchedHitDice);
                    mergeArchetypes(bundle.classArchetypes, fetchedArchetypes);
                    successCount++;
                }
            } catch (Exception e) {
                lastError = e.getMessage();
            }

            // 2. Races / Espèces
            try {
                JSONArray racesArr = fetchFirstAvailable(
                        "https://api.open5e.com/v2/races/?limit=100",
                        "https://api.open5e.com/v1/races/?limit=100"
                );
                List<RemoteRace> fetchedRaces = new ArrayList<>();
                for (int i = 0; i < racesArr.length(); i++) {
                    JSONObject item = racesArr.optJSONObject(i);
                    if (item == null) continue;
                    String name = safeOptString(item, "name", "");
                    String desc = safeOptString(item, "desc", "");
                    if (!name.isEmpty()) {
                        fetchedRaces.add(new RemoteRace(name, shorten(desc, 160)));
                    }
                }
                if (!fetchedRaces.isEmpty()) {
                    bundle.races.clear();
                    bundle.races.addAll(fetchedRaces);
                    successCount++;
                }
            } catch (Exception e) {
                lastError = e.getMessage();
            }

            // 3. Sorts
            try {
                JSONArray spellsArr = fetchFirstAvailable(
                        "https://api.open5e.com/v2/spells/?limit=200",
                        "https://api.open5e.com/v1/spells/?limit=200"
                );
                List<RemoteSpell> fetchedSpells = new ArrayList<>();
                for (int i = 0; i < spellsArr.length(); i++) {
                    JSONObject item = spellsArr.optJSONObject(i);
                    if (item == null) continue;
                    String name = safeOptString(item, "name", "");
                    if (name.isEmpty()) continue;

                    int level = parseSpellLevel(item);
                    String school = extractSchool(item);
                    String desc = safeOptString(item, "desc", "");
                    String castingTime = safeOptString(item, "casting_time", "");
                    String range = safeOptString(item, "range_text", safeOptString(item, "range", ""));

                    StringBuilder meta = new StringBuilder();
                    if (!castingTime.isEmpty()) meta.append(castingTime);
                    if (!range.isEmpty()) {
                        if (meta.length() > 0) meta.append(" • ");
                        meta.append(range);
                    }
                    if (!desc.isEmpty()) {
                        if (meta.length() > 0) meta.append(" • ");
                        meta.append(shorten(desc, 120));
                    }

                    List<String> spellClasses = extractSpellClasses(item);
                    fetchedSpells.add(new RemoteSpell(name, level, school, meta.toString(), spellClasses));
                }
                if (!fetchedSpells.isEmpty()) {
                    bundle.spells.clear();
                    bundle.spells.addAll(fetchedSpells);
                    successCount++;
                }
            } catch (Exception e) {
                lastError = e.getMessage();
            }

            if (successCount > 0) {
                bundle.lastSyncTimestamp = System.currentTimeMillis();
                bundle.source = SOURCE_OPEN5E;
            } else {
                AppDiagnostics.recordNetworkError("Synchro Open5e", lastError);
            }
            CompendiumBundle merged = ensureLocalDataIncluded(bundle);
            try {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_BUNDLE_JSON, toJson(merged).toString())
                        .apply();
            } catch (JSONException ignored) {}

            final int okCount = successCount;
            final String errMsg = lastError != null ? lastError : "Aucune source disponible";
            mainHandler().post(() -> {
                if (callback == null) return;
                if (okCount > 0) {
                    callback.onSuccess(merged);
                } else {
                    callback.onError(errMsg);
                }
            });
        });
    }

    public static List<RemoteSpell> getSpellsForClass(CompendiumBundle bundle, String className, int maxSpellLevel) {
        if (bundle == null || className == null || className.trim().isEmpty()) {
            return Collections.emptyList();
        }
        String target = className.trim().toLowerCase(Locale.ROOT);
        List<String> aliases = expandClassAliases(target);

        List<RemoteSpell> matches = new ArrayList<>();
        for (RemoteSpell sp : bundle.spells) {
            if (sp.level < 0 || sp.level > maxSpellLevel) continue;
            boolean belongs = false;
            if (sp == null) continue;
            for (String c : sp.classes) {
                if (c == null || c.trim().isEmpty()) continue;
                String cl = c.trim().toLowerCase(Locale.ROOT);
                for (String alias : aliases) {
                    if (cl.contains(alias) || alias.contains(cl)) {
                        belongs = true;
                        break;
                    }
                }
                if (belongs) break;
            }
            if (belongs) {
                matches.add(sp);
            }
        }
        return matches;
    }

    /** Alias français / anglais d'une classe (minuscules), pour comparer avec les données Open5e. */
    static List<String> expandClassAliases(String lowerClass) {
        Set<String> set = new LinkedHashSet<>();
        set.add(lowerClass);
        if (lowerClass.contains("artificer") || lowerClass.contains("artificier") || lowerClass.contains("thanatom")) {
            set.add("artificer");
            set.add("artificier");
            set.add("thanatomancien");
            set.add("wizard");
            set.add("magicien");
        }
        if (lowerClass.contains("clerc") || lowerClass.contains("cleric") || lowerClass.contains("relique")) {
            set.add("cleric");
            set.add("clerc");
        }
        if (lowerClass.contains("magicien") || lowerClass.contains("wizard")) {
            set.add("wizard");
            set.add("magicien");
        }
        if (lowerClass.contains("ensorceleur") || lowerClass.contains("sorcerer")) {
            set.add("sorcerer");
            set.add("ensorceleur");
        }
        if (lowerClass.contains("occultiste") || lowerClass.contains("warlock")) {
            set.add("warlock");
            set.add("occultiste");
        }
        if (lowerClass.contains("druide") || lowerClass.contains("druid")) {
            set.add("druid");
            set.add("druide");
        }
        if (lowerClass.contains("barde") || lowerClass.contains("bard")) {
            set.add("bard");
            set.add("barde");
        }
        if (lowerClass.contains("paladin")) {
            set.add("paladin");
        }
        if (lowerClass.contains("rôdeur") || lowerClass.contains("rodeur") || lowerClass.contains("ranger")) {
            set.add("ranger");
            set.add("rôdeur");
        }
        return new ArrayList<>(set);
    }

    private static JSONArray fetchFirstAvailable(String primaryUrl, String fallbackUrl) throws Exception {
        try {
            return fetchResultsArray(primaryUrl);
        } catch (Exception firstError) {
            if (fallbackUrl != null && !fallbackUrl.isEmpty()) {
                return fetchResultsArray(fallbackUrl);
            }
            throw firstError;
        }
    }

    private static JSONArray fetchResultsArray(String startUrl) throws Exception {
        JSONArray all = new JSONArray();
        String nextUrl = startUrl;
        int pages = 0;

        while (nextUrl != null && !nextUrl.trim().isEmpty() && pages < MAX_PAGES) {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(nextUrl).openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
                conn.setReadTimeout(READ_TIMEOUT_MS);
                conn.setRequestProperty("Accept", "application/json");
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    throw new IllegalStateException("HTTP " + code);
                }
                JSONObject root = new JSONObject(NetIO.readBounded(conn.getInputStream(), NetIO.MAX_RESPONSE_CHARS));
                JSONArray arr = root.optJSONArray("results");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject item = arr.optJSONObject(i);
                        if (item != null) all.put(item);
                    }
                }
                String next = safeOptString(root, "next", "");
                nextUrl = (next.isEmpty() || "null".equalsIgnoreCase(next)) ? null : next;
                pages++;
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        return all;
    }

    /**
     * Lit une réponse Open5e /classes : noms, dés de vie et archétypes. v1 : tableau « archetypes » ;
     * v2 : une sous-classe est un objet classe dont « subclass_of » n'est pas nul (objet, URL ou clé).
     * Les valeurs JSON null sont ignorées.
     */
    static void collectClassData(JSONArray arr, Set<String> classes, Map<String, Integer> hitDice,
                                 Map<String, List<String>> archetypes) {
        if (arr == null) return;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject item = arr.optJSONObject(i);
            if (item == null) continue;
            String name = safeOptString(item, "name", "");
            if (name.isEmpty()) continue;
            Object parentRaw = item.has("subclass_of") ? item.opt("subclass_of") : null;
            if (parentRaw != null && parentRaw != JSONObject.NULL) {
                String parent;
                if (parentRaw instanceof JSONObject) {
                    parent = safeOptString((JSONObject) parentRaw, "name", safeOptString((JSONObject) parentRaw, "key", ""));
                } else {
                    parent = String.valueOf(parentRaw).trim();
                }
                parent = parentFromReference(parent);
                if (!parent.isEmpty()) addArchetype(archetypes, parent, name);
                continue;
            }
            classes.add(name);
            int hd = parseHitDie(safeOptString(item, "hit_dice", ""));
            if (hd > 0) hitDice.put(name, hd);
            JSONArray arch = item.optJSONArray("archetypes");
            if (arch == null) continue;
            for (int j = 0; j < arch.length(); j++) {
                JSONObject a = arch.optJSONObject(j);
                String an = a != null ? safeOptString(a, "name", "") : "";
                if (!an.isEmpty()) addArchetype(archetypes, name, an);
            }
        }
    }

    /** « https://…/classes/srd_cleric/ » ou « srd_cleric » -> « cleric » ; un nom simple est conservé. */
    static String parentFromReference(String ref) {
        if (ref == null) return "";
        String r = ref.trim();
        if (r.isEmpty() || "null".equalsIgnoreCase(r)) return "";
        if (r.contains("/")) {
            String[] parts = r.split("/");
            r = "";
            for (int i = parts.length - 1; i >= 0; i--) {
                if (!parts[i].trim().isEmpty()) {
                    r = parts[i].trim();
                    break;
                }
            }
        }
        int us = r.lastIndexOf('_');
        if (us >= 0 && us < r.length() - 1 && !r.contains(" ")) r = r.substring(us + 1);
        return r;
    }

    private static void addArchetype(Map<String, List<String>> map, String className, String archetype) {
        List<String> l = map.get(className);
        if (l == null) {
            l = new ArrayList<>();
            map.put(className, l);
        }
        if (!l.contains(archetype)) l.add(archetype);
    }

    static void mergeArchetypes(Map<String, List<String>> into, Map<String, List<String>> from) {
        for (Map.Entry<String, List<String>> e : from.entrySet()) {
            for (String a : e.getValue()) addArchetype(into, e.getKey(), a);
        }
    }

    /**
     * Déclare les archétypes Open5e au registre des sous-classes (source « open5e »), sans jamais
     * remplacer une sous-classe embarquée de même nom (alias anglais compris).
     */
    public static void registerArchetypes(CompendiumBundle b) {
        List<Dnd5eCompendium.SubclassDefinition> defs = new ArrayList<>();
        if (b != null) {
            for (Map.Entry<String, List<String>> e : b.classArchetypes.entrySet()) {
                String parent = Dnd5eCompendium.canonicalClassName(e.getKey());
                if (parent.isEmpty()) continue;
                for (String a : e.getValue()) {
                    if (a == null || a.trim().isEmpty()) continue;
                    defs.add(Dnd5eCompendium.createCustomSubclass(parent, a.trim(),
                            Dnd5eCompendium.getSubclassUnlockLevel(parent),
                            "Archétype Open5e (référence secondaire, capacités non détaillées hors ligne).",
                            Dnd5eCompendium.SubclassDefinition.SOURCE_OPEN5E));
                }
            }
        }
        Dnd5eCompendium.setExternalSubclasses("open5e", defs);
    }

    static String safeOptString(JSONObject obj, String key, String fallback) {
        if (obj == null || !obj.has(key) || obj.isNull(key)) return fallback;
        String v = obj.optString(key, fallback);
        return v == null ? fallback : v.trim();
    }

    private static int parseHitDie(String hitDiceStr) {
        if (hitDiceStr == null) return 0;
        int idx = hitDiceStr.toLowerCase(Locale.ROOT).indexOf('d');
        if (idx >= 0) {
            String digits = hitDiceStr.substring(idx + 1).replaceAll("\\D", "");
            if (!digits.isEmpty()) {
                try { return Integer.parseInt(digits); } catch (NumberFormatException ignored) {}
            }
        }
        return 0;
    }

    private static int parseSpellLevel(JSONObject item) {
        if (item == null) return 0;
        for (String key : new String[]{"level_int", "spell_level", "level"}) {
            if (!item.has(key) || item.isNull(key)) continue;
            Object raw = item.opt(key);
            if (raw instanceof Number) {
                return Math.max(0, Math.min(9, ((Number) raw).intValue()));
            }
            String text = String.valueOf(raw).trim().toLowerCase(Locale.ROOT);
            if (text.contains("cantrip") || text.contains("tour")) return 0;
            String digits = text.replaceAll("^\\D*(\\d+).*$", "$1");
            if (!digits.isEmpty() && digits.matches("\\d+")) {
                try { return Math.max(0, Math.min(9, Integer.parseInt(digits))); } catch (NumberFormatException ignored) {}
            }
        }
        return 0;
    }

    private static String extractSchool(JSONObject item) {
        if (item == null) return "Magie";
        Object schoolObj = item.opt("school");
        String school;
        if (schoolObj instanceof JSONObject) {
            school = safeOptString((JSONObject) schoolObj, "name", "");
        } else {
            school = safeOptString(item, "school", "");
        }
        return school.isEmpty() ? "Magie" : school;
    }

    private static List<String> extractSpellClasses(JSONObject item) {
        List<String> out = new ArrayList<>();
        if (item == null) return out;
        Object classesObj = item.opt("classes");
        if (classesObj == null || classesObj == JSONObject.NULL
                || (classesObj instanceof String && ((String) classesObj).trim().isEmpty())) {
            // API v1 : liste des classes dans "dnd_class" (texte séparé par des virgules)
            classesObj = safeOptString(item, "dnd_class", "");
        }
        if (classesObj instanceof JSONArray) {
            JSONArray arr = (JSONArray) classesObj;
            for (int i = 0; i < arr.length(); i++) {
                Object el = arr.opt(i);
                if (el instanceof JSONObject) {
                    String n = safeOptString((JSONObject) el, "name", "");
                    if (!n.isEmpty()) out.add(n);
                } else if (el != null && el != JSONObject.NULL) {
                    String s = String.valueOf(el).trim();
                    if (!s.isEmpty()) out.add(s);
                }
            }
        } else if (classesObj instanceof String) {
            for (String part : ((String) classesObj).split(",")) {
                String p = part.trim();
                if (!p.isEmpty()) out.add(p);
            }
        }
        return out;
    }

    private static String shorten(String text, int maxLen) {
        if (text == null) return "";
        String clean = text.replaceAll("\\s+", " ").trim();
        return clean.length() <= maxLen ? clean : clean.substring(0, maxLen).trim() + "...";
    }

    private static CompendiumBundle buildFallbackBundle() {
        CompendiumBundle b = new CompendiumBundle();
        b.classNames.addAll(Dnd5eCompendium.getAllClassNames());
        for (String r : FALLBACK_RACES) {
            b.races.add(new RemoteRace(r, "Race / Espèce D&D 5e"));
        }
        b.spells.addAll(FALLBACK_SPELLS);
        return b;
    }

    private static CompendiumBundle ensureLocalDataIncluded(CompendiumBundle raw) {
        for (String localClass : Dnd5eCompendium.getAllClassNames()) {
            boolean found = false;
            for (String existing : raw.classNames) {
                if (localClass.equalsIgnoreCase(existing)) {
                    found = true;
                    break;
                }
            }
            if (!found) raw.classNames.add(localClass);
        }
        if (raw.races.isEmpty()) {
            for (String r : FALLBACK_RACES) raw.races.add(new RemoteRace(r, "Race / Espèce D&D 5e"));
        }
        for (RemoteSpell fb : FALLBACK_SPELLS) {
            boolean found = false;
            for (RemoteSpell ex : raw.spells) {
                if (ex != null && fb.name.equalsIgnoreCase(ex.name) && ex.level == fb.level) {
                    found = true;
                    break;
                }
            }
            if (!found) raw.spells.add(fb);
        }
        return raw;
    }

    /** Enveloppe du cache (visible pour les tests). */
    static JSONObject toJson(CompendiumBundle b) throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("schemaVersion", CACHE_SCHEMA_VERSION);
        obj.put("lastSyncTimestamp", b.lastSyncTimestamp);
        obj.put("source", b.source != null ? b.source : SOURCE_FALLBACK);
        obj.put("entriesCountByCategory", new JSONObject(b.entriesCountByCategory()));
        obj.put("classNames", new JSONArray(b.classNames));
        obj.put("classHitDice", new JSONObject(b.classHitDice));
        JSONObject archObj = new JSONObject();
        for (Map.Entry<String, List<String>> e : b.classArchetypes.entrySet()) {
            archObj.put(e.getKey(), new JSONArray(e.getValue()));
        }
        obj.put("classArchetypes", archObj);

        JSONArray rArr = new JSONArray();
        for (RemoteRace r : b.races) {
            rArr.put(new JSONObject().put("name", r.name).put("summary", r.summary));
        }
        obj.put("races", rArr);

        JSONArray sArr = new JSONArray();
        for (RemoteSpell s : b.spells) {
            sArr.put(new JSONObject()
                    .put("name", s.name)
                    .put("level", s.level)
                    .put("school", s.school)
                    .put("summary", s.summary)
                    .put("classes", new JSONArray(s.classes)));
        }
        obj.put("spells", sArr);
        return obj;
    }

    static CompendiumBundle fromJson(JSONObject obj) throws JSONException {
        CompendiumBundle b = new CompendiumBundle();
        b.schemaVersion = obj.optInt("schemaVersion", 2);
        b.lastSyncTimestamp = Math.max(0L, obj.optLong("lastSyncTimestamp", 0L));
        b.source = safeOptString(obj, "source", SOURCE_OPEN5E);
        JSONArray cArr = obj.optJSONArray("classNames");
        if (cArr != null) {
            for (int i = 0; i < cArr.length(); i++) {
                String c = cArr.optString(i, "").trim();
                if (!c.isEmpty() && !"null".equals(c)) b.classNames.add(c);
            }
        }
        JSONObject hdObj = obj.optJSONObject("classHitDice");
        if (hdObj != null) {
            JSONArray keys = hdObj.names();
            if (keys != null) {
                for (int i = 0; i < keys.length(); i++) {
                    String k = keys.optString(i);
                    b.classHitDice.put(k, hdObj.optInt(k, 8));
                }
            }
        }
        JSONObject archObj = obj.optJSONObject("classArchetypes");
        if (archObj != null) {
            JSONArray archKeys = archObj.names();
            if (archKeys != null) {
                for (int i = 0; i < archKeys.length(); i++) {
                    String k = archKeys.optString(i, "").trim();
                    JSONArray la = archObj.optJSONArray(k);
                    if (k.isEmpty() || la == null) continue;
                    for (int j = 0; j < la.length(); j++) {
                        String an = la.isNull(j) ? "" : la.optString(j, "").trim();
                        if (!an.isEmpty() && !"null".equals(an)) addArchetype(b.classArchetypes, k, an);
                    }
                }
            }
        }
        JSONArray rArr = obj.optJSONArray("races");
        if (rArr != null) {
            for (int i = 0; i < rArr.length(); i++) {
                JSONObject ro = rArr.optJSONObject(i);
                if (ro == null) continue;
                String rn = safeOptString(ro, "name", "");
                if (!rn.isEmpty()) b.races.add(new RemoteRace(rn, safeOptString(ro, "summary", "")));
            }
        }
        JSONArray sArr = obj.optJSONArray("spells");
        if (sArr != null) {
            for (int i = 0; i < sArr.length(); i++) {
                JSONObject so = sArr.optJSONObject(i);
                if (so != null && !safeOptString(so, "name", "").isEmpty()) {
                    List<String> cls = new ArrayList<>();
                    JSONArray ca = so.optJSONArray("classes");
                    if (ca != null) {
                        for (int j = 0; j < ca.length(); j++) {
                            String cv = ca.optString(j, "").trim();
                            if (!cv.isEmpty() && !"null".equals(cv)) cls.add(cv);
                        }
                    }
                    b.spells.add(new RemoteSpell(
                            safeOptString(so, "name", ""), so.optInt("level", 0),
                            safeOptString(so, "school", ""), safeOptString(so, "summary", ""), cls
                    ));
                }
            }
        }
        return b;
    }
}