package com.roll20app.vttvault;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collection;
import java.util.EnumMap;
import java.util.Map;

/**
 * Options d'affichage activables / désactivables (anti-surcharge). Valeurs par défaut choisies
 * pour une fiche épurée : les malus ne s'empilent pas sur la fiche (badge compact + panneau dédié).
 * La partie logique ({@link #effectsBadge}, état en mémoire) est pure et testable en JVM.
 */
public final class UiOptions {

    public enum Flag {
        EFFECTS_PANEL("Badge « Effets & Malus » dans l'onglet Combat", true),
        CONDITIONS_TAB("Onglet « Conditions » dédié (barre du bas)", true),
        HEADER_EFFECTS_BADGE("Badge malus dans l'en-tête (masqué sans malus actif)", true),
        CONDITIONS_ON_SHEET("Afficher la liste des malus sur la fiche", false),
        ADVANCED_DAMAGE("Calculateur dégâts / résistances avancé", true),
        INITIATIVE("Tracker d'initiative", true),
        DETAILED_PURSE("Bourse multi-devises détaillée (PC / PA / PE / PO / PP)", true),
        TECH_BADGES("Badges techniques (Rituel / Concentration / Source / Composantes)", true),
        QUICK_VIEW("Mode Table / Lecture rapide", true),
        HEADER_ACTIONS("Barre de raccourcis en haut (repos, initiative, carnet…)", false),
        COLLAPSE_LONG_LISTS("Replier les longues listes (inventaire, sorts)", true),
        IDENTITY_ON_ALL_TABS("Bloc d'identité (nom, classe, XP) sur tous les onglets", false);

        public final String label;
        public final boolean defaultValue;

        Flag(String label, boolean defaultValue) {
            this.label = label;
            this.defaultValue = defaultValue;
        }

        String prefKey() {
            return "ui_opt_" + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final String PREFS_NAME = "vtt_vault_native_prefs";

    private final Map<Flag, Boolean> values = new EnumMap<>(Flag.class);

    public UiOptions() {
        for (Flag f : Flag.values()) values.put(f, f.defaultValue);
    }

    public boolean isEnabled(Flag f) {
        Boolean v = values.get(f);
        return v != null ? v : f.defaultValue;
    }

    public void set(Flag f, boolean enabled) {
        values.put(f, enabled);
    }

    public static UiOptions load(Context ctx) {
        UiOptions o = new UiOptions();
        if (ctx == null) return o;
        SharedPreferences p = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        for (Flag f : Flag.values()) o.values.put(f, p.getBoolean(f.prefKey(), f.defaultValue));
        return o;
    }

    public void save(Context ctx) {
        if (ctx == null) return;
        SharedPreferences.Editor e = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit();
        for (Flag f : Flag.values()) e.putBoolean(f.prefKey(), isEnabled(f));
        e.apply();
    }

    /**
     * Texte du badge compact d'en-tête : « ⚠️ 2 malus • 🧠 Concentration », ou "" si rien n'est
     * actif (le badge est alors masqué).
     */
    public static String effectsBadge(Collection<String> conditions, String concentration) {
        int n = 0;
        if (conditions != null) for (String c : conditions) if (c != null && !c.trim().isEmpty()) n++;
        boolean conc = concentration != null && !concentration.trim().isEmpty();
        StringBuilder sb = new StringBuilder();
        if (n > 0) sb.append("⚠️ ").append(n).append(n > 1 ? " malus" : " malus");
        if (conc) sb.append(sb.length() > 0 ? " • " : "").append("🧠 Concentration");
        return sb.toString();
    }
}
