package com.roll20app.vttvault;

import android.content.Context;
import android.content.res.Configuration;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * Règles responsive (pures, testables en JVM) pour tous les téléphones : du petit écran 320 dp à
 * la tablette / au pliable, en portrait comme en paysage, et quelle que soit la taille de police
 * système (jusqu'à 200 %).
 *
 * <p>Notion clé : le <b>budget texte</b> = largeur en dp ÷ échelle de police. C'est la largeur
 * « utile » pour du texte : un téléphone de 411 dp avec une police à 200 % se comporte comme un
 * écran de 205 dp. Les rangées de cartes / boutons passent en grille 2 × 2 quand ce budget est
 * trop faible, au lieu de couper les mots en plein milieu (« Dégât-s », « Compend-ium »).</p>
 */
final class ResponsiveLayout {

    /** Seuil Material « medium » : à partir de 600 dp, la fiche passe en grille élargie. */
    static final int WIDE_DP = 600;
    /** Largeur de contenu maximale (dp) sur grand écran. */
    static final int MAX_CONTENT_DP = 840;
    /** En dessous de ce budget texte, les rangées de 4 boutons passent en 2 × 2. */
    static final int ACTIONS_4_COLUMNS_DP = 380;
    /** En dessous de ce budget texte, les 4 cartes du Résumé passent en 2 × 2. */
    static final int STATS_4_COLUMNS_DP = 300;
    /** En dessous de ce budget texte, les cartes côte à côte (dés de vie / jets contre la mort) s'empilent. */
    static final int SIDE_BY_SIDE_DP = 380;
    /** Largeur (dp) occupée dans l'en-tête par le logo, les boutons, l'avatar, le menu et les marges. */
    static final int HEADER_FIXED_DP = 190;
    /** Largeur (dp) du titre « D&D Sheet » à 100 % de police. */
    static final int BRAND_TITLE_DP = 135;
    /** Plafond des légendes en petites capitales (« INITIATIVE », « VITESSE ») : un seul mot ne se coupe plus. */
    static final float CAPTION_FONT_CAP = 1.15f;
    /** Hauteur (dp) sous laquelle l'écran est « court » (téléphone en paysage) : barres compactes. */
    static final int SHORT_HEIGHT_DP = 480;
    /** Facteur maximal appliqué aux libellés de navigation (le contenu, lui, suit la police système). */
    static final float CHROME_FONT_CAP = 1.3f;

    private ResponsiveLayout() {
    }

    static boolean isWide(int screenWidthDp) {
        return screenWidthDp >= WIDE_DP;
    }

    /** Largeur utile pour du texte : largeur ÷ échelle de police (une police réduite ne l'agrandit pas). */
    static int textBudgetDp(int screenWidthDp, float fontScale) {
        float scale = Float.isNaN(fontScale) || fontScale < 1f ? 1f : fontScale;
        return Math.round(Math.max(0, screenWidthDp) / scale);
    }

    /** Grille d'attributs : 3 × 2 sur téléphone, 6 × 1 sur écran large, 2 × 3 si le texte est très grand. */
    static int abilityColumns(int screenWidthDp) {
        return abilityColumns(screenWidthDp, 1f);
    }

    static int abilityColumns(int screenWidthDp, float fontScale) {
        if (isWide(screenWidthDp) && textBudgetDp(screenWidthDp, fontScale) >= WIDE_DP / 2 + 60) return 6;
        return textBudgetDp(screenWidthDp, fontScale) < 190 ? 2 : 3;
    }

    /** Cartes du Résumé (CA, PV, maîtrise, perception passive) : 4 ou 2 colonnes. */
    static int summaryStatColumns(int screenWidthDp, float fontScale) {
        return textBudgetDp(screenWidthDp, fontScale) >= STATS_4_COLUMNS_DP ? 4 : 2;
    }

    /** Rangée d'actions rapides (Dégâts, Soins, PV temp., Effets) : 4 ou 2 colonnes. */
    static int quickActionColumns(int screenWidthDp, float fontScale) {
        return textBudgetDp(screenWidthDp, fontScale) >= ACTIONS_4_COLUMNS_DP ? 4 : 2;
    }

    /** Deux cartes côte à côte (dés de vie / jets contre la mort) ou empilées. */
    static boolean sideBySide(int screenWidthDp, float fontScale) {
        return textBudgetDp(screenWidthDp, fontScale) >= SIDE_BY_SIDE_DP;
    }

    /** Titre affiché seulement s'il tient sur une ligne à côté des boutons de l'en-tête (sinon logo seul). */
    static boolean showBrandTitle(int screenWidthDp, float fontScale) {
        float scale = Math.max(1f, Math.min(Float.isNaN(fontScale) ? 1f : fontScale, CHROME_FONT_CAP));
        return BRAND_TITLE_DP * scale <= screenWidthDp - HEADER_FIXED_DP;
    }

    /** Écran court (paysage sur téléphone, fenêtre partagée) : navigation sans libellés, en-tête compact. */
    static boolean isShort(int screenHeightDp) {
        return screenHeightDp > 0 && screenHeightDp < SHORT_HEIGHT_DP;
    }

    /** Marge latérale (dp) : 16 dp, ou de quoi centrer une colonne de {@link #MAX_CONTENT_DP} dp. */
    static int sideMarginDp(int screenWidthDp) {
        int base = Parchment.MARGIN_DP;
        if (screenWidthDp <= MAX_CONTENT_DP + 2 * base) return base;
        return (screenWidthDp - MAX_CONTENT_DP) / 2;
    }

    /** Taille de texte (sp) plafonnée à {@link #CHROME_FONT_CAP} × pour la navigation et l'en-tête. Pur. */
    static float cappedSp(float sp, float fontScale) {
        return cappedSp(sp, fontScale, CHROME_FONT_CAP);
    }

    /** Taille (sp) telle que la taille finale ne dépasse pas {@code cap} × la taille nominale. Pur. */
    static float cappedSp(float sp, float fontScale, float cap) {
        if (Float.isNaN(fontScale) || fontScale <= 0f) return sp;
        return fontScale <= cap ? sp : sp * cap / fontScale;
    }

    // --- Aides Android (non pures) ------------------------------------------------------------

    static Configuration config(Context ctx) {
        return ctx.getResources().getConfiguration();
    }

    static int widthDp(Context ctx) {
        return config(ctx).screenWidthDp;
    }

    static float fontScale(Context ctx) {
        return config(ctx).fontScale;
    }

    /** Légende courte en capitales (titre de carte) : taille plafonnée à {@link #CAPTION_FONT_CAP}. */
    static void captionText(TextView tv, float sp) {
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, cappedSp(sp, fontScale(tv.getContext()), CAPTION_FONT_CAP));
    }

    /** Applique une taille plafonnée (libellés d'interface : navigation, titre) en une seule ligne. */
    static void chromeText(TextView tv, float sp) {
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, cappedSp(sp, fontScale(tv.getContext())));
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
    }

    /**
     * Range des vues en grille de {@code columns} colonnes (rangées horizontales à poids égaux).
     * Une dernière rangée incomplète garde des cellules de même largeur.
     */
    static LinearLayout grid(Context ctx, List<? extends View> items, int columns, int gapDp) {
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        int cols = Math.max(1, columns);
        int gap = R20UiFactory.dp(ctx, gapDp);
        LinearLayout row = null;
        for (int i = 0; i < items.size(); i++) {
            if (i % cols == 0) {
                row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) rlp.topMargin = gap;
                col.addView(row, rlp);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i % cols > 0) lp.leftMargin = gap;
            row.addView(items.get(i), lp);
        }
        int rest = items.size() % cols;
        if (rest != 0 && row != null) {
            for (int i = rest; i < cols; i++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 0, 1f);
                lp.leftMargin = gap;
                row.addView(new View(ctx), lp);
            }
        }
        return col;
    }
}
