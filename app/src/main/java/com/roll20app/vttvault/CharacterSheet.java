package com.roll20app.vttvault;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class CharacterSheet {

    public static final String[] ABILITY_KEYS = {"str", "dex", "con", "int", "wis", "cha"};
    public static final String[] ABILITY_LABELS = {
            "FORCE", "DEXTÉRITÉ", "CONSTITUTION", "INTELLIGENCE", "SAGESSE", "CHARISME"
    };

    public static final int[] XP_TABLE = {
            0, 0, 300, 900, 2700, 6500, 14000, 23000, 34000, 48000, 64000,
            85000, 100000, 120000, 140000, 165000, 195000, 225000, 265000, 305000, 355000
    };

    public static final String[][] SKILLS_META = {
            {"acrobatics", "Acrobaties", "dex", "Dex"},
            {"arcana", "Arcanes", "int", "Int"},
            {"athletics", "Athlétisme", "str", "For"},
            {"stealth", "Discrétion", "dex", "Dex"},
            {"animalHandling", "Dressage", "wis", "Sag"},
            {"sleightOfHand", "Escamotage", "dex", "Dex"},
            {"history", "Histoire", "int", "Int"},
            {"intimidation", "Intimidation", "cha", "Cha"},
            {"investigation", "Investigation", "int", "Int"},
            {"medicine", "Médecine", "wis", "Sag"},
            {"nature", "Nature", "int", "Int"},
            {"perception", "Perception", "wis", "Sag"},
            {"insight", "Perspicacité", "wis", "Sag"},
            {"persuasion", "Persuasion", "cha", "Cha"},
            {"religion", "Religion", "int", "Int"},
            {"performance", "Représentation", "cha", "Cha"},
            {"survival", "Survie", "wis", "Sag"},
            {"deception", "Tromperie", "cha", "Cha"}
    };

    public enum CompendiumCategory {
        ALL("Tout voir"),
        SPELLS("Sorts"),
        FEATURES("Capacités & Traits"),
        EQUIPMENT("Équipement"),
        CLASSES("Classes"),
        RACES("Races & Historiques");

        public final String label;

        CompendiumCategory(String label) {
            this.label = label;
        }
    }

    public static class CompendiumEntry {
        public String id;
        public CompendiumCategory category;
        public String name;
        public String subtitle;
        public int level;
        public List<String> tags;
        public String summary;
        public String details;

        public CompendiumEntry() {
            this.id = "";
            this.category = CompendiumCategory.SPELLS;
            this.name = "";
            this.subtitle = "";
            this.level = 0;
            this.tags = new ArrayList<>();
            this.summary = "";
            this.details = "";
        }

        public CompendiumEntry(
                String id,
                CompendiumCategory category,
                String name,
                String subtitle,
                int level,
                List<String> tags,
                String summary,
                String details
        ) {
            this.id = id != null ? id : "";
            this.category = category != null ? category : CompendiumCategory.SPELLS;
            this.name = name != null ? name : "";
            this.subtitle = subtitle != null ? subtitle : "";
            this.level = level;
            this.tags = tags != null ? new ArrayList<>(tags) : new ArrayList<>();
            this.summary = summary != null ? summary : "";
            this.details = details != null ? details : "";
        }

        public boolean canAddToSheet() {
            return category == CompendiumCategory.SPELLS
                    || category == CompendiumCategory.FEATURES
                    || category == CompendiumCategory.EQUIPMENT;
        }
    }

    /**
     * État de l'onglet Compendium : isolé de la fiche personnage.
     * Par défaut, activeCategory = ALL (tout est visible d'un coup).
     */
    public static class CompendiumBrowserState {
        public CompendiumCategory activeCategory = CompendiumCategory.ALL;
        public String searchQuery = "";
        public int levelFilter = -1; // -1 = tous niveaux
        public List<CompendiumEntry> entries = new ArrayList<>(buildDefaultCompendiumEntries());

        public List<CompendiumEntry> getVisibleEntries() {
            String q = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);
            List<CompendiumEntry> out = new ArrayList<>();
            for (CompendiumEntry e : entries) {
                if (activeCategory != null && activeCategory != CompendiumCategory.ALL && e.category != activeCategory) {
                    continue;
                }
                if (levelFilter >= 0 && e.category == CompendiumCategory.SPELLS && e.level != levelFilter) {
                    continue;
                }
                if (!q.isEmpty()) {
                    boolean matches = e.name.toLowerCase(Locale.ROOT).contains(q)
                            || e.category.label.toLowerCase(Locale.ROOT).contains(q)
                            || e.subtitle.toLowerCase(Locale.ROOT).contains(q)
                            || e.summary.toLowerCase(Locale.ROOT).contains(q)
                            || e.details.toLowerCase(Locale.ROOT).contains(q);
                    if (!matches) {
                        for (String tag : e.tags) {
                            if (tag.toLowerCase(Locale.ROOT).contains(q)) {
                                matches = true;
                                break;
                            }
                        }
                    }
                    if (!matches) continue;
                }
                out.add(e);
            }
            return out;
        }
    }

    public static class ClassLevelEntry {
        public String className;
        public String subclassName;
        public int level;

        public ClassLevelEntry(String className, String subclassName, int level) {
            this.className = className;
            this.subclassName = subclassName != null ? subclassName : "";
            this.level = Math.max(1, Math.min(20, level));
        }

        public String formatDisplay() {
            String base = className + " " + level;
            return (subclassName != null && !subclassName.trim().isEmpty())
                    ? base + " (" + subclassName.trim() + ")"
                    : base;
        }
    }

    public static class AttackItem {
        public String name;
        public String bonus;
        public String damage;

        public AttackItem(String name, String bonus, String damage) {
            this.name = name;
            this.bonus = bonus;
            this.damage = damage;
        }
    }

    public static class EquipmentItem {
        public String name;
        public int qty;

        public EquipmentItem(String name, int qty) {
            this.name = name;
            this.qty = qty;
        }
    }

    public static class FeatureItem {
        public String name;
        public String source;
        public String desc;

        public FeatureItem(String name, String source, String desc) {
            this.name = name;
            this.source = source;
            this.desc = desc;
        }
    }

    public static class SpellItem {
        public int level;
        public String name;
        public String school;
        public String notes;

        public SpellItem(int level, String name, String school, String notes) {
            this.level = level;
            this.name = name;
            this.school = school;
            this.notes = notes;
        }
    }

    public String id;
    public String name = "Nouveau Personnage";
    public String clazz = "Classe";
    public String subclass = "";
    public int level = 1;
    public final List<ClassLevelEntry> classLevels = new ArrayList<>();

    public String background = "";
    public String playerName = "";
    public String race = "";
    public String alignment = "";
    public String xp = "0";
    public boolean inspiration = false;

    public final Map<String, Integer> abilities = new LinkedHashMap<>();
    public final Map<String, Boolean> saveProfs = new HashMap<>();
    public final Map<String, Integer> skillProfs = new HashMap<>();
    public String proficiencies = "";

    public int ac = 10;
    public String speed = "9 m";
    public int hpMax = 10;
    public int hpCurrent = 10;
    public int hpTemp = 0;
    public String hitDiceTotal = "1d8";
    public String hitDiceCurrent = "1";
    public final boolean[] deathSuccess = new boolean[3];
    public final boolean[] deathFail = new boolean[3];

    public final List<AttackItem> attacks = new ArrayList<>();
    public final Map<String, Integer> coins = new LinkedHashMap<>();
    public final List<EquipmentItem> equipment = new ArrayList<>();

    public String traits = "";
    public String ideals = "";
    public String bonds = "";
    public String flaws = "";
    public final List<FeatureItem> features = new ArrayList<>();
    public String appearance = "";
    public String backstory = "";

    public String spellcastingClass = "";
    public String spellAbility = "none";
    public final int[] spellSlotsUsed = new int[9];
    public final int[] spellSlotsMax = new int[9];
    public final List<SpellItem> spells = new ArrayList<>();

    public final transient CompendiumBrowserState compendiumState = new CompendiumBrowserState();

    public CharacterSheet(String id) {
        this.id = id;
        for (String k : ABILITY_KEYS) {
            abilities.put(k, 10);
            saveProfs.put(k, false);
        }
        for (String[] sk : SKILLS_META) {
            skillProfs.put(sk[0], 0);
        }
        coins.put("cp", 0);
        coins.put("sp", 0);
        coins.put("ep", 0);
        coins.put("gp", 0);
        coins.put("pp", 0);
    }

    /**
     * Ajoute un sort, une capacité ou un équipement du compendium à la fiche
     * sans jamais modifier la classe, la sous-classe, le niveau ni les stats.
     */
    public void addCompendiumEntryToSheet(CompendiumEntry entry) {
        if (entry == null) return;
        String descText = !entry.details.isEmpty() ? entry.details : entry.summary;
        if (entry.category == CompendiumCategory.SPELLS) {
            spells.add(new SpellItem(
                    Math.max(0, Math.min(9, entry.level)),
                    entry.name,
                    entry.subtitle,
                    descText
            ));
        } else if (entry.category == CompendiumCategory.FEATURES) {
            features.add(new FeatureItem(
                    entry.name,
                    entry.subtitle.isEmpty() ? "Compendium" : entry.subtitle,
                    descText
            ));
        } else if (entry.category == CompendiumCategory.EQUIPMENT) {
            equipment.add(new EquipmentItem(entry.name, 1));
        }
    }

    public static List<CompendiumEntry> buildDefaultCompendiumEntries() {
        List<CompendiumEntry> list = new ArrayList<>();
        list.add(new CompendiumEntry(
                "spell_fireball",
                CompendiumCategory.SPELLS,
                "Fireball",
                "Évocation • Niv. 3",
                3,
                Arrays.asList("feu", "zone", "3e"),
                "Éclair de flammes explosif en sphère de 6 m de rayon.",
                "Incantation : 1 action | Portée : 45 m | Durée : Instantanée. Jet de sauvegarde de Dextérité (8d6 dégâts de feu, moitié en cas de réussite)."
        ));
        list.add(new CompendiumEntry(
                "spell_healing_word",
                CompendiumCategory.SPELLS,
                "Mot de guérison",
                "Évocation • Niv. 1",
                1,
                Arrays.asList("soin", "action bonus", "1er"),
                "Soigne rapidement une créature visible à portée.",
                "Incantation : 1 action bonus | Portée : 18 m | Durée : Instantanée. Récupère 1d4 + modificateur d'incantation PV."
        ));
        list.add(new CompendiumEntry(
                "feat_darkvision",
                CompendiumCategory.FEATURES,
                "Vision dans le noir",
                "Trait racial",
                0,
                Arrays.asList("vision", "obscurité"),
                "Permet de voir dans l'obscurité comme en lumière vive.",
                "Dans l'obscurité totale, la zone est perçue en nuances de gris."
        ));
        list.add(new CompendiumEntry(
                "eq_leather_armor",
                CompendiumCategory.EQUIPMENT,
                "Armure de cuir",
                "Armure légère",
                0,
                Arrays.asList("armure", "ca"),
                "CA 11 + modificateur de Dextérité.",
                "Plastron assoupli et renforcé, sans désavantage aux tests de Discrétion."
        ));
        list.add(new CompendiumEntry(
                "cls_bard",
                CompendiumCategory.CLASSES,
                "Barde",
                "Dé de vie : d8 • Incantation : Charisme",
                1,
                Arrays.asList("soutien", "charisme", "sorts"),
                "Lanceur de sorts polyvalent reposant sur l'Inspiration bardique.",
                "Consultation libre : n'altère pas la classe actuelle du personnage."
        ));
        list.add(new CompendiumEntry(
                "race_human",
                CompendiumCategory.RACES,
                "Humain",
                "Taille Moyenne • Vitesse 9 m",
                0,
                Arrays.asList("polyvalent", "9m"),
                "Adaptable à tous les rôles et historiques.",
                "Consultation libre : n'altère pas la race actuelle du personnage."
        ));
        return Collections.unmodifiableList(list);
    }

    public int getTotalLevel() {
        if (classLevels.isEmpty()) {
            return Math.max(1, Math.min(20, level));
        }
        int sum = 0;
        for (ClassLevelEntry entry : classLevels) {
            sum += entry.level;
        }
        return Math.max(1, Math.min(20, sum));
    }

    public int getClassLevel(String targetClassName) {
        if (targetClassName == null) return 0;
        for (ClassLevelEntry entry : classLevels) {
            if (entry.className.equalsIgnoreCase(targetClassName.trim())) {
                return entry.level;
            }
        }
        if (clazz != null && clazz.equalsIgnoreCase(targetClassName.trim())) {
            return level;
        }
        return 0;
    }

    public boolean hasClass(String targetClassName) {
        return getClassLevel(targetClassName) > 0;
    }

    public void addOrIncrementClassLevel(String className, String subclassName) {
        if (getTotalLevel() >= 20) return;
        if (classLevels.isEmpty() && clazz != null && !clazz.trim().isEmpty()) {
            classLevels.add(new ClassLevelEntry(clazz.trim(), subclass, level));
        }
        for (ClassLevelEntry entry : classLevels) {
            if (entry.className.equalsIgnoreCase(className.trim())) {
                entry.level += 1;
                if (subclassName != null && !subclassName.trim().isEmpty()) {
                    entry.subclassName = subclassName.trim();
                }
                syncSummaryFromClassLevels();
                return;
            }
        }
        classLevels.add(new ClassLevelEntry(className.trim(), subclassName, 1));
        syncSummaryFromClassLevels();
    }

    public void syncSummaryFromClassLevels() {
        if (classLevels.isEmpty()) return;
        this.level = getTotalLevel();
        if (classLevels.size() == 1) {
            this.clazz = classLevels.get(0).className;
            this.subclass = classLevels.get(0).subclassName;
        } else {
            List<String> parts = new ArrayList<>();
            for (ClassLevelEntry entry : classLevels) {
                parts.add(entry.formatDisplay());
            }
            this.clazz = String.join(" / ", parts);
            this.subclass = "Multiclasse (Total Niv. " + this.level + "/20)";
        }
    }

    public String buildGroupedHitDicePool() {
        if (classLevels.isEmpty()) {
            return getTotalLevel() + "d8";
        }
        Map<Integer, Integer> poolByDie = new LinkedHashMap<>();
        for (ClassLevelEntry entry : classLevels) {
            Dnd5eCompendium.ClassDefinition def = Dnd5eCompendium.getClassDef(entry.className);
            int sides = def != null ? def.hitDieSides : 8;
            poolByDie.put(sides, poolByDie.getOrDefault(sides, 0) + entry.level);
        }
        List<String> parts = new ArrayList<>();
        for (Map.Entry<Integer, Integer> e : poolByDie.entrySet()) {
            parts.add(e.getValue() + "d" + e.getKey());
        }
        return String.join(" + ", parts);
    }

    public static int getAbilityMod(int score) {
        return (int) Math.floor((score - 10) / 2.0);
    }

    public static int getProficiencyBonus(int level) {
        int safe = Math.max(1, Math.min(20, level));
        return 2 + (safe - 1) / 4;
    }

    public static String getTierLabel(int level) {
        if (level <= 4) return "Palier 1 (Apprentis)";
        if (level <= 10) return "Palier 2 (Héros)";
        if (level <= 16) return "Palier 3 (Maîtres)";
        return "Palier 4 (Légendes)";
    }

    public static String formatSigned(int value) {
        return value >= 0 ? "+" + value : String.valueOf(value);
    }

    public int getAbility(String key) {
        Integer v = abilities.get(key);
        return v != null ? v : 10;
    }

    public void setAbility(String key, int score) {
        abilities.put(key, Math.max(1, Math.min(30, score)));
    }

    public int getSkillRank(String key) {
        Integer r = skillProfs.get(key);
        return r != null ? r : 0;
    }

    public JSONObject toJson() {
        JSONObject obj = new JSONObject();
        try {
            obj.put("id", id);
            obj.put("name", name);
            obj.put("clazz", clazz);
            obj.put("subclass", subclass);
            obj.put("level", getTotalLevel());

            JSONArray clArr = new JSONArray();
            for (ClassLevelEntry cl : classLevels) {
                clArr.put(new JSONObject()
                        .put("className", cl.className)
                        .put("subclassName", cl.subclassName)
                        .put("level", cl.level));
            }
            obj.put("classLevels", clArr);

            obj.put("background", background);
            obj.put("playerName", playerName);
            obj.put("race", race);
            obj.put("alignment", alignment);
            obj.put("xp", xp);
            obj.put("inspiration", inspiration);

            JSONObject abObj = new JSONObject();
            for (Map.Entry<String, Integer> e : abilities.entrySet()) abObj.put(e.getKey(), e.getValue());
            obj.put("abilities", abObj);

            JSONObject svObj = new JSONObject();
            for (Map.Entry<String, Boolean> e : saveProfs.entrySet()) svObj.put(e.getKey(), e.getValue());
            obj.put("saveProfs", svObj);

            JSONObject skObj = new JSONObject();
            for (Map.Entry<String, Integer> e : skillProfs.entrySet()) skObj.put(e.getKey(), e.getValue());
            obj.put("skillProfs", skObj);

            obj.put("proficiencies", proficiencies);
            obj.put("ac", ac);
            obj.put("speed", speed);
            obj.put("hpMax", hpMax);
            obj.put("hpCurrent", hpCurrent);
            obj.put("hpTemp", hpTemp);
            obj.put("hitDiceTotal", hitDiceTotal);
            obj.put("hitDiceCurrent", hitDiceCurrent);

            JSONArray dsArr = new JSONArray();
            JSONArray dfArr = new JSONArray();
            for (int i = 0; i < 3; i++) {
                dsArr.put(deathSuccess[i]);
                dfArr.put(deathFail[i]);
            }
            obj.put("deathSuccess", dsArr);
            obj.put("deathFail", dfArr);

            JSONArray atkArr = new JSONArray();
            for (AttackItem a : attacks) {
                atkArr.put(new JSONObject().put("name", a.name).put("bonus", a.bonus).put("damage", a.damage));
            }
            obj.put("attacks", atkArr);

            JSONObject coinObj = new JSONObject();
            for (Map.Entry<String, Integer> e : coins.entrySet()) coinObj.put(e.getKey(), e.getValue());
            obj.put("coins", coinObj);

            JSONArray eqArr = new JSONArray();
            for (EquipmentItem eq : equipment) {
                eqArr.put(new JSONObject().put("name", eq.name).put("qty", eq.qty));
            }
            obj.put("equipment", eqArr);

            obj.put("traits", traits);
            obj.put("ideals", ideals);
            obj.put("bonds", bonds);
            obj.put("flaws", flaws);

            JSONArray featArr = new JSONArray();
            for (FeatureItem f : features) {
                featArr.put(new JSONObject().put("name", f.name).put("source", f.source).put("desc", f.desc));
            }
            obj.put("features", featArr);

            obj.put("appearance", appearance);
            obj.put("backstory", backstory);
            obj.put("spellcastingClass", spellcastingClass);
            obj.put("spellAbility", spellAbility);

            JSONArray usedArr = new JSONArray();
            JSONArray maxArr = new JSONArray();
            for (int i = 0; i < 9; i++) {
                usedArr.put(spellSlotsUsed[i]);
                maxArr.put(spellSlotsMax[i]);
            }
            obj.put("spellSlotsUsed", usedArr);
            obj.put("spellSlotsMax", maxArr);

            JSONArray spArr = new JSONArray();
            for (SpellItem sp : spells) {
                spArr.put(new JSONObject()
                        .put("level", sp.level)
                        .put("name", sp.name)
                        .put("school", sp.school)
                        .put("notes", sp.notes));
            }
            obj.put("spells", spArr);
        } catch (JSONException ignored) {}
        return obj;
    }

    public static CharacterSheet fromJson(JSONObject obj) {
        CharacterSheet c = new CharacterSheet(obj.optString("id", "char_" + System.currentTimeMillis()));
        c.name = obj.optString("name", c.name);
        c.clazz = obj.optString("clazz", c.clazz);
        c.subclass = obj.optString("subclass", c.subclass);
        c.level = obj.optInt("level", 1);

        JSONArray clArr = obj.optJSONArray("classLevels");
        if (clArr != null && clArr.length() > 0) {
            for (int i = 0; i < clArr.length(); i++) {
                JSONObject co = clArr.optJSONObject(i);
                if (co != null) {
                    c.classLevels.add(new ClassLevelEntry(
                            co.optString("className", "Classe"),
                            co.optString("subclassName", ""),
                            co.optInt("level", 1)
                    ));
                }
            }
            c.syncSummaryFromClassLevels();
        } else if (c.clazz != null && !c.clazz.trim().isEmpty()) {
            c.classLevels.add(new ClassLevelEntry(c.clazz.trim(), c.subclass, c.level));
        }

        c.background = obj.optString("background", "");
        c.playerName = obj.optString("playerName", "");
        c.race = obj.optString("race", "");
        c.alignment = obj.optString("alignment", "");
        c.xp = obj.optString("xp", "0");
        c.inspiration = obj.optBoolean("inspiration", false);

        JSONObject ab = obj.optJSONObject("abilities");
        if (ab != null) {
            for (String k : ABILITY_KEYS) c.setAbility(k, ab.optInt(k, 10));
        }
        JSONObject sv = obj.optJSONObject("saveProfs");
        if (sv != null) {
            for (String k : ABILITY_KEYS) c.saveProfs.put(k, sv.optBoolean(k, false));
        }
        JSONObject sk = obj.optJSONObject("skillProfs");
        if (sk != null) {
            for (String[] m : SKILLS_META) c.skillProfs.put(m[0], sk.optInt(m[0], 0));
        }

        c.proficiencies = obj.optString("proficiencies", "");
        c.ac = obj.optInt("ac", 10);
        c.speed = obj.optString("speed", "9 m");
        c.hpMax = obj.optInt("hpMax", 10);
        c.hpCurrent = obj.optInt("hpCurrent", 10);
        c.hpTemp = obj.optInt("hpTemp", 0);
        c.hitDiceTotal = obj.optString("hitDiceTotal", "1d8");
        c.hitDiceCurrent = obj.optString("hitDiceCurrent", "1");

        JSONArray ds = obj.optJSONArray("deathSuccess");
        JSONArray df = obj.optJSONArray("deathFail");
        for (int i = 0; i < 3; i++) {
            c.deathSuccess[i] = ds != null && ds.optBoolean(i, false);
            c.deathFail[i] = df != null && df.optBoolean(i, false);
        }

        JSONArray atks = obj.optJSONArray("attacks");
        if (atks != null) {
            for (int i = 0; i < atks.length(); i++) {
                JSONObject a = atks.optJSONObject(i);
                if (a != null) c.attacks.add(new AttackItem(a.optString("name"), a.optString("bonus"), a.optString("damage")));
            }
        }

        JSONObject cn = obj.optJSONObject("coins");
        if (cn != null) {
            for (String k : Arrays.asList("cp", "sp", "ep", "gp", "pp")) c.coins.put(k, cn.optInt(k, 0));
        }

        JSONArray eqs = obj.optJSONArray("equipment");
        if (eqs != null) {
            for (int i = 0; i < eqs.length(); i++) {
                JSONObject e = eqs.optJSONObject(i);
                if (e != null) c.equipment.add(new EquipmentItem(e.optString("name"), e.optInt("qty", 1)));
            }
        }

        c.traits = obj.optString("traits", "");
        c.ideals = obj.optString("ideals", "");
        c.bonds = obj.optString("bonds", "");
        c.flaws = obj.optString("flaws", "");

        JSONArray feats = obj.optJSONArray("features");
        if (feats != null) {
            for (int i = 0; i < feats.length(); i++) {
                JSONObject f = feats.optJSONObject(i);
                if (f != null) c.features.add(new FeatureItem(f.optString("name"), f.optString("source"), f.optString("desc")));
            }
        }

        c.appearance = obj.optString("appearance", "");
        c.backstory = obj.optString("backstory", "");
        c.spellcastingClass = obj.optString("spellcastingClass", "");
        c.spellAbility = obj.optString("spellAbility", "none");

        JSONArray su = obj.optJSONArray("spellSlotsUsed");
        JSONArray sm = obj.optJSONArray("spellSlotsMax");
        for (int i = 0; i < 9; i++) {
            c.spellSlotsUsed[i] = su != null ? su.optInt(i, 0) : 0;
            c.spellSlotsMax[i] = sm != null ? sm.optInt(i, 0) : 0;
        }

        JSONArray sps = obj.optJSONArray("spells");
        if (sps != null) {
            for (int i = 0; i < sps.length(); i++) {
                JSONObject s = sps.optJSONObject(i);
                if (s != null) c.spells.add(new SpellItem(s.optInt("level", 0), s.optString("name"), s.optString("school"), s.optString("notes")));
            }
        }
        return c;
    }

    /** Réimporté depuis Esy Allah Lekalbar_2.pdf */
    public static CharacterSheet createEsyPreset() {
        CharacterSheet c = new CharacterSheet("preset_esy");
        c.name = "Esy Allah Lekalbar";
        c.clazz = "Thanatomancer Artificer";
        c.subclass = "Thanatomancer";
        c.level = 3;
        c.classLevels.add(new ClassLevelEntry("Thanatomancer Artificer", "Thanatomancer", 3));
        c.background = "Criminel (Tueur à gages)";
        c.playerName = "";
        c.race = "Lié à l'ombre";
        c.alignment = "Chaotique mauvais";
        c.xp = "882";
        c.setAbility("str", 8);
        c.setAbility("dex", 15);
        c.setAbility("con", 14);
        c.setAbility("int", 18);
        c.setAbility("wis", 12);
        c.setAbility("cha", 10);
        c.saveProfs.put("con", true);
        c.saveProfs.put("int", true);
        c.skillProfs.put("arcana", 1);
        c.skillProfs.put("investigation", 1);
        c.skillProfs.put("medicine", 1);
        c.skillProfs.put("nature", 1);
        c.skillProfs.put("religion", 1);
        c.skillProfs.put("sleightOfHand", 1);
        c.skillProfs.put("stealth", 1);
        c.proficiencies = "ARMURE: Armures légères, Armures intermédiaires, Boucliers\n"
                + "ARME: Armes simples\n"
                + "OUTIL: Alchemist's Supplies, Thieves' Tools, Tinker's Tools\n"
                + "LANGUE: Commun, Abyssal, Éthérien";
        c.ac = 18;
        c.speed = "9 m";
        c.hpMax = 41;
        c.hpCurrent = 41;
        c.hitDiceTotal = "3d8";
        c.hitDiceCurrent = "3";
        c.attacks.add(new AttackItem("Trait de feu", "+4", "1d10 feu"));
        c.attacks.add(new AttackItem("Scalpel", "+4", "1d4+2 perforant"));
        c.attacks.add(new AttackItem("Catapulte", "DC 12", "3d8 contondant"));
        c.attacks.add(new AttackItem("Arbalète légère", "+4", "1d8+2 perforant"));
        c.attacks.add(new AttackItem("Dague +1", "+5", "1d4+3 perforant"));
        c.coins.put("cp", 100);
        c.coins.put("sp", 45);
        c.coins.put("ep", 0);
        c.coins.put("gp", 95);
        c.coins.put("pp", 0);
        c.equipment.add(new EquipmentItem("Sac à dos", 1));
        c.equipment.add(new EquipmentItem("Kit d'empoisonneur", 1));
        c.equipment.add(new EquipmentItem("Thieves' Tools", 1));
        c.equipment.add(new EquipmentItem("Tinker's Tools", 1));
        c.equipment.add(new EquipmentItem("Alchemist's Supplies", 1));
        c.equipment.add(new EquipmentItem("Torche", 10));
        c.equipment.add(new EquipmentItem("Scalpel", 2));
        c.equipment.add(new EquipmentItem("Vêtements communs sombres avec une capuche", 1));
        c.equipment.add(new EquipmentItem("Carreaux d'arbalète", 180));
        c.equipment.add(new EquipmentItem("Rations", 11));
        c.equipment.add(new EquipmentItem("Boîte d'allume-feu", 1));
        c.equipment.add(new EquipmentItem("Bouclier", 1));
        c.equipment.add(new EquipmentItem("Arbalète légère", 6));
        c.equipment.add(new EquipmentItem("Armure d'écailles", 1));
        c.equipment.add(new EquipmentItem("Corde en chanvre (15 m)", 1));
        c.equipment.add(new EquipmentItem("Fiole", 3));
        c.equipment.add(new EquipmentItem("Gourde", 1));
        c.equipment.add(new EquipmentItem("Cruche alchimique", 1));
        c.equipment.add(new EquipmentItem("Sac sans fond", 1));
        c.equipment.add(new EquipmentItem("Cimeterres", 4));
        c.equipment.add(new EquipmentItem("Armure de cuir cloutée", 1));
        c.equipment.add(new EquipmentItem("Lance", 12));
        c.equipment.add(new EquipmentItem("Épée courte", 6));
        c.equipment.add(new EquipmentItem("Épée longue", 4));
        c.equipment.add(new EquipmentItem("Dague +1", 1));
        c.traits = "« Une mort propre exige la même précision qu'une greffe réussie. »";
        c.ideals = "Pragmatisme : « La morale est un luxe de ceux qui ont encore un cœur qui bat. L'efficacité et le contrat sont les seules vraies lois. »";
        c.bonds = "Le Maître de l'Ombre : « Je retrouverai ceux qui m'ont transformé. Que ce soit pour les remercier ou pour disséquer leurs créations. »";
        c.flaws = "Perfectionnisme Macabre : « Je refuse de laisser un corps rare intact sur un champ de bataille s'il contient des composants d'exception, même si cela me ralentit ou choque mes soi-disant alliés. »";
        c.features.add(new FeatureItem("Voile d'ombre", "Lié à l'ombre", "Action bonus en lumière faible/obscurité pour devenir invisible (1/repos long)."));
        c.features.add(new FeatureItem("Fantôme dans la machine", "Lié à l'ombre", "Maîtrise de Discrétion."));
        c.features.add(new FeatureItem("Amélioration mécanique", "Lié à l'ombre", "Option raciale choisie (Robustesse, Force, Mobilité ou Sens étendus)."));
        c.features.add(new FeatureItem("Accointances avec la pègre", "Criminel", "Contact fiable dans le réseau criminel pour messages et informations."));
        c.features.add(new FeatureItem("Artificiel vivant", "Thanatomancer", "Avantage/résistance poison, immunité maladies, pas de nourriture/eau/respiration, repos long en 4 h."));
        c.features.add(new FeatureItem("Veil Techniques (Mortis)", "Thanatomancer Niv.3", "Points Mortis (2 + 1/niv. Thanatomancer dès niv.3, DD 12). Corrupting Essence & Wraith's Reflex."));
        c.features.add(new FeatureItem("Bricolage magique", "Artificier Niv.1", "Propriétés magiques mineures sur objets non magiques TP (max = mod. Int, min. 1)."));
        c.features.add(new FeatureItem("Imprégnation d'objet", "Artificier Niv.2", "Sac sans fond, Baguette des secrets, Baguette de détection de la magie, Cruche alchimique."));
        c.features.add(new FeatureItem("Corrupting Essence (1 Mortis)", "Mortis", "+3 dégâts nécrotiques (mod. Int) puis +2 nécrotiques (bonus maîtrise) au coup suivant."));
        c.features.add(new FeatureItem("Wraith's Reflex (1 Mortis)", "Mortis", "Réaction : se téléporte de 4,50 m sans attaque d'opportunité quand touché au CaC."));
        c.features.add(new FeatureItem("Précision du prédateur", "Trait / Capacité", "Dégâts nécrotiques bonus (mod. Dex + maîtrise) et pas de réaction sur cible surprise/1er round."));
        c.spellcastingClass = "Thanatomancer Artificer";
        c.spellAbility = "int";
        c.spellSlotsMax[0] = 3;
        c.spellSlotsMax[1] = 3;
        c.spells.add(new SpellItem(0, "Réparation", "Transmutation", "1 min • Contact • Répare fissure/fêlure ≤ 30 cm"));
        c.spells.add(new SpellItem(0, "Malcorith's Grim Gaze", "Divination", "1 action • 10 m • JDS Sag DD 12 • Pensées/émotions & avantage"));
        c.spells.add(new SpellItem(0, "Trait de feu", "Évocation", "1 action • 36 m • Attaque sort • 1d10 feu"));
        c.spells.add(new SpellItem(0, "Toll the Dead", "Nécromancie", "1 action • 18 m • JDS Sag DD 12 • 1d8 (1d12 si blessé) nécrotique"));
        c.spells.add(new SpellItem(0, "Soul Scythe", "Nécromancie", "1 action • 9 m • JDS Cha DD 12 • 1d8 nécrotique & -3 m vitesse"));
        c.spells.add(new SpellItem(1, "Identification", "Divination", "1 min • Contact • Rituel • Propriétés/sorts d'objet ou créature"));
        c.spells.add(new SpellItem(1, "Catapulte", "Transmutation", "1 action • 27 m • JDS Dex • 3d8 contondant (500 g à 2,5 kg)"));
        c.spells.add(new SpellItem(1, "Alarme", "Abjuration", "1 min • 9 m • Rituel • Cube 6 m pendant 8 h"));
        c.spells.add(new SpellItem(1, "Graisse", "Conjuration", "1 action • 18 m • Carré 3 m • JDS Dex ou à terre"));
        c.spells.add(new SpellItem(1, "False Life", "Nécromancie", "1 action • Perso • 1d4+4 PV temporaires (1 h)"));
        c.spells.add(new SpellItem(1, "Inflict Wounds", "Nécromancie", "1 action • Contact • Attaque sort • 3d10 nécrotique"));
        return c;
    }

    /** Réimporté depuis test_2.pdf (Zurvek Voidcarve) */
    public static CharacterSheet createZurvekPreset() {
        CharacterSheet c = new CharacterSheet("preset_zurvek");
        c.name = "Zurvek Voidcarve (copy)";
        c.clazz = "Pugiliste";
        c.subclass = "Pugiliste";
        c.level = 3;
        c.classLevels.add(new ClassLevelEntry("Pugiliste", "", 3));
        c.background = "Chasseur de primes urbain";
        c.playerName = "";
        c.race = "Greffé";
        c.alignment = "Neutre";
        c.xp = "882";
        c.setAbility("str", 16);
        c.setAbility("dex", 13);
        c.setAbility("con", 16);
        c.setAbility("int", 10);
        c.setAbility("wis", 11);
        c.setAbility("cha", 8);
        c.saveProfs.put("str", true);
        c.saveProfs.put("con", true);
        c.skillProfs.put("acrobatics", 1);
        c.skillProfs.put("athletics", 1);
        c.skillProfs.put("insight", 1);
        c.skillProfs.put("stealth", 1);
        c.proficiencies = "ARMURE: Armures légères\n"
                + "ARME: Arbalète de poing, Armes courantes, Armes improvisées, Fouet\n"
                + "OUTIL: Cornemuse, Smith's Tools, Trousse de déguisement, Échecs draconiques\n"
                + "LANGUE: Commun, Orc";
        c.ac = 16;
        c.speed = "9 m";
        c.hpMax = 28;
        c.hpCurrent = 28;
        c.hitDiceTotal = "3d8";
        c.hitDiceCurrent = "3";
        c.attacks.add(new AttackItem("Frappe à main nue", "+5", "1d6+3 contondant"));
        c.attacks.add(new AttackItem("Queue de scorpion", "+5", "1d4 perforant"));
        c.attacks.add(new AttackItem("Enchaînement", "+5", "1d6+3 contondant"));
        c.attacks.add(new AttackItem("Frappe et...", "+5", "1d6+3 contondant"));
        c.coins.put("cp", 100);
        c.coins.put("sp", 94);
        c.coins.put("ep", 44);
        c.coins.put("gp", 47);
        c.coins.put("pp", 0);
        c.equipment.add(new EquipmentItem("Armure de cuir", 1));
        c.equipment.add(new EquipmentItem("Outils de forgeron", 1));
        c.equipment.add(new EquipmentItem("Sac de couchage", 1));
        c.equipment.add(new EquipmentItem("Torches", 10));
        c.equipment.add(new EquipmentItem("Outre d'eau", 1));
        c.equipment.add(new EquipmentItem("Boîte à amadou", 1));
        c.equipment.add(new EquipmentItem("Vêtements de chasseur de primes", 1));
        c.equipment.add(new EquipmentItem("Bandages de combat", 1));
        c.equipment.add(new EquipmentItem("Ration", 10));
        c.equipment.add(new EquipmentItem("Gamelle", 1));
        c.equipment.add(new EquipmentItem("Corde de chanvre (15 m)", 1));
        c.equipment.add(new EquipmentItem("Sac à dos", 1));
        c.equipment.add(new EquipmentItem("Potion de soin", 1));
        c.traits = "« Je résous la plupart de mes problèmes en frappant très fort dessus. Si ça ne marche pas, c'est juste que je n'ai pas frappé assez fort. »";
        c.ideals = "Loyauté envers la meute : « La vraie force ne se mesure pas à ce que l'on peut détruire, mais à ceux que l'on est capable de garder en vie. »";
        c.bonds = "Les compagnons d'armes : « Mes alliés sont ma seule vraie famille ; je raserais une ville entière si l'un d'eux était en danger. »";
        c.flaws = "Impulsivité brutale : « La réflexion m'est étrangère : face à un choix, une énigme ou une insulte, mon premier réflexe est toujours la violence. »";
        c.features.add(new FeatureItem("Résilience cousue dans la chair", "Greffé", "Résistance poison, immunité maladies, CA sans armure 13 + CON (bouclier autorisé)."));
        c.features.add(new FeatureItem("Type de créature (Créature artificielle)", "Greffé", "Considéré comme Créature artificielle (Construct) pour les effets ciblés."));
        c.features.add(new FeatureItem("Tête Dure (Iron Chin)", "Pugiliste", "Armure légère ou sans armure sans bouclier : CA de classe 12 + CON (15 ; ou 16 avec greffe)."));
        c.features.add(new FeatureItem("Reconstruction adaptative", "Greffé", "Remplace un membre par celui d'une créature de même taille (1/repos long)."));
        c.features.add(new FeatureItem("Harmonisation symbiotique", "Greffé", "Détache une greffe magique sans rituel (-1 limite d'harmonisation pendant 30 jours)."));
        c.features.add(new FeatureItem("Intention masquée", "Pugiliste", "Maîtrise du kit de déguisement + Tromperie, Intuition, Intimidation ou Persuasion."));
        c.features.add(new FeatureItem("Origines disparates — Queue de scorpion", "Pugiliste", "Action bonus 1,5 m : 1d4 perforant + JDS Con ou 1d4 poison (utilisations = mod. For / repos long)."));
        c.features.add(new FeatureItem("Pugilat", "Pugiliste", "Mains nues & armes de pugiliste : 1d6+3 contondant + frappe/lutte en action bonus."));
        c.features.add(new FeatureItem("Connexion", "Chasseur de primes", "Contact fiable dans le milieu social des proies (pègre, rue ou haute société)."));
        c.features.add(new FeatureItem("Connaissance des rues", "Pugiliste Niv.2", "Repos léger via fête/entraînement ; après 8 h de fête en ville, connaît tous les lieux publics."));
        c.features.add(new FeatureItem("Amoché mais debout", "Pugiliste Niv.3", "Si PV < moitié max : PV temp. = niveau pugiliste + mod. CON et récupère points Cran (1/repos court/long)."));
        c.appearance = "Posture imposante et voûtée vers l'avant, épaules larges, torse nu cicatrisé, bandages de combat aux mains/poignets.";
        c.spellcastingClass = "";
        c.spellAbility = "none";
        return c;
    }

    /** Réimporté depuis Maelor_fiche_perso_2.pdf */
    public static CharacterSheet createMaelorPreset() {
        CharacterSheet c = new CharacterSheet("preset_maelor");
        c.name = "Maelor";
        c.clazz = "Clerc";
        c.subclass = "Domaine de la Relique vivante";
        c.level = 1;
        c.classLevels.add(new ClassLevelEntry("Clerc", "Domaine de la Relique vivante", 1));
        c.background = "Sage (Bibliothécaire)";
        c.playerName = "";
        c.race = "Éthérien Lumineux";
        c.alignment = "Loyal bon";
        c.xp = "882";
        c.setAbility("str", 8);
        c.setAbility("dex", 15);
        c.setAbility("con", 14);
        c.setAbility("int", 15);
        c.setAbility("wis", 16);
        c.setAbility("cha", 10);
        c.saveProfs.put("con", true);
        c.saveProfs.put("wis", true);
        c.saveProfs.put("cha", true);
        c.skillProfs.put("arcana", 1);
        c.skillProfs.put("history", 1);
        c.skillProfs.put("insight", 1);
        c.skillProfs.put("medicine", 1);
        c.skillProfs.put("religion", 1);
        c.proficiencies = "ARMURE: Armures légères, Armures intermédiaires, Boucliers\n"
                + "ARME: Armes courantes\n"
                + "OUTIL: Matériel de calligraphe, Outils de potier\n"
                + "LANGUE: Commun, Draconique, Elfique, Sylvestre";
        c.ac = 15;
        c.speed = "9 m";
        c.hpMax = 20;
        c.hpCurrent = 20;
        c.hitDiceTotal = "1d8";
        c.hitDiceCurrent = "1";
        c.attacks.add(new AttackItem("Blessure", "+5", "3d10 nécrotique"));
        c.attacks.add(new AttackItem("Flamme sacrée", "DC 13", "1d8 radiant"));
        c.attacks.add(new AttackItem("Soins", "—", "1d8+3 soins"));
        c.attacks.add(new AttackItem("Trait de décomposition", "DC 13", "1d8 nécrotique"));
        c.attacks.add(new AttackItem("Éclair traçant", "+5", "4d6 radiant"));
        c.attacks.add(new AttackItem("Flamme lugubre", "+5", "2d8 nécrotique"));
        c.attacks.add(new AttackItem("Prayer of Healing", "—", "2d8+3 soins"));
        c.attacks.add(new AttackItem("Mot de guérison", "—", "1d4+3 soins"));
        c.attacks.add(new AttackItem("Masse d'armes", "+3", "1d6+1 contondant"));
        c.attacks.add(new AttackItem("Dague", "+3", "1d4+1 perforant"));
        c.attacks.add(new AttackItem("Arbalète légère", "+3", "1d8+1 perforant"));
        c.coins.put("cp", 100);
        c.coins.put("sp", 44);
        c.coins.put("ep", 37);
        c.coins.put("gp", 13);
        c.coins.put("pp", 0);
        c.equipment.add(new EquipmentItem("Petit couteau", 1));
        c.equipment.add(new EquipmentItem("Boîte d'allume-feu", 1));
        c.equipment.add(new EquipmentItem("Dague", 1));
        c.equipment.add(new EquipmentItem("Habits de cérémonie", 1));
        c.equipment.add(new EquipmentItem("Gourde", 1));
        c.equipment.add(new EquipmentItem("Carreaux", 20));
        c.equipment.add(new EquipmentItem("Encensoir", 1));
        c.equipment.add(new EquipmentItem("Sac d'ecclésiastique", 1));
        c.equipment.add(new EquipmentItem("Bouteille d'encre noire", 1));
        c.equipment.add(new EquipmentItem("Symbole sacré", 1));
        c.equipment.add(new EquipmentItem("Plume d'écriture", 1));
        c.equipment.add(new EquipmentItem("Lettre d'un collègue mort", 1));
        c.equipment.add(new EquipmentItem("Bouclier", 1));
        c.equipment.add(new EquipmentItem("Couverture", 1));
        c.equipment.add(new EquipmentItem("Boîte pour l'aumône", 1));
        c.equipment.add(new EquipmentItem("Bâtonnet d'encens", 2));
        c.equipment.add(new EquipmentItem("Vêtements communs", 1));
        c.equipment.add(new EquipmentItem("Armure d'écailles", 1));
        c.equipment.add(new EquipmentItem("Bourse", 1));
        c.equipment.add(new EquipmentItem("Sac à dos", 1));
        c.equipment.add(new EquipmentItem("Rations", 2));
        c.equipment.add(new EquipmentItem("Bougie", 10));
        c.equipment.add(new EquipmentItem("Masse d'armes", 1));
        c.equipment.add(new EquipmentItem("Arbalète légère", 1));
        c.traits = "J'ai lu tous les livres des plus grandes bibliothèques du monde (du moins je me vante de l'avoir fait) et j'explique patiemment aux autres.";
        c.ideals = "Beauté : Ce qui est beau nous montre au-delà de cela ce qui est vrai (Bon).";
        c.bonds = "J'ai cherché toute ma vie la réponse à une question.";
        c.flaws = "La plupart des gens crient et courent quand ils voient un démon ; moi je m'arrête et je prends des notes sur son anatomie.";
        c.features.add(new FeatureItem("Vision dans le noir", "Éthérien Lumineux", "Vision dans le noir sur 36 m (nuances de gris dans le noir)."));
        c.features.add(new FeatureItem("Sorts du domaine de la Relique vivante", "Domaine", "Sorts de domaine ajoutés selon les niveaux de clerc."));
        c.features.add(new FeatureItem("Ouïe éthérée", "Éthérien Lumineux", "Entend le plan Éthéré dans un rayon de 9 m."));
        c.features.add(new FeatureItem("Résilience lunaire", "Éthérien Lumineux", "Maîtrise Arcanes et avantage aux JDS contre l'état charmé."));
        c.features.add(new FeatureItem("Rayonnement lunaire", "Éthérien Lumineux", "Dès le niv. 3 : lance rayon de lune (carac. Cha) 1/repos long ou via emplacement."));
        c.features.add(new FeatureItem("Réapprovisionnement divin", "Conduit divin", "Action bonus + symbole sacré pour récupérer un emplacement de sort (niv. ≤ moitié maîtrise arrondi sup.)."));
        c.features.add(new FeatureItem("Héritage sacré", "Domaine", "Maîtrise JDS Constitution + 2 outils d'artisan."));
        c.features.add(new FeatureItem("Conduit divin : vague de pureté", "Conduit divin", "Action + symbole sacré : purge jusqu'à 3 créatures à 9 m (états, maladie, malédiction)."));
        c.features.add(new FeatureItem("Affinité avec l'énergie négative", "Domaine", "Avantage aux JDS contre les effets de vieillissement."));
        c.features.add(new FeatureItem("Conduit divin : renvoi des morts-vivants", "Conduit divin", "Action + symbole sacré : JDS Sagesse des morts-vivants à 9 m pendant 1 min."));
        c.features.add(new FeatureItem("Chercheur", "Sage", "Sait où et auprès de qui trouver les informations ou ouvrages recherchés."));
        c.features.add(new FeatureItem("Conduit divin", "Clerc", "Canalise l'énergie divine (DD = DD des sorts de clerc) ; se recharge au repos court ou long."));
        c.features.add(new FeatureItem("Rituel", "Clerc", "Lance les sorts de clerc préparés portant l'étiquette rituel."));
        c.features.add(new FeatureItem("Incarnation divine", "Domaine", "Corps comme symbole sacré/focaliseur, marques divines, avantage Persuasion avec les dévots."));
        c.features.add(new FeatureItem("Incorporel", "Éthérien Lumineux", "Action : devient incorporel jusqu'à la fin du tour (1/repos long)."));
        c.spellcastingClass = "Clerc";
        c.spellAbility = "wis";
        c.spellSlotsMax[0] = 3;
        c.spellSlotsMax[1] = 5;
        c.spellSlotsMax[2] = 2;
        c.spells.add(new SpellItem(0, "Thaumaturgie", "Transmutation", "1 action • 9 m • V • Jusqu'à 1 min"));
        c.spells.add(new SpellItem(0, "Flamme sacrée", "Évocation", "1 action • 18 m • VS • JDS Dex • 1d8 radiant"));
        c.spells.add(new SpellItem(0, "Assistance", "Divination", "1 action • Contact • VS • Concentration • +1d4 test carac."));
        c.spells.add(new SpellItem(1, "Bénédiction", "Enchantement", "1 action • 9 m • VSM • Concentration • +1d4 attaques/JDS"));
        c.spells.add(new SpellItem(1, "Mot de guérison", "Évocation", "Action bonus • 18 m • V • 1d4 + mod. soins"));
        c.spells.add(new SpellItem(1, "Flamme lugubre", "Nécromancie", "1 action • 9 m • VS • 2d8+mod nécrotique (soigne mort-vivant consentant 1d8+mod)"));
        c.spells.add(new SpellItem(1, "Fléau", "Enchantement", "1 action • 9 m • VSM • Concentration • JDS Cha • -1d4 attaques/JDS"));
        c.spells.add(new SpellItem(1, "Soins", "Évocation", "1 action • Contact • VS • 1d8 + mod. soins"));
        c.spells.add(new SpellItem(1, "Cérémonie", "Abjuration", "1 heure • Contact • VSM • Rites religieux"));
        c.spells.add(new SpellItem(1, "Sanctuaire", "Abjuration", "Action bonus • 9 m • VSM • 1 min • JDS Sag pour attaquer/cibler"));
        c.spells.add(new SpellItem(1, "Purify Food and Drink", "Transmutation", "1 action • 10 ft • VS • Sphère 5 ft nourriture/boisson"));
        c.spells.add(new SpellItem(1, "Bouclier de la foi", "Abjuration", "Action bonus • 18 m • VSM • Concentration • +2 CA"));
        c.spells.add(new SpellItem(1, "Trait de décomposition", "Évocation", "1 action • 36 m • VSM • Concentration • 1d8 + 1d4/tour nécrotique"));
        c.spells.add(new SpellItem(1, "Detect Evil and Good", "Divination", "1 action • Perso • VS • Concentration • 30 ft"));
        c.spells.add(new SpellItem(1, "Détection de la magie", "Divination", "1 action • Perso • VS • Concentration • 9 m • Rituel"));
        c.spells.add(new SpellItem(1, "Blessure", "Nécromancie", "1 action • Contact • VS • Attaque sort • 3d10 nécrotique"));
        c.spells.add(new SpellItem(1, "Éclair traçant", "Évocation", "1 action • 120 ft • VS • Attaque sort • 4d6 radiant + avantage prochain coup"));
        c.spells.add(new SpellItem(2, "Calm Emotions", "Enchantement", "1 action • 60 ft • VS • Concentration • Sphère 20 ft • JDS Cha"));
        c.spells.add(new SpellItem(2, "Silence", "Illusion", "1 action • 120 ft • VS • Concentration • Sphère 20 ft (10 min)"));
        c.spells.add(new SpellItem(2, "Hold Person", "Enchantement", "1 action • 60 ft • VSM • Concentration • JDS Sag • Paralysé"));
        c.spells.add(new SpellItem(2, "Prayer of Healing", "Évocation", "10 min • 30 ft • V • 2d8 + mod. soins jusqu'à 6 créatures"));
        return c;
    }
}