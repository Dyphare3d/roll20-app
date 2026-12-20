package com.roll20app.vttvault;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.widget.Button;
import android.widget.TextView;

/**
 * Palette, typographie et dimensions communes de l'UI construite en code.
 * <p>
 * Deux palettes : « Parchemin moderne » (clair, spécification design) et « Table sombre »
 * (fort contraste, faible fatigue visuelle). La palette active est choisie par
 * {@link #apply(boolean)} au début de {@code MainActivity.onCreate} selon {@link ThemeMode}
 * (changement de thème = recréation de l'activité, donc toute l'UI relit ces valeurs).
 * Les champs ne sont volontairement pas {@code final} : ils ne doivent pas être recopiés
 * comme constantes à la compilation.
 */
public final class Parchment {

    // Palette (spécification) — valeurs par défaut = thème clair.
    /** Fond « parchemin ». */
    public static int BG = 0xFFF4EFE6;
    /** Cartes « ivoire doux ». */
    public static int CARD = 0xFFFCF9F3;
    /** Bordures « sépia clair ». */
    public static int BORDER = 0xFFD8CEBC;
    /** Accent principal « rouge bordeaux ». */
    public static int ACCENT = 0xFF8B2635;
    /** Accent secondaire « vert forêt ». */
    public static int GREEN = 0xFF2E6F40;
    /** Texte principal « encre sombre ». */
    public static int INK = 0xFF1F1D1A;
    /** Texte secondaire « sépia foncé ». */
    public static int MUTED = 0xFF5E584F;

    // Nuances dérivées
    public static int BORDER_SOFT = 0xFFE7DFD0;
    public static int SURFACE = 0xFFF1EADC;
    public static int HINT = 0xFF9A9183;
    public static int ACCENT_DARK = 0xFF6E1D29;
    public static int ACCENT_TINT = 0xFFF5E6E3;
    public static int ACCENT_SOFT = 0xFFD9A7AE;
    /** Texte d'accent sur teinte d'accent (boutons « -1 », « Terminer »…). */
    public static int ACCENT_INK = 0xFF6E1D29;
    /** Bordure des cartes d'attributs (bordeaux atténué). */
    public static int ATTRIBUTE_BORDER = 0xFFC9A3A3;
    public static int GREEN_TINT = 0xFFE3EFE5;
    public static int GREEN_INK = 0xFF14532D;
    public static int GREEN_BORDER = 0xFF9FCBAA;
    /** Avertissements (malus, coûts, alertes) : ambre. */
    public static int GOLD_TINT = 0xFFF6E7CF;
    public static int GOLD_INK = 0xFF8A5A1C;
    public static int GOLD_BORDER = 0xFFE5C99B;
    /** Favoris (étoile). */
    public static int STAR = 0xFFC08A12;
    /** Magie (concentration, pacte, homebrew) : violet. */
    public static int MAGIC_TINT = 0xFFEDE9FE;
    public static int MAGIC_INK = 0xFF5B21B6;
    /** Information (PV temporaires, rituel, Open5e, sur-incantation) : bleu. */
    public static int INFO_TINT = 0xFFE0F2FE;
    public static int INFO_INK = 0xFF075985;

    /** Vrai si la palette « Table sombre » est active. */
    public static boolean dark = false;

    // Dimensions (dp)
    public static final int MARGIN_DP = 16;
    public static final int RADIUS_DP = 12;
    public static final int TOUCH_DP = 48;
    public static final int FAB_DP = 56;

    private Parchment() {
    }

    /** Active la palette claire (« Parchemin moderne ») ou sombre (« Table sombre »). */
    public static void apply(boolean darkTheme) {
        dark = darkTheme;
        if (darkTheme) {
            BG = 0xFF141210;
            CARD = 0xFF1E1B17;
            BORDER = 0xFF3B352D;
            ACCENT = 0xFFC94A5E;
            GREEN = 0xFF6FC08A;
            INK = 0xFFEEE7DA;
            MUTED = 0xFFB5AB98;
            BORDER_SOFT = 0xFF2C2822;
            SURFACE = 0xFF2A2620;
            HINT = 0xFF8A8172;
            ACCENT_DARK = 0xFF8B2635;
            ACCENT_TINT = 0xFF3A1F25;
            ACCENT_SOFT = 0xFF7A3743;
            ACCENT_INK = 0xFFF2B8C1;
            ATTRIBUTE_BORDER = 0xFF5C3B40;
            GREEN_TINT = 0xFF1C3324;
            GREEN_INK = 0xFFA7E3BA;
            GREEN_BORDER = 0xFF2F6B45;
            GOLD_TINT = 0xFF3A2E19;
            GOLD_INK = 0xFFF0C274;
            GOLD_BORDER = 0xFF7A5F2E;
            STAR = 0xFFE8B931;
            MAGIC_TINT = 0xFF2D2540;
            MAGIC_INK = 0xFFC4B5FD;
            INFO_TINT = 0xFF16303F;
            INFO_INK = 0xFF7DD3FC;
        } else {
            BG = 0xFFF4EFE6;
            CARD = 0xFFFCF9F3;
            BORDER = 0xFFD8CEBC;
            ACCENT = 0xFF8B2635;
            GREEN = 0xFF2E6F40;
            INK = 0xFF1F1D1A;
            MUTED = 0xFF5E584F;
            BORDER_SOFT = 0xFFE7DFD0;
            SURFACE = 0xFFF1EADC;
            HINT = 0xFF9A9183;
            ACCENT_DARK = 0xFF6E1D29;
            ACCENT_TINT = 0xFFF5E6E3;
            ACCENT_SOFT = 0xFFD9A7AE;
            ACCENT_INK = 0xFF6E1D29;
            ATTRIBUTE_BORDER = 0xFFC9A3A3;
            GREEN_TINT = 0xFFE3EFE5;
            GREEN_INK = 0xFF14532D;
            GREEN_BORDER = 0xFF9FCBAA;
            GOLD_TINT = 0xFFF6E7CF;
            GOLD_INK = 0xFF8A5A1C;
            GOLD_BORDER = 0xFFE5C99B;
            STAR = 0xFFC08A12;
            MAGIC_TINT = 0xFFEDE9FE;
            MAGIC_INK = 0xFF5B21B6;
            INFO_TINT = 0xFFE0F2FE;
            INFO_INK = 0xFF075985;
        }
        R20UiFactory.syncPalette();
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

    /** Puce / bouton bascule : actif = accent plein, inactif = surface. */
    public static void styleChip(Context ctx, Button b, boolean active) {
        b.setBackground(R20UiFactory.roundedBox(ctx, active ? ACCENT : SURFACE, active ? ACCENT : BORDER, 1, 999));
        b.setTextColor(active ? Color.WHITE : INK);
    }
}
