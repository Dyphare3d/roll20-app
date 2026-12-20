package com.roll20app.vttvault;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Normalisation de texte partagée (clés canoniques, déduplication local / Open5e / PDF / homebrew,
 * recherche) : minuscules {@link Locale#ROOT}, sans diacritiques, ligatures dépliées, apostrophes
 * typographiques unifiées, espaces fusionnés, plus des alias FR/EN pour les écoles de magie et les
 * classes. Sans état mutable : utilisable depuis n'importe quel thread.
 */
public final class TextNormalizer {

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    /** {libellé canonique (FR), alias…} — écoles de magie. */
    static final String[][] SCHOOL_ALIASES = {
            {"Abjuration", "abjuration"},
            {"Divination", "divination"},
            {"Enchantement", "enchantement", "enchantment"},
            {"Évocation", "evocation"},
            {"Illusion", "illusion"},
            {"Invocation", "invocation", "conjuration"},
            {"Nécromancie", "necromancie", "necromancy"},
            {"Transmutation", "transmutation"}
    };

    /** {nom canonique (FR), alias…} — classes du Manuel des joueurs + Artificier. */
    static final String[][] CLASS_ALIASES = {
            {"Barbare", "barbarian"}, {"Barde", "bard"}, {"Clerc", "cleric", "pretre"}, {"Druide", "druid"},
            {"Ensorceleur", "sorcerer"}, {"Guerrier", "fighter"}, {"Magicien", "wizard", "mage"}, {"Moine", "monk"},
            {"Occultiste", "warlock", "sorcier"}, {"Paladin", "paladin"}, {"Rôdeur", "ranger", "rodeur"},
            {"Roublard", "rogue"}, {"Artificier", "artificer"}
    };

    private static final Map<String, String> SCHOOL_INDEX = buildIndex(SCHOOL_ALIASES);
    private static final Map<String, String> CLASS_INDEX = buildIndex(CLASS_ALIASES);

    private TextNormalizer() {}

    private static Map<String, String> buildIndex(String[][] table) {
        Map<String, String> m = new HashMap<>();
        for (String[] row : table) {
            for (String alias : row) m.put(fold(alias), row[0]);
        }
        return m;
    }

    /** Minuscules sans accents (« Évocation » = « evocation »), sans fusion d'espaces. */
    public static String fold(String s) {
        if (s == null || s.isEmpty()) return "";
        boolean ascii = true;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) > 0x7E) { ascii = false; break; }
        }
        if (ascii) return s.toLowerCase(Locale.ROOT); // chemin rapide (cas le plus fréquent)
        String n = s.replace('\u2019', '\'').replace('\u2018', '\'').replace('\u02BC', '\'')
                .replace("œ", "oe").replace("Œ", "OE").replace("æ", "ae").replace("Æ", "AE")
                .replace('\u00A0', ' ').replace('\u202F', ' ');
        n = MARKS.matcher(Normalizer.normalize(n, Normalizer.Form.NFD)).replaceAll("");
        return n.toLowerCase(Locale.ROOT);
    }

    /** {@link #fold} + espaces fusionnés et rognés : forme de comparaison / clé. */
    public static String normalize(String s) {
        String f = fold(s);
        if (f.isEmpty()) return f;
        return SPACES.matcher(f).replaceAll(" ").trim();
    }

    /** Libellé français canonique d'une école (« Necromancy » → « Nécromancie »), ou le texte rogné. */
    public static String canonicalSchool(String s) {
        String hit = SCHOOL_INDEX.get(normalize(s));
        return hit != null ? hit : (s == null ? "" : s.trim());
    }

    /** Nom français canonique d'une classe (« Wizard » → « Magicien »), ou null si inconnue. */
    public static String canonicalClassOrNull(String s) {
        return CLASS_INDEX.get(normalize(s));
    }

    /**
     * Forme normalisée d'un nom pour une clé canonique. Pour les classes, les alias FR/EN sont
     * ramenés au nom français (« Fighter » = « Guerrier »), y compris la partie parente d'une
     * sous-classe « Classe — Sous-classe ».
     */
    public static String keyName(boolean isClassCategory, String name) {
        String n = normalize(name);
        if (!isClassCategory || n.isEmpty()) return n;
        int sep = n.indexOf(" — ");
        String parent = sep >= 0 ? n.substring(0, sep) : n;
        String canon = CLASS_INDEX.get(parent);
        if (canon == null) return n;
        String folded = normalize(canon);
        return sep >= 0 ? folded + n.substring(sep) : folded;
    }
}
