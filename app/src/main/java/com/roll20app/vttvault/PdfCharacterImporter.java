package com.roll20app.vttvault;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import com.tom_roush.pdfbox.text.TextPosition;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PdfCharacterImporter {

    public static class ImportResult {
        public final CharacterSheet sheet;
        public final JSONObject jsonPayload;
        public final String extractedText;
        public final int pageCount;
        public final boolean hadSelectableText;

        public ImportResult(
                CharacterSheet sheet,
                JSONObject jsonPayload,
                String extractedText,
                int pageCount,
                boolean hadSelectableText
        ) {
            this.sheet = sheet;
            this.jsonPayload = jsonPayload;
            this.extractedText = extractedText;
            this.pageCount = pageCount;
            this.hadSelectableText = hadSelectableText;
        }
    }

    private static final class PositionedToken {
        final String text;
        final float x;
        final float y;
        final float pageWidth;

        PositionedToken(String text, float x, float y, float pageWidth) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.pageWidth = pageWidth > 0 ? pageWidth : 612f;
        }
    }

    private static final class PageZones {
        final int pageNumber;
        final List<String> leftCol;
        final List<String> centerCol;
        final List<String> rightCol;
        final List<String> allLines;

        PageZones(
                int pageNumber,
                List<String> leftCol,
                List<String> centerCol,
                List<String> rightCol,
                List<String> allLines
        ) {
            this.pageNumber = pageNumber;
            this.leftCol = leftCol;
            this.centerCol = centerCol;
            this.rightCol = rightCol;
            this.allLines = allLines;
        }
    }

    private static final List<String> KNOWN_CLASSES = Arrays.asList(
            "Thanatomancer Artificer", "Barde", "Bard", "Pugiliste", "Pugilist",
            "Artificier", "Artificer", "Clerc", "Cleric", "Magicien", "Wizard",
            "Ensorceleur", "Sorcerer", "Occultiste", "Warlock", "Druide", "Druid",
            "Paladin", "Guerrier", "Fighter", "Barbare", "Barbarian",
            "Roublard", "Rogue", "Moine", "Monk", "Rôdeur", "Ranger"
    );

    private static final List<String> KNOWN_RACES = Arrays.asList(
            "Né-de-dracoliche", "Éthérien Lumineux", "Éthérien Jumineux",
            "Lié à l'ombre", "Greffé", "Demi-Elfe", "Demi-Orc",
            "Drakéide", "Tieffelin", "Halfelin", "Humain", "Elfe", "Nain", "Gnome"
    );

    private static final List<String> KNOWN_ALIGNMENTS = Arrays.asList(
            "Loyal bon", "Neutre bon", "Chaotique bon",
            "Loyal neutre", "Neutre strict", "Neutre", "Chaotique neutre",
            "Loyal mauvais", "Neutre mauvais", "Chaotique mauvais"
    );

    private static final List<String> KNOWN_SPELLS = Arrays.asList(
            "Contact glacial", "Protection contre les armes", "Illusion mineure",
            "Sommeil", "Fou rire de Tasha", "Héroïsme", "Murmures dissonants",
            "Réparation", "Malcorith's Grim Gaze", "Trait de feu", "Toll the Dead",
            "Soul Scythe", "Identification", "Catapulte", "Alarme", "Graisse",
            "False Life", "Inflict Wounds", "Thaumaturgie", "Flamme sacrée",
            "Assistance", "Bénédiction", "Mot de guérison", "Flamme lugubre",
            "Fléau", "Soins", "Cérémonie", "Sanctuaire", "Purify Food and Drink",
            "Bouclier de la foi", "Trait de décomposition", "Detect Evil and Good",
            "Détection de la magie", "Blessure", "Éclair traçant", "Calm Emotions",
            "Silence", "Hold Person", "Prayer of Healing"
    );

    private static final List<String> CANTRIP_NAMES = Arrays.asList(
            "Contact glacial", "Protection contre les armes", "Illusion mineure",
            "Réparation", "Malcorith's Grim Gaze", "Trait de feu", "Toll the Dead",
            "Soul Scythe", "Thaumaturgie", "Flamme sacrée", "Assistance"
    );

    private static final List<String> KNOWN_FEATURES = Arrays.asList(
            "Ascendance draconique (Airain)",
            "Connaissance arcanique",
            "Vision dans le noir",
            "Touché par les tombes (Gravetouched)",
            "Résistance draconique",
            "Arme de souffle",
            "Incantation",
            "Inspiration bardique (d6)",
            "Touche-à-tout",
            "Chant reposant",
            "Voile d'ombre",
            "Fantôme dans la machine",
            "Amélioration mécanique",
            "Accointances avec la pègre",
            "Wraith's Reflex (1 Mortis, réaction)",
            "Artificiel vivant",
            "Veil Techniques (Mortis)",
            "Bricolage magique",
            "Imprégnation d'objet",
            "Corrupting Essence (1 Mortis)",
            "Précision du prédateur",
            "Résilience cousue dans la chair",
            "Type de créature (Créature artificielle)",
            "Tête Dure (Iron Chin)",
            "Reconstruction adaptative",
            "Harmonisation symbiotique",
            "Intention masquée",
            "Origines disparates",
            "Pugilat",
            "Connexion",
            "Connaissance des rue",
            "Amoché mais debout",
            "Sorts du domaine de la Relique vivante",
            "Ouïe éthérée",
            "Résilience lunaire",
            "Rayonnement lunaire",
            "Réapprovisionnement divin",
            "Héritage sacré",
            "Conduit divin: vague de pureté",
            "Affinité avec l'énergie négative",
            "Conduit divin: renvoi des morts-vivants",
            "Chercheur",
            "Conduit divin",
            "Rituel",
            "Incarnation divine",
            "Incorporel"
    );

    private static final Pattern SAVE_OR_SKILL_PREFIX = Pattern.compile(
            "^[O•●]?\\s*-?\\d+\\s+(Force|Dextérité|Constitution|Intelligence|Sagesse|Charisme|Acrobaties|Dressage|Arcanes|Athlétisme|Tromperie|Histoire|Perspicacité|Intimidation|Investigation|Médecine|Nature|Perception|Persuasion|Religion|Escamotage|Discrétion|Survie)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    private static final Pattern SPELL_HEADER_LINE = Pattern.compile(
            "^(abjuration|conjuration|divination|enchantment|evocation|illusion|necromancy|transmutation)\\s+(cantrip|[0-9])$",
            Pattern.CASE_INSENSITIVE
    );

    private PdfCharacterImporter() {}

    public static ImportResult importFromPdfUri(Context context, Uri uri) throws IOException {
        PDFBoxResourceLoader.init(context.getApplicationContext());
        String displayName = queryDisplayName(context, uri);

        StringBuilder structuredBuilder = new StringBuilder();
        int pages = 0;

        try (InputStream inputStream = context.getContentResolver().openInputStream(uri)) {
            if (inputStream == null) {
                throw new IOException("Impossible d'ouvrir le flux du fichier PDF.");
            }
            try (PDDocument doc = PDDocument.load(inputStream)) {
                pages = doc.getNumberOfPages();
                if (!doc.isEncrypted()) {
                    for (int p = 1; p <= pages; p++) {
                        List<PositionedToken> tokens = extractPageTokens(doc, p);
                        PageZones zones = buildPageZones(p, tokens);
                        structuredBuilder.append("=== PAGE ").append(p).append(" ===\n");
                        for (String line : zones.allLines) {
                            structuredBuilder.append(line).append('\n');
                        }
                        structuredBuilder.append('\n');
                    }
                }
            }
        }

        String normalized = structuredBuilder.toString().trim();
        boolean hasText = !normalized.replaceAll("=== PAGE \\d+ ===", "").trim().isEmpty();

        JSONObject jsonPayload = parseTextToJson(normalized, displayName);
        CharacterSheet sheet = buildSheetFromJson(jsonPayload, displayName);
        return new ImportResult(sheet, jsonPayload, normalized, pages, hasText);
    }

    public static CharacterSheet buildSheetFromJson(JSONObject json, String fallbackName) {
        CharacterSheet sheet = CharacterSheet.fromJson(json);
        sheet.id = "pdf_" + System.currentTimeMillis();
        if (sheet.name == null || sheet.name.trim().isEmpty()) {
            String cleanFallback = cleanFileTitle(fallbackName);
            sheet.name = !cleanFallback.isEmpty() ? cleanFallback : "Nouveau Personnage";
        }
        return sheet;
    }

    public static JSONObject createBlankTemplateJson(String fallbackName) throws JSONException {
        String cleanFallback = cleanFileTitle(fallbackName);
        String defaultName = !cleanFallback.isEmpty() ? cleanFallback : "Nouveau Personnage";

        JSONObject abilities = new JSONObject();
        abilities.put("str", 10);
        abilities.put("dex", 10);
        abilities.put("con", 10);
        abilities.put("int", 10);
        abilities.put("wis", 10);
        abilities.put("cha", 10);

        JSONObject saveProfs = new JSONObject();
        saveProfs.put("str", false);
        saveProfs.put("wis", false);
        saveProfs.put("con", false);
        saveProfs.put("dex", false);
        saveProfs.put("cha", false);
        saveProfs.put("int", false);

        JSONObject skillProfs = new JSONObject();
        skillProfs.put("nature", 0);
        skillProfs.put("survival", 0);
        skillProfs.put("medicine", 0);
        skillProfs.put("history", 0);
        skillProfs.put("acrobatics", 0);
        skillProfs.put("perception", 0);
        skillProfs.put("religion", 0);
        skillProfs.put("persuasion", 0);
        skillProfs.put("insight", 0);
        skillProfs.put("performance", 0);
        skillProfs.put("deception", 0);
        skillProfs.put("sleightOfHand", 0);
        skillProfs.put("stealth", 0);
        skillProfs.put("arcana", 0);
        skillProfs.put("investigation", 0);
        skillProfs.put("athletics", 0);
        skillProfs.put("intimidation", 0);
        skillProfs.put("animalHandling", 0);

        JSONObject coins = new JSONObject();
        coins.put("cp", 0);
        coins.put("sp", 0);
        coins.put("ep", 0);
        coins.put("gp", 0);
        coins.put("pp", 0);

        JSONArray deathSuccess = new JSONArray(Arrays.asList(false, false, false));
        JSONArray deathFail = new JSONArray(Arrays.asList(false, false, false));
        JSONArray spellSlotsUsed = new JSONArray(Arrays.asList(0, 0, 0, 0, 0, 0, 0, 0, 0));
        JSONArray spellSlotsMax = new JSONArray(Arrays.asList(0, 0, 0, 0, 0, 0, 0, 0, 0));

        JSONObject root = new JSONObject();
        root.put("id", "char_" + System.currentTimeMillis());
        root.put("name", defaultName);
        root.put("clazz", "Classe");
        root.put("subclass", "");
        root.put("level", 1);
        root.put("classLevels", new JSONArray());
        root.put("background", "");
        root.put("playerName", "");
        root.put("race", "");
        root.put("alignment", "");
        root.put("xp", "0");
        root.put("inspiration", false);
        root.put("abilities", abilities);
        root.put("saveProfs", saveProfs);
        root.put("skillProfs", skillProfs);
        root.put("proficiencies", "");
        root.put("ac", 10);
        root.put("speed", "9 m");
        root.put("hpMax", 10);
        root.put("hpCurrent", 10);
        root.put("hpTemp", 0);
        root.put("hitDiceTotal", "1d8");
        root.put("hitDiceCurrent", "1");
        root.put("deathSuccess", deathSuccess);
        root.put("deathFail", deathFail);
        root.put("attacks", new JSONArray());
        root.put("coins", coins);
        root.put("equipment", new JSONArray());
        root.put("traits", "");
        root.put("ideals", "");
        root.put("bonds", "");
        root.put("flaws", "");
        root.put("features", new JSONArray());
        root.put("appearance", "");
        root.put("backstory", "");
        root.put("spellcastingClass", "");
        root.put("spellAbility", "none");
        root.put("spellSlotsUsed", spellSlotsUsed);
        root.put("spellSlotsMax", spellSlotsMax);
        root.put("spells", new JSONArray());
        return root;
    }

    public static JSONObject parseTextToJson(String rawText, String fallbackName) {
        try {
            JSONObject root = createBlankTemplateJson(fallbackName);
            if (rawText == null || rawText.trim().isEmpty()) {
                return root;
            }

            List<PageZones> pages = splitIntoPageZones(rawText);
            List<String> allLines = new ArrayList<>();
            for (PageZones pz : pages) {
                allLines.addAll(pz.allLines);
            }

            boolean isBlankRoll20Sheet = rawText.contains("New Adventurer")
                    && !containsAnyKnownClass(rawText)
                    && !containsAnyKnownRace(rawText);

            for (PageZones pz : pages) {
                String nameLine = findLineBeforeLabelContaining(pz.allLines, "NOM DU PERSONNAGE");
                if (nameLine != null && !isLabelLine(nameLine)) {
                    root.put("name", "New Adventurer".equalsIgnoreCase(nameLine)
                            ? "Nouveau Personnage"
                            : nameLine);
                }

                if (!isBlankRoll20Sheet) {
                    String metaLine = findLineBeforeLabelContaining(pz.allLines, "POINTS D'EXPÉRIENCE");
                    if (metaLine != null) {
                        for (String r : KNOWN_RACES) {
                            if (containsWord(metaLine, r)) {
                                root.put("race", "Éthérien Jumineux".equalsIgnoreCase(r) ? "Éthérien Lumineux" : r);
                                break;
                            }
                        }
                        for (String a : KNOWN_ALIGNMENTS) {
                            if (containsWord(metaLine, a)) {
                                root.put("alignment", a);
                                break;
                            }
                        }
                        Matcher xpInMeta = Pattern.compile("\\b(\\d{1,7})\\b").matcher(metaLine);
                        String lastNum = null;
                        while (xpInMeta.find()) {
                            lastNum = xpInMeta.group(1);
                        }
                        if (lastNum != null) {
                            root.put("xp", lastNum);
                        }
                    }

                    String classHistLine = findLineBeforeLabelContaining(pz.allLines, "HISTORIQUE");
                    if (classHistLine != null && !isLabelLine(classHistLine)) {
                        Matcher histParen = Pattern.compile("([A-Za-zÀ-ÖØ-öø-ÿ'’\\-]+\\s*\\([^)]+\\))").matcher(classHistLine);
                        if (histParen.find()) {
                            root.put("background", histParen.group(1).trim());
                        }
                    }

                    Matcher hpMaxMatcher = Pattern.compile("Points de vie max\\s+(\\d{1,3})", Pattern.CASE_INSENSITIVE)
                            .matcher(joinLines(pz.allLines));
                    if (hpMaxMatcher.find()) {
                        int hpMax = clamp(parseIntSafe(hpMaxMatcher.group(1), root.optInt("hpMax", 10)), 1, 999);
                        root.put("hpMax", hpMax);
                        root.put("hpCurrent", hpMax);
                    }

                    String hpCurLine = findLineBeforeLabelContaining(pz.allLines, "POINTS DE VIE ACTUELS");
                    if (hpCurLine != null) {
                        Matcher m = Pattern.compile("\\b(\\d{1,3})\\b").matcher(hpCurLine);
                        if (m.find()) {
                            int hpMax = root.optInt("hpMax", 10);
                            root.put("hpCurrent", clamp(parseIntSafe(m.group(1), hpMax), 0, hpMax));
                        }
                    }

                    List<String> abilitySource = pz.leftCol.size() >= 6 ? pz.leftCol : pz.allLines;
                    JSONObject abilities = root.getJSONObject("abilities");
                    String[][] abilityDefs = {
                            {"str", "FORCE"},
                            {"dex", "DEXTÉRITÉ"},
                            {"con", "CONSTITUTION"},
                            {"int", "INTELLIGENCE"},
                            {"wis", "SAGESSE"},
                            {"cha", "CHARISME"}
                    };
                    for (String[] def : abilityDefs) {
                        Pattern p = Pattern.compile("^" + def[1] + "\\b(?:\\s+(-?\\d{1,2}))?", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
                        for (String line : abilitySource) {
                            if (SAVE_OR_SKILL_PREFIX.matcher(line).find()) {
                                continue;
                            }
                            Matcher m = p.matcher(line);
                            if (m.find() && m.group(1) != null) {
                                int val = parseIntSafe(m.group(1), -1);
                                if (val >= 3 && val <= 25) {
                                    abilities.put(def[0], val);
                                }
                                break;
                            }
                        }
                    }
                }
            }

            if (!isBlankRoll20Sheet) {
                if (root.optString("race", "").isEmpty()) {
                    for (String r : KNOWN_RACES) {
                        if (containsWord(rawText, r)) {
                            root.put("race", "Éthérien Jumineux".equalsIgnoreCase(r) ? "Éthérien Lumineux" : r);
                            break;
                        }
                    }
                }
                if (root.optString("alignment", "").isEmpty()) {
                    for (String a : KNOWN_ALIGNMENTS) {
                        if (containsWord(rawText, a)) {
                            root.put("alignment", a);
                            break;
                        }
                    }
                }

                String clazz = "";
                int level = 1;
                for (String line : allLines) {
                    for (String cls : KNOWN_CLASSES) {
                        Pattern p = Pattern.compile(
                                "\\b" + Pattern.quote(cls) + "\\b\\s*(?:niv(?:eau)?\\.?\\s*)?(\\d{1,2})",
                                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
                        );
                        Matcher m = p.matcher(line);
                        if (m.find()) {
                            clazz = cls;
                            level = clamp(parseIntSafe(m.group(1), 1), 1, 20);
                            break;
                        }
                    }
                    if (!clazz.isEmpty()) break;
                }
                if (clazz.isEmpty()) {
                    for (String cls : KNOWN_CLASSES) {
                        if (containsWord(rawText, cls)) {
                            clazz = cls;
                            break;
                        }
                    }
                }

                String subclass = "";
                Matcher subMatcher = Pattern.compile(
                        "(Collège (?:du|de la|des) [^\\n…]+|Domaine (?:du|de la|des) [^\\n…]+|Voie (?:du|de la|des) [^\\n…]+|Serment (?:du|de la|des) [^\\n…]+|Cercle (?:du|de la|des) [^\\n…]+|Thanatomancer)",
                        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
                ).matcher(rawText);
                if (subMatcher.find()) {
                    subclass = subMatcher.group(1).trim();
                }

                if (!clazz.isEmpty()) {
                    if (level <= 1) {
                        level = extractLevel(allLines, rawText);
                    }
                    root.put("clazz", clazz);
                    root.put("subclass", subclass);
                    root.put("level", level);

                    JSONArray classLevels = new JSONArray();
                    JSONObject clObj = new JSONObject();
                    clObj.put("className", clazz);
                    clObj.put("subclassName", subclass);
                    clObj.put("level", level);
                    classLevels.put(clObj);
                    root.put("classLevels", classLevels);

                    Dnd5eCompendium.ClassDefinition def = Dnd5eCompendium.getClassDef(clazz);
                    if (def != null) {
                        root.put("hitDiceTotal", level + "d" + def.hitDieSides);
                        root.put("hitDiceCurrent", String.valueOf(level));
                        if (!"none".equals(def.spellAbility)) {
                            root.put("spellAbility", def.spellAbility);
                            root.put("spellcastingClass", clazz);
                        }
                    }
                }

                Matcher speedMatcher = Pattern.compile("\\b(\\d{1,2}\\s*m)\\b", Pattern.CASE_INSENSITIVE).matcher(rawText);
                if (speedMatcher.find()) {
                    root.put("speed", speedMatcher.group(1).trim());
                }

                JSONObject coins = root.getJSONObject("coins");
                String[][] coinDefs = {
                        {"cp", "CP"},
                        {"sp", "SP"},
                        {"ep", "EP"},
                        {"gp", "GP"},
                        {"pp", "PP"}
                };
                for (String[] cd : coinDefs) {
                    Pattern p = Pattern.compile("\\b(\\d{1,6})\\s*" + cd[1] + "\\b", Pattern.CASE_INSENSITIVE);
                    Matcher m = p.matcher(rawText);
                    if (m.find()) {
                        coins.put(cd[0], parseIntSafe(m.group(1), 0));
                    }
                }

                JSONArray equipment = new JSONArray();
                Set<String> seenEq = new LinkedHashSet<>();
                for (String line : allLines) {
                    Matcher eqM = Pattern.compile("^(\\d{1,3})\\s+([A-Za-zÀ-ÖØ-öø-ÿ'’\\-+() ]{2,45})$").matcher(line);
                    if (eqM.find()) {
                        int qty = parseIntSafe(eqM.group(1), 1);
                        String itemName = eqM.group(2).trim();
                        if (qty >= 1 && qty <= 500 && seenEq.add(itemName.toLowerCase(Locale.ROOT))) {
                            JSONObject eqObj = new JSONObject();
                            eqObj.put("name", itemName);
                            eqObj.put("qty", qty);
                            equipment.put(eqObj);
                        }
                    }
                }
                root.put("equipment", equipment);

                Map<String, JSONObject> spellByKey = new LinkedHashMap<>();
                for (int i = 1; i < allLines.size(); i++) {
                    Matcher hdr = SPELL_HEADER_LINE.matcher(allLines.get(i).trim());
                    if (hdr.find()) {
                        String sName = allLines.get(i - 1).trim();
                        if (!sName.isEmpty() && !isLabelLine(sName)) {
                            String school = hdr.group(1).trim();
                            String lvlStr = hdr.group(2).trim();
                            int sLevel = "cantrip".equalsIgnoreCase(lvlStr) ? 0 : clamp(parseIntSafe(lvlStr, 1), 0, 9);
                            JSONObject spObj = new JSONObject();
                            spObj.put("level", sLevel);
                            spObj.put("name", sName);
                            spObj.put("school", school);
                            spObj.put("notes", "Importé depuis PDF");
                            spellByKey.put(sName.toLowerCase(Locale.ROOT), spObj);
                        }
                    }
                }
                for (String spellName : KNOWN_SPELLS) {
                    String k = spellName.toLowerCase(Locale.ROOT);
                    if (containsWord(rawText, spellName) && !spellByKey.containsKey(k)) {
                        boolean isCantrip = false;
                        for (String cName : CANTRIP_NAMES) {
                            if (cName.equalsIgnoreCase(spellName)) {
                                isCantrip = true;
                                break;
                            }
                        }
                        JSONObject spObj = new JSONObject();
                        spObj.put("level", isCantrip ? 0 : 1);
                        spObj.put("name", spellName);
                        spObj.put("school", "");
                        spObj.put("notes", "Importé depuis PDF");
                        spellByKey.put(k, spObj);
                    }
                }
                JSONArray spells = new JSONArray();
                for (JSONObject spObj : spellByKey.values()) {
                    spells.put(spObj);
                }
                root.put("spells", spells);

                JSONArray features = new JSONArray();
                Set<String> seenFeats = new LinkedHashSet<>();
                for (String feat : KNOWN_FEATURES) {
                    if (rawText.toLowerCase(Locale.ROOT).contains(feat.toLowerCase(Locale.ROOT))
                            && seenFeats.add(feat.toLowerCase(Locale.ROOT))) {
                        JSONObject fObj = new JSONObject();
                        fObj.put("name", feat);
                        fObj.put("source", "PDF");
                        fObj.put("desc", "Importé depuis fiche PDF");
                        features.put(fObj);
                    }
                }
                root.put("features", features);
            }

            root.put("backstory", rawText.length() > 6000 ? rawText.substring(0, 6000) : rawText);
            return root;
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private static boolean containsAnyKnownClass(String text) {
        for (String cls : KNOWN_CLASSES) {
            if (containsWord(text, cls)) return true;
        }
        return false;
    }

    private static boolean containsAnyKnownRace(String text) {
        for (String r : KNOWN_RACES) {
            if (containsWord(text, r)) return true;
        }
        return false;
    }

    private static List<PositionedToken> extractPageTokens(PDDocument doc, int pageNumber) throws IOException {
        final List<PositionedToken> tokens = new ArrayList<>();
        final float pageWidth = doc.getPage(pageNumber - 1).getMediaBox() != null
                ? doc.getPage(pageNumber - 1).getMediaBox().getWidth()
                : 612f;

        PDFTextStripper stripper = new PDFTextStripper() {
            @Override
            protected void writeString(String text, List<TextPosition> textPositions) throws IOException {
                if (text == null || text.trim().isEmpty() || textPositions == null || textPositions.isEmpty()) {
                    return;
                }
                TextPosition first = textPositions.get(0);
                tokens.add(new PositionedToken(text.trim(), first.getXDirAdj(), first.getYDirAdj(), pageWidth));
            }
        };
        stripper.setStartPage(pageNumber);
        stripper.setEndPage(pageNumber);
        stripper.setSortByPosition(true);
        stripper.getText(doc);
        return tokens;
    }

    private static PageZones buildPageZones(int pageNumber, List<PositionedToken> tokens) {
        List<PositionedToken> leftTokens = new ArrayList<>();
        List<PositionedToken> centerTokens = new ArrayList<>();
        List<PositionedToken> rightTokens = new ArrayList<>();

        for (PositionedToken t : tokens) {
            float ratioX = t.x / t.pageWidth;
            if (ratioX < 0.34f) {
                leftTokens.add(t);
            } else if (ratioX < 0.67f) {
                centerTokens.add(t);
            } else {
                rightTokens.add(t);
            }
        }

        List<String> leftLines = clusterTokensToLines(leftTokens);
        List<String> centerLines = clusterTokensToLines(centerTokens);
        List<String> rightLines = clusterTokensToLines(rightTokens);

        List<String> allLines = new ArrayList<>();
        allLines.addAll(leftLines);
        allLines.addAll(centerLines);
        allLines.addAll(rightLines);
        return new PageZones(pageNumber, leftLines, centerLines, rightLines, allLines);
    }

    private static List<String> clusterTokensToLines(List<PositionedToken> tokens) {
        List<String> result = new ArrayList<>();
        if (tokens.isEmpty()) return result;

        List<PositionedToken> sorted = new ArrayList<>(tokens);
        sorted.sort((a, b) -> {
            if (Math.abs(a.y - b.y) > 4.5f) {
                return Float.compare(a.y, b.y);
            }
            return Float.compare(a.x, b.x);
        });

        float currentY = sorted.get(0).y;
        StringBuilder buf = new StringBuilder();
        for (PositionedToken t : sorted) {
            if (Math.abs(t.y - currentY) > 4.5f) {
                String line = buf.toString().trim();
                if (!line.isEmpty()) result.add(line);
                buf.setLength(0);
                currentY = t.y;
            } else if (buf.length() > 0) {
                buf.append(' ');
            }
            buf.append(t.text);
        }
        String last = buf.toString().trim();
        if (!last.isEmpty()) result.add(last);
        return result;
    }

    private static List<PageZones> splitIntoPageZones(String rawText) {
        List<PageZones> out = new ArrayList<>();
        int pageNum = 1;
        List<String> current = new ArrayList<>();

        for (String line : rawText.split("\n")) {
            String t = line.trim();
            if (t.isEmpty()) continue;
            Matcher m = Pattern.compile("^=== PAGE (\\d+) ===$").matcher(t);
            if (m.find()) {
                if (!current.isEmpty()) {
                    out.add(new PageZones(pageNum, new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), current));
                    current = new ArrayList<>();
                }
                pageNum = parseIntSafe(m.group(1), pageNum + 1);
                continue;
            }
            current.add(t);
        }
        if (!current.isEmpty()) {
            out.add(new PageZones(pageNum, new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), current));
        }
        return out;
    }

    private static String joinLines(List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (String l : lines) {
            sb.append(l).append('\n');
        }
        return sb.toString();
    }

    private static int extractLevel(List<String> lines, String rawText) {
        Matcher m = Pattern.compile("(?:NIVEAU|LEVEL|NIV\\.?)\\s*:?\\s*(\\d{1,2})", Pattern.CASE_INSENSITIVE)
                .matcher(rawText);
        if (m.find()) {
            return clamp(parseIntSafe(m.group(1), 1), 1, 20);
        }
        for (int i = 0; i < lines.size() - 1; i++) {
            if ("Total".equalsIgnoreCase(lines.get(i).trim())) {
                String next = lines.get(i + 1).trim();
                if (next.matches("\\d{1,2}")) {
                    int val = parseIntSafe(next, 1);
                    if (val >= 1 && val <= 20) {
                        return val;
                    }
                }
            }
        }
        return 1;
    }

    private static String findLineBeforeLabelContaining(List<String> lines, String fragment) {
        String upFrag = fragment.toUpperCase(Locale.ROOT);
        for (int i = 1; i < lines.size(); i++) {
            if (lines.get(i).toUpperCase(Locale.ROOT).contains(upFrag)) {
                return lines.get(i - 1).trim();
            }
        }
        return null;
    }

    private static boolean isLabelLine(String s) {
        String up = s.toUpperCase(Locale.ROOT);
        return up.contains("DUNGEONS")
                || up.contains("NOM DU PERSONNAGE")
                || up.contains("CLASSE ET NIVEAU")
                || up.contains("HISTORIQUE")
                || up.contains("ALIGNEMENT")
                || up.contains("POINTS D'EXPÉRIENCE")
                || up.contains("INSPIRATION")
                || up.equals("RACE");
    }

    private static boolean containsWord(String text, String word) {
        Pattern p = Pattern.compile(
                "\\b" + Pattern.quote(word) + "\\b",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
        );
        return p.matcher(text).find();
    }

    private static String queryDisplayName(Context context, Uri uri) {
        if ("content".equalsIgnoreCase(uri.getScheme())) {
            try (Cursor cursor = context.getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0) {
                        String name = cursor.getString(idx);
                        if (name != null && !name.trim().isEmpty()) {
                            return name.trim();
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        String last = uri.getLastPathSegment();
        return last != null ? last : "fiche_personnage.pdf";
    }

    private static String cleanFileTitle(String fileName) {
        if (fileName == null) return "";
        String noExt = fileName.replaceFirst("(?i)\\.(pdf|json|txt)$", "");
        noExt = noExt.replaceAll("\\s*_\\s*Roll20 Characters$", "");
        return noExt.replace('_', ' ').trim();
    }

    private static int parseIntSafe(String raw, int fallback) {
        if (raw == null) return fallback;
        try {
            return Integer.parseInt(raw.replaceAll("[^\\d-]", "").trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static int clamp(int val, int min, int max) {
        return Math.max(min, Math.min(max, val));
    }
}