package com.roll20app.vttvault;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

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
    }

    private CompendiumRepository() {}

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
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<Entry> out = new ArrayList<>();

        for (Entry e : list) {
            if (category != null && category != Category.ALL && e.category != category) {
                continue;
            }
            if (!q.isEmpty()) {
                boolean match = e.name.toLowerCase(Locale.ROOT).contains(q)
                        || e.category.label.toLowerCase(Locale.ROOT).contains(q)
                        || e.subtitle.toLowerCase(Locale.ROOT).contains(q)
                        || e.summary.toLowerCase(Locale.ROOT).contains(q)
                        || e.details.toLowerCase(Locale.ROOT).contains(q);
                if (!match) {
                    for (String tag : e.tags) {
                        if (tag.toLowerCase(Locale.ROOT).contains(q)) {
                            match = true;
                            break;
                        }
                    }
                }
                if (!match) continue;
            }
            out.add(e);
        }
        return out;
    }
}