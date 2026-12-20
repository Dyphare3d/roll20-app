package com.roll20app.vttvault;

import android.content.Context;
import android.content.res.Configuration;

import androidx.appcompat.app.AppCompatDelegate;

/**
 * Thème visuel : Sombre (« Table sombre », défaut), Clair (« Parchemin moderne ») ou Suivre le
 * système. Appliqué via {@link AppCompatDelegate#setDefaultNightMode(int)} (ressources
 * {@code values-night}) puis {@link Parchment#apply(boolean)} pour l'UI construite en code.
 * La partie {@link #resolveDark(boolean)} / {@link #fromKey(String)} est pure (testable en JVM).
 */
public enum ThemeMode {
    DARK("🌙 Sombre — Table sombre (fort contraste, faible fatigue visuelle)", AppCompatDelegate.MODE_NIGHT_YES),
    LIGHT("☀️ Clair — Parchemin moderne (lisible en plein jour)", AppCompatDelegate.MODE_NIGHT_NO),
    SYSTEM("📱 Suivre le système", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);

    public static final String KEY = "theme_mode";
    /** Défaut recommandé : table sombre. */
    public static final ThemeMode DEFAULT = DARK;

    public final String label;
    public final int nightMode;

    ThemeMode(String label, int nightMode) {
        this.label = label;
        this.nightMode = nightMode;
    }

    /** Palette sombre ? {@code systemNight} = le système est en mode nuit. */
    public boolean resolveDark(boolean systemNight) {
        return this == DARK || (this == SYSTEM && systemNight);
    }

    public static ThemeMode fromKey(String key) {
        if (key != null) {
            for (ThemeMode m : values()) if (m.name().equals(key)) return m;
        }
        return DEFAULT;
    }

    public static ThemeMode load(Context ctx) {
        if (ctx == null) return DEFAULT;
        return fromKey(ctx.getSharedPreferences(UiOptions.PREFS_NAME, Context.MODE_PRIVATE).getString(KEY, null));
    }

    public static void save(Context ctx, ThemeMode mode) {
        ctx.getSharedPreferences(UiOptions.PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString(KEY, (mode != null ? mode : DEFAULT).name()).apply();
    }

    /** Vrai si la configuration (déjà résolue par AppCompat) est en mode nuit. */
    public static boolean isNight(Configuration cfg) {
        return cfg != null && (cfg.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }
}
