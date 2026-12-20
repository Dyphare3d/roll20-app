package com.roll20app.vttvault;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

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
        /** École de magie (texte, insensible à la casse) ; vide = toutes. */
        public String schoolFilter = "";
        public boolean concentrationOnly = false;
        public boolean ritualOnly = false;
        /** Sorts compatibles avec les classes de la fiche active uniquement. */
        public boolean classCompatibleOnly = false;
        public boolean favoritesOnly = false;
        /** Origines retenues ("LOCAL", "OPEN5E", "IMPORTED", "HOMEBREW") ; vide = toutes. */
        public final Set<String> originFilters = new LinkedHashSet<>();
        public List<CompendiumEntry> entries = new ArrayList<>(buildDefaultCompendiumEntries());

        /** Filtres seuls (les entrées ne sont pas sérialisées : elles viennent du compendium). */
        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("activeCategory", activeCategory != null ? activeCategory.name() : CompendiumCategory.ALL.name());
                o.put("searchQuery", searchQuery != null ? searchQuery : "");
                o.put("levelFilter", levelFilter);
                o.put("schoolFilter", schoolFilter != null ? schoolFilter : "");
                o.put("concentrationOnly", concentrationOnly);
                o.put("ritualOnly", ritualOnly);
                o.put("classCompatibleOnly", classCompatibleOnly);
                o.put("favoritesOnly", favoritesOnly);
                o.put("originFilters", new JSONArray(originFilters));
            } catch (JSONException ignored) {}
            return o;
        }

        public void readJson(JSONObject o) {
            if (o == null) return;
            try {
                activeCategory = CompendiumCategory.valueOf(JsonSafe.str(o, "activeCategory", CompendiumCategory.ALL.name()));
            } catch (IllegalArgumentException e) {
                activeCategory = CompendiumCategory.ALL;
            }
            searchQuery = o.isNull("searchQuery") ? "" : JsonSafe.str(o, "searchQuery", "");
            levelFilter = Math.max(-1, Math.min(9, o.optInt("levelFilter", -1)));
            schoolFilter = o.isNull("schoolFilter") ? "" : JsonSafe.str(o, "schoolFilter", "");
            concentrationOnly = o.optBoolean("concentrationOnly", false);
            ritualOnly = o.optBoolean("ritualOnly", false);
            classCompatibleOnly = o.optBoolean("classCompatibleOnly", false);
            favoritesOnly = o.optBoolean("favoritesOnly", false);
            originFilters.clear();
            JSONArray of = o.optJSONArray("originFilters");
            if (of != null) {
                for (int i = 0; i < of.length(); i++) {
                    String v = of.optString(i, "").trim();
                    if (!v.isEmpty() && !"null".equals(v)) originFilters.add(v);
                }
            }
        }

        public List<CompendiumEntry> getVisibleEntries() {
            String q = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);
            List<CompendiumEntry> out = new ArrayList<>();
            for (CompendiumEntry e : entries) {
                if (e == null || e.name == null) continue;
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
                            if (tag != null && tag.toLowerCase(Locale.ROOT).contains(q)) {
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
        /** Identifiant stable de la sous-classe (voir {@link Dnd5eCompendium#buildSubclassId}) ; "" si aucune. */
        public String subclassId = "";
        /** true une fois la sous-classe validée à son palier : modifiable seulement par correction explicite. */
        public boolean subclassLocked = false;

        public ClassLevelEntry(String className, String subclassName, int level) {
            this.className = className;
            this.subclassName = subclassName != null ? subclassName : "";
            this.level = Math.max(1, Math.min(20, level));
        }

        public boolean hasSubclass() {
            return subclassName != null && !subclassName.trim().isEmpty();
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
        /** Porté / équipé (compte dans le calcul de CA). */
        public boolean equipped = false;
        /** Harmonisé (3 objets maximum, voir {@link InventoryRules#MAX_ATTUNED}). */
        public boolean attuned = false;
        /** L'objet exige une harmonisation pour fonctionner. */
        public boolean requiresAttunement = false;
        /** Poids unitaire en livres (0 = inconnu). */
        public double weight = 0;
        /** Catégorie libre (Arme, Armure, Bouclier, Outil, Consommable…). */
        public String category = "";
        /** "", "light", "medium", "heavy" ou "shield" (voir {@link InventoryRules}). */
        public String armorType = "";
        /** CA de base de l'armure (bouclier : 2). */
        public int acBase = 0;
        /** Bonus magique de CA (+1, +2…) ; pour un objet non-armure, bonus de CA quand il est équipé. */
        public int acBonus = 0;

        public EquipmentItem(String name, int qty) {
            this.name = name;
            this.qty = qty;
        }

        public boolean isArmorOrShield() {
            return armorType != null && !armorType.isEmpty();
        }
    }

    public static class FeatureItem {
        public static final String RECHARGE_SHORT = "short";
        public static final String RECHARGE_LONG = "long";

        public String name;
        public String source;
        public String desc;
        /** Charges (0 = capacité sans charges). */
        public int usesMax = 0;
        public int usesCurrent = 0;
        /** "short" (repos court ou long), "long" (repos long), "" (aucune recharge automatique). */
        public String recharge = "";

        public FeatureItem(String name, String source, String desc) {
            this.name = name;
            this.source = source;
            this.desc = desc;
        }
    }

    /** Ressource de classe / sous-classe (Rage, Ki, Conduit divin…) ou ressource personnalisée. */
    public static class ResourcePool {
        public static final String SHORT_REST = "SHORT_REST";
        public static final String LONG_REST = "LONG_REST";
        public static final String MANUAL = "MANUAL";
        public static final String DAWN = "DAWN";

        public String id;
        public String label;
        public int current;
        public int max;
        /** SHORT_REST (repos court ou long), LONG_REST, DAWN (traité au repos long), MANUAL. */
        public String resetOn;
        public String sourceClassOrSubclass;
        /** true : calculée depuis les classes (max mis à jour à chaque montée de niveau). */
        public boolean autoManaged;

        public ResourcePool(String id, String label, int max, String resetOn, String source, boolean autoManaged) {
            this.id = id != null ? id : "res_" + System.currentTimeMillis();
            this.label = label != null ? label : "";
            this.max = Math.max(0, max);
            this.current = this.max;
            this.resetOn = normalizeReset(resetOn);
            this.sourceClassOrSubclass = source != null ? source : "";
            this.autoManaged = autoManaged;
        }

        public static String normalizeReset(String r) {
            if (SHORT_REST.equals(r) || LONG_REST.equals(r) || DAWN.equals(r)) return r;
            return MANUAL;
        }

        public static String resetLabel(String r) {
            switch (normalizeReset(r)) {
                case SHORT_REST: return "repos court";
                case LONG_REST: return "repos long";
                case DAWN: return "aube";
                default: return "manuel";
            }
        }

        public void clamp() {
            max = Math.max(0, max);
            current = Math.max(0, Math.min(current, max));
        }

        JSONObject toJson() throws JSONException {
            return new JSONObject().put("id", id).put("label", label).put("current", current).put("max", max)
                    .put("resetOn", resetOn).put("source", sourceClassOrSubclass).put("auto", autoManaged);
        }

        static ResourcePool fromJson(JSONObject o) {
            if (o == null) return null;
            String label = o.isNull("label") ? "" : JsonSafe.str(o, "label", "").trim();
            if (label.isEmpty()) return null;
            ResourcePool p = new ResourcePool(o.isNull("id") ? null : JsonSafe.str(o, "id", null), label,
                    o.optInt("max", 0), o.isNull("resetOn") ? MANUAL : JsonSafe.str(o, "resetOn", MANUAL),
                    o.isNull("source") ? "" : JsonSafe.str(o, "source", ""), o.optBoolean("auto", false));
            p.current = o.optInt("current", p.max);
            p.clamp();
            return p;
        }
    }

    public static class SpellItem {
        public int level;
        public String name;
        public String school;
        public String notes;
        /** Sort de sous-classe toujours préparé (ne compte pas dans la limite quotidienne). */
        public boolean alwaysPrepared = false;
        /** Origine du sort accordé (ex. « Domaine de la Vie ») ; "" sinon. Sérialisé aussi en « sourceSubclass ». */
        public String grantedBy = "";
        /** Préparé aujourd'hui (classes à préparation). Les anciennes fiches sont migrées à true. */
        public boolean prepared = true;
        public boolean ritual = false;
        public boolean concentration = false;
        /** Composantes explicites « V, S, M » ("" = lues dans les notes). */
        public String components = "";
        /** Description de la composante matérielle. */
        public String materialText = "";
        /** Coût en PO de la composante matérielle (0 = sans coût). */
        public int materialCostGp = 0;
        /** La composante matérielle est consommée par le sort. */
        public boolean materialConsumed = false;
        /** Effet aux niveaux supérieurs ("" = lu dans les notes). */
        public String higherLevels = "";

        /** Rituel : drapeau explicite ou mention dans l'école / les notes. */
        public boolean isRitual() {
            return ritual || CompendiumRepository.fold((school != null ? school : "") + " " + (notes != null ? notes : "")).contains("rituel");
        }

        /** Concentration : drapeau explicite ou mention dans l'école / les notes. */
        public boolean isConcentration() {
            return concentration || CompendiumRepository.fold((school != null ? school : "") + " " + (notes != null ? notes : "")).contains("concentration");
        }

        /** Alias du modèle de données : sous-classe source d'un sort toujours préparé. */
        public String getSourceSubclass() {
            return grantedBy != null ? grantedBy : "";
        }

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

    public final CompendiumBrowserState compendiumState = new CompendiumBrowserState();

    // --- État de partie en direct ---
    public static final int SESSION_LOG_MAX = 50;
    /** Sort sur lequel le personnage se concentre ("" = aucune concentration). */
    public String concentrationSpell = "";
    /** Clés des conditions actives (voir {@link RulesEngine.Condition}). */
    public final List<String> conditions = new ArrayList<>();
    /** Niveau d'épuisement 0-6 ; > 0 si et seulement si la condition « EXHAUSTION » est active. */
    public int exhaustionLevel = 0;
    /** Magie de pacte (Occultiste), séparée des emplacements multiclasse ; recharge au repos court. */
    public int pactSlotsMax = 0;
    public int pactSlotsUsed = 0;
    public int pactSlotLevel = 0;
    /** Historique de session (repos, dégâts, montées de niveau…), le plus récent en premier. */
    public final List<String> sessionLog = new ArrayList<>();
    /** Instantané JSON pris avant la dernière montée de niveau ("" = rien à annuler). */
    public String previousLevelSnapshot = "";
    /** Instantanés des dernières montées de niveau (le plus récent à la fin), bornés à {@link #LEVEL_SNAPSHOT_MAX}. */
    public final List<String> levelSnapshotHistory = new ArrayList<>();
    public static final int LEVEL_SNAPSHOT_MAX = 3;
    /** Ressources de classe / sous-classe et ressources personnalisées. */
    public final List<ResourcePool> resources = new ArrayList<>();
    /** Tracker d'initiative de la rencontre en cours. */
    public final InitiativeTracker initiativeTracker = new InitiativeTracker();
    /** Carnet de campagne (notes, PNJ / lieux, quêtes). */
    public final CampaignNotebook campaign = new CampaignNotebook();
    /** Types de dégâts (libellés FR, ex. « feu ») : résistances, vulnérabilités, immunités. */
    public final List<String> resistances = new ArrayList<>();
    public final List<String> vulnerabilities = new ArrayList<>();
    public final List<String> immunities = new ArrayList<>();
    /**
     * Champs de premier niveau inconnus de cette version (sauvegarde écrite par une version plus
     * récente, outil externe…) : conservés tels quels et ré-écrits par {@link #toJson()}.
     */
    private JSONObject unknownFields = new JSONObject();
    /** Anciens alias absorbés par la migration : jamais ré-émis. */
    private static final String[] LEGACY_ALIAS_KEYS = {"tempHp", "concentratingSpellName"};
    /** Version du format JSON de la fiche (voir {@link #migrateFromJson}). */
    public static final int SCHEMA_VERSION = 2;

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

    public void addLog(String message) {
        if (message == null || message.trim().isEmpty()) return;
        String stamp = new java.text.SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE).format(new java.util.Date());
        sessionLog.add(0, stamp + " — " + message.trim());
        while (sessionLog.size() > SESSION_LOG_MAX) sessionLog.remove(sessionLog.size() - 1);
    }

    /** Nombre total de dés de vie : un par niveau de personnage. */
    public int getTotalHitDice() {
        return getTotalLevel();
    }

    public int getAvailableHitDice() {
        return Math.max(0, Math.min(getTotalHitDice(), RulesEngine.countHitDice(hitDiceCurrent, getTotalHitDice())));
    }

    /**
     * Fin de repos court : recharge des capacités « repos court » et de la magie de pacte.
     * Les dés de vie sont dépensés séparément (voir {@code SessionDialogs}).
     * @return nombre de capacités rechargées
     */
    public int finishShortRest() {
        int recharged = 0;
        for (FeatureItem f : features) {
            if (f == null || f.usesMax <= 0) continue;
            if (FeatureItem.RECHARGE_SHORT.equals(f.recharge) && f.usesCurrent < f.usesMax) {
                f.usesCurrent = f.usesMax;
                recharged++;
            }
        }
        pactSlotsUsed = 0;
        recharged += rechargeResources(ResourcePool.SHORT_REST);
        return recharged;
    }

    /**
     * Repos long : PV au maximum, PV temporaires perdus, dés de vie dépensés récupérés (moitié du
     * total, minimum 1), emplacements (y compris pacte) et charges remis à neuf, jets contre la
     * mort réinitialisés, concentration terminée.
     * @return résumé lisible pour le journal de session
     */
    public String applyLongRest() {
        int before = getAvailableHitDice();
        int after = RulesEngine.hitDiceAfterLongRest(getTotalHitDice(), before);
        int hpGained = Math.max(0, hpMax - hpCurrent);
        hpCurrent = hpMax;
        hpTemp = 0;
        hitDiceCurrent = String.valueOf(after);
        Arrays.fill(spellSlotsUsed, 0);
        pactSlotsUsed = 0;
        Arrays.fill(deathSuccess, false);
        Arrays.fill(deathFail, false);
        int recharged = 0;
        for (FeatureItem f : features) {
            if (f == null || f.usesMax <= 0) continue;
            if (f.recharge != null && !f.recharge.isEmpty() && f.usesCurrent < f.usesMax) {
                f.usesCurrent = f.usesMax;
                recharged++;
            }
        }
        recharged += rechargeResources(ResourcePool.SHORT_REST, ResourcePool.LONG_REST, ResourcePool.DAWN);
        String endedConcentration = concentrationSpell != null && !concentrationSpell.isEmpty()
                ? ", fin de concentration (" + concentrationSpell + ")" : "";
        concentrationSpell = "";
        // 5e : un repos long réduit l'épuisement d'un niveau.
        String exhaustion = "";
        if (exhaustionLevel > 0) {
            setExhaustionLevel(exhaustionLevel - 1);
            exhaustion = exhaustionLevel > 0 ? ", épuisement niv. " + exhaustionLevel : ", épuisement dissipé";
        }
        String summary = "Repos long : +" + hpGained + " PV, dés de vie " + before + " → " + after + "/" + getTotalHitDice()
                + ", emplacements restaurés, " + recharged + " capacité(s) rechargée(s)" + endedConcentration + exhaustion;
        addLog(summary);
        return summary;
    }

    /** Fixe le niveau d'épuisement (borné 0-6) et synchronise la condition « Épuisement ». */
    public void setExhaustionLevel(int level) {
        exhaustionLevel = Math.max(0, Math.min(RulesEngine.EXHAUSTION_MAX, level));
        String key = RulesEngine.Condition.EXHAUSTION.name();
        boolean has = hasCondition(key);
        if (exhaustionLevel > 0 && !has) conditions.add(key);
        if (exhaustionLevel == 0 && has) {
            for (int i = conditions.size() - 1; i >= 0; i--) {
                if (RulesEngine.Condition.fromKey(conditions.get(i)) == RulesEngine.Condition.EXHAUSTION) conditions.remove(i);
            }
        }
    }

    /**
     * Cohérence condition / niveau après chargement ou sélection des conditions : condition cochée
     * sans niveau → niveau 1 ; condition retirée → niveau 0.
     */
    public void normalizeExhaustion() {
        boolean has = false;
        for (String k : conditions) if (RulesEngine.Condition.fromKey(k) == RulesEngine.Condition.EXHAUSTION) has = true;
        if (has && exhaustionLevel <= 0) exhaustionLevel = 1;
        else if (!has) exhaustionLevel = 0;
        exhaustionLevel = Math.min(RulesEngine.EXHAUSTION_MAX, exhaustionLevel);
    }

    /** Avantage / désavantage des conditions actives, épuisement par niveau compris. */
    public RulesEngine.RollAdjust rollAdjust(RulesEngine.RollKind kind, String abilityKey) {
        return RulesEngine.conditionAdjust(conditions, kind, abilityKey, exhaustionLevel);
    }

    public boolean hasCondition(String key) {
        if (key == null) return false;
        for (String c : conditions) if (key.equalsIgnoreCase(c)) return true;
        return false;
    }

    /** Mémorise l'état actuel (sans instantané imbriqué) avant une montée de niveau. */
    public void captureLevelSnapshot() {
        JSONObject o = toJson();
        o.remove("previousLevelSnapshot");
        o.remove("levelSnapshotHistory");
        if (levelSnapshotHistory.isEmpty() && previousLevelSnapshot != null && !previousLevelSnapshot.trim().isEmpty()) {
            levelSnapshotHistory.add(previousLevelSnapshot);
        }
        levelSnapshotHistory.add(o.toString());
        while (levelSnapshotHistory.size() > LEVEL_SNAPSHOT_MAX) levelSnapshotHistory.remove(0);
        previousLevelSnapshot = o.toString();
    }

    public boolean hasLevelSnapshot() {
        return !levelSnapshotHistory.isEmpty()
                || (previousLevelSnapshot != null && !previousLevelSnapshot.trim().isEmpty());
    }

    /** Nombre de montées de niveau annulables (au plus {@link #LEVEL_SNAPSHOT_MAX}). */
    public int getLevelSnapshotCount() {
        if (!levelSnapshotHistory.isEmpty()) return levelSnapshotHistory.size();
        return hasLevelSnapshot() ? 1 : 0;
    }

    /** Fiche telle qu'avant la dernière montée de niveau (même id), ou null si aucun instantané valide. */
    public CharacterSheet restoreLevelSnapshot() {
        if (!hasLevelSnapshot()) return null;
        List<String> history = new ArrayList<>(levelSnapshotHistory);
        if (history.isEmpty()) history.add(previousLevelSnapshot);
        String top = history.remove(history.size() - 1);
        try {
            CharacterSheet restored = fromJson(new JSONObject(top));
            restored.id = this.id;
            restored.levelSnapshotHistory.clear();
            restored.levelSnapshotHistory.addAll(history);
            restored.previousLevelSnapshot = history.isEmpty() ? "" : history.get(history.size() - 1);
            restored.addLog("Montée de niveau annulée (retour au niveau " + restored.getTotalLevel() + ")");
            return restored;
        } catch (JSONException e) {
            return null;
        }
    }

    /**
     * Ajoute un sort, une capacité ou un équipement du compendium à la fiche
     * sans jamais modifier la classe, la sous-classe, le niveau ni les stats.
     */
    public void addCompendiumEntryToSheet(CompendiumEntry entry) {
        if (entry == null || entry.name == null || entry.name.trim().isEmpty()) return;
        String cleanName = entry.name.trim();
        String details = entry.details != null ? entry.details.trim() : "";
        String summary = entry.summary != null ? entry.summary.trim() : "";
        String subtitle = entry.subtitle != null ? entry.subtitle.trim() : "";
        String descText = !details.isEmpty() ? details : summary;

        if (entry.category == CompendiumCategory.SPELLS) {
            int lvl = Math.max(0, Math.min(9, entry.level));
            for (SpellItem existing : spells) {
                if (existing == null) continue;
                if (existing.level == lvl && cleanName.equalsIgnoreCase(existing.name != null ? existing.name.trim() : null)) {
                    if (existing.notes == null || existing.notes.trim().isEmpty()) {
                        existing.notes = descText;
                    }
                    return;
                }
            }
            SpellItem added = new SpellItem(lvl, cleanName, subtitle, descText);
            SpellCasting.Components comp = SpellCasting.parseComponents(descText);
            if (!comp.isEmpty()) {
                added.components = comp.code();
                added.materialText = comp.materialText;
                added.materialCostGp = comp.costGp;
                added.materialConsumed = comp.consumed;
            }
            spells.add(added);
        } else if (entry.category == CompendiumCategory.FEATURES) {
            for (FeatureItem existing : features) {
                if (existing != null && cleanName.equalsIgnoreCase(existing.name != null ? existing.name.trim() : null)) return;
            }
            features.add(new FeatureItem(
                    cleanName,
                    subtitle.isEmpty() ? "Compendium" : subtitle,
                    descText
            ));
        } else if (entry.category == CompendiumCategory.EQUIPMENT) {
            for (EquipmentItem existing : equipment) {
                if (existing != null && cleanName.equalsIgnoreCase(existing.name != null ? existing.name.trim() : null)) {
                    existing.qty += 1;
                    return;
                }
            }
            EquipmentItem item = new EquipmentItem(cleanName, 1);
            item.weight = InventoryRules.detectWeight(descText);
            InventoryRules.autoFill(item);
            equipment.add(item);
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

    // ------------------------------------------------------------------------------------------
    // Ressources, PV temporaires, préparation des sorts
    // ------------------------------------------------------------------------------------------

    public ResourcePool findResource(String id) {
        if (id == null) return null;
        for (ResourcePool p : resources) if (p != null && id.equals(p.id)) return p;
        return null;
    }

    /**
     * Met les ressources de classe à jour (ajout, nouveau maximum, retrait de celles qui ne
     * s'appliquent plus). Les ressources personnalisées ne sont jamais touchées.
     * @return nombre de ressources ajoutées ou modifiées
     */
    public int syncClassResources() {
        List<ResourcePool> templates = Dnd5eCompendium.computeClassResources(this);
        int changes = 0;
        Set<String> wanted = new LinkedHashSet<>();
        for (ResourcePool t : templates) {
            wanted.add(t.id);
            ResourcePool existing = findResource(t.id);
            if (existing == null) {
                resources.add(t);
                changes++;
                continue;
            }
            if (!existing.autoManaged) continue;
            if (existing.max != t.max || !existing.label.equals(t.label) || !existing.resetOn.equals(t.resetOn)) {
                int spent = Math.max(0, existing.max - existing.current);
                existing.label = t.label;
                existing.resetOn = t.resetOn;
                existing.sourceClassOrSubclass = t.sourceClassOrSubclass;
                existing.max = t.max;
                existing.current = Math.max(0, t.max - spent);
                existing.clamp();
                changes++;
            }
        }
        for (int i = resources.size() - 1; i >= 0; i--) {
            ResourcePool p = resources.get(i);
            if (p != null && p.autoManaged && !wanted.contains(p.id)) {
                resources.remove(i);
                changes++;
            }
        }
        return changes;
    }

    /** Recharge les ressources dont le type de recharge figure dans {@code resets} ; retourne leur nombre. */
    int rechargeResources(String... resets) {
        int n = 0;
        for (ResourcePool p : resources) {
            if (p == null) continue;
            for (String r : resets) {
                if (r.equals(p.resetOn) && p.current < p.max) {
                    p.current = p.max;
                    n++;
                    break;
                }
            }
        }
        return n;
    }

    /**
     * Repos court : dépense un dé de vie dont le jet vaut {@code roll} (+ mod. CON, minimum 1 PV).
     * @return PV réellement récupérés (≥ 0), ou -1 si aucun dé n'est disponible ou si les PV sont au maximum
     */
    // ------------------------------------------------------------------------------------------
    // Jets contre la mort, soins, perception passive
    // ------------------------------------------------------------------------------------------

    public int getDeathSuccessCount() {
        int n = 0;
        for (boolean b : deathSuccess) if (b) n++;
        return n;
    }

    public int getDeathFailureCount() {
        int n = 0;
        for (boolean b : deathFail) if (b) n++;
        return n;
    }

    public void resetDeathSaves() {
        Arrays.fill(deathSuccess, false);
        Arrays.fill(deathFail, false);
    }

    /** Ajoute {@code n} échecs (plafonné à 3) ; retourne le nombre réellement ajouté. */
    public int addDeathFailures(int n) {
        int added = 0;
        for (int i = 0; i < deathFail.length && added < n; i++) {
            if (!deathFail[i]) {
                deathFail[i] = true;
                added++;
            }
        }
        return added;
    }

    private void addDeathSuccess() {
        for (int i = 0; i < deathSuccess.length; i++) {
            if (!deathSuccess[i]) {
                deathSuccess[i] = true;
                return;
            }
        }
    }

    public boolean isStable() {
        return hpCurrent <= 0 && getDeathSuccessCount() >= 3 && getDeathFailureCount() < 3;
    }

    public boolean isDead() {
        return getDeathFailureCount() >= 3;
    }

    /**
     * Enregistre un jet contre la mort (d20 naturel) : 1 = deux échecs, 2-9 = échec,
     * 10-19 = succès, 20 = le personnage reprend 1 PV (jets réinitialisés). 3 succès = stable,
     * 3 échecs = mort.
     */
    public CombatMath.DeathSaveResult recordDeathSave(int d20) {
        if (hpCurrent > 0) return CombatMath.DeathSaveResult.NOT_DYING;
        if (isDead()) return CombatMath.DeathSaveResult.DEAD;
        if (isStable()) return CombatMath.DeathSaveResult.STABILIZED;
        int r = Math.max(1, Math.min(20, d20));
        CombatMath.DeathSaveResult res;
        if (r == 20) {
            hpCurrent = Math.min(Math.max(1, hpMax), 1);
            resetDeathSaves();
            addLog("Jet contre la mort : 20 naturel → 1 PV, conscient");
            return CombatMath.DeathSaveResult.REVIVED;
        } else if (r == 1) {
            addDeathFailures(2);
            res = CombatMath.DeathSaveResult.DOUBLE_FAILURE;
        } else if (r >= 10) {
            addDeathSuccess();
            res = CombatMath.DeathSaveResult.SUCCESS;
        } else {
            addDeathFailures(1);
            res = CombatMath.DeathSaveResult.FAILURE;
        }
        if (isDead()) res = CombatMath.DeathSaveResult.DEAD;
        else if (isStable()) res = CombatMath.DeathSaveResult.STABILIZED;
        addLog("Jet contre la mort : " + r + " → " + getDeathSuccessCount() + " succès / " + getDeathFailureCount() + " échec(s)"
                + (res == CombatMath.DeathSaveResult.DEAD ? " — mort" : res == CombatMath.DeathSaveResult.STABILIZED ? " — stabilisé" : ""));
        return res;
    }

    /** Soins : plafonnés aux PV max ; depuis 0 PV, les jets contre la mort sont réinitialisés. @return PV rendus */
    public int heal(int amount) {
        int before = hpCurrent;
        hpCurrent = RulesEngine.applyHealing(hpCurrent, hpMax, amount);
        if (before <= 0 && hpCurrent > 0) resetDeathSaves();
        return hpCurrent - before;
    }

    /** Perception passive = 10 + modificateur de Sagesse + maîtrise / expertise en Perception. */
    public int getPassivePerception() {
        return 10 + getAbilityMod(getAbility("wis")) + getSkillRank("perception") * getProficiencyBonus(getTotalLevel());
    }

    public int spendHitDie(int roll) {
        int available = getAvailableHitDice();
        if (available <= 0 || hpCurrent >= hpMax) return -1;
        int heal = RulesEngine.shortRestHeal(roll, getAbilityMod(getAbility("con")));
        int before = hpCurrent;
        hpCurrent = RulesEngine.applyHealing(hpCurrent, hpMax, heal);
        hitDiceCurrent = String.valueOf(available - 1);
        return hpCurrent - before;
    }

    /**
     * Copie indépendante de la fiche (copie profonde via JSON) : nouvel id, nom « (copie) »,
     * historique d'annulation vidé, état de compendium propre à la copie.
     */
    public CharacterSheet duplicate(String newId) {
        CharacterSheet copy = fromJson(toJson());
        copy.id = newId != null && !newId.trim().isEmpty() ? newId.trim() : "char_" + System.currentTimeMillis();
        copy.name = (name != null ? name : "") + " (copie)";
        copy.levelSnapshotHistory.clear();
        copy.previousLevelSnapshot = "";
        copy.addLog("Copie de « " + name + " »");
        return copy;
    }

    /** Renomme la fiche (nom rogné, non vide) ; retourne faux si le nom est invalide ou inchangé. */
    public boolean rename(String newName) {
        String n = newName != null ? newName.trim() : "";
        if (n.isEmpty() || n.equals(name)) return false;
        addLog("Renommée : « " + name + " » → « " + n + " »");
        name = n;
        return true;
    }

    /** Concentration active ? */
    public boolean isConcentrating() {
        return concentrationSpell != null && !concentrationSpell.trim().isEmpty();
    }

    /** Termine la concentration (journalisée) ; sans effet si aucune n'est active. */
    public void breakConcentration(String reason) {
        if (!isConcentrating()) return;
        addLog("Concentration terminée (" + concentrationSpell + ")"
                + (reason != null && !reason.trim().isEmpty() ? " : " + reason.trim() : ""));
        concentrationSpell = "";
    }

    /**
     * Résultat d'un JS de Constitution de concentration : maintenue si total ≥ DD et pas d'échec
     * automatique, sinon perdue. Retourne vrai si la concentration est maintenue.
     */
    public boolean resolveConcentrationSave(int total, boolean autoFail, int dc) {
        if (!isConcentrating()) return false;
        boolean success = !autoFail && total >= dc;
        if (success) {
            addLog("Concentration maintenue (" + concentrationSpell + ") : " + total + " vs DD " + dc);
        } else {
            addLog("Concentration perdue (" + concentrationSpell + ") : "
                    + (autoFail ? "échec automatique" : total + " vs DD " + dc));
            concentrationSpell = "";
        }
        return success;
    }

    /** PV temporaires : non cumulatifs, on garde la valeur la plus élevée. */
    public void gainTempHp(int amount) {
        hpTemp = RulesEngine.gainTempHp(hpTemp, amount);
    }

    /** Plafond de sorts préparés (classes à préparation), ou -1 si aucune classe ne prépare ses sorts. */
    public int getPreparedSpellLimit() {
        return RulesEngine.computePreparedSpellLimit(this);
    }

    /** Sorts préparés comptant dans la limite quotidienne (hors tours de magie et sorts toujours préparés). */
    public int countPreparedAgainstLimit() {
        int n = 0;
        for (SpellItem s : spells) {
            if (s != null && s.level > 0 && s.prepared && !s.alwaysPrepared) n++;
        }
        return n;
    }

    /**
     * Bascule l'état « préparé » d'un sort en respectant le plafond. Sans effet (false) pour un tour
     * de magie, un sort toujours préparé, une classe sans préparation, ou si le plafond est atteint.
     */
    public boolean togglePrepared(SpellItem s) {
        if (s == null || s.level <= 0 || s.alwaysPrepared) return false;
        int limit = getPreparedSpellLimit();
        if (limit < 0) return false;
        if (!s.prepared && countPreparedAgainstLimit() >= limit) return false;
        s.prepared = !s.prepared;
        return true;
    }

    /**
     * Repos long : remplace la sélection de sorts préparés (noms, casse ignorée). Les sorts toujours
     * préparés et les tours de magie ne sont pas concernés. Refusée (false, fiche inchangée) si la
     * sélection dépasse le plafond.
     */
    public boolean applyPreparedSelection(java.util.Collection<String> spellNames) {
        int limit = getPreparedSpellLimit();
        if (limit < 0) return false;
        Set<String> wanted = new java.util.HashSet<>();
        if (spellNames != null) for (String n : spellNames) if (n != null) wanted.add(TextNormalizer.normalize(n));
        int count = 0;
        for (SpellItem s : spells) {
            if (s != null && s.level > 0 && !s.alwaysPrepared && wanted.contains(TextNormalizer.normalize(s.name))) count++;
        }
        if (count > limit) return false;
        for (SpellItem s : spells) {
            if (s == null || s.level <= 0 || s.alwaysPrepared) continue;
            s.prepared = wanted.contains(TextNormalizer.normalize(s.name));
        }
        addLog("Sorts préparés : " + count + " / " + limit);
        return true;
    }

    /** Sort utilisable aujourd'hui : tour de magie, toujours préparé, préparé, ou classe sans préparation. */
    public boolean isSpellUsable(SpellItem s) {
        if (s == null) return false;
        return s.level <= 0 || s.alwaysPrepared || s.prepared || getPreparedSpellLimit() < 0;
    }

    public void addOrIncrementClassLevel(String className, String subclassName) {
        if (getTotalLevel() >= 20) return;
        if (classLevels.isEmpty() && clazz != null && !clazz.trim().isEmpty()) {
            classLevels.add(new ClassLevelEntry(clazz.trim(), subclass, level));
        }
        for (ClassLevelEntry entry : classLevels) {
            if (entry.className.equalsIgnoreCase(className.trim())) {
                entry.level += 1;
                if (subclassName != null && !subclassName.trim().isEmpty()
                        && (!entry.subclassLocked || !entry.hasSubclass())) {
                    entry.subclassName = subclassName.trim();
                    entry.subclassId = "";
                }
                normalizeSubclassState(false);
                syncSummaryFromClassLevels();
                return;
            }
        }
        classLevels.add(new ClassLevelEntry(className.trim(), subclassName, 1));
        normalizeSubclassState(false);
        syncSummaryFromClassLevels();
    }

    // ------------------------------------------------------------------------------------------
    // Sous-classes : choix, verrouillage, capacités / sorts / maîtrises accordés
    // ------------------------------------------------------------------------------------------

    /** Ligne de classe (insensible à la casse et aux alias « Cleric » / « Clerc »), ou null. */
    public ClassLevelEntry getClassEntry(String className) {
        if (className == null) return null;
        String wanted = CompendiumRepository.fold(Dnd5eCompendium.canonicalClassName(className));
        for (ClassLevelEntry e : classLevels) {
            if (e == null || e.className == null) continue;
            if (e.className.trim().equalsIgnoreCase(className.trim())
                    || CompendiumRepository.fold(Dnd5eCompendium.canonicalClassName(e.className)).equals(wanted)) {
                return e;
            }
        }
        return null;
    }

    /**
     * Résout l'id des sous-classes connues et, si {@code lockReached}, verrouille toute sous-classe
     * choisie dont le palier de déblocage est atteint (migration des anciennes sauvegardes).
     */
    public void normalizeSubclassState(boolean lockReached) {
        for (ClassLevelEntry e : classLevels) {
            if (e == null) continue;
            if (e.subclassName == null) e.subclassName = "";
            if (e.subclassId == null) e.subclassId = "";
            if (e.subclassName.trim().isEmpty()) {
                e.subclassId = "";
                e.subclassLocked = false;
                continue;
            }
            Dnd5eCompendium.SubclassDefinition sd = Dnd5eCompendium.getSubclassDef(e.className, e.subclassName);
            if (e.subclassId.isEmpty()) {
                e.subclassId = sd != null ? sd.id : Dnd5eCompendium.buildSubclassId(e.className, e.subclassName);
            }
            if (lockReached && e.level >= Dnd5eCompendium.getSubclassUnlockLevel(e.className)) {
                e.subclassLocked = true;
            }
        }
    }

    /**
     * Choisit (ou corrige avec {@code force}) la sous-classe d'une classe présente sur la fiche.
     * Une seule sous-classe par classe : la nouvelle remplace l'ancienne. Une sous-classe verrouillée
     * n'est modifiée qu'avec {@code force = true} (correction explicite).
     * @return false si la classe est absente ou si la sous-classe est verrouillée sans {@code force}
     */
    public boolean chooseSubclass(String className, String subclassName, boolean force) {
        ClassLevelEntry e = getClassEntry(className);
        if (e == null) return false;
        String clean = subclassName != null ? subclassName.trim() : "";
        if (e.subclassLocked && !force && !clean.equalsIgnoreCase(e.subclassName != null ? e.subclassName.trim() : "")) {
            return false;
        }
        Dnd5eCompendium.SubclassDefinition sd = Dnd5eCompendium.getSubclassDef(e.className, clean);
        e.subclassName = sd != null ? sd.name : clean;
        e.subclassId = clean.isEmpty() ? "" : (sd != null ? sd.id : Dnd5eCompendium.buildSubclassId(e.className, clean));
        e.subclassLocked = !clean.isEmpty() && e.level >= Dnd5eCompendium.getSubclassUnlockLevel(e.className);
        syncSummaryFromClassLevels();
        return true;
    }

    /** Niveau de lanceur multiclasse (complets + demi + tiers ; magie de pacte exclue). */
    public int getEffectiveCasterLevel() {
        return RulesEngine.computeCasterLevel(classLevels);
    }

    public boolean hasFeature(String featureName) {
        if (featureName == null) return false;
        for (FeatureItem f : features) {
            if (f != null && f.name != null && f.name.trim().equalsIgnoreCase(featureName.trim())) return true;
        }
        return false;
    }

    public SpellItem findSpell(String spellName) {
        if (spellName == null) return null;
        for (SpellItem s : spells) {
            if (s != null && s.name != null && s.name.trim().equalsIgnoreCase(spellName.trim())) return s;
        }
        return null;
    }

    /** Ajoute les capacités de sous-classe des niveaux de classe {@code from..to} absentes de la fiche. */
    public int addSubclassFeatures(ClassLevelEntry entry, int from, int to) {
        Dnd5eCompendium.SubclassDefinition sd = entry != null
                ? Dnd5eCompendium.getSubclassDef(entry.className, entry.subclassName) : null;
        if (sd == null) return 0;
        int added = 0;
        for (Dnd5eCompendium.LevelFeature f : sd.getFeaturesBetween(Math.max(1, from), Math.min(20, to))) {
            if (hasFeature(f.name)) continue;
            features.add(new FeatureItem(f.name, entry.className + " (" + sd.name + ")", f.desc));
            added++;
        }
        return added;
    }

    /**
     * Sorts toujours préparés de la sous-classe jusqu'au niveau de classe de l'entrée (Domaine,
     * Serment…). Sans doublon : un sort déjà présent est seulement marqué « toujours préparé ».
     * Les listes étendues (Occultiste) ne sont pas ajoutées d'office.
     * @return nombre de sorts ajoutés
     */
    public int addSubclassBonusSpells(ClassLevelEntry entry) {
        Dnd5eCompendium.SubclassDefinition sd = entry != null
                ? Dnd5eCompendium.getSubclassDef(entry.className, entry.subclassName) : null;
        if (sd == null || !sd.alwaysPreparedBonusSpells) return 0;
        int added = 0;
        for (Dnd5eCompendium.BonusSpell b : sd.getBonusSpellsUpTo(entry.level)) {
            SpellItem existing = findSpell(b.name);
            if (existing != null) {
                existing.alwaysPrepared = true;
                if (existing.grantedBy == null || existing.grantedBy.isEmpty()) existing.grantedBy = sd.name;
                continue;
            }
            SpellItem s = new SpellItem(b.spellLevel, b.name, "", "Toujours préparé (" + sd.name
                    + ") : ne compte pas dans la limite de sorts préparés ; nécessite un emplacement de niveau " + b.spellLevel + "+.");
            s.alwaysPrepared = true;
            s.grantedBy = sd.name;
            spells.add(s);
            added++;
        }
        return added;
    }

    /** Ajoute aux maîtrises les seules maîtrises explicitement accordées par la sous-classe. */
    public boolean addSubclassProficiencies(ClassLevelEntry entry) {
        Dnd5eCompendium.SubclassDefinition sd = entry != null
                ? Dnd5eCompendium.getSubclassDef(entry.className, entry.subclassName) : null;
        if (sd == null) return false;
        List<String> all = new ArrayList<>();
        all.addAll(sd.extraArmorProficiencies);
        all.addAll(sd.extraWeaponProficiencies);
        all.addAll(sd.extraToolProficiencies);
        List<String> missing = new ArrayList<>();
        String current = proficiencies != null ? proficiencies.toLowerCase(Locale.ROOT) : "";
        for (String p : all) {
            if (!current.contains(p.toLowerCase(Locale.ROOT))) missing.add(p);
        }
        if (missing.isEmpty()) return false;
        String line = "[" + sd.name + "] " + String.join(", ", missing);
        proficiencies = (proficiencies == null || proficiencies.trim().isEmpty()) ? line : proficiencies + "\n" + line;
        return true;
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
                        .put("subclassId", cl.subclassId != null ? cl.subclassId : "")
                        .put("subclassLocked", cl.subclassLocked)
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
                JSONObject eo = new JSONObject().put("name", eq.name).put("qty", eq.qty);
                if (eq.equipped) eo.put("equipped", true);
                if (eq.attuned) eo.put("attuned", true);
                if (eq.requiresAttunement) eo.put("requiresAttunement", true);
                if (eq.weight > 0) eo.put("weight", eq.weight);
                if (eq.category != null && !eq.category.isEmpty()) eo.put("category", eq.category);
                if (eq.armorType != null && !eq.armorType.isEmpty()) eo.put("armorType", eq.armorType);
                if (eq.acBase != 0) eo.put("acBase", eq.acBase);
                if (eq.acBonus != 0) eo.put("acBonus", eq.acBonus);
                eqArr.put(eo);
            }
            obj.put("equipment", eqArr);

            obj.put("traits", traits);
            obj.put("ideals", ideals);
            obj.put("bonds", bonds);
            obj.put("flaws", flaws);

            JSONArray featArr = new JSONArray();
            for (FeatureItem f : features) {
                featArr.put(new JSONObject().put("name", f.name).put("source", f.source).put("desc", f.desc)
                        .put("usesMax", f.usesMax).put("usesCurrent", f.usesCurrent)
                        .put("recharge", f.recharge != null ? f.recharge : ""));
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
                        .put("notes", sp.notes)
                        .put("alwaysPrepared", sp.alwaysPrepared)
                        .put("grantedBy", sp.grantedBy != null ? sp.grantedBy : "")
                        .put("sourceSubclass", sp.grantedBy != null ? sp.grantedBy : "")
                        .put("prepared", sp.prepared)
                        .put("ritual", sp.ritual)
                        .put("concentration", sp.concentration)
                        .put("components", sp.components != null ? sp.components : "")
                        .put("materialText", sp.materialText != null ? sp.materialText : "")
                        .put("materialCostGp", sp.materialCostGp)
                        .put("materialConsumed", sp.materialConsumed)
                        .put("higherLevels", sp.higherLevels != null ? sp.higherLevels : ""));
            }
            obj.put("spells", spArr);

            obj.put("concentrationSpell", concentrationSpell != null ? concentrationSpell : "");
            obj.put("conditions", new JSONArray(conditions));
            obj.put("exhaustionLevel", exhaustionLevel);
            obj.put("pactSlots", new JSONObject()
                    .put("max", pactSlotsMax).put("used", pactSlotsUsed).put("level", pactSlotLevel));
            obj.put("sessionLog", new JSONArray(sessionLog));
            obj.put("previousLevelSnapshot", previousLevelSnapshot != null ? previousLevelSnapshot : "");
            obj.put("levelSnapshotHistory", new JSONArray(levelSnapshotHistory));
            JSONArray resArr = new JSONArray();
            for (ResourcePool p : resources) if (p != null) resArr.put(p.toJson());
            obj.put("resources", resArr);
            obj.put("schemaVersion", SCHEMA_VERSION);
            obj.put("compendiumState", compendiumState.toJson());
            obj.put("initiativeTracker", initiativeTracker.toJson());
            obj.put("campaign", campaign.toJson());
            obj.put("resistances", new JSONArray(resistances));
            obj.put("vulnerabilities", new JSONArray(vulnerabilities));
            obj.put("immunities", new JSONArray(immunities));
            if (unknownFields.length() > 0) {
                Iterator<String> it = unknownFields.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    if (!obj.has(k)) obj.put(k, unknownFields.get(k));
                }
            }
        } catch (JSONException ignored) {}
        return obj;
    }

    /** Champs inconnus conservés (copie). */
    public JSONObject getUnknownFields() {
        try {
            return new JSONObject(unknownFields.toString());
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    /**
     * Migration centralisée des sauvegardes (v1 sans « schemaVersion » -> v{@value #SCHEMA_VERSION}).
     * Retourne une copie complétée : aucun champ existant n'est écrasé.
     * <ul>
     *   <li>classLevels : subclassId "" / subclassLocked (résolus ensuite par normalizeSubclassState) ;</li>
     *   <li>pactSlots, hpTemp (alias « tempHp »), concentrationSpell (alias « concentratingSpellName ») ;</li>
     *   <li>compendiumState, resources, levelSnapshotHistory ;</li>
     *   <li>sorts : prepared = true (tout restait utilisable en v1), sourceSubclass <-> grantedBy.</li>
     * </ul>
     */
    public static JSONObject migrateFromJson(JSONObject raw) {
        JSONObject o;
        try {
            o = raw != null ? new JSONObject(raw.toString()) : new JSONObject();
        } catch (JSONException e) {
            o = new JSONObject();
        }
        try {
            int version = o.optInt("schemaVersion", 1);
            if (!o.has("hpTemp") || o.isNull("hpTemp")) o.put("hpTemp", Math.max(0, o.optInt("tempHp", 0)));
            if (!o.has("concentrationSpell") || o.isNull("concentrationSpell")) {
                o.put("concentrationSpell", o.isNull("concentratingSpellName") ? "" : JsonSafe.str(o, "concentratingSpellName", ""));
            }
            if (o.optJSONObject("pactSlots") == null) {
                o.put("pactSlots", new JSONObject().put("max", 0).put("used", 0).put("level", 0));
            }
            if (o.optJSONObject("compendiumState") == null) o.put("compendiumState", new JSONObject());
            if (o.optJSONArray("resources") == null) o.put("resources", new JSONArray());
            JSONArray cls = o.optJSONArray("classLevels");
            if (cls != null) {
                for (int i = 0; i < cls.length(); i++) {
                    JSONObject e = cls.optJSONObject(i);
                    if (e == null) continue;
                    if (!e.has("subclassId") || e.isNull("subclassId")) e.put("subclassId", "");
                    // Absent en v1 : sera verrouillée par normalizeSubclassState si le palier est atteint.
                    if (!e.has("subclassLocked")) e.put("subclassLocked", false);
                }
            }
            JSONArray sps = o.optJSONArray("spells");
            if (sps != null) {
                for (int i = 0; i < sps.length(); i++) {
                    JSONObject s = sps.optJSONObject(i);
                    if (s == null) continue;
                    if (!s.has("prepared")) s.put("prepared", true);
                    String src = s.isNull("sourceSubclass") ? "" : JsonSafe.str(s, "sourceSubclass", "");
                    String granted = s.isNull("grantedBy") ? "" : JsonSafe.str(s, "grantedBy", "");
                    if (granted.isEmpty() && !src.isEmpty()) s.put("grantedBy", src);
                }
            }
            if (version < SCHEMA_VERSION) o.put("schemaVersion", SCHEMA_VERSION);
        } catch (JSONException ignored) {}
        return o;
    }

    public static CharacterSheet fromJson(JSONObject rawObj) {
        JSONObject obj = migrateFromJson(rawObj);
        CharacterSheet c = new CharacterSheet(JsonSafe.str(obj, "id", "char_" + System.currentTimeMillis()));
        c.name = JsonSafe.str(obj, "name", c.name);
        c.clazz = JsonSafe.str(obj, "clazz", c.clazz);
        c.subclass = JsonSafe.str(obj, "subclass", c.subclass);
        c.level = obj.optInt("level", 1);

        JSONArray clArr = obj.optJSONArray("classLevels");
        if (clArr != null && clArr.length() > 0) {
            for (int i = 0; i < clArr.length(); i++) {
                JSONObject co = clArr.optJSONObject(i);
                if (co != null) {
                    ClassLevelEntry cle = new ClassLevelEntry(
                            co.isNull("className") ? "Classe" : JsonSafe.str(co, "className", "Classe"),
                            co.isNull("subclassName") ? "" : JsonSafe.str(co, "subclassName", ""),
                            co.optInt("level", 1)
                    );
                    // Anciennes sauvegardes : clés absentes -> résolues par normalizeSubclassState.
                    cle.subclassId = co.isNull("subclassId") ? "" : JsonSafe.str(co, "subclassId", "");
                    cle.subclassLocked = co.optBoolean("subclassLocked", false);
                    c.classLevels.add(cle);
                }
            }
            String savedSubclass = c.subclass;
            c.syncSummaryFromClassLevels();
            // Classe unique sans sous-classe dans l'entrée : on garde le libellé enregistré
            // (affichage uniquement) au lieu de l'effacer — aller-retour JSON sans perte.
            if (c.classLevels.size() == 1 && !c.classLevels.get(0).hasSubclass()
                    && savedSubclass != null && !savedSubclass.trim().isEmpty()) {
                c.subclass = savedSubclass;
            }
        } else if (c.clazz != null && !c.clazz.trim().isEmpty()) {
            c.classLevels.add(new ClassLevelEntry(c.clazz.trim(), c.subclass, c.level));
        }

        c.background = JsonSafe.str(obj, "background", "");
        c.playerName = JsonSafe.str(obj, "playerName", "");
        c.race = JsonSafe.str(obj, "race", "");
        c.alignment = JsonSafe.str(obj, "alignment", "");
        c.xp = JsonSafe.str(obj, "xp", "0");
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

        c.proficiencies = JsonSafe.str(obj, "proficiencies", "");
        c.ac = obj.optInt("ac", 10);
        c.speed = JsonSafe.str(obj, "speed", "9 m");
        c.hpMax = obj.optInt("hpMax", 10);
        c.hpCurrent = obj.optInt("hpCurrent", 10);
        c.hpTemp = obj.optInt("hpTemp", 0);
        c.hitDiceTotal = JsonSafe.str(obj, "hitDiceTotal", "1d8");
        c.hitDiceCurrent = JsonSafe.str(obj, "hitDiceCurrent", "1");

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
                if (a != null) c.attacks.add(new AttackItem(JsonSafe.str(a, "name"), JsonSafe.str(a, "bonus"), JsonSafe.str(a, "damage")));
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
                if (e == null) continue;
                EquipmentItem it = new EquipmentItem(JsonSafe.str(e, "name"), e.optInt("qty", 1));
                it.equipped = e.optBoolean("equipped", false);
                it.attuned = e.optBoolean("attuned", false);
                it.requiresAttunement = e.optBoolean("requiresAttunement", false);
                it.weight = Math.max(0, e.optDouble("weight", 0));
                if (Double.isNaN(it.weight) || Double.isInfinite(it.weight)) it.weight = 0;
                it.category = e.isNull("category") ? "" : JsonSafe.str(e, "category", "");
                it.armorType = e.isNull("armorType") ? "" : JsonSafe.str(e, "armorType", "");
                it.acBase = e.optInt("acBase", 0);
                it.acBonus = e.optInt("acBonus", 0);
                c.equipment.add(it);
            }
        }

        c.traits = JsonSafe.str(obj, "traits", "");
        c.ideals = JsonSafe.str(obj, "ideals", "");
        c.bonds = JsonSafe.str(obj, "bonds", "");
        c.flaws = JsonSafe.str(obj, "flaws", "");

        JSONArray feats = obj.optJSONArray("features");
        if (feats != null) {
            for (int i = 0; i < feats.length(); i++) {
                JSONObject f = feats.optJSONObject(i);
                if (f == null) continue;
                FeatureItem fi = new FeatureItem(JsonSafe.str(f, "name"), JsonSafe.str(f, "source"), JsonSafe.str(f, "desc"));
                fi.usesMax = Math.max(0, f.optInt("usesMax", 0));
                fi.usesCurrent = Math.max(0, Math.min(fi.usesMax, f.optInt("usesCurrent", fi.usesMax)));
                String rc = JsonSafe.str(f, "recharge", "");
                fi.recharge = FeatureItem.RECHARGE_SHORT.equals(rc) || FeatureItem.RECHARGE_LONG.equals(rc) ? rc : "";
                c.features.add(fi);
            }
        }

        c.appearance = JsonSafe.str(obj, "appearance", "");
        c.backstory = JsonSafe.str(obj, "backstory", "");
        c.spellcastingClass = JsonSafe.str(obj, "spellcastingClass", "");
        c.spellAbility = JsonSafe.str(obj, "spellAbility", "none");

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
                if (s != null) {
                    SpellItem si = new SpellItem(s.optInt("level", 0), JsonSafe.str(s, "name"), JsonSafe.str(s, "school"), JsonSafe.str(s, "notes"));
                    si.alwaysPrepared = s.optBoolean("alwaysPrepared", false);
                    si.grantedBy = s.isNull("grantedBy") ? "" : JsonSafe.str(s, "grantedBy", "");
                    si.prepared = s.optBoolean("prepared", true);
                    si.ritual = s.optBoolean("ritual", false);
                    si.concentration = s.optBoolean("concentration", false);
                    si.components = s.isNull("components") ? "" : JsonSafe.str(s, "components", "");
                    si.materialText = s.isNull("materialText") ? "" : JsonSafe.str(s, "materialText", "");
                    si.materialCostGp = Math.max(0, s.optInt("materialCostGp", 0));
                    si.materialConsumed = s.optBoolean("materialConsumed", false);
                    si.higherLevels = s.isNull("higherLevels") ? "" : JsonSafe.str(s, "higherLevels", "");
                    c.spells.add(si);
                }
            }
        }

        c.concentrationSpell = obj.isNull("concentrationSpell") ? "" : JsonSafe.str(obj, "concentrationSpell", "");
        JSONArray conds = obj.optJSONArray("conditions");
        if (conds != null) {
            for (int i = 0; i < conds.length(); i++) {
                String k = conds.isNull(i) ? "" : conds.optString(i, "").trim();
                if (!k.isEmpty() && !c.hasCondition(k)) c.conditions.add(k);
            }
        }
        // Absent / null dans les anciennes sauvegardes : 0, puis 1 si la condition était cochée.
        c.exhaustionLevel = obj.isNull("exhaustionLevel") ? 0 : obj.optInt("exhaustionLevel", 0);
        c.normalizeExhaustion();
        JSONObject pact = obj.optJSONObject("pactSlots");
        if (pact != null) {
            c.pactSlotsMax = Math.max(0, pact.optInt("max", 0));
            c.pactSlotsUsed = Math.max(0, Math.min(c.pactSlotsMax, pact.optInt("used", 0)));
            c.pactSlotLevel = Math.max(0, Math.min(5, pact.optInt("level", 0)));
        }
        JSONArray log = obj.optJSONArray("sessionLog");
        if (log != null) {
            for (int i = 0; i < log.length() && c.sessionLog.size() < SESSION_LOG_MAX; i++) {
                String l = log.isNull(i) ? "" : log.optString(i, "");
                if (!l.trim().isEmpty()) c.sessionLog.add(l);
            }
        }
        c.previousLevelSnapshot = obj.isNull("previousLevelSnapshot") ? "" : JsonSafe.str(obj, "previousLevelSnapshot", "");
        JSONArray snaps = obj.optJSONArray("levelSnapshotHistory");
        if (snaps != null) {
            for (int i = 0; i < snaps.length(); i++) {
                String snap = snaps.isNull(i) ? "" : snaps.optString(i, "");
                if (!snap.trim().isEmpty()) c.levelSnapshotHistory.add(snap);
            }
            while (c.levelSnapshotHistory.size() > LEVEL_SNAPSHOT_MAX) c.levelSnapshotHistory.remove(0);
        }
        if (c.levelSnapshotHistory.isEmpty() && !c.previousLevelSnapshot.trim().isEmpty()) {
            c.levelSnapshotHistory.add(c.previousLevelSnapshot);
        }
        JSONArray resArr = obj.optJSONArray("resources");
        if (resArr != null) {
            for (int i = 0; i < resArr.length(); i++) {
                ResourcePool p = ResourcePool.fromJson(resArr.optJSONObject(i));
                if (p != null && c.findResource(p.id) == null) c.resources.add(p);
            }
        }
        c.compendiumState.readJson(obj.optJSONObject("compendiumState"));
        c.initiativeTracker.readJson(obj.optJSONObject("initiativeTracker"));
        c.campaign.readJson(obj.optJSONObject("campaign"));
        readStringList(obj.optJSONArray("resistances"), c.resistances);
        readStringList(obj.optJSONArray("vulnerabilities"), c.vulnerabilities);
        readStringList(obj.optJSONArray("immunities"), c.immunities);
        c.normalizeSubclassState(true);
        c.captureUnknownFields(obj);
        return c;
    }

    private static void readStringList(JSONArray arr, List<String> out) {
        if (arr == null) return;
        for (int i = 0; i < arr.length(); i++) {
            if (arr.isNull(i)) continue;
            String v = arr.optString(i, "").trim();
            if (!v.isEmpty() && !out.contains(v)) out.add(v);
        }
    }

    /** Clés écrites par {@link #toJson()} (calculées une fois, sur une fiche vierge). */
    private static volatile Set<String> knownJsonKeys;

    private static Set<String> knownJsonKeys() {
        Set<String> k = knownJsonKeys;
        if (k == null) {
            Set<String> s = new java.util.HashSet<>();
            Iterator<String> it = new CharacterSheet("__keys__").toJson().keys();
            while (it.hasNext()) s.add(it.next());
            k = Collections.unmodifiableSet(s);
            knownJsonKeys = k;
        }
        return k;
    }

    private void captureUnknownFields(JSONObject source) {
        Set<String> known = knownJsonKeys();
        JSONObject extras = new JSONObject();
        Iterator<String> it = source.keys();
        while (it.hasNext()) {
            String k = it.next();
            if (known.contains(k)) continue;
            boolean legacy = false;
            for (String a : LEGACY_ALIAS_KEYS) if (a.equals(k)) { legacy = true; break; }
            if (legacy) continue;
            try {
                extras.put(k, source.get(k));
            } catch (JSONException ignored) {}
        }
        unknownFields = extras;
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
        c.normalizeSubclassState(true);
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
        c.normalizeSubclassState(true);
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
        c.normalizeSubclassState(true);
        return c;
    }
}