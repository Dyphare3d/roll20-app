package com.roll20app.vttvault;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.view.View;

/**
 * Profils d'affichage : Standard, Compact, Confort, Contraste élevé. L'échelle de texte est
 * appliquée via {@code attachBaseContext} (changement = {@code recreate()}) ; le contraste élevé
 * ajoute un filtre de couleurs matériel sur la vue racine. Tous les profils imposent une zone
 * tactile minimale de 48 dp aux boutons (recommandation Android / Material).
 */
public enum DisplayProfile {
    STANDARD("Standard", 1.0f, false, 48),
    COMPACT("Compact (texte réduit, zones tactiles 48 dp conservées)", 0.9f, false, 48),
    COMFORT("Confort (texte agrandi)", 1.15f, false, 48),
    HIGH_CONTRAST("Contraste élevé (texte agrandi + contraste renforcé)", 1.15f, true, 48);

    public static final String PREFS_NAME = "vtt_vault_native_prefs";
    public static final String KEY = "display_profile";
    /** Zone tactile minimale (dp) recommandée par Android. */
    public static final int MIN_TOUCH_DP = 48;

    public final String label;
    public final float fontScale;
    public final boolean highContrast;
    public final int minTouchDp;

    DisplayProfile(String label, float fontScale, boolean highContrast, int minTouchDp) {
        this.label = label;
        this.fontScale = fontScale;
        this.highContrast = highContrast;
        this.minTouchDp = minTouchDp;
    }

    public static DisplayProfile fromKey(String key) {
        if (key != null) {
            for (DisplayProfile p : values()) if (p.name().equals(key)) return p;
        }
        return STANDARD;
    }

    public static DisplayProfile load(Context ctx) {
        if (ctx == null) return STANDARD;
        SharedPreferences p = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return fromKey(p.getString(KEY, STANDARD.name()));
    }

    public static void save(Context ctx, DisplayProfile profile) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString(KEY, (profile != null ? profile : STANDARD).name()).apply();
    }

    /** Contexte dont l'échelle de police est multipliée par celle du profil (préférence système conservée). */
    public Context wrap(Context base) {
        if (base == null || fontScale == 1.0f) return base;
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        cfg.fontScale = cfg.fontScale * fontScale;
        return base.createConfigurationContext(cfg);
    }

    /** Applique (ou retire) le filtre de contraste sur la vue racine. */
    public void applyTo(View root) {
        R20UiFactory.minTouchTargetDp = minTouchDp;
        if (root == null) return;
        if (!highContrast) {
            root.setLayerType(View.LAYER_TYPE_NONE, null);
            return;
        }
        Paint paint = new Paint();
        paint.setColorFilter(new ColorMatrixColorFilter(contrastMatrix(1.35f)));
        root.setLayerType(View.LAYER_TYPE_HARDWARE, paint);
    }

    /** Matrice de contraste centrée sur le gris moyen (128). */
    static ColorMatrix contrastMatrix(float c) {
        float t = (1f - c) * 128f;
        return new ColorMatrix(new float[]{
                c, 0, 0, 0, t,
                0, c, 0, 0, t,
                0, 0, c, 0, t,
                0, 0, 0, 1, 0});
    }
}
