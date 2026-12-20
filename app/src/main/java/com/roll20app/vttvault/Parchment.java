package com.roll20app.vttvault;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.widget.Button;
import android.widget.TextView;

/**
 * Thème « Parchemin moderne » (spécification design D&D Sheet) : palette, typographie et
 * dimensions communes. Toute l'UI construite en code puise ici ses couleurs.
 */
public final class Parchment {

    // Palette (spécification)
    /** Fond « parchemin ». */
    public static final int BG = 0xFFF4EFE6;
    /** Cartes « ivoire doux ». */
    public static final int CARD = 0xFFFCF9F3;
    /** Bordures « sépia clair ». */
    public static final int BORDER = 0xFFD8CEBC;
    /** Accent principal « rouge bordeaux ». */
    public static final int ACCENT = 0xFF8B2635;
    /** Accent secondaire « vert forêt ». */
    public static final int GREEN = 0xFF2E6F40;
    /** Texte principal « encre sombre ». */
    public static final int INK = 0xFF1F1D1A;
    /** Texte secondaire « sépia foncé ». */
    public static final int MUTED = 0xFF5E584F;

    // Nuances dérivées
    public static final int BORDER_SOFT = 0xFFE7DFD0;
    public static final int SURFACE = 0xFFF1EADC;
    public static final int HINT = 0xFF9A9183;
    public static final int ACCENT_DARK = 0xFF6E1D29;
    public static final int ACCENT_TINT = 0xFFF5E6E3;
    public static final int ACCENT_SOFT = 0xFFD9A7AE;
    /** Bordure des cartes d'attributs (bordeaux atténué). */
    public static final int ATTRIBUTE_BORDER = 0xFFC9A3A3;
    public static final int GREEN_TINT = 0xFFE3EFE5;
    public static final int GOLD_TINT = 0xFFF6E7CF;
    public static final int GOLD_INK = 0xFF8A5A1C;
    public static final int GOLD_BORDER = 0xFFE5C99B;

    // Dimensions (dp)
    public static final int MARGIN_DP = 16;
    public static final int RADIUS_DP = 12;
    public static final int TOUCH_DP = 48;
    public static final int FAB_DP = 56;

    private Parchment() {
    }

    /** Titres : serif. */
    public static void serif(TextView tv) {
        tv.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
    }

    /** Chiffres alignés (tabular figures). */
    public static void tabular(TextView tv) {
        tv.setFontFeatureSettings("tnum");
    }

    /** Couleur d'un modificateur : vert si positif, sépia si nul, bordeaux si négatif. */
    public static int modifierColor(int mod) {
        return mod > 0 ? GREEN : mod < 0 ? ACCENT : MUTED;
    }

    /** Puce / bouton bascule : actif = bordeaux plein, inactif = surface claire. */
    public static void styleChip(Context ctx, Button b, boolean active) {
        b.setBackground(R20UiFactory.roundedBox(ctx, active ? ACCENT : SURFACE, active ? ACCENT : BORDER, 1, 999));
        b.setTextColor(active ? Color.WHITE : INK);
    }
}
