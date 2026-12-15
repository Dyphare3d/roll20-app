package com.roll20app.vttvault;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Dnd5eCompendium {

    public static class LevelFeature {
        public final int level;
        public final String name;
        public final String source;
        public final String desc;

        public LevelFeature(int level, String name, String source, String desc) {
            this.level = level;
            this.name = name;
            this.source = source;
            this.desc = desc;
        }
    }

    public static class ClassDefinition {
        public final String name;
        public final int hitDieSides;
        public final List<String> savingThrows;
        public final String spellAbility;
        public final String casterType; // "full", "half", "pact", "none"
        public final int subclassUnlockLevel;
        public final List<String> subclasses;
        public final List<LevelFeature> features;

        public ClassDefinition(
                String name,
                int hitDieSides,
                List<String> savingThrows,
                String spellAbility,
                String casterType,
                int subclassUnlockLevel,
                List<String> subclasses,
                List<LevelFeature> features
        ) {
            this.name = name;
            this.hitDieSides = hitDieSides;
            this.savingThrows = savingThrows;
            this.spellAbility = spellAbility;
            this.casterType = casterType;
            this.subclassUnlockLevel = subclassUnlockLevel;
            this.subclasses = subclasses;
            this.features = features;
        }

        public List<LevelFeature> getFeaturesForLevel(int targetLevel, String chosenSubclass) {
            List<LevelFeature> result = new ArrayList<>();
            for (LevelFeature f : features) {
                if (f.level == targetLevel) {
                    if ("Classe".equals(f.source)
                            || (chosenSubclass != null && !chosenSubclass.trim().isEmpty()
                            && f.source.equalsIgnoreCase(chosenSubclass.trim()))) {
                        result.add(f);
                    }
                }
            }
            return result;
        }
    }

    private static final Map<String, ClassDefinition> CLASSES = new LinkedHashMap<>();

    private static final int[][] FULL_CASTER_SLOTS = {
            {0,0,0,0,0,0,0,0,0},
            {2,0,0,0,0,0,0,0,0}, {3,0,0,0,0,0,0,0,0}, {4,2,0,0,0,0,0,0,0}, {4,3,0,0,0,0,0,0,0},
            {4,3,2,0,0,0,0,0,0}, {4,3,3,0,0,0,0,0,0}, {4,3,3,1,0,0,0,0,0}, {4,3,3,2,0,0,0,0,0},
            {4,3,3,3,1,0,0,0,0}, {4,3,3,3,2,0,0,0,0}, {4,3,3,3,2,1,0,0,0}, {4,3,3,3,2,1,0,0,0},
            {4,3,3,3,2,1,1,0,0}, {4,3,3,3,2,1,1,0,0}, {4,3,3,3,2,1,1,1,0}, {4,3,3,3,2,1,1,1,0},
            {4,3,3,3,2,1,1,1,1}, {4,3,3,3,3,1,1,1,1}, {4,3,3,3,3,2,1,1,1}, {4,3,3,3,3,2,2,1,1}
    };

    private static final int[][] HALF_CASTER_SLOTS = {
            {0,0,0,0,0,0,0,0,0},
            {0,0,0,0,0,0,0,0,0}, {2,0,0,0,0,0,0,0,0}, {3,0,0,0,0,0,0,0,0}, {3,0,0,0,0,0,0,0,0},
            {4,2,0,0,0,0,0,0,0}, {4,2,0,0,0,0,0,0,0}, {4,3,0,0,0,0,0,0,0}, {4,3,0,0,0,0,0,0,0},
            {4,3,2,0,0,0,0,0,0}, {4,3,2,0,0,0,0,0,0}, {4,3,3,0,0,0,0,0,0}, {4,3,3,0,0,0,0,0,0},
            {4,3,3,1,0,0,0,0,0}, {4,3,3,1,0,0,0,0,0}, {4,3,3,2,0,0,0,0,0}, {4,3,3,2,0,0,0,0,0},
            {4,3,3,3,1,0,0,0,0}, {4,3,3,3,1,0,0,0,0}, {4,3,3,3,2,0,0,0,0}, {4,3,3,3,2,0,0,0,0}
    };

    static {
        register(new ClassDefinition(
                "Barbare", 12, Arrays.asList("str", "con"), "none", "none", 3,
                Arrays.asList("Voie du Berserker", "Voie du Guerrier totem"),
                Arrays.asList(
                        new LevelFeature(1, "Rage", "Classe", "Action bonus : avantage tests/JDS FOR, bonus dégâts mêlée FOR (+2), résistance dégâts contondants/perforants/tranchants."),
                        new LevelFeature(1, "Défense sans armure", "Classe", "Sans armure : CA = 10 + mod. DEX + mod. CON (bouclier autorisé)."),
                        new LevelFeature(2, "Attaque téméraire", "Classe", "Avantage aux attaques de mêlée FOR ce tour, mais les attaques contre vous ont l'avantage jusqu'au tour suivant."),
                        new LevelFeature(2, "Sens du danger", "Classe", "Avantage aux JDS de Dextérité contre les effets visibles (pièges, sorts)."),
                        new LevelFeature(3, "Voie primitive", "Classe", "Choix de votre sous-classe de Barbare."),
                        new LevelFeature(3, "Frénésie", "Voie du Berserker", "En rage, permet une attaque d'arme de mêlée en action bonus à chaque tour (1 niveau d'épuisement à la fin)."),
                        new LevelFeature(4, "Amélioration de caractéristiques", "Classe", "+2 à une caractéristique ou +1 à deux caractéristiques (max 20)."),
                        new LevelFeature(5, "Attaque supplémentaire", "Classe", "Vous pouvez attaquer deux fois au lieu d'une lors de l'action Attaquer."),
                        new LevelFeature(5, "Déplacement rapide", "Classe", "Votre vitesse augmente de +3 m tant que vous ne portez pas d'armure lourde.")
                )
        ));

        register(new ClassDefinition(
                "Barde", 8, Arrays.asList("dex", "cha"), "cha", "full", 3,
                Arrays.asList("Collège du Savoir", "Collège de la Vaillance"),
                Arrays.asList(
                        new LevelFeature(1, "Incantation", "Classe", "Lance des sorts de barde via le Charisme."),
                        new LevelFeature(1, "Inspiration bardique (d6)", "Classe", "Action bonus à 18 m : offre un d6 à un allié (utilisations = mod. CHA / repos long)."),
                        new LevelFeature(2, "Touche-à-tout", "Classe", "Ajoute la moitié du bonus de maîtrise aux tests de caractéristique sans maîtrise."),
                        new LevelFeature(2, "Chant reposant (d6)", "Classe", "Alliés récupèrent +1d6 PV supplémentaires lors d'un repos court."),
                        new LevelFeature(3, "Collège bardique & Expertise", "Classe", "Double le bonus de maîtrise sur 2 compétences choisies et débloque le Collège."),
                        new LevelFeature(4, "Amélioration de caractéristiques", "Classe", "+2 à une caractéristique ou +1 à deux caractéristiques."),
                        new LevelFeature(5, "Source d'inspiration & Inspiration (d8)", "Classe", "Dé d'inspiration passe à d8 et se récupère sur repos court ou long.")
                )
        ));

        register(new ClassDefinition(
                "Clerc", 8, Arrays.asList("wis", "cha"), "wis", "full", 1,
                Arrays.asList("Domaine de la Vie", "Domaine de la Lumière", "Domaine de la Relique vivante"),
                Arrays.asList(
                        new LevelFeature(1, "Incantation & Domaine divin", "Classe", "Prépare mod. SAG + niveau sorts de clerc."),
                        new LevelFeature(2, "Conduit divin (1/repos)", "Classe", "Renvoi des morts-vivants + pouvoir de Domaine (DD = DD de sorts)."),
                        new LevelFeature(3, "Sorts de niveau 2", "Classe", "Accès aux sorts de clerc de niveau 2."),
                        new LevelFeature(4, "Amélioration de caractéristiques", "Classe", "+2 à une caractéristique ou +1 à deux caractéristiques."),
                        new LevelFeature(5, "Destruction des morts-vivants (FP 1/2)", "Classe", "Détruit instantanément les morts-vivants de FP <= 1/2 ratant leur JDS contre le Renvoi.")
                )
        ));

        register(new ClassDefinition(
                "Domaine de la Relique vivante", 8, Arrays.asList("con", "wis", "cha"), "wis", "full", 1,
                Collections.singletonList("Domaine de la Relique vivante"),
                Arrays.asList(
                        new LevelFeature(1, "Héritage sacré", "Classe", "Maîtrise JDS Constitution et 2 outils d'artisan."),
                        new LevelFeature(2, "Conduit divin : Vague de pureté", "Classe", "Action + symbole sacré (9 m) : purge jusqu'à 3 créatures d'un état (aveuglé, assourdi, paralysé, pétrifié, empoisonné, charmé), maladie ou malédiction."),
                        new LevelFeature(3, "Réapprovisionnement divin", "Classe", "Action bonus + Conduit divin : récupère un emplacement de sort <= moitié bonus maîtrise arrondi sup. (1/repos long)."),
                        new LevelFeature(4, "Amélioration de caractéristiques", "Classe", "+2 à une caractéristique ou +1 à deux caractéristiques."),
                        new LevelFeature(5, "Destruction des morts-vivants (FP 1/2)", "Classe", "Détruit les morts-vivants de FP <= 1/2 lors du Renvoi.")
                )
        ));

        register(new ClassDefinition(
                "Druide", 8, Arrays.asList("int", "wis"), "wis", "full", 2,
                Arrays.asList("Cercle de la Terre", "Cercle de la Lune"),
                Arrays.asList(
                        new LevelFeature(1, "Druidique & Incantation", "Classe", "Langue secrète des druides et incantation basée sur la Sagesse."),
                        new LevelFeature(2, "Forme sauvage", "Classe", "Action : transformation en bête déjà observée (2/repos court ou long)."),
                        new LevelFeature(3, "Sorts de niveau 2", "Classe", "Accès aux sorts de druide de niveau 2."),
                        new LevelFeature(4, "Amélioration de caractéristiques & Forme sauvage améliorée", "Classe", "+2 à une caractéristique ou +1 à deux ; bêtes jusqu'à FP 1/2 avec nage."),
                        new LevelFeature(5, "Sorts de niveau 3", "Classe", "Accès aux sorts de druide de niveau 3.")
                )
        ));

        register(new ClassDefinition(
                "Ensorceleur", 6, Arrays.asList("con", "cha"), "cha", "full", 1,
                Arrays.asList("Lignée draconique", "Magie sauvage"),
                Arrays.asList(
                        new LevelFeature(1, "Incantation & Origine magique", "Classe", "Sorts innés lancés avec le Charisme."),
                        new LevelFeature(2, "Source de magie (Points de sorcellerie)", "Classe", "Points de sorcellerie égaux au niveau d'ensorceleur pour créer/convertir des emplacements."),
                        new LevelFeature(3, "Métamagie", "Classe", "Choisit 2 options de Métamagie (Sort accéléré, Sort jumeau, Sort subtil, Sort étendu...)."),
                        new LevelFeature(4, "Amélioration de caractéristiques", "Classe", "+2 à une caractéristique ou +1 à deux caractéristiques."),
                        new LevelFeature(5, "Sorts de niveau 3", "Classe", "Accès aux sorts de niveau 3 et 5 points de sorcellerie.")
                )
        ));

        register(new ClassDefinition(
                "Guerrier", 10, Arrays.asList("str", "con"), "none", "none", 3,
                Arrays.asList("Champion", "Maître de guerre", "Chevalier occulte"),
                Arrays.asList(
                        new LevelFeature(1, "Style de combat & Second souffle", "Classe", "Action bonus : récupère 1d10 + niveau de guerrier PV (1/repos court ou long)."),
                        new LevelFeature(2, "Sursaut d'activité", "Classe", "Permet d'effectuer une action supplémentaire durant votre tour (1/repos court ou long)."),
                        new LevelFeature(3, "Archétype martial", "Classe", "Débloque votre spécialisation de Guerrier."),
                        new LevelFeature(3, "Critique amélioré", "Champion", "Vos attaques avec une arme infligent un coup critique sur un jet de 19 ou 20."),
                        new LevelFeature(4, "Amélioration de caractéristiques", "Classe", "+2 à une caractéristique ou +1 à deux caractéristiques."),
                        new LevelFeature(5, "Attaque supplémentaire", "Classe", "Vous pouvez attaquer deux fois lors de l'action Attaquer.")
                )
        ));

        register(new ClassDefinition(
                "Magicien", 6, Arrays.asList("int", "wis"), "int", "full", 2,
                Arrays.asList("École d'Évocation", "École d'Abjuration", "École de Nécromancie"),
                Arrays.asList(
                        new LevelFeature(1, "Incantation & Restauration arcanique", "Classe", "1/jour après un repos court, récupère des emplacements dont la somme <= niveau/2 arrondi sup."),
                        new LevelFeature(2, "Tradition arcanique", "Classe", "Choisit une école de magie."),
                        new LevelFeature(3, "Sorts de niveau 2", "Classe", "Ajoute 2 nouveaux sorts de niveau 2 au grimoire."),
                        new LevelFeature(4, "Amélioration de caractéristiques", "Classe", "+2 à une caractéristique ou +1 à deux caractéristiques."),
                        new LevelFeature(5, "Sorts de niveau 3", "Classe", "Accès aux sorts puissants de niveau 3 (Boule de feu, Contresort...).")
                )
        ));

        register(new ClassDefinition(
                "Moine", 8, Arrays.asList("str", "dex"), "none", "none", 3,
                Arrays.asList("Voie de la Main ouverte", "Voie de l'Ombre"),
                Arrays.asList(
                        new LevelFeature(1, "Défense sans armure & Arts martiaux (d4)", "Classe", "CA = 10 + DEX + SAG sans armure ni bouclier ; frappe à mains nues en action bonus."),
                        new LevelFeature(2, "Ki & Déplacement sans armure (+3 m)", "Classe", "Points de Ki = niveau. Déluge de coups, Défense patiente, Déplacement aérien."),
                        new LevelFeature(3, "Tradition monastique & Parade de projectiles", "Classe", "Réaction : réduit les dégâts à distance de 1d10 + DEX + niveau de moine."),
                        new LevelFeature(4, "Amélioration de caractéristiques & Chute ralentie", "Classe", "+2 à une caractéristique ; réaction : réduit les dégâts de chute de 5 × niveau."),
                        new LevelFeature(5, "Attaque supplémentaire & Frappe étourdissante", "Classe", "2 attaques + dépense 1 Ki sur touche : JDS CON ou étourdi jusqu'à la fin du prochain tour.")
                )
        ));

        register(new ClassDefinition(
                "Occultiste", 8, Arrays.asList("wis", "cha"), "cha", "pact", 1,
                Arrays.asList("Le Fiélon", "L'Archifée", "Le Grand Ancien"),
                Arrays.asList(
                        new LevelFeature(1, "Patron d'outre-monde & Magie de pacte", "Classe", "Emplacements de pacte récupérés sur repos court ou long."),
                        new LevelFeature(2, "Manifestations occultes", "Classe", "Apprend 2 manifestations occultes (ex: Décharge déchirante, Vision du diable)."),
                        new LevelFeature(3, "Faveur de pacte", "Classe", "Pacte de la Chaîne, de la Lame ou du Grimoire."),
                        new LevelFeature(4, "Amélioration de caractéristiques", "Classe", "+2 à une caractéristique ou +1 à deux caractéristiques."),
                        new LevelFeature(5, "Manifestations occultes (3) & Sorts de niveau 3", "Classe", "Les emplacements de pacte passent au niveau 3.")
                )
        ));

        register(new ClassDefinition(
                "Paladin", 10, Arrays.asList("wis", "cha"), "cha", "half", 3,
                Arrays.asList("Serment de Dévotion", "Serment des Anciens", "Serment de Vengeance"),
                Arrays.asList(
                        new LevelFeature(1, "Sens divin & Imposition des mains", "Classe", "Réserve de soin = 5 × niveau de paladin."),
                        new LevelFeature(2, "Style de combat, Incantation & Châtiment divin", "Classe", "Sur touche au CaC, dépense un emplacement pour +2d8 dégâts radiants (+1d8/niv. d'emplacement)."),
                        new LevelFeature(3, "Santé divine & Serment sacré", "Classe", "Immunité aux maladies et Canalisation d'énergie divine."),
                        new LevelFeature(4, "Amélioration de caractéristiques", "Classe", "+2 à une caractéristique ou +1 à deux caractéristiques."),
                        new LevelFeature(5, "Attaque supplémentaire", "Classe", "Deux attaques lors de l'action Attaquer.")
                )
        ));

        register(new ClassDefinition(
                "Pugiliste", 8, Arrays.asList("str", "con"), "none", "none", 3,
                Arrays.asList("La Main Lourde", "Le Chien des Rues"),
                Arrays.asList(
                        new LevelFeature(1, "Tête Dure & Pugilat (d6)", "Classe", "CA sans armure/armure légère = 12 + mod. CON. Frappes à mains nues 1d6 + frappe/lutte en action bonus."),
                        new LevelFeature(2, "Cran (Moxie) & Connaissance des rues", "Classe", "Points de Cran = niveau (récupérés sur repos court/long) pour enchaînements et esquives."),
                        new LevelFeature(3, "Amoché mais debout & Club de combat", "Classe", "Sous la moitié des PV max : gagne PV temp = niveau + CON et récupère ses points Cran (1/repos)."),
                        new LevelFeature(4, "Amélioration de caractéristiques", "Classe", "+2 à une caractéristique ou +1 à deux caractéristiques."),
                        new LevelFeature(5, "Attaque supplémentaire & Pugilat (d8)", "Classe", "2 attaques par action Attaquer ; dé de pugilat passe à d8.")
                )
        ));

        register(new ClassDefinition(
                "Rôdeur", 10, Arrays.asList("str", "dex"), "wis", "half", 3,
                Arrays.asList("Chasseur", "Maître des bêtes"),
                Arrays.asList(
                        new LevelFeature(1, "Ennemi juré & Explorateur-né", "Classe", "Avantage survie/pistage sur ennemis jurés et maîtrise du terrain."),
                        new LevelFeature(2, "Style de combat & Incantation", "Classe", "Sorts de rôdeur basés sur la Sagesse."),
                        new LevelFeature(3, "Archétype de rôdeur & Vigilance primitive", "Classe", "Spécialisation de rôdeur."),
                        new LevelFeature(4, "Amélioration de caractéristiques", "Classe", "+2 à une caractéristique ou +1 à deux caractéristiques."),
                        new LevelFeature(5, "Attaque supplémentaire", "Classe", "Deux attaques lors de l'action Attaquer.")
                )
        ));

        register(new ClassDefinition(
                "Roublard", 8, Arrays.asList("dex", "int"), "none", "none", 3,
                Arrays.asList("Voleur", "Assassin", "Arnaqueur arcanique"),
                Arrays.asList(
                        new LevelFeature(1, "Expertise & Attaque sournoise (1d6)", "Classe", "1/tour avec avantage ou allié au CaC : +1d6 dégâts (augmente tous les 2 niveaux)."),
                        new LevelFeature(2, "Ruse", "Classe", "Action bonus : Se cacher, Se désengager ou Foncer."),
                        new LevelFeature(3, "Archétype de roublard & Attaque sournoise (2d6)", "Classe", "Dégâts sournois passent à 2d6."),
                        new LevelFeature(4, "Amélioration de caractéristiques", "Classe", "+2 à une caractéristique ou +1 à deux caractéristiques."),
                        new LevelFeature(5, "Esquive instinctive & Attaque sournoise (3d6)", "Classe", "Réaction : divise par deux les dégâts d'une attaque d'un attaquant visible.")
                )
        ));

        register(new ClassDefinition(
                "Thanatomancer Artificer", 8, Arrays.asList("con", "int"), "int", "half", 3,
                Collections.singletonList("Thanatomancer"),
                Arrays.asList(
                        new LevelFeature(1, "Bricolage magique & Incantation", "Classe", "Imprègne de petits objets non magiques et prépare mod. INT + niveau/2 sorts."),
                        new LevelFeature(2, "Imprégnation d'objets", "Classe", "Connaît 4 imprégnations (Sac sans fond, Cruche alchimique, Baguette des secrets...) et en maintient 2 actives."),
                        new LevelFeature(3, "Veil Techniques (Mortis) & Wraith's Reflex", "Classe", "Points Mortis (DD 12), Corrupting Essence (+INT + maîtrise nécrotique) et téléportation réflexe de 4,50 m."),
                        new LevelFeature(4, "Amélioration de caractéristiques", "Classe", "+2 à une caractéristique ou +1 à deux caractéristiques (augmente aussi le DD Mortis et les sorts préparés)."),
                        new LevelFeature(5, "Attaque supplémentaire / Conduit nécrotique", "Classe", "Attaque supplémentaire avec arme imprégnée et +1 point Mortis.")
                )
        ));
    }

    private static void register(ClassDefinition def) {
        CLASSES.put(def.name, def);
    }

    private Dnd5eCompendium() {}

    public static List<String> getAllClassNames() {
        return new ArrayList<>(CLASSES.keySet());
    }

    public static ClassDefinition getClassDef(String className) {
        if (className == null) return null;
        for (Map.Entry<String, ClassDefinition> entry : CLASSES.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(className.trim())) {
                return entry.getValue();
            }
        }
        return null;
    }

    public static boolean isAsiLevel(int level) {
        return level == 4 || level == 8 || level == 12 || level == 16 || level == 19;
    }

    public static int[] getSpellSlotsForClass(String className, int level) {
        int lvl = Math.max(1, Math.min(20, level));
        ClassDefinition def = getClassDef(className);
        if (def == null || "none".equals(def.casterType)) {
            return new int[]{0, 0, 0, 0, 0, 0, 0, 0, 0};
        }
        if ("full".equals(def.casterType)) {
            return Arrays.copyOf(FULL_CASTER_SLOTS[lvl], 9);
        }
        if ("half".equals(def.casterType)) {
            return Arrays.copyOf(HALF_CASTER_SLOTS[lvl], 9);
        }
        if ("pact".equals(def.casterType)) {
            int[] slots = new int[9];
            int count = lvl == 1 ? 1 : (lvl <= 10 ? 2 : (lvl <= 16 ? 3 : 4));
            int slotLvl = Math.min(5, (lvl + 1) / 2);
            slots[slotLvl - 1] = count;
            return slots;
        }
        return new int[]{0, 0, 0, 0, 0, 0, 0, 0, 0};
    }

    public static String buildCompendiumSummary(String className) {
        ClassDefinition def = getClassDef(className);
        if (def == null) {
            return "Classe personnalisée : sélectionnez une classe du compendium pour afficher ses dés de vie, sauvegardes et capacités par niveau.";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("CLASSE : ").append(def.name).append("\n");
        sb.append("• Dé de vie : d").append(def.hitDieSides).append(" par niveau\n");
        sb.append("• Jets de sauvegarde maîtrisés : ").append(String.join(", ", def.savingThrows).toUpperCase()).append("\n");
        sb.append("• Caractéristique d'incantation : ").append("none".equals(def.spellAbility) ? "Aucune" : def.spellAbility.toUpperCase()).append("\n");
        sb.append("• Sous-classes : ").append(String.join(", ", def.subclasses)).append("\n\n");
        sb.append("PROGRESSION PAR NIVEAU :\n");
        for (LevelFeature f : def.features) {
            sb.append("• Niv. ").append(f.level).append(" — ").append(f.name)
                    .append(" [").append(f.source).append("] : ").append(f.desc).append("\n\n");
        }
        return sb.toString().trim();
    }

    public static int getCantripDiceCountForLevel(int characterLevel) {
        if (characterLevel >= 17) return 4;
        if (characterLevel >= 11) return 3;
        if (characterLevel >= 5) return 2;
        return 1;
    }

    public static String upgradeSpellText(CharacterSheet.SpellItem spell, int newCharacterLevel, int upcastSlotLevel) {
        String baseNotes = spell.notes != null ? spell.notes.trim() : "";
        if (spell.level == 0) {
            int diceCount = getCantripDiceCountForLevel(newCharacterLevel);
            String scaled = baseNotes.replaceAll("(?i)\\b1(d\\d+)", diceCount + "$1");
            if (scaled.equals(baseNotes) && !baseNotes.contains("Niv." + newCharacterLevel)) {
                return (baseNotes.isEmpty() ? "" : baseNotes + " • ")
                        + "Échelle tour de magie niv." + newCharacterLevel + " (" + diceCount + " dés)";
            }
            return scaled;
        } else {
            int effectiveSlot = Math.max(spell.level, upcastSlotLevel);
            String tag = "[Amélioré Niv." + effectiveSlot + "]";
            if (baseNotes.contains(tag)) return baseNotes;
            return (baseNotes.isEmpty() ? "" : baseNotes + " • ") + tag;
        }
    }

}