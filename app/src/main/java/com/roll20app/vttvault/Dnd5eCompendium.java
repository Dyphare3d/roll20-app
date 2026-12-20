package com.roll20app.vttvault;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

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

        /**
         * Capacités gagnées au niveau de classe {@code targetLevel} : capacités de classe, puis celles
         * de la sous-classe choisie (table {@link SubclassDefinition}), sans doublon de nom.
         */
        public List<LevelFeature> getFeaturesForLevel(int targetLevel, String chosenSubclass) {
            List<LevelFeature> result = new ArrayList<>();
            SubclassDefinition sd = getSubclassDef(name, chosenSubclass);
            if (features != null) {
                for (LevelFeature f : features) {
                    if (f != null && f.level == targetLevel) {
                        if ("Classe".equals(f.source)
                                || (chosenSubclass != null && !chosenSubclass.trim().isEmpty()
                                && (chosenSubclass.trim().equalsIgnoreCase(f.source) || (sd != null && sd.matches(f.source))))) {
                            result.add(f);
                        }
                    }
                }
            }
            if (sd != null) {
                for (LevelFeature f : sd.getFeaturesAt(targetLevel)) {
                    boolean dup = false;
                    for (LevelFeature r : result) {
                        if (r.name != null && r.name.equalsIgnoreCase(f.name)) {
                            dup = true;
                            break;
                        }
                    }
                    if (!dup) result.add(f);
                }
            }
            return result;
        }
    }

    /** Sort accordé par une sous-classe (domaine, serment, patron…). */
    public static final class BonusSpell {
        public final String name;
        public final int spellLevel;
        /** Niveau de classe auquel le sort devient disponible. */
        public final int classLevel;

        public BonusSpell(String name, int spellLevel, int classLevel) {
            this.name = name;
            this.spellLevel = spellLevel;
            this.classLevel = classLevel;
        }
    }

    /**
     * Sous-classe (Domaine divin, Archétype martial, Patron…) rattachée à une classe parente.
     * Les capacités et sorts sont indexés par niveau de la classe parente (pas par niveau total).
     */
    public static class SubclassDefinition {
        public static final String SOURCE_SRD = "SRD 5.1";
        public static final String SOURCE_PHB = "Manuel des joueurs (hors SRD)";
        public static final String SOURCE_HOMEBREW = "Homebrew / Non-SRD";
        public static final String SOURCE_OPEN5E = "Open5e (référence)";

        public final String id;
        public final String parentClassName;
        public final String name;
        public final String summary;
        public final int unlockLevel;
        public final String source;
        public final Map<Integer, List<LevelFeature>> featuresByLevel;
        /** Niveau de classe -> noms des sorts accordés à ce niveau. */
        public final Map<Integer, List<String>> bonusSpellsByLevel;
        /** Nom du sort -> niveau du sort. */
        public final Map<String, Integer> bonusSpellLevels;
        /** true : sorts toujours préparés (Clerc, Paladin…) ; false : simple extension de la liste (Occultiste). */
        public final boolean alwaysPreparedBonusSpells;
        /** null ou "third" (Chevalier occulte, Escroc arcanique)… */
        public final String overrideCasterType;
        /** null ou "int" / "wis" / "cha". */
        public final String overrideSpellAbility;
        public final List<String> extraArmorProficiencies;
        public final List<String> extraWeaponProficiencies;
        public final List<String> extraToolProficiencies;
        /** Autres noms reconnus (anglais Open5e, variantes de traduction). */
        public final List<String> aliases;

        public SubclassDefinition(
                String id, String parentClassName, String name, String summary, int unlockLevel, String source,
                Map<Integer, List<LevelFeature>> featuresByLevel,
                Map<Integer, List<String>> bonusSpellsByLevel, Map<String, Integer> bonusSpellLevels,
                boolean alwaysPreparedBonusSpells, String overrideCasterType, String overrideSpellAbility,
                List<String> extraArmorProficiencies, List<String> extraWeaponProficiencies,
                List<String> extraToolProficiencies, List<String> aliases
        ) {
            this.parentClassName = parentClassName != null ? parentClassName.trim() : "";
            this.name = name != null ? name.trim() : "";
            this.id = id != null && !id.trim().isEmpty() ? id.trim() : buildSubclassId(this.parentClassName, this.name);
            this.summary = summary != null ? summary : "";
            this.unlockLevel = Math.max(1, Math.min(20, unlockLevel));
            this.source = source != null ? source : SOURCE_HOMEBREW;
            this.featuresByLevel = featuresByLevel != null ? featuresByLevel : new TreeMap<>();
            this.bonusSpellsByLevel = bonusSpellsByLevel != null ? bonusSpellsByLevel : new TreeMap<>();
            this.bonusSpellLevels = bonusSpellLevels != null ? bonusSpellLevels : new LinkedHashMap<>();
            this.alwaysPreparedBonusSpells = alwaysPreparedBonusSpells;
            this.overrideCasterType = overrideCasterType;
            this.overrideSpellAbility = overrideSpellAbility;
            this.extraArmorProficiencies = extraArmorProficiencies != null ? extraArmorProficiencies : Collections.emptyList();
            this.extraWeaponProficiencies = extraWeaponProficiencies != null ? extraWeaponProficiencies : Collections.emptyList();
            this.extraToolProficiencies = extraToolProficiencies != null ? extraToolProficiencies : Collections.emptyList();
            this.aliases = aliases != null ? aliases : Collections.emptyList();
        }

        public boolean isHomebrew() {
            return SOURCE_HOMEBREW.equals(source);
        }

        public boolean isSrd() {
            return SOURCE_SRD.equals(source);
        }

        public boolean matches(String subclassName) {
            if (subclassName == null || subclassName.trim().isEmpty()) return false;
            String f = CompendiumRepository.fold(subclassName.trim());
            if (f.equals(CompendiumRepository.fold(name)) || f.equals(CompendiumRepository.fold(id))) return true;
            for (String a : aliases) if (f.equals(CompendiumRepository.fold(a))) return true;
            return false;
        }

        public List<LevelFeature> getFeaturesAt(int classLevel) {
            List<LevelFeature> l = featuresByLevel.get(classLevel);
            return l != null ? new ArrayList<>(l) : new ArrayList<>();
        }

        /** Capacités des niveaux de classe {@code from..to} inclus. */
        public List<LevelFeature> getFeaturesBetween(int from, int to) {
            List<LevelFeature> out = new ArrayList<>();
            for (Map.Entry<Integer, List<LevelFeature>> e : featuresByLevel.entrySet()) {
                if (e.getKey() >= from && e.getKey() <= to) out.addAll(e.getValue());
            }
            return out;
        }

        /** Sorts accordés jusqu'au niveau de classe donné (inclus). */
        public List<BonusSpell> getBonusSpellsUpTo(int classLevel) {
            List<BonusSpell> out = new ArrayList<>();
            for (Map.Entry<Integer, List<String>> e : bonusSpellsByLevel.entrySet()) {
                if (e.getKey() > classLevel) continue;
                for (String n : e.getValue()) {
                    Integer sl = bonusSpellLevels.get(n);
                    out.add(new BonusSpell(n, sl != null ? sl : 1, e.getKey()));
                }
            }
            return out;
        }

        public List<BonusSpell> getBonusSpellsAt(int classLevel) {
            List<BonusSpell> out = new ArrayList<>();
            List<String> l = bonusSpellsByLevel.get(classLevel);
            if (l == null) return out;
            for (String n : l) {
                Integer sl = bonusSpellLevels.get(n);
                out.add(new BonusSpell(n, sl != null ? sl : 1, classLevel));
            }
            return out;
        }

        /** Description lisible (compendium, aperçu de montée de niveau). */
        public String describe() {
            StringBuilder sb = new StringBuilder();
            sb.append("Sous-classe de ").append(parentClassName).append(" • déblocage au niveau ")
                    .append(unlockLevel).append(" de classe • ").append(source);
            if (!summary.isEmpty()) sb.append("\n").append(summary);
            if ("third".equals(overrideCasterType)) {
                sb.append("\nIncantation (tiers-lanceur, ").append(overrideSpellAbility != null ? overrideSpellAbility.toUpperCase(Locale.ROOT) : "?")
                        .append(") : compte pour niveau/3 dans le calcul multiclasse.");
            }
            List<String> profs = new ArrayList<>();
            profs.addAll(extraArmorProficiencies);
            profs.addAll(extraWeaponProficiencies);
            profs.addAll(extraToolProficiencies);
            if (!profs.isEmpty()) sb.append("\nMaîtrises accordées : ").append(String.join(", ", profs));
            for (Map.Entry<Integer, List<LevelFeature>> e : featuresByLevel.entrySet()) {
                for (LevelFeature f : e.getValue()) {
                    sb.append("\n• Niv. ").append(e.getKey()).append(" — ").append(f.name).append(" : ").append(f.desc);
                }
            }
            if (!bonusSpellsByLevel.isEmpty()) {
                sb.append(alwaysPreparedBonusSpells ? "\nSorts toujours préparés :" : "\nSorts ajoutés à la liste de classe :");
                for (Map.Entry<Integer, List<String>> e : bonusSpellsByLevel.entrySet()) {
                    sb.append("\n  Niv. ").append(e.getKey()).append(" : ").append(String.join(", ", e.getValue()));
                }
            }
            return sb.toString();
        }
    }

    public static String buildSubclassId(String parentClassName, String subclassName) {
        String p = CompendiumRepository.fold(parentClassName).replaceAll("[^a-z0-9]+", "_");
        String n = CompendiumRepository.fold(subclassName).replaceAll("[^a-z0-9]+", "_");
        return ("sc_" + p + "_" + n).replaceAll("_+", "_").replaceAll("_$", "");
    }

    /** Construction compacte des tables de sous-classes. */
    private static final class SubBuilder {
        private final String parent;
        private final String name;
        private final String source;
        private String summary = "";
        private Integer unlock;
        private final Map<Integer, List<LevelFeature>> feats = new TreeMap<>();
        private final Map<Integer, List<String>> spells = new TreeMap<>();
        private final Map<String, Integer> spellLevels = new LinkedHashMap<>();
        private boolean alwaysPrepared;
        private String caster;
        private String ability;
        private final List<String> armor = new ArrayList<>();
        private final List<String> weapons = new ArrayList<>();
        private final List<String> tools = new ArrayList<>();
        private final List<String> aliases = new ArrayList<>();

        SubBuilder(String parent, String name, String source) {
            this.parent = parent;
            this.name = name;
            this.source = source;
        }

        SubBuilder summary(String s) { this.summary = s; return this; }
        SubBuilder unlock(int lvl) { this.unlock = lvl; return this; }
        SubBuilder alias(String... a) { aliases.addAll(Arrays.asList(a)); return this; }
        SubBuilder armor(String... a) { armor.addAll(Arrays.asList(a)); return this; }
        SubBuilder weapons(String... a) { weapons.addAll(Arrays.asList(a)); return this; }
        SubBuilder tools(String... a) { tools.addAll(Arrays.asList(a)); return this; }
        SubBuilder caster(String type, String ab) { this.caster = type; this.ability = ab; return this; }
        SubBuilder prepared() { this.alwaysPrepared = true; return this; }

        SubBuilder feat(int lvl, String n, String d) {
            List<LevelFeature> l = feats.get(lvl);
            if (l == null) {
                l = new ArrayList<>();
                feats.put(lvl, l);
            }
            l.add(new LevelFeature(lvl, n, name, d));
            return this;
        }

        SubBuilder spells(int classLvl, int spellLvl, String... names) {
            List<String> l = spells.get(classLvl);
            if (l == null) {
                l = new ArrayList<>();
                spells.put(classLvl, l);
            }
            for (String n : names) {
                l.add(n);
                spellLevels.put(n, spellLvl);
            }
            return this;
        }

        SubclassDefinition build() {
            int u = unlock != null ? unlock : getSubclassUnlockLevel(parent);
            return new SubclassDefinition(null, parent, name, summary, u, source, feats, spells, spellLevels,
                    alwaysPrepared, caster, ability, armor, weapons, tools, aliases);
        }

        void register() {
            SubclassDefinition d = build();
            STATIC_SUBCLASSES.put(subclassKey(d.parentClassName, d.name), d);
        }
    }

    private static String subclassKey(String parent, String name) {
        return CompendiumRepository.fold(parent) + "::" + CompendiumRepository.fold(name);
    }

    /** Sous-classes embarquées (SRD / Manuel des joueurs / homebrew du projet). */
    private static final Map<String, SubclassDefinition> STATIC_SUBCLASSES = new LinkedHashMap<>();
    /** Sous-classes externes par provenance ("homebrew", "open5e") : remplacées en bloc, jamais destructives. */
    private static final Map<String, List<SubclassDefinition>> EXTERNAL_SUBCLASSES = new LinkedHashMap<>();

    /** Table des tiers-lanceurs (Chevalier occulte, Escroc arcanique) par niveau de classe. */
    private static final int[][] THIRD_CASTER_SLOTS = {
            {0,0,0,0,0,0,0,0,0}, {0,0,0,0,0,0,0,0,0}, {0,0,0,0,0,0,0,0,0},
            {2,0,0,0,0,0,0,0,0}, {3,0,0,0,0,0,0,0,0}, {3,0,0,0,0,0,0,0,0}, {3,0,0,0,0,0,0,0,0},
            {4,2,0,0,0,0,0,0,0}, {4,2,0,0,0,0,0,0,0}, {4,2,0,0,0,0,0,0,0}, {4,3,0,0,0,0,0,0,0},
            {4,3,0,0,0,0,0,0,0}, {4,3,0,0,0,0,0,0,0}, {4,3,2,0,0,0,0,0,0}, {4,3,2,0,0,0,0,0,0},
            {4,3,2,0,0,0,0,0,0}, {4,3,3,0,0,0,0,0,0}, {4,3,3,0,0,0,0,0,0}, {4,3,3,0,0,0,0,0,0},
            {4,3,3,1,0,0,0,0,0}, {4,3,3,1,0,0,0,0,0}
    };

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

    // ------------------------------------------------------------------------------------------
    // Sous-classes (D&D 5e 2014). Capacités indexées par niveau de la classe parente.
    // ------------------------------------------------------------------------------------------

    // Déclaré avant le bloc statique qui l'utilise (ordre d'initialisation).
    /** Correspondances anglais (Open5e) -> classes françaises du compendium. */
    private static final String[][] CLASS_ALIASES = {
            {"Barbare", "barbarian"}, {"Barde", "bard"}, {"Clerc", "cleric"}, {"Druide", "druid"},
            {"Ensorceleur", "sorcerer"}, {"Guerrier", "fighter"}, {"Magicien", "wizard"}, {"Moine", "monk"},
            {"Occultiste", "warlock", "sorcier"}, {"Paladin", "paladin"}, {"Rôdeur", "ranger", "rodeur"},
            {"Roublard", "rogue"}
    };

    static {
        final String SRD = SubclassDefinition.SOURCE_SRD;
        final String PHB = SubclassDefinition.SOURCE_PHB;
        final String HB = SubclassDefinition.SOURCE_HOMEBREW;

        // Barbare — Voie primitive (niv. 3)
        new SubBuilder("Barbare", "Voie du Berserker", SRD).alias("Path of the Berserker", "Berserker")
                .summary("Rage pure, frénésie et représailles.")
                .feat(3, "Frénésie", "En rage, permet une attaque d'arme de mêlée en action bonus à chaque tour (1 niveau d'épuisement à la fin).")
                .feat(6, "Rage aveugle", "Immunisé contre les états charmé et effrayé pendant la rage.")
                .feat(10, "Présence intimidante", "Action : effraie une créature à 9 m (JS de Sagesse).")
                .feat(14, "Représailles", "Réaction : attaque de mêlée contre une créature à 1,50 m qui vous inflige des dégâts.")
                .register();
        new SubBuilder("Barbare", "Voie du Guerrier totem", PHB).alias("Path of the Totem Warrior", "Totem Warrior")
                .summary("Esprit animal guide (ours, aigle, loup…).")
                .feat(3, "Chercheur d'esprit", "Lance Communication avec les animaux et Sens animal en rituel.")
                .feat(3, "Esprit totem", "Choix d'un totem (ours, aigle, loup) modifiant la rage.")
                .feat(6, "Aspect de la bête", "Bénéfice permanent lié à l'animal choisi.")
                .feat(10, "Marcheur spirituel", "Lance Communion avec la nature en rituel.")
                .feat(14, "Lien totémique", "Bénéfice de rage supplémentaire lié à l'animal choisi.")
                .register();

        // Barde — Collège bardique (niv. 3)
        new SubBuilder("Barde", "Collège du Savoir", SRD).alias("College of Lore", "Lore")
                .summary("Érudition, compétences supplémentaires et Mots cinglants.")
                .feat(3, "Compétences supplémentaires", "Maîtrise de trois compétences au choix.")
                .feat(3, "Mots cinglants", "Réaction : dépense une Inspiration bardique pour réduire un jet d'attaque, de caractéristique ou de dégâts adverse.")
                .feat(6, "Secrets magiques supplémentaires", "Apprend deux sorts de n'importe quelle classe.")
                .feat(14, "Talent inégalé", "Ajoute un dé d'Inspiration bardique à ses propres tests de caractéristique.")
                .register();
        new SubBuilder("Barde", "Collège de la Vaillance", PHB).alias("College of Valor", "Valor")
                .summary("Barde guerrier inspirant au combat.")
                .armor("armures intermédiaires", "boucliers").weapons("armes de guerre")
                .feat(3, "Maîtrises supplémentaires", "Armures intermédiaires, boucliers et armes de guerre.")
                .feat(3, "Inspiration au combat", "L'Inspiration bardique peut s'ajouter aux dégâts ou à la CA.")
                .feat(6, "Attaque supplémentaire", "Deux attaques par action Attaquer.")
                .feat(14, "Magie de combat", "Après avoir lancé un sort par une action, attaque d'arme en action bonus.")
                .register();

        // Clerc — Domaine divin (niv. 1), sorts de domaine toujours préparés
        new SubBuilder("Clerc", "Domaine de la Vie", SRD).alias("Life Domain", "Life").prepared()
                .summary("Soins renforcés et armures lourdes.")
                .armor("armures lourdes")
                .feat(1, "Maîtrise supplémentaire", "Maîtrise des armures lourdes.")
                .feat(1, "Disciple de la vie", "Les sorts de soins de niveau 1+ rendent 2 + niveau du sort PV supplémentaires.")
                .feat(2, "Conduit divin : Préservation de la vie", "Répartit 5 × niveau de clerc PV entre les créatures à 9 m (jusqu'à la moitié de leurs PV max).")
                .feat(6, "Guérisseur béni", "Soigner autrui vous rend 2 + niveau du sort PV.")
                .feat(8, "Frappe divine", "Une fois par tour, +1d8 dégâts radiants avec une arme (2d8 au niv. 14).")
                .feat(17, "Guérison suprême", "Les dés de soins des sorts donnent leur valeur maximale.")
                .spells(1, 1, "Bénédiction", "Soins")
                .spells(3, 2, "Restauration partielle", "Arme spirituelle")
                .spells(5, 3, "Lueur d'espoir", "Retour à la vie")
                .spells(7, 4, "Protection contre la mort", "Gardien de la foi")
                .spells(9, 5, "Soins de groupe", "Rappel à la vie")
                .register();
        new SubBuilder("Clerc", "Domaine de la Lumière", PHB).alias("Light Domain", "Light").prepared()
                .summary("Feu et lumière radieuse.")
                .feat(1, "Sort mineur supplémentaire", "Apprend le tour de magie Lumière.")
                .feat(1, "Illumination protectrice", "Réaction : impose le désavantage à un attaquant visible à 9 m (mod. SAG fois / repos long).")
                .feat(2, "Conduit divin : Radiance de l'aube", "Dissipe les ténèbres magiques ; 2d10 + niveau de clerc dégâts radiants à 9 m (JS CON).")
                .feat(6, "Illumination améliorée", "Illumination protectrice protège aussi les alliés.")
                .feat(8, "Incantation puissante", "Ajoute le mod. SAG aux dégâts des tours de magie de clerc.")
                .feat(17, "Couronne de lumière", "Aura de lumière : désavantage aux JS des ennemis contre le feu et le radiant.")
                .spells(1, 1, "Mains brûlantes", "Lueurs féeriques")
                .spells(3, 2, "Sphère de feu", "Rayon ardent")
                .spells(5, 3, "Lumière du jour", "Boule de feu")
                .spells(7, 4, "Gardien de la foi", "Mur de feu")
                .spells(9, 5, "Colonne de flamme", "Scrutation")
                .register();
        {
            // Homebrew du projet : capacités reprises de la fiche « Domaine de la Relique vivante ».
            SubBuilder relic = new SubBuilder("Clerc", "Domaine de la Relique vivante", HB)
                    .summary("Domaine homebrew : purification et réapprovisionnement divin.");
            ClassDefinition relicDef = CLASSES.get("Domaine de la Relique vivante");
            if (relicDef != null) {
                for (LevelFeature f : relicDef.features) {
                    if (f == null || f.name.startsWith("Amélioration") || f.name.startsWith("Destruction")) continue;
                    relic.feat(f.level, f.name, f.desc);
                }
            }
            relic.register();
        }

        // Druide — Cercle druidique (niv. 2)
        new SubBuilder("Druide", "Cercle de la Terre", SRD).alias("Circle of the Land", "Land").prepared()
                .summary("Sorts de cercle selon le terrain choisi (à ajouter manuellement : arctique, côte, désert, forêt…).")
                .feat(2, "Sort mineur supplémentaire", "Apprend un tour de magie de druide supplémentaire.")
                .feat(2, "Récupération naturelle", "Au repos court, récupère des emplacements (total ≤ moitié du niveau de druide, arrondi sup.).")
                .feat(3, "Sorts de cercle", "Sorts toujours préparés selon le terrain choisi (niv. 3, 5, 7, 9).")
                .feat(6, "Traversée des terrains", "Le terrain difficile non magique ne coûte pas de déplacement supplémentaire.")
                .feat(10, "Protection de la nature", "Immunisé contre le poison, les maladies, et ne peut être charmé/effrayé par élémentaires et fées.")
                .feat(14, "Sanctuaire naturel", "Les bêtes et plantes doivent réussir un JS de Sagesse pour vous attaquer.")
                .register();
        new SubBuilder("Druide", "Cercle de la Lune", PHB).alias("Circle of the Moon", "Moon")
                .summary("Forme sauvage de combat.")
                .feat(2, "Forme sauvage de combat", "Forme sauvage en action bonus ; soins en dépensant des emplacements.")
                .feat(2, "Formes de cercle", "Bêtes de FP 1 (puis niveau / 3).")
                .feat(6, "Frappe primitive", "Les attaques en forme de bête sont magiques.")
                .feat(10, "Forme sauvage élémentaire", "Deux utilisations de Forme sauvage pour devenir un élémentaire.")
                .feat(14, "Mille formes", "Lance Modification d'apparence à volonté.")
                .register();

        // Ensorceleur — Origine magique (niv. 1)
        new SubBuilder("Ensorceleur", "Lignée draconique", SRD).alias("Draconic Bloodline", "Draconic")
                .summary("Ascendance draconique : résilience et affinité élémentaire.")
                .feat(1, "Ancêtre dragon", "Type de dragon choisi ; avantage aux tests de Charisme avec les dragons.")
                .feat(1, "Résilience draconique", "+1 PV par niveau d'ensorceleur ; CA 13 + mod. DEX sans armure.")
                .feat(6, "Affinité élémentaire", "+ mod. CHA aux dégâts du type de l'ancêtre ; résistance pour 1 point de sorcellerie.")
                .feat(14, "Ailes de dragon", "Vitesse de vol égale à la vitesse.")
                .feat(18, "Présence draconique", "5 points de sorcellerie : aura de terreur ou de fascination (18 m).")
                .register();
        new SubBuilder("Ensorceleur", "Magie sauvage", PHB).alias("Wild Magic")
                .summary("Magie chaotique et déferlements.")
                .feat(1, "Déferlement de magie sauvage", "Après un sort de niveau 1+, le MD peut faire lancer un d20 (1 = table de magie sauvage).")
                .feat(1, "Marées du chaos", "Avantage à un jet d'attaque, test ou JS (1 fois / repos long).")
                .feat(6, "Chance infléchie", "Réaction, 2 points de sorcellerie : ±1d4 au jet d'une créature visible.")
                .feat(14, "Chaos contrôlé", "Lance deux fois sur la table de magie sauvage et choisit.")
                .feat(18, "Bombardement de sorts", "Relance un dé de dégâts au maximum et l'ajoute (1 fois par tour).")
                .register();

        // Guerrier — Archétype martial (niv. 3)
        new SubBuilder("Guerrier", "Champion", SRD).alias("Champion")
                .summary("Excellence martiale simple : critiques élargis.")
                .feat(3, "Critique amélioré", "Vos attaques avec une arme infligent un coup critique sur un jet de 19 ou 20.")
                .feat(7, "Athlète remarquable", "+ moitié du bonus de maîtrise aux tests FOR/DEX/CON non maîtrisés.")
                .feat(10, "Style de combat supplémentaire", "Choisit un second style de combat.")
                .feat(15, "Critique supérieur", "Coup critique sur 18 à 20.")
                .feat(18, "Survivant", "Récupère 5 + mod. CON PV par tour sous la moitié des PV.")
                .register();
        new SubBuilder("Guerrier", "Maître de guerre", PHB).alias("Battle Master")
                .summary("Manœuvres alimentées par des dés de supériorité.")
                .feat(3, "Supériorité martiale", "3 manœuvres, 4 dés de supériorité (d8) rechargés au repos court.")
                .feat(3, "Étudiant de la guerre", "Maîtrise d'un type d'outils d'artisan.")
                .feat(7, "Jauger l'adversaire", "1 minute d'observation pour comparer ses capacités à une créature.")
                .feat(10, "Supériorité martiale améliorée", "Dés de supériorité d10.")
                .feat(15, "Implacable", "Récupère un dé de supériorité à l'initiative s'il n'en a plus.")
                .feat(18, "Supériorité martiale améliorée (d12)", "Dés de supériorité d12.")
                .register();
        new SubBuilder("Guerrier", "Chevalier occulte", PHB).alias("Eldritch Knight")
                .summary("Tiers-lanceur (Intelligence, liste de magicien : abjuration et évocation surtout).")
                .caster("third", "int")
                .feat(3, "Incantation", "Sorts de magicien (INT) ; emplacements de tiers-lanceur.")
                .feat(3, "Lien avec une arme", "Lie jusqu'à deux armes : impossible à désarmer, rappel en action bonus.")
                .feat(7, "Magie de guerre", "Après un tour de magie par une action, attaque d'arme en action bonus.")
                .feat(10, "Frappe occulte", "Une cible touchée a le désavantage à son prochain JS contre vos sorts.")
                .feat(15, "Charge arcanique", "Fougue : téléportation de 9 m.")
                .feat(18, "Magie de guerre améliorée", "Après un sort par une action, attaque d'arme en action bonus.")
                .register();

        // Magicien — Tradition arcanique (niv. 2)
        new SubBuilder("Magicien", "École d'Évocation", SRD).alias("School of Evocation", "Evocation", "Évocation")
                .summary("Évocateur : sculpter les sorts et renforcer les dégâts.")
                .feat(2, "Évocateur savant", "Copier un sort d'évocation coûte moitié moins d'or et de temps.")
                .feat(2, "Sculpter les sorts", "Protège 1 + niveau du sort créatures de vos sorts d'évocation.")
                .feat(6, "Sort mineur puissant", "Les tours de magie à JS infligent la moitié des dégâts en cas de réussite.")
                .feat(10, "Évocation renforcée", "+ mod. INT aux dégâts d'un sort d'évocation de magicien.")
                .feat(14, "Surcharge", "Dégâts maximaux d'un sort de niveau 5 ou moins (puis dégâts nécrotiques en cas de réutilisation).")
                .register();
        new SubBuilder("Magicien", "École d'Abjuration", PHB).alias("School of Abjuration", "Abjuration")
                .summary("Protections arcaniques.")
                .feat(2, "Abjurateur savant", "Copier un sort d'abjuration coûte moitié moins.")
                .feat(2, "Protection arcanique", "Lancer une abjuration crée une protection de 2 × niveau + mod. INT PV.")
                .feat(6, "Protection projetée", "Réaction : la protection absorbe les dégâts d'un allié à 9 m.")
                .feat(10, "Abjuration améliorée", "Ajoute la maîtrise aux tests de caractéristique des abjurations (Contresort, Dissipation).")
                .feat(14, "Résistance aux sorts", "Avantage aux JS contre les sorts ; résistance aux dégâts des sorts.")
                .register();
        new SubBuilder("Magicien", "École de Nécromancie", PHB).alias("School of Necromancy", "Necromancy", "Nécromancie")
                .summary("Maître de la mort et des morts-vivants.")
                .feat(2, "Nécromancien savant", "Copier un sort de nécromancie coûte moitié moins.")
                .feat(2, "Moisson macabre", "Tuer avec un sort rend 2 × niveau du sort PV (3 × pour la nécromancie).")
                .feat(6, "Serviteurs morts-vivants", "Animation des morts : une créature de plus, PV et dégâts améliorés.")
                .feat(10, "Habitué à la non-mort", "Résistance nécrotique ; PV max non réductibles.")
                .feat(14, "Commandement des morts-vivants", "Action : prend le contrôle d'un mort-vivant (JS CHA).")
                .register();

        // Moine — Tradition monastique (niv. 3)
        new SubBuilder("Moine", "Voie de la Main ouverte", SRD).alias("Way of the Open Hand", "Open Hand")
                .summary("Maître du combat à mains nues.")
                .feat(3, "Technique de la main ouverte", "Déluge de coups : renverser, repousser ou priver de réaction.")
                .feat(6, "Plénitude du corps", "Action : récupère 3 × niveau de moine PV (1 fois / repos long).")
                .feat(11, "Tranquillité", "Effet de Sanctuaire après un repos long.")
                .feat(17, "Paume vibratoire", "3 points de ki : vibrations mortelles (JS CON ou 0 PV).")
                .register();
        new SubBuilder("Moine", "Voie de l'Ombre", PHB).alias("Way of Shadow", "Shadow")
                .summary("Ninja des ténèbres.")
                .feat(3, "Arts de l'ombre", "2 points de ki : Ténèbres, Vision dans le noir, Passage sans trace, Silence.")
                .feat(6, "Pas de l'ombre", "Téléportation de 18 m entre zones d'ombre, avantage à la prochaine attaque.")
                .feat(11, "Cape d'ombres", "Invisible dans la pénombre ou les ténèbres.")
                .feat(17, "Opportuniste", "Réaction : attaque une créature touchée par un allié à 1,50 m.")
                .register();

        // Occultiste — Patron d'outremonde (niv. 1), sorts ajoutés à la liste (non préparés d'office)
        new SubBuilder("Occultiste", "Le Fiélon", SRD).alias("The Fiend", "Fiend", "Fiélon")
                .summary("Pacte avec un fiélon des Plans inférieurs.")
                .feat(1, "Bénédiction du ténébreux", "Réduire un ennemi à 0 PV donne mod. CHA + niveau d'occultiste PV temporaires.")
                .feat(6, "Chance du ténébreux", "Ajoute 1d10 à un test ou JS (1 fois / repos court ou long).")
                .feat(10, "Résistance fiélonne", "Résistance à un type de dégâts choisi après chaque repos.")
                .feat(14, "Plongeon en enfer", "Envoie une créature touchée dans les Plans inférieurs (10d10 psychiques).")
                .spells(1, 1, "Mains brûlantes", "Injonction")
                .spells(3, 2, "Cécité/Surdité", "Rayon ardent")
                .spells(5, 3, "Boule de feu", "Nuage puant")
                .spells(7, 4, "Bouclier de feu", "Mur de feu")
                .spells(9, 5, "Colonne de flamme", "Sanctification")
                .register();
        new SubBuilder("Occultiste", "L'Archifée", PHB).alias("The Archfey", "Archfey", "Archifée")
                .summary("Pacte avec un seigneur féerique.")
                .feat(1, "Présence féerique", "Action : charme ou effraie les créatures dans un cube de 3 m (JS SAG).")
                .feat(6, "Échappée brumeuse", "Réaction aux dégâts : invisible et téléporté de 18 m.")
                .feat(10, "Défenses envoûtantes", "Immunisé contre charmé ; retourne le charme contre son auteur.")
                .feat(14, "Sombre délire", "Charme ou effraie une créature dans une illusion (1 minute).")
                .spells(1, 1, "Lueurs féeriques", "Sommeil")
                .spells(3, 2, "Apaisement des émotions", "Force fantasmagorique")
                .spells(5, 3, "Clignotement", "Croissance végétale")
                .spells(7, 4, "Domination de bête", "Invisibilité supérieure")
                .spells(9, 5, "Domination de personne", "Apparence trompeuse")
                .register();
        new SubBuilder("Occultiste", "Le Grand Ancien", PHB).alias("The Great Old One", "Great Old One", "Grand Ancien")
                .summary("Pacte avec une entité indicible.")
                .feat(1, "Esprit éveillé", "Télépathie à 9 m avec toute créature comprenant une langue.")
                .feat(6, "Bouclier entropique", "Réaction : désavantage à une attaque ; si elle rate, avantage contre l'attaquant.")
                .feat(10, "Bouclier de pensées", "Pensées illisibles ; résistance psychique et renvoi des dégâts psychiques.")
                .feat(14, "Création d'asservi", "Charme durablement un humanoïde inconscient.")
                .spells(1, 1, "Murmures dissonants", "Fou rire de Tasha")
                .spells(3, 2, "Détection des pensées", "Force fantasmagorique")
                .spells(5, 3, "Clairvoyance", "Communication à distance")
                .spells(7, 4, "Domination de bête", "Tentacules noirs d'Evard")
                .spells(9, 5, "Domination de personne", "Télékinésie")
                .register();

        // Paladin — Serment sacré (niv. 3), sorts de serment toujours préparés
        new SubBuilder("Paladin", "Serment de Dévotion", SRD).alias("Oath of Devotion", "Devotion").prepared()
                .summary("Idéaux du chevalier : honneur, devoir, pureté.")
                .feat(3, "Conduit divin : Arme sacrée", "+ mod. CHA aux jets d'attaque d'une arme pendant 1 minute.")
                .feat(3, "Conduit divin : Renvoi des impies", "Renvoie fiélons et morts-vivants (JS SAG).")
                .feat(7, "Aura de dévotion", "Vous et vos alliés à 3 m ne pouvez être charmés (9 m au niv. 18).")
                .feat(15, "Pureté d'esprit", "Effet permanent de Protection contre le mal et le bien.")
                .feat(20, "Nimbe sacré", "Aura de lumière solaire infligeant 10 dégâts radiants aux ennemis.")
                .spells(3, 1, "Protection contre le mal et le bien", "Sanctuaire")
                .spells(5, 2, "Restauration partielle", "Zone de vérité")
                .spells(9, 3, "Lueur d'espoir", "Dissipation de la magie")
                .spells(13, 4, "Liberté de mouvement", "Gardien de la foi")
                .spells(17, 5, "Communion", "Colonne de flamme")
                .register();
        new SubBuilder("Paladin", "Serment des Anciens", PHB).alias("Oath of the Ancients", "Ancients").prepared()
                .summary("Défense de la lumière et de la vie.")
                .feat(3, "Conduit divin : Courroux de la nature", "Entrave une créature avec des lianes spectrales.")
                .feat(3, "Conduit divin : Renvoi des infidèles", "Renvoie fées et fiélons (JS SAG).")
                .feat(7, "Aura de garde", "Vous et vos alliés à 3 m avez la résistance aux dégâts des sorts.")
                .feat(15, "Sentinelle immortelle", "Revient à 1 PV au lieu de tomber à 0 (1 fois / repos long).")
                .feat(20, "Champion antique", "Forme de puissance primordiale pendant 1 minute.")
                .spells(3, 1, "Frappe piégeuse", "Communication avec les animaux")
                .spells(5, 2, "Rayon de lune", "Foulée brumeuse")
                .spells(9, 3, "Croissance végétale", "Protection contre l'énergie")
                .spells(13, 4, "Tempête de grêle", "Peau de pierre")
                .spells(17, 5, "Communion avec la nature", "Passage par les arbres")
                .register();
        new SubBuilder("Paladin", "Serment de Vengeance", PHB).alias("Oath of Vengeance", "Vengeance").prepared()
                .summary("Punir les auteurs de grands méfaits.")
                .feat(3, "Conduit divin : Abjuration de l'ennemi", "Effraie et immobilise une créature (JS SAG).")
                .feat(3, "Conduit divin : Vœu d'inimitié", "Avantage aux attaques contre une créature pendant 1 minute.")
                .feat(7, "Vengeur implacable", "Après une attaque d'opportunité réussie, déplacement de la moitié de la vitesse.")
                .feat(15, "Âme de vengeance", "Réaction : attaque la cible du Vœu d'inimitié quand elle attaque.")
                .feat(20, "Ange vengeur", "Ailes et aura de terreur pendant 1 heure.")
                .spells(3, 1, "Fléau", "Marque du chasseur")
                .spells(5, 2, "Immobilisation de personne", "Foulée brumeuse")
                .spells(9, 3, "Hâte", "Protection contre l'énergie")
                .spells(13, 4, "Bannissement", "Porte dimensionnelle")
                .spells(17, 5, "Immobilisation de monstre", "Scrutation")
                .register();

        // Rôdeur — Archétype de rôdeur (niv. 3)
        new SubBuilder("Rôdeur", "Chasseur", SRD).alias("Hunter")
                .summary("Spécialiste de la traque des menaces.")
                .feat(3, "Proie du chasseur", "Tueur de colosses, Tueur de géants ou Briseur de hordes.")
                .feat(7, "Tactiques défensives", "Échapper à la horde, Défense contre les attaques multiples ou Volonté de fer.")
                .feat(11, "Attaques multiples", "Volée ou Attaque tourbillonnante.")
                .feat(15, "Défense du chasseur supérieure", "Esquive totale, Résistance aux coups ou Riposte.")
                .register();
        new SubBuilder("Rôdeur", "Maître des bêtes", PHB).alias("Beast Master")
                .summary("Combat aux côtés d'un compagnon animal.")
                .feat(3, "Compagnon du rôdeur", "Bête de FP 1/4 maximum agissant sur vos ordres.")
                .feat(7, "Entraînement exceptionnel", "Le compagnon peut Se précipiter, Se désengager, Esquiver ou Aider en action bonus.")
                .feat(11, "Fureur bestiale", "Le compagnon attaque deux fois.")
                .feat(15, "Partage des sorts", "Un sort ciblant vous-même affecte aussi le compagnon à 9 m.")
                .register();

        // Roublard — Archétype roublard (niv. 3)
        new SubBuilder("Roublard", "Voleur", SRD).alias("Thief")
                .summary("Cambrioleur agile.")
                .feat(3, "Mains lestes", "Action bonus : Escamotage, outils de voleur ou Utiliser un objet.")
                .feat(3, "Monte-en-l'air", "Escalade sans coût supplémentaire ; saut allongé de mod. DEX × 30 cm.")
                .feat(9, "Furtivité suprême", "Avantage à Discrétion si vous ne vous déplacez pas de plus de la moitié de la vitesse.")
                .feat(13, "Utilisation d'objets magiques", "Ignore les restrictions de classe, race et niveau des objets magiques.")
                .feat(17, "Réflexes de voleur", "Deux tours au premier round de combat.")
                .register();
        new SubBuilder("Roublard", "Assassin", PHB).alias("Assassin")
                .summary("Tueur à gages et maître du déguisement.")
                .tools("kit de déguisement", "kit d'empoisonneur")
                .feat(3, "Maîtrises supplémentaires", "Kit de déguisement et kit d'empoisonneur.")
                .feat(3, "Assassinat", "Avantage contre les créatures qui n'ont pas agi ; critique automatique sur une créature surprise.")
                .feat(9, "Expert en infiltration", "Crée de fausses identités.")
                .feat(13, "Imposteur", "Imite la voix, l'écriture et le comportement d'autrui.")
                .feat(17, "Frappe mortelle", "Sur une créature surprise : JS CON ou dégâts doublés.")
                .register();
        new SubBuilder("Roublard", "Escroc arcanique", PHB).alias("Arcane Trickster", "Arnaqueur arcanique")
                .summary("Tiers-lanceur (Intelligence, liste de magicien : enchantement et illusion surtout).")
                .caster("third", "int")
                .feat(3, "Incantation", "Sorts de magicien (INT) ; emplacements de tiers-lanceur.")
                .feat(3, "Main de mage escamoteuse", "Main de mage invisible pouvant voler, crocheter ou désamorcer.")
                .feat(9, "Embuscade magique", "Désavantage au JS contre vos sorts si vous êtes caché.")
                .feat(13, "Escroc polyvalent", "Action bonus : la main de mage donne l'avantage contre une créature.")
                .feat(17, "Voleur de sorts", "Réaction : vole un sort lancé contre vous (JS avec votre caractéristique).")
                .register();

        // Sous-classes homebrew listées par les classes homebrew du projet (sans table détaillée).
        for (ClassDefinition def : CLASSES.values()) {
            for (String scName : def.subclasses) {
                if (findStaticSubclass(def.name, scName) != null) continue;
                new SubBuilder(def.name, scName, isOfficialClass(def.name) ? PHB : HB)
                        .unlock(def.subclassUnlockLevel)
                        .summary("Sous-classe sans table détaillée dans le compendium : capacités à saisir sur la fiche.")
                        .register();
            }
        }
    }

    private static SubclassDefinition findStaticSubclass(String className, String subclassName) {
        String parent = canonicalClassName(className);
        for (SubclassDefinition d : STATIC_SUBCLASSES.values()) {
            if (CompendiumRepository.fold(d.parentClassName).equals(CompendiumRepository.fold(parent)) && d.matches(subclassName)) {
                return d;
            }
        }
        return null;
    }

    /** Nom de classe du compendium correspondant (« Cleric » -> « Clerc »), ou le nom d'origine nettoyé. */
    public static String canonicalClassName(String className) {
        if (className == null) return "";
        String clean = className.trim();
        String fast = TextNormalizer.canonicalClassOrNull(clean);
        if (fast != null) return fast;
        String f = CompendiumRepository.fold(clean);
        for (String[] row : CLASS_ALIASES) {
            for (String alias : row) {
                if (f.equals(CompendiumRepository.fold(alias))) return row[0];
            }
        }
        ClassDefinition def = getClassDef(clean);
        return def != null ? def.name : clean;
    }

    /** true pour les 12 classes officielles du Manuel des joueurs (2014). */
    public static boolean isOfficialClass(String className) {
        String c = canonicalClassName(className);
        for (String[] row : CLASS_ALIASES) if (row[0].equals(c)) return true;
        return false;
    }

    /**
     * Niveau de classe auquel la sous-classe se choisit (règles 5e 2014) :
     * 1 Clerc / Ensorceleur / Occultiste ; 2 Druide / Magicien ; 3 pour les autres classes officielles.
     * Classes homebrew : valeur déclarée par la classe, sinon par une sous-classe homebrew, sinon 3.
     */
    public static int getSubclassUnlockLevel(String className) {
        String c = canonicalClassName(className);
        switch (c) {
            case "Clerc":
            case "Ensorceleur":
            case "Occultiste":
                return 1;
            case "Druide":
            case "Magicien":
                return 2;
            case "Barbare":
            case "Barde":
            case "Guerrier":
            case "Moine":
            case "Paladin":
            case "Rôdeur":
            case "Roublard":
                return 3;
            default:
                break;
        }
        ClassDefinition def = getClassDef(c);
        if (def != null && def.subclassUnlockLevel >= 1) return Math.min(20, def.subclassUnlockLevel);
        synchronized (EXTERNAL_SUBCLASSES) {
            int best = -1;
            for (List<SubclassDefinition> l : EXTERNAL_SUBCLASSES.values()) {
                for (SubclassDefinition d : l) {
                    if (CompendiumRepository.fold(d.parentClassName).equals(CompendiumRepository.fold(c))) {
                        best = best < 0 ? d.unlockLevel : Math.min(best, d.unlockLevel);
                    }
                }
            }
            if (best > 0) return best;
        }
        return 3;
    }

    /** Sous-classes connues pour une classe : embarquées d'abord, puis homebrew et Open5e (sans doublon). */
    public static List<SubclassDefinition> getSubclassesForClass(String className) {
        List<SubclassDefinition> out = new ArrayList<>();
        if (className == null || className.trim().isEmpty()) return out;
        String parent = CompendiumRepository.fold(canonicalClassName(className));
        for (SubclassDefinition d : STATIC_SUBCLASSES.values()) {
            if (CompendiumRepository.fold(d.parentClassName).equals(parent)) out.add(d);
        }
        synchronized (EXTERNAL_SUBCLASSES) {
            for (List<SubclassDefinition> l : EXTERNAL_SUBCLASSES.values()) {
                for (SubclassDefinition d : l) {
                    if (!CompendiumRepository.fold(canonicalClassName(d.parentClassName)).equals(parent)) continue;
                    boolean dup = false;
                    for (SubclassDefinition o : out) {
                        if (o.matches(d.name)) {
                            dup = true;
                            break;
                        }
                    }
                    if (!dup) out.add(d);
                }
            }
        }
        return out;
    }

    /** Définition d'une sous-classe (nom, alias ou id), ou null si inconnue. */
    public static SubclassDefinition getSubclassDef(String className, String subclassName) {
        if (subclassName == null || subclassName.trim().isEmpty()) return null;
        for (SubclassDefinition d : getSubclassesForClass(className)) {
            if (d.matches(subclassName)) return d;
        }
        return null;
    }

    /** Sous-classes embarquées uniquement (SRD, Manuel des joueurs, homebrew du projet). */
    public static List<SubclassDefinition> getEmbeddedSubclasses() {
        return new ArrayList<>(STATIC_SUBCLASSES.values());
    }

    /** Toutes les sous-classes (embarquées + externes), pour le compendium. */
    public static List<SubclassDefinition> getAllSubclasses() {
        List<SubclassDefinition> out = new ArrayList<>(STATIC_SUBCLASSES.values());
        synchronized (EXTERNAL_SUBCLASSES) {
            for (List<SubclassDefinition> l : EXTERNAL_SUBCLASSES.values()) {
                for (SubclassDefinition d : l) {
                    boolean dup = false;
                    for (SubclassDefinition o : out) {
                        if (CompendiumRepository.fold(canonicalClassName(o.parentClassName))
                                .equals(CompendiumRepository.fold(canonicalClassName(d.parentClassName))) && o.matches(d.name)) {
                            dup = true;
                            break;
                        }
                    }
                    if (!dup) out.add(d);
                }
            }
        }
        return out;
    }

    /** Remplace les sous-classes d'une provenance ("homebrew", "open5e") ; les tables embarquées ne sont jamais modifiées. */
    public static void setExternalSubclasses(String sourceTag, List<SubclassDefinition> defs) {
        if (sourceTag == null) return;
        synchronized (EXTERNAL_SUBCLASSES) {
            if (defs == null || defs.isEmpty()) {
                EXTERNAL_SUBCLASSES.remove(sourceTag);
            } else {
                EXTERNAL_SUBCLASSES.put(sourceTag, new ArrayList<>(defs));
            }
        }
    }

    /** Sous-classe minimale (homebrew ou référence Open5e) sans capacités détaillées. */
    public static SubclassDefinition createCustomSubclass(String parentClassName, String name, int unlockLevel,
                                                          String summary, String source) {
        String parent = canonicalClassName(parentClassName);
        int u = unlockLevel >= 1 ? unlockLevel : getSubclassUnlockLevel(parent);
        return new SubclassDefinition(null, parent, name, summary, u, source,
                null, null, null, false, null, null, null, null, null, null);
    }

    /**
     * Prérequis de multiclassage (Manuel des joueurs, ch. 6) : chaque ligne doit être satisfaite
     * (ET), au moins une caractéristique de la ligne à 13 (OU). null = classe sans prérequis connu.
     */
    public static String[][] getMulticlassPrerequisites(String className) {
        switch (canonicalClassName(className)) {
            case "Barbare": return new String[][]{{"str"}};
            case "Barde": return new String[][]{{"cha"}};
            case "Clerc": return new String[][]{{"wis"}};
            case "Druide": return new String[][]{{"wis"}};
            case "Ensorceleur": return new String[][]{{"cha"}};
            case "Guerrier": return new String[][]{{"str", "dex"}};
            case "Magicien": return new String[][]{{"int"}};
            case "Moine": return new String[][]{{"dex"}, {"wis"}};
            case "Occultiste": return new String[][]{{"cha"}};
            case "Paladin": return new String[][]{{"str"}, {"cha"}};
            case "Rôdeur": return new String[][]{{"dex"}, {"wis"}};
            case "Roublard": return new String[][]{{"dex"}};
            default:
                if (RulesEngine.isArtificer(className)) return new String[][]{{"int"}};
                return null;
        }
    }

    /** Maîtrises obtenues en prenant la classe en multiclasse (jamais les maîtrises complètes de niveau 1). */
    public static List<String> getMulticlassProficiencies(String className) {
        switch (canonicalClassName(className)) {
            case "Barbare": return Arrays.asList("boucliers", "armes courantes", "armes de guerre");
            case "Barde": return Arrays.asList("armures légères", "une compétence", "un instrument de musique");
            case "Clerc": return Arrays.asList("armures légères", "armures intermédiaires", "boucliers");
            case "Druide": return Arrays.asList("armures légères", "armures intermédiaires", "boucliers (non métalliques)");
            case "Guerrier": return Arrays.asList("armures légères", "armures intermédiaires", "boucliers", "armes courantes", "armes de guerre");
            case "Moine": return Arrays.asList("armes courantes", "épées courtes");
            case "Paladin": return Arrays.asList("armures légères", "armures intermédiaires", "boucliers", "armes courantes", "armes de guerre");
            case "Rôdeur": return Arrays.asList("armures légères", "armures intermédiaires", "boucliers", "armes courantes", "armes de guerre", "une compétence");
            case "Roublard": return Arrays.asList("armures légères", "une compétence", "outils de voleur");
            case "Occultiste": return Arrays.asList("armures légères", "armes courantes");
            case "Ensorceleur":
            case "Magicien":
                return Collections.emptyList();
            default:
                return null;
        }
    }

    /**
     * Ressources de classe / sous-classe (5e 2014) calculées depuis la répartition des niveaux.
     * Conduit divin : une seule réserve en multiclasse Clerc / Paladin (on garde le plus grand nombre
     * d'utilisations ; reprendre la capacité n'en ajoute pas).
     */
    public static List<CharacterSheet.ResourcePool> computeClassResources(CharacterSheet s) {
        List<CharacterSheet.ResourcePool> out = new ArrayList<>();
        if (s == null) return out;
        final String SR = CharacterSheet.ResourcePool.SHORT_REST;
        final String LR = CharacterSheet.ResourcePool.LONG_REST;
        int channel = 0;
        String channelSource = "";
        for (CharacterSheet.ClassLevelEntry e : s.classLevels) {
            if (e == null) continue;
            int l = e.level;
            String c = canonicalClassName(e.className);
            SubclassDefinition sd = getSubclassDef(e.className, e.subclassName);
            switch (c) {
                case "Barbare": {
                    int rage = l >= 20 ? 99 : l >= 17 ? 6 : l >= 12 ? 5 : l >= 6 ? 4 : l >= 3 ? 3 : 2;
                    out.add(new CharacterSheet.ResourcePool("res_rage", l >= 20 ? "Rage (illimitée)" : "Rage", rage, LR, c, true));
                    break;
                }
                case "Barde": {
                    int cha = Math.max(1, CharacterSheet.getAbilityMod(s.getAbility("cha")));
                    // Source d'inspiration (niv. 5) : recharge au repos court.
                    out.add(new CharacterSheet.ResourcePool("res_bardic_inspiration", "Inspiration bardique (d"
                            + (l >= 15 ? 12 : l >= 10 ? 10 : l >= 5 ? 8 : 6) + ")", cha, l >= 5 ? SR : LR, c, true));
                    break;
                }
                case "Clerc":
                    if (l >= 2) {
                        int n = l >= 18 ? 3 : l >= 6 ? 2 : 1;
                        if (n > channel) {
                            channel = n;
                            channelSource = c;
                        }
                    }
                    break;
                case "Paladin":
                    out.add(new CharacterSheet.ResourcePool("res_lay_on_hands", "Imposition des mains (PV)", 5 * l, LR, c, true));
                    out.add(new CharacterSheet.ResourcePool("res_divine_sense", "Sens divin",
                            Math.max(1, 1 + CharacterSheet.getAbilityMod(s.getAbility("cha"))), LR, c, true));
                    if (l >= 3 && channel < 1) {
                        channel = 1;
                        channelSource = c;
                    }
                    break;
                case "Druide":
                    if (l >= 2 && l < 20) out.add(new CharacterSheet.ResourcePool("res_wild_shape", "Forme sauvage", 2, SR, c, true));
                    break;
                case "Ensorceleur":
                    if (l >= 2) out.add(new CharacterSheet.ResourcePool("res_sorcery_points", "Points de sorcellerie", l, LR, c, true));
                    break;
                case "Moine":
                    if (l >= 2) out.add(new CharacterSheet.ResourcePool("res_ki", "Ki", l, SR, c, true));
                    break;
                case "Guerrier":
                    out.add(new CharacterSheet.ResourcePool("res_second_wind", "Second souffle", 1, SR, c, true));
                    if (l >= 2) out.add(new CharacterSheet.ResourcePool("res_action_surge", "Fougue", l >= 17 ? 2 : 1, SR, c, true));
                    if (l >= 9) out.add(new CharacterSheet.ResourcePool("res_indomitable", "Indomptable", l >= 17 ? 3 : l >= 13 ? 2 : 1, LR, c, true));
                    if (sd != null && "Maître de guerre".equals(sd.name) && l >= 3) {
                        out.add(new CharacterSheet.ResourcePool("res_superiority_dice", "Dés de supériorité (d"
                                + (l >= 18 ? 12 : l >= 10 ? 10 : 8) + ")", l >= 15 ? 6 : l >= 7 ? 5 : 4, SR, sd.name, true));
                    }
                    break;
                default:
                    break;
            }
            if (sd != null && "Magie sauvage".equals(sd.name)) {
                out.add(new CharacterSheet.ResourcePool("res_tides_of_chaos", "Marées du chaos", 1, LR, sd.name, true));
            }
            if (sd != null && "Le Fiélon".equals(sd.name) && l >= 6) {
                out.add(new CharacterSheet.ResourcePool("res_dark_ones_luck", "Chance du ténébreux", 1, SR, sd.name, true));
            }
            if (sd != null && "Domaine de la Lumière".equals(sd.name)) {
                out.add(new CharacterSheet.ResourcePool("res_warding_flare", "Illumination protectrice",
                        Math.max(1, CharacterSheet.getAbilityMod(s.getAbility("wis"))), LR, sd.name, true));
            }
        }
        if (channel > 0) {
            out.add(new CharacterSheet.ResourcePool("res_channel_divinity", "Conduit divin", channel, SR, channelSource, true));
        }
        return out;
    }

    /** Table des tiers-lanceurs (niveau de classe 0..20). */
    public static int[] getThirdCasterSlots(int classLevel) {
        int lvl = Math.max(0, Math.min(20, classLevel));
        return Arrays.copyOf(THIRD_CASTER_SLOTS[lvl], 9);
    }

    /** Emplacements d'une classe seule en tenant compte d'une sous-classe tiers-lanceur. */
    public static int[] getSpellSlotsForClass(String className, String subclassName, int level) {
        ClassDefinition def = getClassDef(canonicalClassName(className));
        SubclassDefinition sd = getSubclassDef(className, subclassName);
        if ((def == null || "none".equals(def.casterType)) && sd != null
                && "third".equals(sd.overrideCasterType) && level >= sd.unlockLevel) {
            return getThirdCasterSlots(level);
        }
        return getSpellSlotsForClass(className, level);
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
            int[] pact = getPactMagic(lvl);
            int[] slots = new int[9];
            slots[pact[1] - 1] = pact[0];
            return slots;
        }
        return new int[]{0, 0, 0, 0, 0, 0, 0, 0, 0};
    }

    /** Table des lanceurs complets au niveau de lanceur donné (0..20 ; 0 = aucun emplacement). */
    public static int[] getFullCasterSlots(int casterLevel) {
        int lvl = Math.max(0, Math.min(20, casterLevel));
        return Arrays.copyOf(FULL_CASTER_SLOTS[lvl], 9);
    }

    /**
     * Magie de pacte de l'Occultiste : {nombre d'emplacements, niveau des emplacements}
     * pour un niveau d'Occultiste 1..20 ; {0, 0} si niveau <= 0.
     */
    public static int[] getPactMagic(int warlockLevel) {
        if (warlockLevel <= 0) return new int[]{0, 0};
        int lvl = Math.min(20, warlockLevel);
        int count = lvl == 1 ? 1 : (lvl <= 10 ? 2 : (lvl <= 16 ? 3 : 4));
        int slotLvl = Math.max(1, Math.min(5, (lvl + 1) / 2));
        return new int[]{count, slotLvl};
    }

    public static String buildCompendiumSummary(String className) {
        ClassDefinition def = getClassDef(className);
        if (def == null) {
            return "Classe personnalisée : sélectionnez une classe du compendium pour afficher ses dés de vie, sauvegardes et capacités par niveau.";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("CLASSE : ").append(def.name).append("\n");
        sb.append("• Dé de vie : d").append(def.hitDieSides).append(" par niveau\n");
        sb.append("• Jets de sauvegarde maîtrisés : ").append(String.join(", ", def.savingThrows).toUpperCase(Locale.ROOT)).append("\n");
        sb.append("• Caractéristique d'incantation : ").append("none".equals(def.spellAbility) ? "Aucune" : def.spellAbility.toUpperCase(Locale.ROOT)).append("\n");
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
        if (spell == null) return "";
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
            int effectiveSlot = Math.max(1, Math.min(9, Math.max(spell.level, upcastSlotLevel)));
            String tag = "[Amélioré Niv." + effectiveSlot + "]";
            if (baseNotes.contains(tag)) return baseNotes;
            return (baseNotes.isEmpty() ? "" : baseNotes + " • ") + tag;
        }
    }

}