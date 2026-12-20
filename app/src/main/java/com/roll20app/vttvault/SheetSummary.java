package com.roll20app.vttvault;

import java.util.ArrayList;
import java.util.List;

/**
 * Textes du « Résumé » de la fiche (maquette Parchemin moderne) : logique pure, testable en JVM.
 */
final class SheetSummary {

    private SheetSummary() {
    }

    /** « Demi-Elfe • Clerc • Niv. 6 » (éléments vides ignorés). */
    static String identityLine(CharacterSheet c) {
        List<String> parts = new ArrayList<>();
        if (c.race != null && !c.race.trim().isEmpty()) parts.add(c.race.trim());
        if (c.clazz != null && !c.clazz.trim().isEmpty() && !"Classe".equals(c.clazz.trim())) parts.add(c.clazz.trim());
        parts.add("Niv. " + c.getTotalLevel());
        return String.join(" • ", parts);
    }

    /** « Sous-classe : Domaine de la Vie », ou "" sans sous-classe (la classe est déjà sur la ligne d'identité). */
    static String subclassLine(CharacterSheet c) {
        String sub = c.subclass != null ? c.subclass.trim() : "";
        return sub.isEmpty() ? "" : "Sous-classe : " + sub;
    }

    /** Cases d'emplacements : ☒ utilisé, ☐ disponible (max plafonné à 9 cases). */
    static String slotBoxes(int used, int max) {
        int m = Math.max(0, Math.min(9, max));
        int u = Math.max(0, Math.min(m, used));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < m; i++) {
            if (i > 0) sb.append(' ');
            sb.append(i < u ? '☒' : '☐');
        }
        return sb.toString();
    }

    /**
     * Nouvel état « utilisés » quand on touche la case {@code index} : toucher la dernière case
     * cochée la libère, toucher une case libre coche jusqu'à elle.
     */
    static int toggleSlot(int used, int max, int index) {
        if (index < 0 || index >= max) return used;
        return index < used ? index : index + 1;
    }

    /** « restants » d'une ressource : « 2 / 2 restants ». */
    static String resourceLine(CharacterSheet.ResourcePool r) {
        return r.current + " / " + r.max + " restant" + (r.current > 1 ? "s" : "");
    }

    /** Sous-titre de la carte CA : armure et bouclier équipés, ou formule. */
    static String armorSubtitle(InventoryRules.ArmorClassResult r) {
        if (r == null) return "";
        if (r.armor != null && r.shield != null) return r.armor.name + " + " + r.shield.name;
        if (r.armor != null) return r.armor.name;
        if (r.shield != null) return "Bouclier";
        return "Sans armure";
    }

    /** HUD de combat : « 🧠 Concentration : Bénédiction » ou « Aucune concentration ». */
    static String hudConcentrationLine(String spell) {
        String sp = spell != null ? spell.trim() : "";
        return sp.isEmpty() ? "🧠 Aucune concentration" : "🧠 Concentration : " + sp;
    }

    /**
     * Rappel du DD du jet de sauvegarde de Constitution (5e : 10 ou la moitié des dégâts subis,
     * le plus élevé), calculé automatiquement par le calculateur de dégâts.
     */
    static String concentrationDcHint(boolean concentrating) {
        if (!concentrating) return "Lancer un sort de concentration : il apparaîtra ici.";
        return "Si vous subissez des dégâts : JS de CON DD " + RulesEngine.concentrationDc(0)
                + " (ou ½ dégâts si plus élevé) — calculé automatiquement par « 💥 Dégâts ».";
    }
}
