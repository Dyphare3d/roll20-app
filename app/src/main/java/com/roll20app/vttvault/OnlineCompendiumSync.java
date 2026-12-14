package com.roll20app.vttvault;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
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
            this.name = name;
            this.level = level;
            this.school = school;
            this.summary = summary;
            this.classes = classes;
        }
    }

    public static class RemoteRace {
        public final String name;
        public final String summary;

        public RemoteRace(String name, String summary) {
            this.name = name;
            this.summary = summary;
        }
    }

    public static class CompendiumBundle {
        public final List<String> classNames = new ArrayList<>();
        public final Map<String, Integer> classHitDice = new LinkedHashMap<>();
        public final List<RemoteRace> races = new ArrayList<>();
        public final List<RemoteSpell> spells = new ArrayList<>();
    }

    public interface SyncCallback {
        void onSuccess(CompendiumBundle bundle);
        void onError(String message);
    }

    private static final String PREFS_NAME = "dnd5e_online_cache_prefs";
    private static final String KEY_BUNDLE_JSON = "compendium_bundle_v2";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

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
        if (raw != null) {
            try {
                CompendiumBundle parsed = fromJson(new JSONObject(raw));
                return ensureLocalDataIncluded(parsed);
            } catch (JSONException ignored) {}
        }
        return buildFallbackBundle();
    }

    public static void syncFromOpen5e(Context context, SyncCallback callback) {
        EXECUTOR.execute(() -> {
            CompendiumBundle base = loadCachedOrFallback(context);
            CompendiumBundle bundle = new CompendiumBundle();
            bundle.classNames.addAll(base.classNames);
            bundle.classHitDice.putAll(base.classHitDice);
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
                for (int i = 0; i < classesArr.length(); i++) {
                    JSONObject item = classesArr.getJSONObject(i);
                    String name = item.optString("name", "").trim();
                    if (!name.isEmpty()) {
                        fetchedClasses.add(name);
                        int hd = parseHitDie(item.optString("hit_dice", ""));
                        if (hd > 0) fetchedHitDice.put(name, hd);
                    }
                }
                if (!fetchedClasses.isEmpty()) {
                    for (String existing : bundle.classNames) fetchedClasses.add(existing);
                    bundle.classNames.clear();
                    bundle.classNames.addAll(fetchedClasses);
                    bundle.classHitDice.putAll(fetchedHitDice);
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
                    JSONObject item = racesArr.getJSONObject(i);
                    String name = item.optString("name", "").trim();
                    String desc = item.optString("desc", "").trim();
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
                    JSONObject item = spellsArr.getJSONObject(i);
                    String name = item.optString("name", "").trim();
                    if (name.isEmpty()) continue;

                    int level = item.optInt("level", item.optInt("spell_level", 0));
                    String school = extractSchool(item);
                    String desc = item.optString("desc", "").trim();
                    String castingTime = item.optString("casting_time", "").trim();
                    String range = item.optString("range_text", item.optString("range", "")).trim();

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

            CompendiumBundle merged = ensureLocalDataIncluded(bundle);
            try {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_BUNDLE_JSON, toJson(merged).toString())
                        .apply();
            } catch (JSONException ignored) {}

            final int okCount = successCount;
            final String errMsg = lastError != null ? lastError : "Aucune source disponible";
            MAIN_HANDLER.post(() -> {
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
            for (String c : sp.classes) {
                String cl = c.toLowerCase(Locale.ROOT);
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

    private static List<String> expandClassAliases(String lowerClass) {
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

    private static JSONArray fetchResultsArray(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(12000);
        conn.setRequestProperty("Accept", "application/json");
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) {
            throw new IllegalStateException("HTTP " + code);
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
        } finally {
            conn.disconnect();
        }
        JSONObject root = new JSONObject(sb.toString());
        JSONArray arr = root.optJSONArray("results");
        return arr != null ? arr : new JSONArray();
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

    private static String extractSchool(JSONObject item) {
        Object schoolObj = item.opt("school");
        if (schoolObj instanceof JSONObject) {
            return ((JSONObject) schoolObj).optString("name", "Magie");
        }
        return item.optString("school", "Magie");
    }

    private static List<String> extractSpellClasses(JSONObject item) {
        List<String> out = new ArrayList<>();
        Object classesObj = item.opt("classes");
        if (classesObj instanceof JSONArray) {
            JSONArray arr = (JSONArray) classesObj;
            for (int i = 0; i < arr.length(); i++) {
                Object el = arr.opt(i);
                if (el instanceof JSONObject) {
                    String n = ((JSONObject) el).optString("name", "").trim();
                    if (!n.isEmpty()) out.add(n);
                } else if (el != null) {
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
                if (existing.equalsIgnoreCase(localClass)) {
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
                if (ex.name.equalsIgnoreCase(fb.name) && ex.level == fb.level) {
                    found = true;
                    break;
                }
            }
            if (!found) raw.spells.add(fb);
        }
        return raw;
    }

    private static JSONObject toJson(CompendiumBundle b) throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("classNames", new JSONArray(b.classNames));
        obj.put("classHitDice", new JSONObject(b.classHitDice));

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

    private static CompendiumBundle fromJson(JSONObject obj) throws JSONException {
        CompendiumBundle b = new CompendiumBundle();
        JSONArray cArr = obj.optJSONArray("classNames");
        if (cArr != null) {
            for (int i = 0; i < cArr.length(); i++) b.classNames.add(cArr.optString(i));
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
        JSONArray rArr = obj.optJSONArray("races");
        if (rArr != null) {
            for (int i = 0; i < rArr.length(); i++) {
                JSONObject ro = rArr.optJSONObject(i);
                if (ro != null) b.races.add(new RemoteRace(ro.optString("name"), ro.optString("summary")));
            }
        }
        JSONArray sArr = obj.optJSONArray("spells");
        if (sArr != null) {
            for (int i = 0; i < sArr.length(); i++) {
                JSONObject so = sArr.optJSONObject(i);
                if (so != null) {
                    List<String> cls = new ArrayList<>();
                    JSONArray ca = so.optJSONArray("classes");
                    if (ca != null) {
                        for (int j = 0; j < ca.length(); j++) cls.add(ca.optString(j));
                    }
                    b.spells.add(new RemoteSpell(
                            so.optString("name"), so.optInt("level", 0),
                            so.optString("school"), so.optString("summary"), cls
                    ));
                }
            }
        }
        return b;
    }
}