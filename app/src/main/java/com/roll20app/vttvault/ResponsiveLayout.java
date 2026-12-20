package com.roll20app.vttvault;

/**
 * Règles responsive (pures, testables en JVM) : pile épurée sous 600 dp, grille élargie au-delà,
 * largeur de lecture bornée sur tablette / paysage pour éviter les lignes trop longues.
 */
final class ResponsiveLayout {

    /** Seuil Material « medium » : à partir de 600 dp, la fiche passe en grille élargie. */
    static final int WIDE_DP = 600;
    /** Largeur de contenu maximale (dp) sur grand écran. */
    static final int MAX_CONTENT_DP = 840;

    private ResponsiveLayout() {
    }

    static boolean isWide(int screenWidthDp) {
        return screenWidthDp >= WIDE_DP;
    }

    /** Grille d'attributs : 3 × 2 sur téléphone, 6 × 1 sur écran large. */
    static int abilityColumns(int screenWidthDp) {
        return isWide(screenWidthDp) ? 6 : 3;
    }

    /** Marge latérale (dp) : 16 dp, ou de quoi centrer une colonne de {@link #MAX_CONTENT_DP} dp. */
    static int sideMarginDp(int screenWidthDp) {
        int base = Parchment.MARGIN_DP;
        if (screenWidthDp <= MAX_CONTENT_DP + 2 * base) return base;
        return (screenWidthDp - MAX_CONTENT_DP) / 2;
    }
}
