package com.roll20app.vttvault;

import java.util.ArrayList;
import java.util.List;

/**
 * Résumé Markdown d'une fiche, lisible dans Discord (partage rapide au MJ).
 * Sans dépendance Android : testable en JVM.
 */
public final class SheetMarkdownExporter {

    private static final String[] ABILITY_SHORT = {"FOR", "DEX", "CON", "INT", "SAG", "CHA"};

    private SheetMarkdownExporter() {}

    private static String safe(String s) {
        if (s == null) return "";
        // Neutralise les caractères de mise en forme Discord pour ne pas casser le rendu.
        return s.trim().replace("*", "\\*").replace("_", "\\_").replace("`", "'");
    }

    public static String toMarkdown(CharacterSheet c) {
        if (c == null) return "";
        int lvl = c.getTotalLevel();
        int prof = CharacterSheet.getProficiencyBonus(lvl);
        StringBuilder sb = new StringBuilder();
        sb.append("## ").append(safe(c.name)).append('\n');
        List<String> head = new ArrayList<>();
        if (c.race != null && !c.race.trim().isEmpty()) head.add(safe(c.race));
        head.add(safe(c.clazz) + " (niv. " + lvl + ")");
        if (c.background != null && !c.background.trim().isEmpty()) head.add(safe(c.background));
        sb.append("*").append(String.join(" • ", head)).append("*\n\n");

        sb.append("**PV** ").append(c.hpCurrent).append('/').append(c.hpMax);
        if (c.hpTemp > 0) sb.append(" (+").append(c.hpTemp).append(" temp.)");
        sb.append(" • **CA** ").append(c.ac)
                .append(" • **Vitesse** ").append(safe(c.speed))
                .append(" • **Maîtrise** ").append(CharacterSheet.formatSigned(prof)).append('\n');
        sb.append("**Dés de vie** ").append(c.getAvailableHitDice()).append('/').append(c.getTotalHitDice())
                .append(" (").append(safe(c.hitDiceTotal)).append(")\n\n");

        List<String> abilities = new ArrayList<>();
        for (int i = 0; i < CharacterSheet.ABILITY_KEYS.length && i < ABILITY_SHORT.length; i++) {
            int score = c.getAbility(CharacterSheet.ABILITY_KEYS[i]);
            abilities.add(ABILITY_SHORT[i] + " " + score + " (" + CharacterSheet.formatSigned(CharacterSheet.getAbilityMod(score)) + ")");
        }
        sb.append("`").append(String.join(" | ", abilities)).append("`\n");

        if (c.concentrationSpell != null && !c.concentrationSpell.trim().isEmpty()) {
            sb.append("\n🧠 **Concentration** : ").append(safe(c.concentrationSpell)).append('\n');
        }
        if (!c.conditions.isEmpty()) {
            List<String> labels = new ArrayList<>();
            for (String k : c.conditions) {
                RulesEngine.Condition cond = RulesEngine.Condition.fromKey(k);
                labels.add(cond != null ? cond.label : safe(k));
            }
            sb.append("⚠️ **Conditions** : ").append(String.join(", ", labels)).append('\n');
        }

        boolean hasAbility = c.spellAbility != null && !"none".equals(c.spellAbility);
        if (hasAbility) {
            int mod = CharacterSheet.getAbilityMod(c.getAbility(c.spellAbility));
            sb.append("\n**Incantation** : DD ").append(8 + prof + mod)
                    .append(" • attaque ").append(CharacterSheet.formatSigned(prof + mod)).append('\n');
        }
        {
            List<String> slots = new ArrayList<>();
            for (int i = 0; i < 9; i++) {
                if (c.spellSlotsMax[i] > 0) {
                    slots.add("N" + (i + 1) + " " + Math.max(0, c.spellSlotsMax[i] - c.spellSlotsUsed[i]) + "/" + c.spellSlotsMax[i]);
                }
            }
            if (c.pactSlotsMax > 0) {
                slots.add("Pacte N" + c.pactSlotLevel + " " + Math.max(0, c.pactSlotsMax - c.pactSlotsUsed) + "/" + c.pactSlotsMax);
            }
            if (!slots.isEmpty()) sb.append("Emplacements restants : ").append(String.join(" • ", slots)).append('\n');
        }

        if (!c.attacks.isEmpty()) {
            sb.append("\n**Attaques**\n");
            for (CharacterSheet.AttackItem a : c.attacks) {
                if (a == null || a.name == null || a.name.trim().isEmpty()) continue;
                sb.append("- ").append(safe(a.name)).append(" ").append(safe(a.bonus))
                        .append(" — ").append(safe(a.damage)).append('\n');
            }
        }

        if (!c.spells.isEmpty()) {
            int prepLimit = c.getPreparedSpellLimit();
            sb.append("\n**Sorts**");
            if (prepLimit >= 0) {
                sb.append(" — préparés ").append(c.countPreparedAgainstLimit()).append(" / ").append(prepLimit);
            }
            sb.append(" _(★ toujours préparé, ✓ préparé, ○ non préparé, R rituel, C concentration)_\n");
            for (int lvlSpell = 0; lvlSpell <= 9; lvlSpell++) {
                List<String> names = new ArrayList<>();
                for (CharacterSheet.SpellItem sp : c.spells) {
                    if (sp != null && sp.level == lvlSpell && sp.name != null && !sp.name.trim().isEmpty()) {
                        // ★ toujours préparé, ✓ préparé, ○ non préparé (tours de magie : sans marqueur)
                        String mark = "";
                        if (sp.alwaysPrepared) mark = "★ ";
                        else if (lvlSpell > 0 && prepLimit >= 0) mark = sp.prepared ? "✓ " : "○ ";
                        String tags = (sp.isRitual() ? " (R)" : "") + (sp.isConcentration() ? " (C)" : "");
                        names.add(mark + safe(sp.name) + tags);
                    }
                }
                if (!names.isEmpty()) {
                    sb.append("- ").append(lvlSpell == 0 ? "Tours" : "Niv. " + lvlSpell).append(" : ")
                            .append(String.join(", ", names)).append('\n');
                }
            }
        }

        List<String> res = new ArrayList<>();
        for (CharacterSheet.ResourcePool p : c.resources) {
            if (p == null || p.label == null || p.label.trim().isEmpty()) continue;
            res.add(safe(p.label) + " " + p.current + "/" + p.max + " (" + CharacterSheet.ResourcePool.resetLabel(p.resetOn) + ")");
        }
        if (!res.isEmpty()) sb.append("\n**Ressources** : ").append(String.join(", ", res)).append('\n');

        List<String> feats = new ArrayList<>();
        for (CharacterSheet.FeatureItem f : c.features) {
            if (f == null || f.name == null || f.name.trim().isEmpty()) continue;
            String uses = f.usesMax > 0 ? " (" + f.usesCurrent + "/" + f.usesMax + ")" : "";
            feats.add(safe(f.name) + uses);
        }
        if (!feats.isEmpty()) sb.append("\n**Capacités** : ").append(String.join(", ", feats)).append('\n');

        sb.append("\n_Exporté depuis D&D Sheet_");
        return sb.toString();
    }
}
