package com.roll20app.vttvault;

import android.content.Context;

/**
 * Mode de jeu : Standard (fiche complète) ou Combat / HUD minimal (PV et PV temporaires, CA,
 * concentration avec DD du jet de sauvegarde, jets contre la mort, actions clés).
 */
public enum PlayMode {
    STANDARD("📋 Standard — fiche complète"),
    COMBAT_HUD("⚔️ Combat — HUD minimal (PV, CA, concentration, jets contre la mort)");

    public static final String KEY = "play_mode";

    public final String label;

    PlayMode(String label) {
        this.label = label;
    }

    public static PlayMode fromKey(String key) {
        if (key != null) {
            for (PlayMode m : values()) if (m.name().equals(key)) return m;
        }
        return STANDARD;
    }

    public static PlayMode load(Context ctx) {
        if (ctx == null) return STANDARD;
        return fromKey(ctx.getSharedPreferences(UiOptions.PREFS_NAME, Context.MODE_PRIVATE).getString(KEY, null));
    }

    public static void save(Context ctx, PlayMode mode) {
        ctx.getSharedPreferences(UiOptions.PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString(KEY, (mode != null ? mode : STANDARD).name()).apply();
    }
}
