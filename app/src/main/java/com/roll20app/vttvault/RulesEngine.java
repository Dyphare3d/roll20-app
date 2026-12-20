package com.roll20app.vttvault;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Règles D&D 5e (2014) sans dépendance Android : dés de vie, repos, dégâts, concentration,
 * emplacements de sorts multiclasse, magie de pacte, dés de sorts et effets des conditions.
 * Tout est testable en JVM (voir {@code RulesEngineTest}).
 */
public final class RulesEngine {

    private RulesEngine() {}

    private static final Pattern HIT_DICE_GROUP = Pattern.compile("(\\d+)\\s*d\\s*(\\d+)");
    private static final Pattern LEADING_INT = Pattern.compile("^(\\d+)");
    private static final Pattern DICE_EXPR = Pattern.compile(
            "(\\d{1,2})\\s*[dD]\\s*(4|6|8|10|12|20|100)(?:\\s*([+-])\\s*(\\d{1,3}))?(?!\\d)");

    // ------------------------------------------------------------------------------------------
    // Dés de vie & repos
    // ------------------------------------------------------------------------------------------

    /**
     * Compte les dés de vie d'une expression ("3", "3d8", "2d8 + 1d10").
     * Retourne {@code fallback} (borné à 0) si rien n'est lisible.
     */
    public static int countHitDice(String expr, int fallback) {
        if (expr == null || expr.trim().isEmpty()) return Math.max(0, fallback);
        String s = expr.trim().toLowerCase(Locale.ROOT);
        Matcher m = HIT_DICE_GROUP.matcher(s);
        int sum = 0;
        boolean found = false;
        while (m.find()) {
            try {
                sum += Integer.parseInt(m.group(1));
                found = true;
            } catch (NumberFormatException ignored) {}
        }
        if (found) return sum;
        Matcher n = LEADING_INT.matcher(s);
        if (n.find()) {
            try {
                return Integer.parseInt(n.group(1));
            } catch (NumberFormatException ignored) {}
        }
        return Math.max(0, fallback);
    }

    /** Réserve de dés de vie : nombre de faces -> nombre de dés ("2d8 + 1d10" -> {8=2, 10=1}). */
    public static Map<Integer, Integer> parseHitDicePool(String expr) {
        Map<Integer, Integer> pool = new LinkedHashMap<>();
        if (expr == null) return pool;
        Matcher m = HIT_DICE_GROUP.matcher(expr.toLowerCase(Locale.ROOT));
        while (m.find()) {
            try {
                int count = Integer.parseInt(m.group(1));
                int sides = Integer.parseInt(m.group(2));
                if (count > 0 && sides > 0) {
                    Integer prev = pool.get(sides);
                    pool.put(sides, (prev != null ? prev : 0) + count);
                }
            } catch (NumberFormatException ignored) {}
        }
        return pool;
    }

    /** Plus gros dé de la réserve (ex. d10 pour "2d8 + 1d10"), ou {@code fallback}. */
    public static int largestHitDie(String expr, int fallback) {
        int best = 0;
        for (int sides : parseHitDicePool(expr).keySet()) best = Math.max(best, sides);
        return best > 0 ? best : fallback;
    }

    /**
     * Dés de vie disponibles après un repos long : les dés dépensés sont rendus, dans la limite de
     * la moitié du total de dés (minimum 1), sans dépasser le total.
     */
    public static int hitDiceAfterLongRest(int total, int current) {
        int t = Math.max(0, total);
        int c = Math.max(0, Math.min(current, t));
        int spent = t - c;
        int regain = Math.min(spent, Math.max(1, t / 2));
        return c + regain;
    }

    /** PV regagnés en dépensant un dé de vie (jet + mod. CON), au minimum 1 par dé dépensé. */
    public static int shortRestHeal(int roll, int conMod) {
        return Math.max(1, roll + conMod);
    }

    /** PV temporaires : ne se cumulent pas, on conserve la valeur la plus élevée. */
    public static int gainTempHp(int currentTemp, int gain) {
        return Math.max(Math.max(0, currentTemp), Math.max(0, gain));
    }

    /**
     * Plafond de sorts préparés (5e 2014) : Clerc / Druide = mod. SAG + niveau ; Magicien = mod. INT
     * + niveau ; Paladin = mod. CHA + niveau / 2 (dès le niv. 2) ; Artificier = mod. INT + niveau / 2.
     * Minimum 1 par classe ; somme en multiclasse. -1 si aucune classe ne prépare ses sorts
     * (Barde, Ensorceleur, Occultiste, Rôdeur : sorts connus).
     */
    public static int computePreparedSpellLimit(CharacterSheet s) {
        if (s == null) return -1;
        int total = 0;
        boolean any = false;
        for (CharacterSheet.ClassLevelEntry e : s.classLevels) {
            if (e == null) continue;
            String c = Dnd5eCompendium.canonicalClassName(e.className);
            int n;
            if ("Clerc".equals(c) || "Druide".equals(c)) {
                n = CharacterSheet.getAbilityMod(s.getAbility("wis")) + e.level;
            } else if ("Magicien".equals(c)) {
                n = CharacterSheet.getAbilityMod(s.getAbility("int")) + e.level;
            } else if ("Paladin".equals(c)) {
                if (e.level < 2) continue;
                n = CharacterSheet.getAbilityMod(s.getAbility("cha")) + e.level / 2;
            } else if (isArtificer(e.className)) {
                n = CharacterSheet.getAbilityMod(s.getAbility("int")) + e.level / 2;
            } else {
                continue;
            }
            any = true;
            total += Math.max(1, n);
        }
        return any ? total : -1;
    }

    /** Seuil de coup critique des attaques d'arme : 20, 19 (Champion niv. 3), 18 (Champion niv. 15). */
    public static int critThreshold(CharacterSheet s) {
        int t = 20;
        if (s == null) return t;
        for (CharacterSheet.ClassLevelEntry e : s.classLevels) {
            Dnd5eCompendium.SubclassDefinition sd = e != null ? Dnd5eCompendium.getSubclassDef(e.className, e.subclassName) : null;
            if (sd == null || !"Champion".equals(sd.name) || !"Guerrier".equals(sd.parentClassName)) continue;
            if (e.level >= 15) t = Math.min(t, 18);
            else if (e.level >= 3) t = Math.min(t, 19);
        }
        return t;
    }

    public enum RollMode { NORMAL, ADVANTAGE, DISADVANTAGE }

    /** Résultat d'une expression de dés évaluée. */
    public static final class ExpressionRoll {
        public int total;
        /** Valeur du d20 unique retenu (après avantage / désavantage), 0 s'il n'y en a pas. */
        public int naturalD20;
        public boolean critical;
        public boolean fumble;
        public final List<String> parts = new ArrayList<>();
    }

    /**
     * Évalue une expression de dés. Le mode ({@code > 0} avantage, {@code < 0} désavantage) ne
     * s'applique qu'à un d20 unique ; un d20 naturel ≥ {@code critThreshold} est un critique, un 1
     * un échec critique. Le détail des dés n'est conservé que pour les groupes de 12 dés au plus.
     */
    public static ExpressionRoll rollExpression(DiceExpression ex, int mode, int critThreshold, java.util.Random rng) {
        ExpressionRoll out = new ExpressionRoll();
        if (ex == null || rng == null) return out;
        int critAt = Math.max(2, Math.min(20, critThreshold));
        int total = ex.flat;
        for (int[] g : ex.groups) {
            int count = Math.abs(g[0]);
            int sign = g[0] < 0 ? -1 : 1;
            int sides = g[1];
            boolean singleD20 = sides == 20 && count == 1;
            for (int i = 0; i < count; i++) {
                int r = rng.nextInt(sides) + 1;
                if (singleD20 && mode != 0) {
                    int r2 = rng.nextInt(sides) + 1;
                    int chosen = mode > 0 ? Math.max(r, r2) : Math.min(r, r2);
                    out.parts.add((mode > 0 ? "av. max(" : "désav. min(") + r + ", " + r2 + ")");
                    r = chosen;
                } else if (count <= 12) {
                    out.parts.add(String.valueOf(r));
                }
                if (singleD20) {
                    out.naturalD20 = r;
                    out.critical = r >= critAt;
                    out.fumble = r == 1;
                }
                total += sign * r;
            }
        }
        out.total = total;
        return out;
    }

    /** Expression de dés « 1d20+5 », « 8d6 », « 2d6 + 1d4 - 1 », « d20 ». */
    public static final class DiceExpression {
        /** Groupes de dés : {nombre (signé), faces}. */
        public final List<int[]> groups = new ArrayList<>();
        public int flat;

        public boolean hasD20() {
            for (int[] g : groups) if (g[1] == 20 && Math.abs(g[0]) == 1) return true;
            return false;
        }

        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder();
            for (int[] g : groups) {
                if (sb.length() > 0) sb.append(g[0] < 0 ? " - " : " + ");
                else if (g[0] < 0) sb.append("-");
                sb.append(Math.abs(g[0])).append("d").append(g[1]);
            }
            if (flat != 0) sb.append(sb.length() == 0 ? String.valueOf(flat) : (flat > 0 ? " + " + flat : " - " + (-flat)));
            return sb.toString();
        }
    }

    private static final Pattern DICE_TERM = Pattern.compile("([+-]?)\\s*(\\d{0,3})\\s*(?:([dD])\\s*(\\d{1,3}))?");

    private static final Pattern DICE_EXPR_IN_TEXT = Pattern.compile(
            "\\d{0,3}\\s*[dD]\\s*\\d{1,3}(?:\\s*[+-]\\s*(?:\\d{0,3}\\s*[dD]\\s*\\d{1,3}|\\d{1,3}))*");

    /** Première expression de dés d'un texte (« 1d8 + 3 tranchant » -> « 1d8 + 3 »), ou null. */
    public static String extractDiceExpression(String text) {
        if (text == null) return null;
        Matcher m = DICE_EXPR_IN_TEXT.matcher(text);
        return m.find() ? m.group().trim() : null;
    }

    /** Analyse une expression de dés ; null si vide ou invalide (au plus 100 dés, faces 2..100). */
    public static DiceExpression parseDiceExpression(String text) {
        if (text == null) return null;
        String s = text.replace(" ", "").replace("−", "-");
        if (s.isEmpty()) return null;
        DiceExpression out = new DiceExpression();
        Matcher m = DICE_TERM.matcher(s);
        int pos = 0;
        int dice = 0;
        while (pos < s.length()) {
            if (!m.find(pos) || m.start() != pos || m.end() == pos) return null;
            String sign = m.group(1);
            String num = m.group(2);
            boolean isDie = m.group(3) != null;
            if (pos > 0 && sign.isEmpty()) return null;
            int mult = "-".equals(sign) ? -1 : 1;
            try {
                if (isDie) {
                    int count = num.isEmpty() ? 1 : Integer.parseInt(num);
                    int sides = Integer.parseInt(m.group(4));
                    if (count < 1 || sides < 2 || sides > 100) return null;
                    dice += count;
                    out.groups.add(new int[]{mult * count, sides});
                } else {
                    if (num.isEmpty()) return null;
                    out.flat += mult * Integer.parseInt(num);
                }
            } catch (NumberFormatException e) {
                return null;
            }
            pos = m.end();
        }
        if (out.groups.isEmpty() && out.flat == 0 || dice > 100) return null;
        return out;
    }

    // ------------------------------------------------------------------------------------------
    // Points de vie & concentration
    // ------------------------------------------------------------------------------------------

    /**
     * Applique des dégâts : les PV temporaires absorbent en premier.
     * @return {nouveaux PV actuels, nouveaux PV temporaires, dégâts absorbés par les PV temporaires}
     */
    public static int[] applyDamage(int hpCurrent, int hpTemp, int damage) {
        int dmg = Math.max(0, damage);
        int temp = Math.max(0, hpTemp);
        int absorbed = Math.min(temp, dmg);
        int remaining = dmg - absorbed;
        int newCurrent = Math.max(0, hpCurrent - remaining);
        return new int[]{newCurrent, temp - absorbed, absorbed};
    }

    /** Soins : n'affectent jamais les PV temporaires et ne dépassent pas {@code hpMax}. */
    public static int applyHealing(int hpCurrent, int hpMax, int heal) {
        int max = Math.max(1, hpMax);
        return Math.max(0, Math.min(max, Math.max(0, hpCurrent) + Math.max(0, heal)));
    }

    /** DD du jet de sauvegarde de Constitution pour maintenir la concentration. */
    public static int concentrationDc(int damage) {
        return Math.max(10, Math.max(0, damage) / 2);
    }

    // ------------------------------------------------------------------------------------------
    // Emplacements de sorts & magie de pacte
    // ------------------------------------------------------------------------------------------

    static boolean isArtificer(String className) {
        if (className == null) return false;
        String n = className.toLowerCase(Locale.ROOT);
        return n.contains("artificer") || n.contains("artificier");
    }

    /**
     * Niveau de lanceur multiclasse : lanceurs complets = niveau, demi-lanceurs = niveau / 2
     * (arrondi supérieur pour l'Artificier). La magie de pacte n'y entre pas.
     */
    public static int computeCasterLevel(List<CharacterSheet.ClassLevelEntry> classes) {
        if (classes == null) return 0;
        int total = 0;
        for (CharacterSheet.ClassLevelEntry e : classes) {
            if (e == null) continue;
            String type = effectiveCasterType(e);
            if ("full".equals(type)) {
                total += e.level;
            } else if ("half".equals(type)) {
                // Paladin / Rôdeur : moitié arrondie à l'inférieur ; Artificier : arrondi supérieur.
                total += isArtificer(e.className) ? (e.level + 1) / 2 : e.level / 2;
            } else if ("third".equals(type)) {
                // Chevalier occulte / Escroc arcanique : tiers arrondi à l'inférieur.
                total += e.level / 3;
            }
            // "pact" (Occultiste) : jamais additionné, voir computePactMagic.
        }
        return Math.max(0, Math.min(20, total));
    }

    /**
     * Type d'incantation effectif d'une ligne de classe : celui de la classe, ou celui de la
     * sous-classe (« third ») pour une classe non lanceuse une fois la sous-classe débloquée.
     * null si la classe est inconnue du compendium.
     */
    public static String effectiveCasterType(CharacterSheet.ClassLevelEntry e) {
        if (e == null) return null;
        Dnd5eCompendium.ClassDefinition d = Dnd5eCompendium.getClassDef(Dnd5eCompendium.canonicalClassName(e.className));
        String base = d != null ? d.casterType : null;
        Dnd5eCompendium.SubclassDefinition sd = Dnd5eCompendium.getSubclassDef(e.className, e.subclassName);
        if (sd != null && sd.overrideCasterType != null && e.level >= sd.unlockLevel
                && (base == null || "none".equals(base))) {
            return sd.overrideCasterType;
        }
        return base;
    }

    /** Caractéristique d'incantation effective (sous-classe tiers-lanceur incluse), ou "none". */
    public static String effectiveSpellAbility(CharacterSheet.ClassLevelEntry e) {
        if (e == null) return "none";
        Dnd5eCompendium.SubclassDefinition sd = Dnd5eCompendium.getSubclassDef(e.className, e.subclassName);
        if (sd != null && sd.overrideSpellAbility != null && e.level >= sd.unlockLevel) return sd.overrideSpellAbility;
        Dnd5eCompendium.ClassDefinition d = Dnd5eCompendium.getClassDef(Dnd5eCompendium.canonicalClassName(e.className));
        return d != null && d.spellAbility != null ? d.spellAbility : "none";
    }

    private static final String[][] ABILITY_SHORT = {
            {"str", "FOR"}, {"dex", "DEX"}, {"con", "CON"}, {"int", "INT"}, {"wis", "SAG"}, {"cha", "CHA"}
    };

    static String abilityShort(String key) {
        for (String[] r : ABILITY_SHORT) if (r[0].equals(key)) return r[1];
        return key == null ? "?" : key.toUpperCase(Locale.ROOT);
    }

    /** Message si les caractéristiques ne satisfont pas les prérequis de la classe, sinon null. */
    static String describeUnmetPrerequisite(CharacterSheet sheet, String className, String role) {
        String[][] req = Dnd5eCompendium.getMulticlassPrerequisites(className);
        if (req == null) {
            return Dnd5eCompendium.isOfficialClass(className) ? null
                    : role + " " + className + " : prérequis de multiclassage inconnu (classe homebrew / non-SRD), à vérifier avec le MD.";
        }
        List<String> missing = new ArrayList<>();
        for (String[] group : req) {
            boolean ok = false;
            List<String> parts = new ArrayList<>();
            for (String ab : group) {
                int score = sheet.getAbility(ab);
                parts.add(abilityShort(ab) + " " + score);
                if (score >= 13) ok = true;
            }
            if (!ok) {
                List<String> names = new ArrayList<>();
                for (String ab : group) names.add(abilityShort(ab));
                missing.add(String.join(" ou ", names) + " 13 requis (actuel : " + String.join(", ", parts) + ")");
            }
        }
        if (missing.isEmpty()) return null;
        return role + " " + Dnd5eCompendium.canonicalClassName(className) + " : " + String.join(" et ", missing) + ".";
    }

    /**
     * Prérequis de multiclassage (non bloquants) pour ajouter {@code newClass} : caractéristiques
     * d'entrée de la nouvelle classe ET de sortie des classes déjà présentes. Liste vide si la
     * classe est déjà sur la fiche ou si la fiche n'a pas encore de classe.
     */
    public static List<String> checkMulticlassPrerequisites(CharacterSheet sheet, String newClass) {
        List<String> out = new ArrayList<>();
        if (sheet == null || newClass == null || newClass.trim().isEmpty()) return out;
        if (sheet.hasClass(newClass)) return out;
        List<String> existing = new ArrayList<>();
        for (CharacterSheet.ClassLevelEntry e : sheet.classLevels) {
            if (e != null && e.className != null && !e.className.trim().isEmpty()) existing.add(e.className.trim());
        }
        if (existing.isEmpty() && sheet.clazz != null && !sheet.clazz.trim().isEmpty() && !"Classe".equals(sheet.clazz)) {
            existing.add(sheet.clazz.trim());
        }
        if (existing.isEmpty()) return out;
        String in = describeUnmetPrerequisite(sheet, newClass.trim(), "Entrée en");
        if (in != null) out.add(in);
        for (String c : existing) {
            String outMsg = describeUnmetPrerequisite(sheet, c, "Sortie de");
            if (outMsg != null) out.add(outMsg);
        }
        return out;
    }

    /**
     * Emplacements (hors pacte) pour la répartition de classes donnée, ou {@code null} si aucune
     * classe connue du compendium ne lance de sorts (on ne touche alors pas aux valeurs saisies).
     * Une seule classe d'incantation : table propre à la classe ; plusieurs : table multiclasse.
     */
    public static int[] computeSpellSlots(List<CharacterSheet.ClassLevelEntry> classes) {
        if (classes == null) return null;
        List<CharacterSheet.ClassLevelEntry> casters = new ArrayList<>();
        boolean knownPact = false;
        for (CharacterSheet.ClassLevelEntry e : classes) {
            if (e == null) continue;
            String type = effectiveCasterType(e);
            if ("full".equals(type) || "half".equals(type) || "third".equals(type)) casters.add(e);
            else if ("pact".equals(type)) knownPact = true;
        }
        if (casters.isEmpty()) {
            return knownPact ? new int[9] : null;
        }
        if (casters.size() == 1) {
            CharacterSheet.ClassLevelEntry only = casters.get(0);
            if (isArtificer(only.className)) {
                return Dnd5eCompendium.getFullCasterSlots((only.level + 1) / 2);
            }
            if ("third".equals(effectiveCasterType(only))) {
                return Dnd5eCompendium.getThirdCasterSlots(only.level);
            }
            return Dnd5eCompendium.getSpellSlotsForClass(only.className, only.level);
        }
        return Dnd5eCompendium.getFullCasterSlots(computeCasterLevel(classes));
    }

    /** Magie de pacte {emplacements, niveau} d'après la somme des niveaux de classes "pact". */
    public static int[] computePactMagic(List<CharacterSheet.ClassLevelEntry> classes) {
        int pactLevel = 0;
        if (classes != null) {
            for (CharacterSheet.ClassLevelEntry e : classes) {
                if (e == null) continue;
                if ("pact".equals(effectiveCasterType(e))) pactLevel += e.level;
            }
        }
        return Dnd5eCompendium.getPactMagic(pactLevel);
    }

    // ------------------------------------------------------------------------------------------
    // Dés de sorts (dégâts / soins) & surclassement
    // ------------------------------------------------------------------------------------------

    public static final class DiceSpec {
        public final int count;
        public final int sides;
        public final int bonus;

        public DiceSpec(int count, int sides, int bonus) {
            this.count = Math.max(1, count);
            this.sides = Math.max(2, sides);
            this.bonus = bonus;
        }

        @Override
        public String toString() {
            return count + "d" + sides + (bonus != 0 ? (bonus > 0 ? " + " + bonus : " - " + (-bonus)) : "");
        }
    }

    /** Premier jet de dés trouvé dans un texte ("8d6 feu", "1d4 + 4"), ou null. */
    public static DiceSpec parseFirstDice(String text) {
        if (text == null || text.isEmpty()) return null;
        Matcher m = DICE_EXPR.matcher(text);
        if (!m.find()) return null;
        try {
            int count = Integer.parseInt(m.group(1));
            int sides = Integer.parseInt(m.group(2));
            int bonus = 0;
            if (m.group(3) != null && m.group(4) != null) {
                bonus = Integer.parseInt(m.group(4)) * ("-".equals(m.group(3)) ? -1 : 1);
            }
            return count > 0 ? new DiceSpec(count, sides, bonus) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Dés à lancer pour un sort : tours de magie mis à l'échelle du niveau du personnage
     * (x1/x2/x3/x4) ; sorts de niveau 1+ : +1 dé du même type par niveau d'emplacement au-dessus
     * du niveau du sort (règle la plus courante, signalée « à vérifier » dans l'interface).
     */
    public static DiceSpec scaleSpellDice(DiceSpec base, int spellLevel, int slotLevel, int characterLevel) {
        if (base == null) return null;
        if (spellLevel <= 0) {
            int mult = Dnd5eCompendium.getCantripDiceCountForLevel(Math.max(1, characterLevel));
            return new DiceSpec(base.count * mult, base.sides, base.bonus);
        }
        int extra = Math.max(0, Math.min(9, slotLevel) - spellLevel);
        return new DiceSpec(base.count + extra, base.sides, base.bonus);
    }

    // ------------------------------------------------------------------------------------------
    // Conditions & avantage / désavantage
    // ------------------------------------------------------------------------------------------

    public enum RollKind { ABILITY_CHECK, SKILL, SAVE, ATTACK, INITIATIVE, OTHER }

    public enum Condition {
        BLINDED("Aveuglé", "Échec auto aux tests liés à la vue. Désavantage à vos attaques ; avantage aux attaques contre vous."),
        CHARMED("Charmé", "Ne peut pas attaquer le charmeur ; celui-ci a l'avantage aux tests sociaux contre vous."),
        DEAFENED("Assourdi", "Échec auto aux tests liés à l'ouïe."),
        FRIGHTENED("Effrayé", "Désavantage aux tests et aux attaques tant que la source est visible ; impossible de s'en approcher."),
        GRAPPLED("Agrippé", "Vitesse 0."),
        INCAPACITATED("Neutralisé", "Aucune action ni réaction."),
        INVISIBLE("Invisible", "Avantage à vos attaques ; désavantage aux attaques contre vous."),
        PARALYZED("Paralysé", "Neutralisé, immobile. Échec auto aux JS de FOR et DEX ; coups au contact critiques."),
        PETRIFIED("Pétrifié", "Neutralisé. Échec auto aux JS de FOR et DEX ; résistance à tous les dégâts."),
        POISONED("Empoisonné", "Désavantage aux jets d'attaque et aux tests de caractéristique."),
        PRONE("À terre", "Désavantage à vos attaques ; avantage au contact contre vous, désavantage à distance."),
        RESTRAINED("Entravé", "Vitesse 0. Désavantage à vos attaques et aux JS de DEX ; avantage aux attaques contre vous."),
        STUNNED("Étourdi", "Neutralisé. Échec auto aux JS de FOR et DEX ; avantage aux attaques contre vous."),
        UNCONSCIOUS("Inconscient", "Neutralisé, à terre. Échec auto aux JS de FOR et DEX ; coups au contact critiques."),
        EXHAUSTION("Épuisement", "Effets cumulatifs selon le niveau (1 à 6) : voir le panneau Effets & Malus.");

        public final String label;
        public final String reminder;

        Condition(String label, String reminder) {
            this.label = label;
            this.reminder = reminder;
        }

        public static Condition fromKey(String key) {
            if (key == null) return null;
            for (Condition c : values()) {
                if (c.name().equalsIgnoreCase(key.trim()) || c.label.equalsIgnoreCase(key.trim())) return c;
            }
            return null;
        }
    }

    public static final class RollAdjust {
        public boolean advantage;
        public boolean disadvantage;
        public boolean autoFail;
        public final List<String> reasons = new ArrayList<>();

        /** 1 = avantage, -1 = désavantage, 0 = normal (avantage et désavantage s'annulent). */
        public int mode() {
            return resolveMode(advantage, disadvantage);
        }
    }

    public static int resolveMode(boolean advantage, boolean disadvantage) {
        if (advantage == disadvantage) return 0;
        return advantage ? 1 : -1;
    }

    /** Effets des conditions actives sur un jet (attaque, test, sauvegarde de la caractéristique donnée). */
    public static RollAdjust conditionAdjust(Collection<String> conditionKeys, RollKind kind, String abilityKey) {
        return conditionAdjust(conditionKeys, kind, abilityKey, 0);
    }

    /** Niveau d'épuisement maximal (5e : niveau 6 = mort). */
    public static final int EXHAUSTION_MAX = 6;

    private static final String[] EXHAUSTION_EFFECTS = {
            "Désavantage aux tests de caractéristique",
            "Vitesse divisée par deux",
            "Désavantage aux jets d'attaque et de sauvegarde",
            "PV maximum divisés par deux",
            "Vitesse réduite à 0",
            "Mort",
    };

    /** Effets cumulés de l'épuisement au niveau donné (vide au niveau 0). Pur, testable. */
    public static List<String> exhaustionEffects(int level) {
        List<String> out = new ArrayList<>();
        int lvl = Math.max(0, Math.min(EXHAUSTION_MAX, level));
        for (int i = 0; i < lvl; i++) out.add("Niv. " + (i + 1) + " : " + EXHAUSTION_EFFECTS[i]);
        return out;
    }

    /** Vitesse affichée compte tenu de l'épuisement (niv. 2 : moitié, niv. 5+ : 0). Pur, testable. */
    public static String speedWithExhaustion(String speed, int level) {
        String base = speed != null ? speed.trim() : "";
        if (level >= 5) return "0" + (base.isEmpty() ? "" : " (épuisement)");
        if (level < 2 || base.isEmpty()) return base;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)").matcher(base);
        if (!m.find()) return base + " (÷2)";
        int n = Integer.parseInt(m.group(1));
        String halved = (n / 2) + (n % 2 != 0 ? ",5" : "");
        return base.substring(0, m.start()) + halved + base.substring(m.end()) + " (÷2)";
    }

    /**
     * Comme {@link #conditionAdjust(Collection, RollKind, String)}, avec le niveau d'épuisement :
     * niv. 1+ désavantage aux tests, niv. 3+ désavantage aux attaques et sauvegardes. Un épuisement
     * présent sans niveau (ancienne sauvegarde) compte comme niveau 1.
     */
    public static RollAdjust conditionAdjust(Collection<String> conditionKeys, RollKind kind, String abilityKey, int exhaustionLevel) {
        RollAdjust out = new RollAdjust();
        if (conditionKeys == null || kind == null) return out;
        boolean isCheck = kind == RollKind.ABILITY_CHECK || kind == RollKind.SKILL || kind == RollKind.INITIATIVE;
        boolean strDexSave = kind == RollKind.SAVE && ("str".equals(abilityKey) || "dex".equals(abilityKey));
        for (String key : conditionKeys) {
            Condition c = Condition.fromKey(key);
            if (c == null) continue;
            switch (c) {
                case BLINDED:
                case PRONE:
                    if (kind == RollKind.ATTACK) dis(out, c);
                    break;
                case FRIGHTENED:
                case POISONED:
                    if (kind == RollKind.ATTACK || isCheck) dis(out, c);
                    break;
                case EXHAUSTION: {
                    int lvl = Math.max(1, Math.min(EXHAUSTION_MAX, exhaustionLevel));
                    if (isCheck || (lvl >= 3 && (kind == RollKind.ATTACK || kind == RollKind.SAVE))) {
                        out.disadvantage = true;
                        out.reasons.add(c.label + " niv. " + lvl + " (désavantage)");
                    }
                    break;
                }
                case RESTRAINED:
                    if (kind == RollKind.ATTACK || (kind == RollKind.SAVE && "dex".equals(abilityKey))) dis(out, c);
                    break;
                case INVISIBLE:
                    if (kind == RollKind.ATTACK) {
                        out.advantage = true;
                        out.reasons.add(c.label + " (avantage)");
                    }
                    break;
                case PARALYZED:
                case PETRIFIED:
                case STUNNED:
                case UNCONSCIOUS:
                    if (strDexSave) {
                        out.autoFail = true;
                        out.reasons.add(c.label + " (échec automatique)");
                    }
                    break;
                default:
                    break;
            }
        }
        return out;
    }

    private static void dis(RollAdjust out, Condition c) {
        out.disadvantage = true;
        out.reasons.add(c.label + " (désavantage)");
    }
}
