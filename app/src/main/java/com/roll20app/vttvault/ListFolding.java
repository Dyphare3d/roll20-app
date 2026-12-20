package com.roll20app.vttvault;

/**
 * Repli des longues listes (anti-surcharge) : au-delà de {@link #LIMIT} éléments, seuls les
 * premiers sont affichés, suivis d'un bouton « Afficher les N autres ». Logique pure (testable en JVM).
 */
final class ListFolding {

    /** Nombre d'éléments affichés quand la liste est repliée. */
    static final int LIMIT = 8;
    /** Pas de repli pour masquer seulement 1 ou 2 éléments (le bouton prendrait autant de place). */
    static final int MIN_HIDDEN = 3;

    private ListFolding() {
    }

    /** Nombre d'éléments à afficher. Pas de repli pendant une recherche ni si l'option est coupée. */
    static int visibleCount(int total, boolean enabled, boolean expanded, boolean filtering) {
        if (!enabled || expanded || filtering || total - LIMIT < MIN_HIDDEN) return total;
        return LIMIT;
    }

    /** La liste a-t-elle besoin d'un bouton de repli / dépli ? */
    static boolean needsToggle(int total, boolean enabled, boolean filtering) {
        return enabled && !filtering && total - LIMIT >= MIN_HIDDEN;
    }

    /** Libellé du bouton : « ▾ Afficher les 12 autres objets » / « ▴ Réduire la liste ». */
    static String toggleLabel(int total, boolean expanded, String noun) {
        if (expanded) return "▴ Réduire la liste";
        int hidden = Math.max(0, total - LIMIT);
        return "▾ Afficher les " + hidden + " autres " + noun;
    }
}
