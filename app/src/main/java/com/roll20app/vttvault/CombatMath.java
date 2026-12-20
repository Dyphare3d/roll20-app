package com.roll20app.vttvault;

import java.util.Random;

/**
 * Calculs de combat : saisie de dégâts / soins (« -12 », « +8 », « 2d6+3 »), résistance /
 * vulnérabilité / immunité, jets contre la mort. Pur Java, testable en JVM.
 */
public final class CombatMath {

    private CombatMath() {}

    /** Modificateur de dégâts 5e. */
    public enum DamageModifier {
        NORMAL("Normal"), RESISTANCE("Résistance (×½)"), VULNERABILITY("Vulnérabilité (×2)"), IMMUNITY("Immunité (0)");

        public final String label;

        DamageModifier(String label) {
            this.label = label;
        }

        /** Applique le modificateur (résistance : division entière, arrondi inférieur — PHB p. 197). */
        public int apply(int damage) {
            int d = Math.max(0, damage);
            switch (this) {
                case RESISTANCE: return d / 2;
                case VULNERABILITY: return d * 2;
                case IMMUNITY: return 0;
                default: return d;
            }
        }
    }

    /** Types de dégâts 5e (libellés français du PHB). */
    public static final String[] DAMAGE_TYPES = {
            "acide", "contondant", "feu", "force", "foudre", "froid", "nécrotique",
            "perforant", "poison", "psychique", "radiant", "tonnerre", "tranchant"};

    private static boolean containsType(java.util.List<String> list, String type) {
        String t = TextNormalizer.normalize(type);
        if (t.isEmpty() || list == null) return false;
        for (String s : list) if (TextNormalizer.normalize(s).equals(t)) return true;
        return false;
    }

    /**
     * Modificateur applicable à un type de dégâts d'après la fiche : immunité prioritaire ;
     * résistance et vulnérabilité s'annulent ; condition Pétrifié = résistance à tous les dégâts.
     */
    public static DamageModifier modifierFor(CharacterSheet s, String damageType) {
        if (s == null || damageType == null || damageType.trim().isEmpty()) return DamageModifier.NORMAL;
        if (containsType(s.immunities, damageType)) return DamageModifier.IMMUNITY;
        boolean res = containsType(s.resistances, damageType) || s.hasCondition("PETRIFIED");
        boolean vul = containsType(s.vulnerabilities, damageType);
        if (res && vul) return DamageModifier.NORMAL;
        if (res) return DamageModifier.RESISTANCE;
        if (vul) return DamageModifier.VULNERABILITY;
        return DamageModifier.NORMAL;
    }

    /** « feu, froid » → [feu, froid] (rogné, sans doublon, insensible aux accents pour les doublons). */
    public static java.util.List<String> parseTypeList(String csv) {
        java.util.List<String> out = new java.util.ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        if (csv == null) return out;
        for (String part : csv.split("[,;\\n]")) {
            String v = part.trim();
            if (v.isEmpty()) continue;
            if (seen.add(TextNormalizer.normalize(v))) out.add(v);
        }
        return out;
    }

    /** Résultat de l'analyse d'une saisie de PV. */
    public static final class HpChange {
        /** true = soins, false = dégâts. */
        public boolean heal;
        /** Montant brut (après jet de dés éventuel, avant modificateur), ≥ 0. */
        public int amount;
        /** Détail lisible (« 2d6+3 = [4, 5] + 3 = 12 »). */
        public String detail = "";
    }

    /**
     * Analyse « -12 » (dégâts), « +8 » (soins), « 2d6+3 » ou « 12 » (type par défaut).
     * Les dés sont lancés avec {@code rng}. @return null si la saisie est invalide
     */
    public static HpChange parseHpChange(String input, boolean defaultHeal, Random rng) {
        if (input == null) return null;
        String s = input.trim().replace("−", "-");
        if (s.isEmpty()) return null;
        HpChange out = new HpChange();
        out.heal = defaultHeal;
        char c0 = s.charAt(0);
        if (c0 == '+' || c0 == '-') {
            out.heal = c0 == '+';
            s = s.substring(1).trim();
        }
        RulesEngine.DiceExpression ex = RulesEngine.parseDiceExpression(s);
        if (ex == null) return null;
        if (ex.groups.isEmpty()) {
            out.amount = Math.max(0, ex.flat);
            out.detail = String.valueOf(out.amount);
        } else {
            RulesEngine.ExpressionRoll r = RulesEngine.rollExpression(ex, 0, 20, rng != null ? rng : new Random());
            out.amount = Math.max(0, r.total);
            out.detail = ex + " = " + r.parts + (ex.flat != 0 ? " " + CharacterSheet.formatSigned(ex.flat) : "") + " = " + out.amount;
        }
        return out;
    }

    /** Bilan de l'application de dégâts à une fiche. */
    public static final class DamageOutcome {
        public int raw;
        public int effective;
        public int absorbedByTemp;
        public int hpBefore;
        public int hpAfter;
        public boolean droppedToZero;
        /** Dégâts subis alors que le personnage était déjà à 0 PV (échec(s) de jet contre la mort). */
        public int deathFailuresAdded;
        /** Mort instantanée : dégâts restants ≥ PV max (PHB p. 197) ou 3 échecs. */
        public boolean dead;
        public boolean concentrationCheckNeeded;
        public int concentrationDc;
    }

    /**
     * Applique des dégâts : modificateur, puis PV temporaires absorbés avant {@code hpCurrent}.
     * À 0 PV : la concentration est perdue ; des dégâts à 0 PV ajoutent un échec (deux sur un
     * critique) ; un excédent ≥ PV max tue sur le coup.
     */
    public static DamageOutcome applyDamage(CharacterSheet s, int raw, DamageModifier mod, boolean critical) {
        DamageOutcome o = new DamageOutcome();
        o.raw = Math.max(0, raw);
        o.effective = (mod != null ? mod : DamageModifier.NORMAL).apply(o.raw);
        o.hpBefore = s.hpCurrent;
        if (o.effective <= 0) {
            o.hpAfter = s.hpCurrent;
            return o;
        }
        boolean wasAtZero = s.hpCurrent <= 0;
        int[] r = RulesEngine.applyDamage(s.hpCurrent, s.hpTemp, o.effective);
        int overflow = Math.max(0, o.effective - r[2] - Math.max(0, s.hpCurrent));
        s.hpCurrent = r[0];
        s.hpTemp = r[1];
        o.absorbedByTemp = r[2];
        o.hpAfter = s.hpCurrent;
        if (wasAtZero) {
            if (o.effective - o.absorbedByTemp > 0) {
                o.deathFailuresAdded = s.addDeathFailures(critical ? 2 : 1);
                if (overflow >= s.hpMax) markAllFailures(s);
            }
        } else if (s.hpCurrent == 0) {
            o.droppedToZero = true;
            if (overflow >= Math.max(1, s.hpMax)) markAllFailures(s);
        }
        o.dead = s.getDeathFailureCount() >= 3;
        boolean concentrating = s.isConcentrating();
        if (concentrating && s.hpCurrent == 0) {
            s.breakConcentration("0 PV");
        } else if (concentrating) {
            o.concentrationCheckNeeded = true;
            o.concentrationDc = RulesEngine.concentrationDc(o.effective);
        }
        return o;
    }

    private static void markAllFailures(CharacterSheet s) {
        java.util.Arrays.fill(s.deathFail, true);
    }

    /** Issue d'un jet contre la mort. */
    public enum DeathSaveResult {
        SUCCESS, FAILURE, DOUBLE_FAILURE, STABILIZED, REVIVED, DEAD, NOT_DYING
    }
}
