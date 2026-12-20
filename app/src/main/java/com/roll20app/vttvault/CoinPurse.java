package com.roll20app.vttvault;

import java.util.Locale;
import java.util.Map;

/**
 * Bourse 5e (PC / PA / PE / PO / PP) : valeurs, conversion automatique et poids.
 * Règles SRD : 1 PP = 10 PO, 1 PO = 2 PE = 10 PA = 100 PC ; 50 pièces pèsent 1 livre (≈ 0,45 kg).
 * Pur Java (aucune dépendance Android), testable en JVM.
 */
public final class CoinPurse {

    private CoinPurse() {}

    /** Clés de stockage (ordre croissant de valeur), identiques aux sauvegardes existantes. */
    public static final String[] KEYS = {"cp", "sp", "ep", "gp", "pp"};
    /** Libellés français. */
    public static final String[] LABELS = {"PC", "PA", "PE", "PO", "PP"};
    /** Valeur de chaque pièce en pièces de cuivre. */
    public static final int[] VALUE_CP = {1, 10, 50, 100, 1000};
    /** Pièces par livre (SRD). */
    public static final int COINS_PER_POUND = 50;
    public static final double KG_PER_POUND = 0.45;

    public static int indexOf(String key) {
        for (int i = 0; i < KEYS.length; i++) if (KEYS[i].equals(key)) return i;
        return -1;
    }

    public static String label(String key) {
        int i = indexOf(key);
        return i >= 0 ? LABELS[i] : key;
    }

    private static int get(Map<String, Integer> coins, String k) {
        Integer v = coins != null ? coins.get(k) : null;
        return v != null ? Math.max(0, v) : 0;
    }

    /** Valeur totale en pièces de cuivre. */
    public static long totalCopper(Map<String, Integer> coins) {
        long t = 0;
        for (int i = 0; i < KEYS.length; i++) t += (long) get(coins, KEYS[i]) * VALUE_CP[i];
        return t;
    }

    /** Valeur totale exprimée en PO (décimal). */
    public static double totalGold(Map<String, Integer> coins) {
        return totalCopper(coins) / 100.0;
    }

    public static int totalCount(Map<String, Integer> coins) {
        int n = 0;
        for (String k : KEYS) n += get(coins, k);
        return n;
    }

    /** Poids des pièces en livres (50 pièces = 1 lb). */
    public static double weightPounds(Map<String, Integer> coins) {
        return totalCount(coins) / (double) COINS_PER_POUND;
    }

    public static double weightKg(Map<String, Integer> coins) {
        return weightPounds(coins) * KG_PER_POUND;
    }

    /**
     * Convertit {@code amount} pièces de {@code from} en pièces de {@code to}. Seules des
     * quantités exactes sont converties (ex. 10 PA → 1 PO ; 15 PA → 1 PO, 5 PA restent).
     * @return nombre de pièces {@code to} créées (0 si impossible)
     */
    public static int convert(Map<String, Integer> coins, String from, String to, int amount) {
        int fi = indexOf(from), ti = indexOf(to);
        if (coins == null || fi < 0 || ti < 0 || fi == ti || amount <= 0) return 0;
        int have = get(coins, from);
        int use = Math.min(have, amount);
        long cp = (long) use * VALUE_CP[fi];
        long created = cp / VALUE_CP[ti];
        if (created <= 0) return 0;
        long consumedCp = created * VALUE_CP[ti];
        // Pièces source réellement consommées (arrondi supérieur si conversion vers le bas exacte).
        long consumed = (consumedCp + VALUE_CP[fi] - 1) / VALUE_CP[fi];
        long refundCp = consumed * VALUE_CP[fi] - consumedCp; // > 0 seulement pour une conversion « vers le haut » imparfaite
        coins.put(from, (int) (have - consumed));
        coins.put(to, (int) (get(coins, to) + created));
        if (refundCp > 0) addCopperChange(coins, refundCp, fi);
        return (int) created;
    }

    /** Rend la monnaie (en pièces strictement inférieures à l'index {@code below}). */
    private static void addCopperChange(Map<String, Integer> coins, long cp, int below) {
        for (int i = below - 1; i >= 0 && cp > 0; i--) {
            if (KEYS[i].equals("ep")) continue;
            long n = cp / VALUE_CP[i];
            if (n > 0) {
                coins.put(KEYS[i], (int) (get(coins, KEYS[i]) + n));
                cp -= n * VALUE_CP[i];
            }
        }
    }

    /**
     * Regroupe automatiquement la petite monnaie : 10 PC → 1 PA, 10 PA → 1 PO. Les PE et PP
     * ne sont pas touchées (choix du joueur). @return nombre de pièces économisées
     */
    public static int consolidate(Map<String, Integer> coins) {
        if (coins == null) return 0;
        int before = totalCount(coins);
        int cp = get(coins, "cp");
        coins.put("cp", cp % 10);
        coins.put("sp", get(coins, "sp") + cp / 10);
        int sp = get(coins, "sp");
        coins.put("sp", sp % 10);
        coins.put("gp", get(coins, "gp") + sp / 10);
        return before - totalCount(coins);
    }

    /**
     * Ajoute (positif) ou retire (négatif) un montant exprimé en {@code key}. Un retrait supérieur
     * au nombre de pièces de ce type puise dans les autres pièces (de la plus petite à la plus
     * grande) en rendant la monnaie. @return faux si la bourse ne suffit pas (rien n'est modifié)
     */
    public static boolean add(Map<String, Integer> coins, String key, int delta) {
        int i = indexOf(key);
        if (coins == null || i < 0) return false;
        if (delta >= 0) {
            coins.put(key, get(coins, key) + delta);
            return true;
        }
        int need = -delta;
        int have = get(coins, key);
        if (have >= need) {
            coins.put(key, have - need);
            return true;
        }
        long needCp = (long) need * VALUE_CP[i];
        if (totalCopper(coins) < needCp) return false;
        // Paye avec ce qu'on a, de la plus petite pièce à la plus grande, puis rend la monnaie.
        long paid = 0;
        for (int k = 0; k < KEYS.length && paid < needCp; k++) {
            int n = get(coins, KEYS[k]);
            if (n <= 0) continue;
            long remaining = needCp - paid;
            long take = Math.min(n, (remaining + VALUE_CP[k] - 1) / VALUE_CP[k]);
            coins.put(KEYS[k], (int) (n - take));
            paid += take * VALUE_CP[k];
        }
        if (paid > needCp) addCopperChange(coins, paid - needCp, KEYS.length);
        return true;
    }

    /** Résumé lisible : « 12 PO • 5 PA • total 12,5 PO • 0,34 lb ». */
    public static String summary(Map<String, Integer> coins) {
        StringBuilder sb = new StringBuilder();
        for (int i = KEYS.length - 1; i >= 0; i--) {
            int n = get(coins, KEYS[i]);
            if (n > 0) sb.append(sb.length() > 0 ? " • " : "").append(n).append(' ').append(LABELS[i]);
        }
        if (sb.length() == 0) sb.append("Bourse vide");
        sb.append(String.format(Locale.FRANCE, " — total %.2f PO • %.2f lb (%.2f kg)",
                totalGold(coins), weightPounds(coins), weightKg(coins)));
        return sb.toString();
    }
}
