package com.roll20app.vttvault;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class CompendiumRepository {

    public enum Category {
        ALL("Tout"),
        SPELLS("Sorts"),
        FEATURES("Capacités"),
        EQUIPMENT("Équipement"),
        CLASSES("Classes"),
        RACES("Races & Historiques");

        public final String label;

        Category(String label) {
            this.label = label;
        }
    }

    /** Provenance d'une entrée, déduite de son id et de ses tags. */
    public enum Origin {
        LOCAL("Local"),
        OPEN5E("Open5e"),
        IMPORTED("Importé (PDF)"),
        HOMEBREW("Homebrew");

        public final String label;

        Origin(String label) {
            this.label = label;
        }
    }

    public static final String TAG_HOMEBREW = "homebrew";
    public static final String HOMEBREW_ID_PREFIX = "hb_";

    /** Écoles de magie : libellé français + mots-clés reconnus (français et anglais, sans accents). */
    public static final String[][] SPELL_SCHOOLS = {
            {"Abjuration", "abjuration"},
            {"Divination", "divination"},
            {"Enchantement", "enchantement", "enchantment"},
            {"Évocation", "evocation"},
            {"Illusion", "illusion"},
            {"Invocation", "invocation", "conjuration"},
            {"Nécromancie", "necromancie", "necromancy"},
            {"Transmutation", "transmutation"}
    };

    private static final Pattern CONCENTRATION_TEXT = Pattern.compile(
            "(concentration\\s*:\\s*(yes|true|oui))|(duree\\s*:\\s*concentration)|(concentration,)|(\\bconcentration\\s+jusqu)");
    private static final Pattern RITUAL_TEXT = Pattern.compile(
            "(ritual\\s*:\\s*(yes|true|oui))|(\\brituel\\b)");

    public static final class Entry {
        public final String id;
        public final Category category;
        public final String name;
        public final String subtitle;
        public final int level;
        public final String summary;
        public final String details;
        public final List<String> tags;

        public Entry(
                String id,
                Category category,
                String name,
                String subtitle,
                int level,
                String summary,
                String details,
                List<String> tags
        ) {
            this.id = id != null ? id : "";
            this.category = category != null ? category : Category.SPELLS;
            this.name = name != null ? name : "";
            this.subtitle = subtitle != null ? subtitle : "";
            this.level = level;
            this.summary = summary != null ? summary : "";
            this.details = details != null ? details : "";
            this.tags = tags != null
                    ? Collections.unmodifiableList(new ArrayList<>(tags))
                    : Collections.emptyList();
        }

        public boolean isAddableSpell() {
            return category == Category.SPELLS;
        }

        public boolean hasTag(String tag) {
            if (tag == null) return false;
            for (String t : tags) if (tag.equalsIgnoreCase(t)) return true;
            return false;
        }

        // Caches paresseux : l'entrée est immuable, ces valeurs ne changent jamais. Une course
        // entre threads ne fait que recalculer la même valeur (références immuables).
        private String searchCache;
        private String schoolCache;
        private String keyCache;
        private byte concentrationCache = -1;
        private byte ritualCache = -1;

        /** Texte de recherche normalisé (nom, catégorie, sous-titre, résumé, détails, tags). */
        public String searchText() {
            String s = searchCache;
            if (s == null) {
                StringBuilder sb = new StringBuilder(name.length() + subtitle.length() + summary.length() + details.length() + 32);
                sb.append(name).append(' ').append(category.label).append(' ').append(subtitle).append(' ')
                        .append(summary).append(' ').append(details);
                for (String t : tags) if (t != null) sb.append(' ').append(t);
                s = TextNormalizer.fold(sb.toString());
                searchCache = s;
            }
            return s;
        }

        String schoolText() {
            String s = schoolCache;
            if (s == null) {
                s = TextNormalizer.fold(subtitle + " " + String.join(" ", tags) + " " + summary);
                schoolCache = s;
            }
            return s;
        }

        /** Clé canonique mise en cache (voir {@link #buildCanonicalKey}). */
        public String canonicalKey() {
            String k = keyCache;
            if (k == null) {
                k = buildCanonicalKey(category, name, level);
                keyCache = k;
            }
            return k;
        }
    }

    private CompendiumRepository() {}

    // ------------------------------------------------------------------------------------------
    // Sous-classes dans le compendium (embarquées, homebrew, Open5e)
    // ------------------------------------------------------------------------------------------

    public static final String TAG_SUBCLASS = "sous-classe";
    public static final String TAG_PARENT_PREFIX = "parent:";
    private static final String SUBCLASS_NAME_SEPARATOR = " — ";

    /** Nom affiché d'une sous-classe : « Clerc — Domaine de la Vie » (unique par classe parente). */
    public static String subclassDisplayName(String parentClass, String subclassName) {
        String p = parentClass != null ? parentClass.trim() : "";
        String n = subclassName != null ? subclassName.trim() : "";
        return p.isEmpty() ? n : p + SUBCLASS_NAME_SEPARATOR + n;
    }

    /** Clé canonique d'une sous-classe : catégorie Classes, nom « Parent — Sous-classe », niveau = déblocage. */
    public static String buildSubclassKey(String parentClass, String subclassName, int unlockLevel) {
        return buildCanonicalKey(Category.CLASSES, subclassDisplayName(parentClass, subclassName), unlockLevel);
    }

    /** Classe parente déclarée par le tag « parent:… » ("" si absente). */
    public static String parentClassOf(Entry e) {
        if (e == null) return "";
        for (String t : e.tags) {
            if (t != null && t.toLowerCase(Locale.ROOT).startsWith(TAG_PARENT_PREFIX)) {
                return t.substring(TAG_PARENT_PREFIX.length()).trim();
            }
        }
        return "";
    }

    public static boolean isSubclassEntry(Entry e) {
        return e != null && e.category == Category.CLASSES && (e.hasTag(TAG_SUBCLASS) || !parentClassOf(e).isEmpty());
    }

    /** Nom de la sous-classe sans le préfixe « Parent — ». */
    public static String subclassNameOf(Entry e) {
        if (e == null) return "";
        String parent = parentClassOf(e);
        String prefix = parent + SUBCLASS_NAME_SEPARATOR;
        return !parent.isEmpty() && e.name.startsWith(prefix) ? e.name.substring(prefix.length()).trim() : e.name;
    }

    /** Fiche de compendium d'une sous-classe (lecture seule, n'altère jamais la fiche personnage). */
    public static Entry subclassToEntry(Dnd5eCompendium.SubclassDefinition d) {
        List<String> tags = new ArrayList<>();
        tags.add(TAG_SUBCLASS);
        tags.add(TAG_PARENT_PREFIX + d.parentClassName);
        tags.add("classes: " + d.parentClassName);
        if (d.isHomebrew()) tags.add(TAG_HOMEBREW);
        else if (Dnd5eCompendium.SubclassDefinition.SOURCE_OPEN5E.equals(d.source)) tags.add("open5e");
        else tags.add(d.isSrd() ? "srd" : "hors srd");
        if ("third".equals(d.overrideCasterType)) tags.add("tiers-lanceur");
        return new Entry(
                "sub_" + d.id,
                Category.CLASSES,
                subclassDisplayName(d.parentClassName, d.name),
                "Sous-classe de " + d.parentClassName + " • déblocage niv. " + d.unlockLevel + " • " + d.source,
                d.unlockLevel,
                d.summary.isEmpty() ? "Sous-classe de " + d.parentClassName + "." : d.summary,
                d.describe(),
                tags
        );
    }

    /** Sous-classes homebrew déclarées dans le compendium (entrées Classes avec tag « parent:… »). */
    public static List<Dnd5eCompendium.SubclassDefinition> subclassDefsFromEntries(Collection<Entry> entries) {
        List<Dnd5eCompendium.SubclassDefinition> out = new ArrayList<>();
        if (entries == null) return out;
        for (Entry e : entries) {
            if (!isSubclassEntry(e)) continue;
            String parent = parentClassOf(e);
            if (parent.isEmpty()) continue;
            String name = subclassNameOf(e);
            if (name.isEmpty()) continue;
            int unlock = e.level >= 1 ? Math.min(20, e.level) : Dnd5eCompendium.getSubclassUnlockLevel(parent);
            out.add(Dnd5eCompendium.createCustomSubclass(parent, name, unlock,
                    !e.summary.isEmpty() ? e.summary : e.details,
                    originOf(e) == Origin.OPEN5E ? Dnd5eCompendium.SubclassDefinition.SOURCE_OPEN5E
                            : Dnd5eCompendium.SubclassDefinition.SOURCE_HOMEBREW));
        }
        return out;
    }

    public static String buildCanonicalKey(Category category, String name, int level) {
        String cat = category != null ? category.name() : Category.SPELLS.name();
        // Normalisation partagée : casse, accents, espaces, alias FR/EN des classes (TextNormalizer).
        String clean = TextNormalizer.keyName(category == Category.CLASSES, name);
        return cat + "::" + clean + "::" + level;
    }

    public static Origin originOf(Entry e) {
        if (e == null) return Origin.LOCAL;
        String id = e.id.toLowerCase(Locale.ROOT);
        if (id.startsWith(HOMEBREW_ID_PREFIX) || e.hasTag(TAG_HOMEBREW)) return Origin.HOMEBREW;
        if (id.startsWith("open5e") || id.startsWith("sync_") || e.hasTag("open5e")) return Origin.OPEN5E;
        if (id.startsWith("imp_") || e.hasTag("import")) return Origin.IMPORTED;
        return Origin.LOCAL;
    }

    /** Minuscules sans accents, pour des comparaisons tolérantes (« Évocation » = « evocation »). */
    public static String fold(String s) {
        return TextNormalizer.fold(s);
    }

    private static String searchableText(Entry e) {
        return e.searchText();
    }

    public static boolean isConcentration(Entry e) {
        if (e == null) return false;
        if (e.concentrationCache < 0) {
            e.concentrationCache = (byte) ((e.hasTag("concentration") || CONCENTRATION_TEXT.matcher(searchableText(e)).find()) ? 1 : 0);
        }
        return e.concentrationCache == 1;
    }

    public static boolean isRitual(Entry e) {
        if (e == null) return false;
        if (e.ritualCache < 0) {
            e.ritualCache = (byte) ((e.hasTag("rituel") || RITUAL_TEXT.matcher(searchableText(e)).find()) ? 1 : 0);
        }
        return e.ritualCache == 1;
    }

    /** Vrai si l'entrée relève de l'école (libellé français de {@link #SPELL_SCHOOLS}). */
    public static boolean matchesSchool(Entry e, String schoolLabel) {
        if (e == null || schoolLabel == null || schoolLabel.trim().isEmpty()) return true;
        String text = e.schoolText();
        String wanted = fold(schoolLabel);
        for (String[] school : SPELL_SCHOOLS) {
            if (!fold(school[0]).equals(wanted)) continue;
            for (int i = 1; i < school.length; i++) {
                if (text.contains(school[i])) return true;
            }
            return false;
        }
        return text.contains(wanted);
    }

    /** Vrai si l'un des alias de classe (minuscules) apparaît dans les classes connues de l'entrée. */
    public static boolean matchesAnyClass(Entry e, Collection<String> classAliases) {
        if (e == null || classAliases == null || classAliases.isEmpty()) return false;
        String text = searchableText(e);
        for (String alias : classAliases) {
            String a = fold(alias).trim();
            if (a.length() >= 3 && text.contains(a)) return true;
        }
        return false;
    }

    /**
     * Filtrage multicritère : catégorie, recherche, puis filtres de sorts (niveau, école,
     * concentration, rituel, classe compatible), origine et favoris. Dès qu'un filtre propre aux
     * sorts est actif, seules les entrées de sorts restent visibles. Les favoris passent en tête.
     */
    public static List<Entry> filterAdvanced(
            List<Entry> source,
            Category category,
            String query,
            CharacterSheet.CompendiumBrowserState state,
            Set<String> favoriteKeys,
            Collection<String> sheetClassAliases
    ) {
        List<Entry> base = filter(source, category, query);
        if (state == null) return base;
        boolean spellFilter = state.levelFilter >= 0
                || (state.schoolFilter != null && !state.schoolFilter.trim().isEmpty())
                || state.concentrationOnly || state.ritualOnly || state.classCompatibleOnly;
        List<Entry> favorites = new ArrayList<>();
        List<Entry> others = new ArrayList<>();
        for (Entry e : base) {
            if (spellFilter && e.category != Category.SPELLS) continue;
            if (state.levelFilter >= 0 && e.level != state.levelFilter) continue;
            if (!matchesSchool(e, state.schoolFilter)) continue;
            if (state.concentrationOnly && !isConcentration(e)) continue;
            if (state.ritualOnly && !isRitual(e)) continue;
            if (state.classCompatibleOnly && !matchesAnyClass(e, sheetClassAliases)) continue;
            if (!state.originFilters.isEmpty() && !state.originFilters.contains(originOf(e).name())) continue;
            boolean fav = favoriteKeys != null && !favoriteKeys.isEmpty()
                    && favoriteKeys.contains(e.canonicalKey());
            if (state.favoritesOnly && !fav) continue;
            (fav ? favorites : others).add(e);
        }
        favorites.addAll(others);
        return favorites;
    }

    public static JSONObject entryToJson(Entry e) {
        JSONObject o = new JSONObject();
        if (e == null) return o;
        try {
            o.put("id", e.id);
            o.put("category", e.category.name());
            o.put("name", e.name);
            o.put("subtitle", e.subtitle);
            o.put("level", e.level);
            o.put("summary", e.summary);
            o.put("details", e.details);
            o.put("tags", new JSONArray(e.tags));
        } catch (JSONException ignored) {}
        return o;
    }

    /** Entrée relue depuis le JSON, ou null si invalide (nom vide). */
    public static Entry entryFromJson(JSONObject o) {
        if (o == null) return null;
        String name = o.isNull("name") ? "" : o.optString("name", "").trim();
        if (name.isEmpty()) return null;
        Category cat;
        try {
            cat = Category.valueOf(o.optString("category", Category.SPELLS.name()));
        } catch (IllegalArgumentException ex) {
            cat = Category.SPELLS;
        }
        if (cat == Category.ALL) cat = Category.SPELLS;
        List<String> tags = new ArrayList<>();
        JSONArray ta = o.optJSONArray("tags");
        if (ta != null) {
            for (int i = 0; i < ta.length(); i++) {
                String t = ta.optString(i, "").trim();
                if (!t.isEmpty() && !"null".equals(t) && !tags.contains(t)) tags.add(t);
            }
        }
        int level = o.optInt("level", 0);
        if (cat == Category.SPELLS) level = Math.max(0, Math.min(9, level));
        return new Entry(
                o.isNull("id") ? "" : o.optString("id", ""),
                cat,
                name,
                o.isNull("subtitle") ? "" : o.optString("subtitle", ""),
                level,
                o.isNull("summary") ? "" : o.optString("summary", ""),
                o.isNull("details") ? "" : o.optString("details", ""),
                tags
        );
    }

    /**
     * Fusion de deux entrées de même clé canonique : résumé non vide, détails les plus longs,
     * sous-titre non vide, id non vide, union des tags sans doublon. Les champs d'identité
     * (catégorie, nom, niveau) de l'entrée existante sont conservés.
     */
    /**
     * Ajoute / fusionne une entrée dans un index par clé canonique (jamais de doublon : même clé =
     * fusion sans perte via {@link #merge}). Retourne l'entrée stockée, ou null si l'entrée est vide.
     */
    public static Entry mergeInto(java.util.Map<String, Entry> index, Entry entry) {
        if (index == null || entry == null || entry.name.trim().isEmpty()) return null;
        String key = entry.canonicalKey();
        Entry existing = index.get(key);
        Entry merged = existing == null ? entry : merge(existing, entry);
        index.put(key, merged);
        return merged;
    }

    /** Vue combinée : les entrées homebrew remplacent celles de même clé (local / Open5e), ordre conservé. */
    public static List<Entry> combineWithHomebrew(java.util.Map<String, Entry> base, java.util.Map<String, Entry> homebrew) {
        java.util.Map<String, Entry> all = new java.util.LinkedHashMap<>();
        if (base != null) all.putAll(base);
        if (homebrew != null) all.putAll(homebrew);
        return new ArrayList<>(all.values());
    }

    public static Entry merge(Entry existing, Entry incoming) {
        if (existing == null) return incoming;
        if (incoming == null) return existing;
        String mergedSummary = !incoming.summary.isEmpty() ? incoming.summary : existing.summary;
        String mergedDetails = incoming.details.length() >= existing.details.length() ? incoming.details : existing.details;
        String mergedSubtitle = !incoming.subtitle.isEmpty() ? incoming.subtitle : existing.subtitle;
        List<String> mergedTags = new ArrayList<>(existing.tags);
        for (String t : incoming.tags) {
            if (t != null && !t.trim().isEmpty() && !mergedTags.contains(t)) mergedTags.add(t);
        }
        return new Entry(
                existing.id.isEmpty() ? incoming.id : existing.id,
                existing.category,
                existing.name,
                mergedSubtitle,
                existing.level,
                mergedSummary,
                mergedDetails,
                mergedTags
        );
    }

    public static List<Entry> getAllEntries() {
        List<Entry> items = new ArrayList<>();

        items.add(new Entry(
                "spell_fireball",
                Category.SPELLS,
                "Boule de feu (Fireball)",
                "Évocation • Niv. 3",
                3,
                "Sphère de 6 m de rayon infligeant 8d6 dégâts de feu.",
                "Incantation : 1 action | Portée : 45 m | Durée : Instantanée. Jet de sauvegarde de Dextérité (moitié des dégâts en cas de réussite).",
                Arrays.asList("feu", "zone", "niv3")
        ));
        items.add(new Entry(
                "spell_healing_word",
                Category.SPELLS,
                "Mot de guérison (Healing Word)",
                "Évocation • Niv. 1",
                1,
                "Soigne 1d4 + modificateur d'incantation à distance en action bonus.",
                "Incantation : 1 action bonus | Portée : 18 m | Durée : Instantanée. Cible visible ; sans effet sur morts-vivants et artificiels.",
                Arrays.asList("soin", "bonus", "niv1")
        ));
        items.add(new Entry(
                "spell_mage_hand",
                Category.SPELLS,
                "Main de mage (Mage Hand)",
                "Conjuration • Tour de magie",
                0,
                "Main spectrale flottante à 9 m pendant 1 minute.",
                "Incantation : 1 action | Portée : 9 m | Durée : 1 minute. Manipule des objets légers (≤ 5 kg) sans attaquer.",
                Arrays.asList("tour", "utilitaire", "niv0")
        ));
        items.add(new Entry(
                "feat_darkvision",
                Category.FEATURES,
                "Vision dans le noir",
                "Trait racial",
                0,
                "Voit dans l'obscurité comme en lumière vive jusqu'à 18 m (ou portée de la fiche).",
                "Dans l'obscurité totale, les zones sont perçues en nuances de gris. Lecture seule.",
                Arrays.asList("vision", "obscurité")
        ));
        items.add(new Entry(
                "feat_second_wind",
                Category.FEATURES,
                "Second souffle",
                "Capacité de classe",
                1,
                "Récupère 1d10 + niveau par action bonus (1 repos court ou long).",
                "Référence de règle en lecture seule ; ne modifie pas les PV ou le niveau du personnage.",
                Arrays.asList("soin", "repos")
        ));
        items.add(new Entry(
                "eq_chain_shirt",
                Category.EQUIPMENT,
                "Chemise de mailles",
                "Armure intermédiaire",
                0,
                "CA 13 + mod. Dextérité (max +2).",
                "Anneaux métalliques tissés portés sous les vêtements. Lecture seule.",
                Arrays.asList("armure", "ca")
        ));
        items.add(new Entry(
                "eq_thieves_tools",
                Category.EQUIPMENT,
                "Outils de voleur",
                "Outil d'artisan / infiltration",
                0,
                "Permet de crocheter des serrures et désarmer des pièges.",
                "Comprend une lime, une petite scie, un miroir sur manche et des crochets. Lecture seule.",
                Arrays.asList("outil", "serrure")
        ));
        items.add(new Entry(
                "cls_wizard",
                Category.CLASSES,
                "Magicien",
                "Dé de vie : d6 • Incantation : Intelligence",
                1,
                "Lanceur de sorts arcaniques préparant ses sorts depuis un grimoire.",
                "Fiche de référence du compendium uniquement : n'altère jamais la classe de votre personnage.",
                Arrays.asList("intelligence", "arcanes")
        ));
        items.add(new Entry(
                "race_elf",
                Category.RACES,
                "Elfe",
                "Vitesse 9 m • Sens aiguisés",
                0,
                "Perception instinctive, transe de 4 h et résistance aux charmes.",
                "Fiche de référence du compendium uniquement : n'altère jamais la race de votre personnage.",
                Arrays.asList("elfe", "perception")
        ));

        return Collections.unmodifiableList(items);
    }

    public static List<Entry> filter(List<Entry> source, Category category, String query) {
        List<Entry> list = source != null ? source : getAllEntries();
        // Requête normalisée une fois ; texte de chaque entrée normalisé une seule fois (cache) :
        // recherche insensible à la casse, aux accents et aux espaces multiples.
        String q = TextNormalizer.normalize(query);
        List<Entry> out = new ArrayList<>(list.size());

        for (Entry e : list) {
            if (e == null) continue;
            if (category != null && category != Category.ALL && e.category != category) {
                continue;
            }
            if (!q.isEmpty() && !e.searchText().contains(q)) continue;
            out.add(e);
        }
        return out;
    }
}