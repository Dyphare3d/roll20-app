package com.roll20app.vttvault;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lancement de sorts : choix d'emplacement (standard ou pacte), surclassement, rituels et
 * composantes V/S/M. Pur Java, testable en JVM.
 */
public final class SpellCasting {

    private SpellCasting() {}

    /** Une option de lancement : emplacement standard de niveau {@code level} ou magie de pacte. */
    public static final class SlotOption {
        public final int level;
        public final boolean pact;
        public final int remaining;
        public final int max;

        SlotOption(int level, boolean pact, int remaining, int max) {
            this.level = level;
            this.pact = pact;
            this.remaining = remaining;
            this.max = max;
        }

        public String label() {
            return (pact ? "Magie de pacte niv. " : "Emplacement niv. ") + level + " (" + remaining + "/" + max + ")";
        }
    }

    /**
     * Options pour un sort de niveau {@code spellLevel} (≥ 1) : chaque niveau standard ≥ niveau du
     * sort avec au moins un emplacement maximum, puis la magie de pacte si son niveau suffit.
     * Le niveau de pacte est fixe : un emplacement de pacte lance toujours au niveau du pacte.
     */
    public static List<SlotOption> slotOptions(CharacterSheet s, int spellLevel) {
        List<SlotOption> out = new ArrayList<>();
        if (s == null || spellLevel < 1) return out;
        for (int lvl = Math.min(9, spellLevel); lvl <= 9; lvl++) {
            int max = s.spellSlotsMax[lvl - 1];
            if (max <= 0) continue;
            out.add(new SlotOption(lvl, false, Math.max(0, max - s.spellSlotsUsed[lvl - 1]), max));
        }
        if (s.pactSlotsMax > 0 && s.pactSlotLevel >= spellLevel) {
            out.add(new SlotOption(s.pactSlotLevel, true, Math.max(0, s.pactSlotsMax - s.pactSlotsUsed), s.pactSlotsMax));
        }
        return out;
    }

    /** Index de la première option disposant encore d'un emplacement (0 si aucune). */
    public static int firstAvailable(List<SlotOption> options) {
        for (int i = 0; i < options.size(); i++) if (options.get(i).remaining > 0) return i;
        return 0;
    }

    /**
     * Dépense un emplacement. Standard : {@code slotLevel} doit être ≥ niveau du sort et disposer
     * d'un emplacement libre ({@code spellSlotsUsed} incrémenté). Pacte : {@code pactSlotLevel}
     * doit être ≥ niveau du sort ({@code pactSlotsUsed} incrémenté), le sort est lancé au niveau du pacte.
     * @return niveau effectif de lancement, ou -1 si impossible (rien n'est modifié)
     */
    public static int consumeSpellSlot(CharacterSheet s, int spellLevel, int slotLevel, boolean pact) {
        if (s == null || spellLevel < 1 || spellLevel > 9) return -1;
        if (pact) {
            if (s.pactSlotsMax <= 0 || s.pactSlotLevel < spellLevel || s.pactSlotsUsed >= s.pactSlotsMax) return -1;
            s.pactSlotsUsed++;
            return s.pactSlotLevel;
        }
        if (slotLevel < spellLevel || slotLevel > 9) return -1;
        int i = slotLevel - 1;
        if (s.spellSlotsUsed[i] >= s.spellSlotsMax[i]) return -1;
        s.spellSlotsUsed[i]++;
        return slotLevel;
    }

    // --- Rituels --------------------------------------------------------------------------

    public static final String RITUAL_RULE = "Rituel : lancé sans dépenser d'emplacement, il prend 10 minutes de plus "
            + "que son temps d'incantation normal. Il ne peut pas être surclassé. Le sort doit être préparé "
            + "(Clerc, Druide…) ; le Magicien peut lancer tout rituel de son grimoire, le Barde / l'Occultiste "
            + "(Livre des ombres) selon leurs capacités.";

    /** Sorts rituels de la fiche (niveau ≥ 1), triés par niveau puis nom. */
    public static List<CharacterSheet.SpellItem> ritualSpells(CharacterSheet s) {
        List<CharacterSheet.SpellItem> out = new ArrayList<>();
        if (s == null) return out;
        for (CharacterSheet.SpellItem sp : s.spells) {
            if (sp != null && sp.level >= 1 && sp.isRitual()) out.add(sp);
        }
        java.util.Collections.sort(out, (a, b) -> a.level != b.level ? Integer.compare(a.level, b.level)
                : TextNormalizer.fold(a.name).compareTo(TextNormalizer.fold(b.name)));
        return out;
    }

    /** Lançable en rituel maintenant ? (Magicien : grimoire suffit ; sinon le sort doit être utilisable.) */
    public static boolean canCastAsRitual(CharacterSheet s, CharacterSheet.SpellItem sp) {
        if (s == null || sp == null || sp.level < 1 || !sp.isRitual()) return false;
        return s.hasClass("Magicien") || s.isSpellUsable(sp);
    }

    // --- Composantes ----------------------------------------------------------------------

    public static final class Components {
        public boolean verbal;
        public boolean somatic;
        public boolean material;
        public String materialText = "";
        /** Coût en PO de la composante matérielle (0 = aucun coût indiqué). */
        public int costGp;
        public boolean consumed;

        public boolean isEmpty() {
            return !verbal && !somatic && !material;
        }

        /** « V, S, M » (vide si aucune composante connue). */
        public String code() {
            StringBuilder sb = new StringBuilder();
            if (verbal) sb.append("V");
            if (somatic) sb.append(sb.length() > 0 ? ", " : "").append("S");
            if (material) sb.append(sb.length() > 0 ? ", " : "").append("M");
            return sb.toString();
        }

        /** Badge court : « V, S, M 💎100 po (consommée) ». */
        public String badge() {
            String c = code();
            if (costGp > 0) c += " 💎" + costGp + " po" + (consumed ? " (consommée)" : "");
            else if (consumed) c += " (consommée)";
            return c;
        }

        /** Infobulle détaillée. */
        public String tooltip() {
            StringBuilder sb = new StringBuilder();
            sb.append(verbal ? "V : composante verbale (impossible si réduit au silence / bâillonné).\n" : "");
            sb.append(somatic ? "S : composante somatique (une main libre).\n" : "");
            if (material) {
                sb.append("M : ").append(materialText.isEmpty() ? "composante matérielle" : materialText).append('\n');
                if (costGp > 0) {
                    sb.append("Coût : ").append(costGp).append(" po — une sacoche ou un focaliseur ne remplace PAS une composante à coût.\n");
                } else {
                    sb.append("Sans coût : remplaçable par une sacoche à composantes ou un focaliseur.\n");
                }
                if (consumed) sb.append("⚠️ Composante consommée par le sort : à racheter après chaque lancement.\n");
            }
            return sb.toString().trim();
        }
    }

    private static final Pattern COMPONENT_LINE = Pattern.compile(
            "(?i:composantes?|components?)\\s*:?\\s*((?:[VSM]\\s*[,/]?\\s*)+)(\\([^)]*\\))?");
    private static final Pattern COST = Pattern.compile(
            "(?i)(\\d[\\d  .,]*)\\s*(?:po\\b|gp\\b|pi[eè]ces? d['’]or|gold)");

    /** Lit les composantes dans un texte libre (« Composantes : V, S, M (diamant de 300 po, consommé) »). */
    public static Components parseComponents(String text) {
        Components c = new Components();
        if (text == null || text.isEmpty()) return c;
        Matcher m = COMPONENT_LINE.matcher(text);
        if (!m.find()) return c;
        String codes = m.group(1).toUpperCase(Locale.ROOT);
        c.verbal = codes.contains("V");
        c.somatic = codes.contains("S");
        c.material = codes.contains("M");
        String paren = m.group(2);
        if (c.material && paren != null) {
            c.materialText = paren.substring(1, paren.length() - 1).trim();
            applyMaterialDetails(c, c.materialText);
        }
        return c;
    }

    static void applyMaterialDetails(Components c, String material) {
        Matcher cm = COST.matcher(material != null ? material : "");
        if (cm.find()) {
            String digits = cm.group(1).replaceAll("[^0-9]", "");
            try {
                c.costGp = digits.isEmpty() ? 0 : Integer.parseInt(digits);
            } catch (NumberFormatException e) {
                c.costGp = 0;
            }
        }
        String f = TextNormalizer.fold(material != null ? material : "");
        c.consumed = f.contains("consomm") || f.contains("consume") || f.contains("detrui");
    }

    /** Composantes d'un sort de la fiche : champs explicites s'ils existent, sinon lecture des notes. */
    public static Components componentsOf(CharacterSheet.SpellItem sp) {
        if (sp == null) return new Components();
        if (sp.components != null && !sp.components.trim().isEmpty()) {
            Components c = new Components();
            String up = sp.components.toUpperCase(Locale.ROOT);
            c.verbal = up.contains("V");
            c.somatic = up.contains("S");
            c.material = up.contains("M");
            c.materialText = sp.materialText != null ? sp.materialText : "";
            c.costGp = Math.max(0, sp.materialCostGp);
            c.consumed = sp.materialConsumed;
            if (c.costGp == 0 && !c.consumed && !c.materialText.isEmpty()) applyMaterialDetails(c, c.materialText);
            return c;
        }
        return parseComponents((sp.school != null ? sp.school : "") + "\n" + (sp.notes != null ? sp.notes : ""));
    }

    // --- Surclassement --------------------------------------------------------------------

    private static final Pattern HIGHER = Pattern.compile(
            "(?is)(?:aux niveaux sup[ée]rieurs|at higher levels|niveau sup[ée]rieur|emplacement de niveau sup[ée]rieur)\\s*[.:]?\\s*(.{0,400})");

    /** Texte « Aux niveaux supérieurs » des notes (tronqué), ou "". */
    public static String higherLevelText(CharacterSheet.SpellItem sp) {
        if (sp == null) return "";
        if (sp.higherLevels != null && !sp.higherLevels.trim().isEmpty()) return sp.higherLevels.trim();
        String notes = sp.notes != null ? sp.notes : "";
        Matcher m = HIGHER.matcher(notes);
        if (!m.find()) return "";
        String t = m.group(1).trim();
        int cut = t.indexOf("\n\n");
        if (cut > 0) t = t.substring(0, cut);
        return t.length() > 300 ? t.substring(0, 300) + "…" : t;
    }

    /** Rappel de l'effet du surclassement pour un lancement au niveau {@code slotLevel}. */
    public static String upcastReminder(CharacterSheet.SpellItem sp, int slotLevel, int characterLevel) {
        if (sp == null || sp.level < 1 || slotLevel <= sp.level) return "";
        StringBuilder sb = new StringBuilder("Surclassé de +" + (slotLevel - sp.level) + " niveau(x).");
        String txt = higherLevelText(sp);
        String all = (sp.school != null ? sp.school : "") + " " + (sp.notes != null ? sp.notes : "");
        RulesEngine.DiceSpec base = RulesEngine.parseFirstDice(all);
        if (base != null) {
            RulesEngine.DiceSpec scaled = RulesEngine.scaleSpellDice(base, sp.level, slotLevel, characterLevel);
            sb.append(" Dés : ").append(base).append(" → ").append(scaled).append(" (estimation +1 dé / niveau).");
        }
        if (!txt.isEmpty()) sb.append("\nAux niveaux supérieurs : ").append(txt);
        return sb.toString();
    }
}
