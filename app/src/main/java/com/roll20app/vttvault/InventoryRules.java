package com.roll20app.vttvault;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Règles d'inventaire 5e : reconnaissance des armures SRD, calcul de la CA, harmonisation
 * (3 objets maximum), recherche et tri de l'équipement. Pur Java, testable en JVM.
 */
public final class InventoryRules {

    private InventoryRules() {}

    public static final int MAX_ATTUNED = 3;

    public static final String ARMOR_NONE = "";
    public static final String ARMOR_LIGHT = "light";
    public static final String ARMOR_MEDIUM = "medium";
    public static final String ARMOR_HEAVY = "heavy";
    public static final String ARMOR_SHIELD = "shield";

    /** Armures SRD : {nom replié (fragment), type, CA de base}. Ordre : fragments les plus précis d'abord. */
    private static final Object[][] ARMOR_TABLE = {
            {"cuir cloute", ARMOR_LIGHT, 12}, {"studded leather", ARMOR_LIGHT, 12},
            {"matelassee", ARMOR_LIGHT, 11}, {"padded", ARMOR_LIGHT, 11},
            {"armure de cuir", ARMOR_LIGHT, 11}, {"leather armor", ARMOR_LIGHT, 11},
            {"chemise de mailles", ARMOR_MEDIUM, 13}, {"chain shirt", ARMOR_MEDIUM, 13},
            {"armure de peau", ARMOR_MEDIUM, 12}, {"hide", ARMOR_MEDIUM, 12},
            {"ecailles", ARMOR_MEDIUM, 14}, {"scale mail", ARMOR_MEDIUM, 14},
            {"cuirasse", ARMOR_MEDIUM, 14}, {"breastplate", ARMOR_MEDIUM, 14},
            {"demi-plate", ARMOR_MEDIUM, 15}, {"half plate", ARMOR_MEDIUM, 15},
            {"broigne", ARMOR_HEAVY, 14}, {"ring mail", ARMOR_HEAVY, 14},
            {"cotte de mailles", ARMOR_HEAVY, 16}, {"chain mail", ARMOR_HEAVY, 16},
            {"clibanion", ARMOR_HEAVY, 17}, {"splint", ARMOR_HEAVY, 17},
            {"harnois", ARMOR_HEAVY, 18}, {"plate", ARMOR_HEAVY, 18},
            {"bouclier", ARMOR_SHIELD, 2}, {"shield", ARMOR_SHIELD, 2},
    };

    private static final Pattern MAGIC_BONUS = Pattern.compile("\\+\\s*([1-3])\\b");

    /** Type et CA de base reconnus depuis le nom ({"", 0} si l'objet n'est pas une armure SRD). */
    public static Object[] detectArmor(String name) {
        String f = TextNormalizer.fold(name != null ? name : "");
        for (Object[] row : ARMOR_TABLE) {
            if (f.contains((String) row[0])) return new Object[]{row[1], row[2]};
        }
        return new Object[]{ARMOR_NONE, 0};
    }

    /** Bonus magique « +1 / +2 / +3 » lu dans le nom (0 sinon). */
    public static int detectMagicBonus(String name) {
        if (name == null) return 0;
        Matcher m = MAGIC_BONUS.matcher(name);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    private static final Pattern WEIGHT = Pattern.compile(
            "(?i)(?:poids|weight)\\s*:?\\s*(\\d+(?:[.,]\\d+)?)\\s*(lb|lbs|livres?|kg)");

    /** Poids unitaire (lb) lu dans un texte (« Poids : 20 lb », « Weight: 3 kg »), 0 sinon. */
    public static double detectWeight(String text) {
        if (text == null) return 0;
        Matcher m = WEIGHT.matcher(text);
        if (!m.find()) return 0;
        try {
            double v = Double.parseDouble(m.group(1).replace(',', '.'));
            return m.group(2).equalsIgnoreCase("kg") ? v / CoinPurse.KG_PER_POUND : v;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Complète type / CA / bonus d'un objet à partir de son nom si ces champs sont vides. */
    public static void autoFill(CharacterSheet.EquipmentItem it) {
        if (it == null) return;
        if (it.armorType == null || it.armorType.isEmpty()) {
            Object[] d = detectArmor(it.name);
            it.armorType = (String) d[0];
            if (it.acBase <= 0) it.acBase = (Integer) d[1];
        }
        if (it.acBonus == 0 && !it.armorType.isEmpty()) it.acBonus = detectMagicBonus(it.name);
        if ((it.category == null || it.category.isEmpty()) && !it.armorType.isEmpty()) {
            it.category = ARMOR_SHIELD.equals(it.armorType) ? "Bouclier" : "Armure";
        }
    }

    /** Type d'armure effectif : champ explicite, sinon détecté depuis le nom (sans modifier l'objet). */
    public static String effectiveArmorType(CharacterSheet.EquipmentItem it) {
        if (it == null) return ARMOR_NONE;
        if (it.armorType != null && !it.armorType.isEmpty()) return it.armorType;
        return (String) detectArmor(it.name)[0];
    }

    /** CA de base effective (détectée si non renseignée). */
    public static int effectiveAcBase(CharacterSheet.EquipmentItem it) {
        if (it == null) return 0;
        if (it.acBase > 0) return it.acBase;
        return (Integer) detectArmor(it.name)[1];
    }

    /** Bonus magique effectif (« +1 » lu dans le nom d'une armure si non renseigné). */
    public static int effectiveAcBonus(CharacterSheet.EquipmentItem it) {
        if (it == null) return 0;
        if (it.acBonus != 0) return it.acBonus;
        return effectiveArmorType(it).isEmpty() ? 0 : detectMagicBonus(it.name);
    }

    public static int countAttuned(List<CharacterSheet.EquipmentItem> items) {
        int n = 0;
        if (items != null) for (CharacterSheet.EquipmentItem it : items) if (it != null && it.attuned) n++;
        return n;
    }

    /**
     * Harmonise (ou désharmonise) un objet en respectant la limite de {@value #MAX_ATTUNED}.
     * @return faux si la limite est atteinte (l'objet reste non harmonisé)
     */
    public static boolean setAttuned(List<CharacterSheet.EquipmentItem> items, CharacterSheet.EquipmentItem it, boolean attuned) {
        if (it == null) return false;
        if (!attuned) {
            it.attuned = false;
            return true;
        }
        if (it.attuned) return true;
        if (countAttuned(items) >= MAX_ATTUNED) return false;
        it.attuned = true;
        return true;
    }

    /** Détail du calcul de CA. */
    public static final class ArmorClassResult {
        public int total;
        public String formula = "";
        public boolean stealthDisadvantage;
        public CharacterSheet.EquipmentItem armor;
        public CharacterSheet.EquipmentItem shield;
    }

    private static boolean subclassFolded(CharacterSheet s, String fragment) {
        for (CharacterSheet.ClassLevelEntry e : s.classLevels) {
            if (e != null && e.subclassName != null && TextNormalizer.fold(e.subclassName).contains(fragment)) return true;
        }
        return s.subclass != null && TextNormalizer.fold(s.subclass).contains(fragment);
    }

    /**
     * CA calculée depuis l'équipement équipé :
     * légère = base + DEX ; intermédiaire = base + DEX (max +2) ; lourde = base ;
     * sans armure = 10 + DEX (Barbare : + CON ; Moine sans bouclier : + SAG ; Lignée draconique : 13 + DEX) ;
     * bouclier +2 ; bonus magiques des objets équipés (et des objets non-armure équipés à bonus de CA,
     * ex. Anneau de protection, s'ils demandent une harmonisation : seulement si harmonisés).
     */
    public static ArmorClassResult computeArmorClass(CharacterSheet s) {
        ArmorClassResult r = new ArmorClassResult();
        int dex = CharacterSheet.getAbilityMod(s.getAbility("dex"));
        List<String> parts = new ArrayList<>();
        int extra = 0;
        for (CharacterSheet.EquipmentItem it : s.equipment) {
            if (it == null || !it.equipped) continue;
            if (it.requiresAttunement && !it.attuned) continue;
            String type = effectiveArmorType(it);
            if (ARMOR_SHIELD.equals(type)) {
                if (r.shield == null) r.shield = it;
            } else if (!type.isEmpty()) {
                if (r.armor == null || effectiveAcBase(it) + effectiveAcBonus(it) > effectiveAcBase(r.armor) + effectiveAcBonus(r.armor)) r.armor = it;
            } else if (it.acBonus != 0) {
                extra += it.acBonus;
                parts.add(it.name + " " + CharacterSheet.formatSigned(it.acBonus));
            }
        }
        int base;
        if (r.armor != null) {
            String t = effectiveArmorType(r.armor);
            int a = effectiveAcBase(r.armor) + effectiveAcBonus(r.armor);
            if (ARMOR_LIGHT.equals(t)) {
                base = a + dex;
                parts.add(0, r.armor.name + " " + a + " + DEX " + CharacterSheet.formatSigned(dex));
            } else if (ARMOR_MEDIUM.equals(t)) {
                int d = Math.min(2, dex);
                base = a + d;
                parts.add(0, r.armor.name + " " + a + " + DEX " + CharacterSheet.formatSigned(d) + " (max +2)");
            } else {
                base = a;
                parts.add(0, r.armor.name + " " + a);
                r.stealthDisadvantage = true;
            }
        } else if (s.hasClass("Barbare")) {
            int con = CharacterSheet.getAbilityMod(s.getAbility("con"));
            base = 10 + dex + con;
            parts.add(0, "Défense sans armure 10 + DEX " + CharacterSheet.formatSigned(dex) + " + CON " + CharacterSheet.formatSigned(con));
        } else if (s.hasClass("Moine") && r.shield == null) {
            int wis = CharacterSheet.getAbilityMod(s.getAbility("wis"));
            base = 10 + dex + wis;
            parts.add(0, "Défense sans armure 10 + DEX " + CharacterSheet.formatSigned(dex) + " + SAG " + CharacterSheet.formatSigned(wis));
        } else if (s.hasClass("Ensorceleur") && subclassFolded(s, "draconi")) {
            base = 13 + dex;
            parts.add(0, "Résilience draconique 13 + DEX " + CharacterSheet.formatSigned(dex));
        } else {
            base = 10 + dex;
            parts.add(0, "Sans armure 10 + DEX " + CharacterSheet.formatSigned(dex));
        }
        if (r.shield != null) {
            int sh = Math.max(2, effectiveAcBase(r.shield)) + effectiveAcBonus(r.shield);
            base += sh;
            parts.add(r.shield.name + " +" + sh);
        }
        r.total = base + extra;
        StringBuilder f = new StringBuilder();
        for (String p : parts) f.append(f.length() > 0 ? " ; " : "").append(p);
        r.formula = f.toString();
        return r;
    }

    // --- Recherche / tri -------------------------------------------------------------------

    public static final String SORT_NAME = "name";
    public static final String SORT_WEIGHT = "weight";
    public static final String SORT_CATEGORY = "category";

    /** Filtre (insensible aux accents, sur nom et catégorie) puis trie une copie de la liste. */
    public static List<CharacterSheet.EquipmentItem> filterAndSort(List<CharacterSheet.EquipmentItem> items, String query, String sort) {
        List<CharacterSheet.EquipmentItem> out = new ArrayList<>();
        String q = TextNormalizer.normalize(query != null ? query : "");
        if (items != null) {
            for (CharacterSheet.EquipmentItem it : items) {
                if (it == null) continue;
                if (!q.isEmpty()) {
                    String hay = TextNormalizer.normalize((it.name != null ? it.name : "") + " " + (it.category != null ? it.category : ""));
                    if (!hay.contains(q)) continue;
                }
                out.add(it);
            }
        }
        Comparator<CharacterSheet.EquipmentItem> byName = (a, b) ->
                TextNormalizer.fold(a.name != null ? a.name : "").compareTo(TextNormalizer.fold(b.name != null ? b.name : ""));
        if (SORT_WEIGHT.equals(sort)) {
            Collections.sort(out, (a, b) -> {
                int c = Double.compare(b.weight * Math.max(1, b.qty), a.weight * Math.max(1, a.qty));
                return c != 0 ? c : byName.compare(a, b);
            });
        } else if (SORT_CATEGORY.equals(sort)) {
            Collections.sort(out, (a, b) -> {
                String ca = TextNormalizer.fold(a.category != null && !a.category.isEmpty() ? a.category : "~");
                String cb = TextNormalizer.fold(b.category != null && !b.category.isEmpty() ? b.category : "~");
                int c = ca.compareTo(cb);
                return c != 0 ? c : byName.compare(a, b);
            });
        } else if (SORT_NAME.equals(sort)) {
            Collections.sort(out, byName);
        }
        return out;
    }

    /** Poids total de l'équipement (lb), hors pièces. */
    public static double totalWeight(List<CharacterSheet.EquipmentItem> items) {
        double w = 0;
        if (items != null) for (CharacterSheet.EquipmentItem it : items) if (it != null) w += it.weight * Math.max(0, it.qty);
        return w;
    }

    /** Capacité de charge 5e : FOR × 15 lb (taille moyenne). */
    public static int carryCapacity(int strength) {
        return Math.max(0, strength) * 15;
    }

    /** Suffixe d'encombrement : « / 150 lb » ou « / 150 lb ⚠️ surchargé » (pousser/tirer : FOR × 30). Pur, testable. */
    public static String encumbranceSuffix(double carriedLb, int strength) {
        int cap = carryCapacity(strength);
        if (cap <= 0) return "";
        String s = " / " + cap + " lb";
        if (carriedLb > cap) s += carriedLb > cap * 2 ? " ⛔ immobilisé" : " ⚠️ surchargé (vitesse 5 ft)";
        return s;
    }

    public static String formatWeight(double lb) {
        return String.format(Locale.FRANCE, "%.1f lb (%.1f kg)", lb, lb * CoinPurse.KG_PER_POUND);
    }
}
