package com.roll20app.vttvault;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import com.tom_roush.pdfbox.text.TextPosition;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.Closeable;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extraction d'une fiche de personnage D&D 5e imprimée depuis Roll20 (gabarit « D&D 5E by Roll20 »,
 * interface française) vers le JSON de {@link CharacterSheet}.
 *
 * Fonctionne entièrement hors ligne :
 * - PDF avec texte (impression Chrome/Firefox) : texte et positions lus par PDFBox ;
 * - PDF sans texte (ex. « Microsoft Print to PDF », glyphes vectorisés) : rendu des pages par
 *   PdfRenderer puis OCR embarqué ML Kit.
 * Les deux sources produisent des mots positionnés, analysés par le même parseur qui se repère aux
 * libellés de la fiche. Les pastilles de maîtrise (dessins, pas du texte) sont lues dans l'image.
 *
 * Aucune valeur n'est devinée : ce qui est illisible, tronqué ou absent est signalé dans
 * {@link ImportResult#warnings}.
 */
public final class PdfCharacterImporter {

    public static class ImportResult {
        public final CharacterSheet sheet;
        public final JSONObject jsonPayload;
        public final String extractedText;
        public final int pageCount;
        public final boolean hadSelectableText;
        public final boolean usedOcr;
        public final List<String> warnings;

        public ImportResult(
                CharacterSheet sheet,
                JSONObject jsonPayload,
                String extractedText,
                int pageCount,
                boolean hadSelectableText,
                boolean usedOcr,
                List<String> warnings
        ) {
            this.sheet = sheet;
            this.jsonPayload = jsonPayload;
            this.extractedText = extractedText;
            this.pageCount = pageCount;
            this.hadSelectableText = hadSelectableText;
            this.usedOcr = usedOcr;
            this.warnings = Collections.unmodifiableList(new ArrayList<>(warnings));
        }
    }

    // ------------------------------------------------------------------------------------------
    // Modèle de mise en page : coordonnées en fraction de la page (0..1), origine en haut à gauche.
    // ------------------------------------------------------------------------------------------

    static final class Word {
        final String text;
        final float x0, x1, y0, y1;

        Word(String text, float x0, float x1, float y0, float y1) {
            this.text = text;
            this.x0 = x0;
            this.x1 = x1;
            this.y0 = y0;
            this.y1 = y1;
        }

        float yc() { return (y0 + y1) / 2f; }
        float h() { return Math.max(0.004f, y1 - y0); }
    }

    static final class Line {
        final List<Word> words = new ArrayList<>();
        float x0 = 1f, x1 = 0f, y0 = 1f, y1 = 0f;

        void add(Word w) {
            words.add(w);
            x0 = Math.min(x0, w.x0);
            x1 = Math.max(x1, w.x1);
            y0 = Math.min(y0, w.y0);
            y1 = Math.max(y1, w.y1);
        }

        float yc() { return (y0 + y1) / 2f; }

        String text() {
            StringBuilder sb = new StringBuilder();
            for (Word w : words) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(w.text);
            }
            return sb.toString().trim();
        }
    }

    static final class Box {
        final float x0, x1, y0, y1;

        Box(float x0, float x1, float y0, float y1) {
            this.x0 = x0;
            this.x1 = x1;
            this.y0 = y0;
            this.y1 = y1;
        }
    }

    static final class Page {
        final int index;
        final List<Word> words;
        final boolean fromOcr;

        Page(int index, List<Word> words, boolean fromOcr) {
            this.index = index;
            this.words = words;
            this.fromOcr = fromOcr;
        }
    }

    /** Image d'une page rendue (pour l'OCR et la lecture des pastilles). */
    interface PageImage {
        int width();
        int height();
        /** Luminance 0 (noir) .. 255 (blanc). */
        int luminance(int x, int y);
    }

    /** Fournit le rendu raster des pages ; implémentation Android : {@link AndroidPageRenderer}. */
    interface PageRenderer extends Closeable {
        PageImage render(int pageIndex) throws IOException;
    }

    /** Reconnaissance de texte sur une image de page ; implémentation Android : {@link MlKitOcrEngine}. */
    interface OcrEngine extends Closeable {
        List<Word> recognize(PageImage image) throws IOException;

        /** OCR agrandi d'une zone (fractions de page) ; coordonnées rendues en fractions de page. */
        List<Word> recognizeRegion(PageImage image, Box region) throws IOException;
    }

    // ------------------------------------------------------------------------------------------
    // Référentiels (libellés imprimés par la fiche Roll20, noms officiels des classes)
    // ------------------------------------------------------------------------------------------

    private static final String[] ABILITY_KEYS = CharacterSheet.ABILITY_KEYS;
    private static final String[] ABILITY_LABELS = CharacterSheet.ABILITY_LABELS;
    private static final String[] SAVE_NAMES = {"Force", "Dextérité", "Constitution", "Intelligence", "Sagesse", "Charisme"};
    private static final String[][] COIN_DEFS = {{"cp", "CP"}, {"sp", "SP"}, {"ep", "EP"}, {"gp", "GP"}, {"pp", "PP"}};

    /** Classes officielles : nom anglais (tel qu'imprimé par Roll20) -> nom français utilisé par l'app. */
    private static final Map<String, String> OFFICIAL_CLASSES = new LinkedHashMap<>();

    static {
        String[][] pairs = {
                {"Artificer", "Artificier"}, {"Barbarian", "Barbare"}, {"Bard", "Barde"},
                {"Cleric", "Clerc"}, {"Druid", "Druide"}, {"Fighter", "Guerrier"},
                {"Monk", "Moine"}, {"Paladin", "Paladin"}, {"Ranger", "Rôdeur"},
                {"Rogue", "Roublard"}, {"Sorcerer", "Ensorceleur"}, {"Warlock", "Occultiste"},
                {"Wizard", "Magicien"}
        };
        for (String[] p : pairs) {
            OFFICIAL_CLASSES.put(norm(p[0]), p[1]);
            OFFICIAL_CLASSES.put(norm(p[1]), p[1]);
        }
    }

    private static final Pattern SPELL_HEADER = Pattern.compile(
            "^(abjuration|conjuration|divination|enchantment|evocation|illusion|necromancy|transmutation)\\s*(cantrip|[0-9])$",
            Pattern.CASE_INSENSITIVE
    );

    private static final String[][] SPELL_FIELDS = {
            {"DUREE D'INCANTATION", "Durée d'incantation"},
            {"PORTEE", "Portée"},
            {"CIBLE", "Cible"},
            {"COMPOSANTES", "Composantes"},
            {"DUREE", "Durée"},
            {"DESCRIPTION", "Description"}
    };

    /** Libellés anglais du fond de la page des sorts, lus par l'OCR : jamais des noms de sorts. */
    private static final List<String> TEMPLATE_SPELL_WORD_LIST = Arrays.asList(
            "SPELL", "SPELLS", "SLOT", "SLOTS", "TOTAL", "EXPENDED", "SPELLCASTING", "CLASS",
            "ABILITY", "BONUS", "ATTACK", "SAVE", "DC", "NAME", "PREPARED", "LEVEL"
    );
    private static final Pattern TEMPLATE_SPELL_WORDS = Pattern.compile(
            "^((" + String.join("|", TEMPLATE_SPELL_WORD_LIST) + ")\\s*)+$"
    );

    private static final Pattern INT_TOKEN = Pattern.compile("^[+-]?\\d{1,7}$");
    private static final String TRUNCATION = "…";

    private PdfCharacterImporter() {}

    // ------------------------------------------------------------------------------------------
    // Points d'entrée
    // ------------------------------------------------------------------------------------------

    public static ImportResult importFromPdfUri(Context context, Uri uri) throws IOException {
        PDFBoxResourceLoader.init(context.getApplicationContext());
        String displayName = queryDisplayName(context, uri);

        // PdfRenderer exige un fichier navigable : copie locale temporaire du document.
        File tmp = File.createTempFile("import_", ".pdf", context.getCacheDir());
        try {
            try (InputStream in = context.getContentResolver().openInputStream(uri);
                 OutputStream out = new FileOutputStream(tmp)) {
                if (in == null) {
                    throw new IOException("Impossible d'ouvrir le flux du fichier PDF.");
                }
                byte[] buf = new byte[16 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            PageRenderer renderer = null;
            try {
                renderer = new AndroidPageRenderer(tmp);
            } catch (IOException | RuntimeException ignored) {
                // Sans rendu : ni OCR ni pastilles ; signalé par importFromFile.
            }
            try (OcrEngine ocr = new MlKitOcrEngine()) {
                return importFromFile(tmp, displayName, renderer, ocr);
            } catch (RuntimeException | OutOfMemoryError e) {
                // Toute erreur imprévue (PDF malformé, mémoire) devient une erreur d'import, pas un crash.
                throw new IOException("Import impossible : " + e, e);
            } finally {
                if (renderer != null) {
                    try {
                        renderer.close();
                    } catch (IOException ignored) {}
                }
            }
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }

    /** Cœur de l'import, indépendant de la source Android (rendu et OCR fournis en paramètres). */
    static ImportResult importFromFile(File pdf, String displayName, PageRenderer renderer, OcrEngine ocr) throws IOException {
        List<String> warnings = new ArrayList<>();
        List<Page> pages = new ArrayList<>();
        boolean hadText = false;
        int ocrPages = 0;
        List<Integer> unreadPages = new ArrayList<>();
        int pageCount;

        // 1) Texte de toutes les pages, puis fermeture du document avant l'OCR (mémoire).
        List<List<Word>> textWords = new ArrayList<>();
        try (PDDocument doc = PDDocument.load(pdf)) {
            if (doc.isEncrypted()) {
                throw new IOException("PDF chiffré : import impossible.");
            }
            pageCount = doc.getNumberOfPages();
            for (int p = 0; p < pageCount; p++) textWords.add(extractTextWords(doc, p));
        }

        // 2) Les pages sans texte (glyphes vectorisés, scan) passent en OCR embarqué.
        for (int p = 0; p < pageCount; p++) {
            List<Word> words = textWords.get(p);
            if (countLetterWords(words) > 0) {
                hadText = true;
                pages.add(new Page(p, words, false));
                continue;
            }
            List<Word> ocrWords = Collections.emptyList();
            boolean read = false;
            if (renderer != null && ocr != null) {
                try {
                    PageImage img = renderer.render(p);
                    if (img != null) {
                        ocrWords = ocr.recognize(img);
                        read = true;
                        ocrPages++;
                    }
                } catch (IOException | RuntimeException | OutOfMemoryError e) {
                    read = false;
                }
            }
            if (!read) unreadPages.add(p + 1);
            pages.add(new Page(p, ocrWords, true));
        }

        if (ocrPages > 0) {
            warnings.add((hadText ? ocrPages + " page(s) sans texte lue(s)" : "PDF sans texte sélectionnable : fiche lue")
                    + " par reconnaissance optique (OCR). Vérifiez toutes les valeurs importées.");
        }
        if (!unreadPages.isEmpty()) {
            warnings.add("Page(s) " + unreadPages + " sans texte et illisibles (rendu ou OCR impossible) : contenu non importé.");
        }

        JSONObject json = new SheetParser(pages, renderer, ocr, warnings).parse();
        consolidateLists(json, warnings);
        CharacterSheet sheet = buildSheetFromJson(json, displayName);
        if (json.optString("name", "").trim().isEmpty()) {
            warnings.add("Nom du personnage illisible : nom repris du fichier (« " + sheet.name + " »).");
        }
        try {
            json.put("importWarnings", new JSONArray(warnings));
        } catch (JSONException ignored) {}
        return new ImportResult(sheet, json, dumpText(pages), pageCount, hadText, ocrPages > 0, warnings);
    }

    /**
     * Cohérence des listes extraites avant sérialisation : sorts (niveau 0..9, dédoublonnés par
     * niveau + nom), capacités (dédoublonnées par nom), équipement (quantités cumulées par nom),
     * emplacements de sorts (max >= 0, 0 <= dépensés <= max, index 0..8).
     */
    static void consolidateLists(JSONObject root, List<String> warnings) {
        if (root == null) return;
        try {
            JSONArray spellsIn = root.optJSONArray("spells");
            if (spellsIn != null) {
                Map<String, JSONObject> byKey = new LinkedHashMap<>();
                for (int i = 0; i < spellsIn.length(); i++) {
                    JSONObject sp = spellsIn.optJSONObject(i);
                    if (sp == null) continue;
                    String name = sp.isNull("name") ? "" : sp.optString("name", "").trim();
                    if (name.isEmpty()) continue;
                    int lvl = Math.max(0, Math.min(9, sp.optInt("level", 0)));
                    sp.put("name", name);
                    sp.put("level", lvl);
                    String key = lvl + "::" + name.toLowerCase(Locale.ROOT);
                    JSONObject existing = byKey.get(key);
                    if (existing == null) {
                        byKey.put(key, sp);
                    } else if (existing.optString("notes", "").trim().isEmpty()) {
                        existing.put("notes", sp.optString("notes", ""));
                        if (existing.optString("school", "").trim().isEmpty()) {
                            existing.put("school", sp.optString("school", ""));
                        }
                    }
                }
                root.put("spells", new JSONArray(byKey.values()));
            }

            JSONArray featuresIn = root.optJSONArray("features");
            if (featuresIn != null) {
                Map<String, JSONObject> byName = new LinkedHashMap<>();
                for (int i = 0; i < featuresIn.length(); i++) {
                    JSONObject f = featuresIn.optJSONObject(i);
                    if (f == null) continue;
                    String name = f.isNull("name") ? "" : f.optString("name", "").trim();
                    if (name.isEmpty()) continue;
                    String key = name.toLowerCase(Locale.ROOT);
                    JSONObject existing = byName.get(key);
                    if (existing == null) {
                        byName.put(key, f);
                    } else if (existing.optString("desc", "").trim().isEmpty()) {
                        existing.put("desc", f.optString("desc", ""));
                    }
                }
                root.put("features", new JSONArray(byName.values()));
            }

            JSONArray equipmentIn = root.optJSONArray("equipment");
            if (equipmentIn != null) {
                Map<String, JSONObject> byName = new LinkedHashMap<>();
                for (int i = 0; i < equipmentIn.length(); i++) {
                    JSONObject eq = equipmentIn.optJSONObject(i);
                    if (eq == null) continue;
                    String name = eq.isNull("name") ? "" : eq.optString("name", "").trim();
                    if (name.isEmpty()) continue;
                    int qty = Math.max(0, eq.optInt("qty", 0));
                    String key = name.toLowerCase(Locale.ROOT);
                    JSONObject existing = byName.get(key);
                    if (existing == null) {
                        eq.put("name", name);
                        eq.put("qty", qty);
                        byName.put(key, eq);
                    } else {
                        existing.put("qty", existing.optInt("qty", 0) + qty);
                    }
                }
                root.put("equipment", new JSONArray(byName.values()));
            }

            JSONArray max = root.optJSONArray("spellSlotsMax");
            JSONArray used = root.optJSONArray("spellSlotsUsed");
            if (max != null && used != null) {
                boolean clamped = false;
                JSONArray newMax = new JSONArray();
                JSONArray newUsed = new JSONArray();
                for (int i = 0; i < 9; i++) {
                    int m = Math.max(0, max.optInt(i, 0));
                    int u = used.optInt(i, 0);
                    int cu = Math.max(0, Math.min(u, m));
                    if (cu != u) clamped = true;
                    newMax.put(m);
                    newUsed.put(cu);
                }
                root.put("spellSlotsMax", newMax);
                root.put("spellSlotsUsed", newUsed);
                if (clamped && warnings != null) {
                    warnings.add("Emplacements dépensés supérieurs au total (ou négatifs) : ramenés dans les limites, à vérifier.");
                }
            }
        } catch (JSONException e) {
            if (warnings != null) warnings.add("Consolidation des listes importées incomplète : " + e.getMessage());
        }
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
        JSONObject root = createEmptyImportJson();
        root.put("id", "char_" + System.currentTimeMillis());
        root.put("name", defaultName);
        root.put("clazz", "Classe");
        root.put("level", 1);
        JSONObject abilities = root.getJSONObject("abilities");
        for (String k : ABILITY_KEYS) abilities.put(k, 10);
        root.put("ac", 10);
        root.put("speed", "9 m");
        root.put("hpMax", 10);
        root.put("hpCurrent", 10);
        root.put("hitDiceTotal", "1d8");
        root.put("hitDiceCurrent", "1");
        return root;
    }

    /** Squelette JSON d'un import : tout à 0 / vide, rien n'est présumé. */
    private static JSONObject createEmptyImportJson() throws JSONException {
        JSONObject abilities = new JSONObject();
        JSONObject saveProfs = new JSONObject();
        for (String k : ABILITY_KEYS) {
            abilities.put(k, 0);
            saveProfs.put(k, false);
        }
        JSONObject skillProfs = new JSONObject();
        for (String[] sk : CharacterSheet.SKILLS_META) skillProfs.put(sk[0], 0);
        JSONObject coins = new JSONObject();
        for (String[] c : COIN_DEFS) coins.put(c[0], 0);

        JSONObject root = new JSONObject();
        root.put("id", "char_" + System.currentTimeMillis());
        root.put("name", "");
        root.put("clazz", "");
        root.put("subclass", "");
        root.put("level", 0);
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
        root.put("ac", 0);
        root.put("speed", "");
        root.put("hpMax", 0);
        root.put("hpCurrent", 0);
        root.put("hpTemp", 0);
        root.put("hitDiceTotal", "");
        root.put("hitDiceCurrent", "");
        root.put("deathSuccess", new JSONArray(Arrays.asList(false, false, false)));
        root.put("deathFail", new JSONArray(Arrays.asList(false, false, false)));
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
        root.put("spellSlotsUsed", new JSONArray(Arrays.asList(0, 0, 0, 0, 0, 0, 0, 0, 0)));
        root.put("spellSlotsMax", new JSONArray(Arrays.asList(0, 0, 0, 0, 0, 0, 0, 0, 0)));
        root.put("spells", new JSONArray());
        return root;
    }

    // ------------------------------------------------------------------------------------------
    // Analyse de la fiche Roll20
    // ------------------------------------------------------------------------------------------

    private static final class SheetParser {
        private final List<Page> pages;
        private final PageRenderer renderer;
        private final OcrEngine ocr;
        private final List<String> warnings;
        private Page main;

        SheetParser(List<Page> pages, PageRenderer renderer, OcrEngine ocr, List<String> warnings) {
            this.pages = pages;
            this.renderer = renderer;
            this.ocr = ocr;
            this.warnings = warnings;
        }

        /** Relecture OCR agrandie d'une zone de la page principale (petits chiffres manqués). */
        private List<Word> zoomOcr(Box region) {
            if (!main.fromOcr || ocr == null || renderer == null) return Collections.emptyList();
            try {
                PageImage img = renderer.render(main.index);
                return img != null ? ocr.recognizeRegion(img, region) : Collections.<Word>emptyList();
            } catch (IOException | RuntimeException e) {
                return Collections.emptyList();
            }
        }

        JSONObject parse() {
            try {
                JSONObject root = createEmptyImportJson();
                for (Page p : pages) {
                    if (findLabel(p, "NOM DU PERSONNAGE", 0f, 1f, 0f, 1f) != null) {
                        main = p;
                        break;
                    }
                }
                if (main == null) {
                    if (hasAnyWord()) {
                        warnings.add("Mise en page non reconnue (fiche Roll20 « D&D 5E » attendue) : seul le texte brut est importé dans l'historique.");
                        root.put("backstory", truncate(dumpText(pages), 6000));
                    }
                    return root;
                }

                Header header = readHeader();
                if (isBlankRoll20Sheet(header)) {
                    warnings.add("Fiche Roll20 vierge (« New Adventurer ») : aucune donnée de personnage, toutes les valeurs sont à 0 (les caractéristiques s'affichent à 1, minimum de l'app).");
                    return root;
                }

                applyHeader(root, header);
                readAbilities(root);
                readProficiencyDots(root);
                readCombatBlock(root);
                readOtherProficiencies(root);
                readPersonality(root);
                root.put("attacks", readAttacks());
                readCoinsAndEquipment(root);

                List<String> featureNames = readFeatureNames();
                List<String> stream = descriptionStream();
                root.put("features", buildFeatures(featureNames, stream));
                readSpells(root, stream);
                if (findLabel(main, "DEGATS", 0f, 1f, 0f, 1f) == null) {
                    warnings.add("Tableau « Attaques et incantations » introuvable : attaques non lues.");
                }
                warnings.add("Inspiration et jets contre la mort (cases dessinées) ne sont pas importés : à cocher si besoin.");
                return root;
            } catch (JSONException e) {
                warnings.add("Erreur interne pendant l'analyse : " + e.getMessage());
                return new JSONObject();
            }
        }

        private boolean hasAnyWord() {
            for (Page p : pages) if (!p.words.isEmpty()) return true;
            return false;
        }

        // ---- En-tête (nom, classe et niveau, historique, joueur, race, alignement, XP) ----

        private final class Header {
            String name = "", classAndLevel = "", background = "", player = "", race = "", alignment = "", xp = "";
        }

        private Header readHeader() {
            Header h = new Header();
            Box nameLbl = findLabel(main, "NOM DU PERSONNAGE", 0f, 0.5f, 0f, 0.3f);
            if (nameLbl != null) {
                h.name = joinWords(wordsIn(main, 0f, 0.42f, nameLbl.y0 - 0.06f, nameLbl.y0 - 0.001f));
            }
            Box cls = findLabel(main, "CLASSE ET NIVEAU", 0.35f, 1f, 0f, 0.2f);
            Box hist = findLabel(main, "HISTORIQUE", 0.35f, 1f, 0f, 0.2f);
            Box player = findLabel(main, "NOM DU JOUEUR", 0.35f, 1f, 0f, 0.2f);
            Box race = findLabel(main, "RACE", 0.35f, 1f, 0f, 0.2f);
            Box align = findLabel(main, "ALIGNEMENT", 0.35f, 1f, 0f, 0.2f);
            Box xp = findLabel(main, "POINTS D'EXPERIENCE", 0.35f, 1f, 0f, 0.2f);
            float row2Top = cls != null ? cls.y1 + 0.001f : 0f;
            h.classAndLevel = headerCell(cls, hist, "CLASSE ET NIVEAU", 0f);
            h.background = headerCell(hist, player, "HISTORIQUE", 0f);
            h.player = headerCell(player, null, "NOM DU JOUEUR", 0f);
            h.race = headerCell(race, align, "RACE", row2Top);
            h.alignment = headerCell(align, xp, "ALIGNEMENT", row2Top);
            h.xp = headerCell(xp, null, "POINTS D'EXPÉRIENCE", row2Top);
            return h;
        }

        /** Valeur écrite juste au-dessus d'un libellé d'en-tête, limitée à sa colonne. */
        private String headerCell(Box label, Box nextLabel, String labelName, float yMin) {
            if (label == null) {
                warnings.add("Libellé « " + labelName + " » introuvable : valeur non lue.");
                return "";
            }
            float xEnd = nextLabel != null ? nextLabel.x0 - 0.004f : 1f;
            return joinWords(wordsIn(main, label.x0 - 0.01f, xEnd, Math.max(yMin, label.y0 - 0.035f), label.y0 - 0.001f));
        }

        private boolean isBlankRoll20Sheet(Header h) {
            return norm(h.name).equals("NEW ADVENTURER");
        }

        private void applyHeader(JSONObject root, Header h) throws JSONException {
            root.put("name", h.name);
            root.put("background", warnIfTruncated("Historique", h.background));
            root.put("playerName", warnIfTruncated("Nom du joueur", h.player));
            root.put("race", warnIfTruncated("Race", h.race));
            root.put("alignment", warnIfTruncated("Alignement", h.alignment));
            if (!h.xp.isEmpty()) root.put("xp", h.xp);

            JSONArray classLevels = new JSONArray();
            String raw = h.classAndLevel.trim();
            if (raw.isEmpty()) {
                warnings.add("Classe et niveau absents de la fiche : à compléter (niveau 1 affiché par défaut).");
            } else if (raw.endsWith(TRUNCATION)) {
                root.put("subclass", raw);
                warnings.add("Classe et niveau tronqués par Roll20 (« " + raw + " ») : classe et niveau à compléter (niveau 1 affiché par défaut).");
            } else {
                // Multiclasse éventuelle : « Classe A 3 / Classe B 2 »
                for (String part : raw.split("/")) {
                    Matcher m = Pattern.compile("^(.*?)\\s*(\\d{1,2})$").matcher(part.trim());
                    if (!m.find() || m.group(1).trim().isEmpty()) {
                        warnings.add("Classe et niveau illisibles (« " + part.trim() + " ») : à compléter.");
                        continue;
                    }
                    String[] cs = splitClassAndSubclass(m.group(1).trim());
                    int lvl = parseIntSafe(m.group(2), 0);
                    if (lvl < 1 || lvl > 20) {
                        warnings.add("Niveau « " + m.group(2) + " » hors limites pour « " + cs[0]
                                + " » : classe et niveau à compléter (niveau 1 affiché par défaut).");
                        continue;
                    }
                    JSONObject cl = new JSONObject();
                    cl.put("className", cs[0]);
                    cl.put("subclassName", cs[1]);
                    cl.put("level", lvl);
                    classLevels.put(cl);
                }
                if (classLevels.length() > 0) {
                    JSONObject first = classLevels.getJSONObject(0);
                    int total = 0;
                    for (int i = 0; i < classLevels.length(); i++) total += classLevels.getJSONObject(i).optInt("level", 0);
                    root.put("clazz", first.getString("className"));
                    root.put("subclass", first.getString("subclassName"));
                    root.put("level", total);
                    Dnd5eCompendium.ClassDefinition def = Dnd5eCompendium.getClassDef(first.getString("className"));
                    if (def != null && !"none".equals(def.spellAbility)) {
                        root.put("spellcastingClass", first.getString("className"));
                    }
                }
            }
            root.put("classLevels", classLevels);
        }

        /** « Thanatomancer Artificer » -> {Artificier, Thanatomancer} ; classe non officielle gardée telle quelle. */
        private String[] splitClassAndSubclass(String text) {
            String[] tokens = text.split("\\s+");
            for (int i = tokens.length - 1; i >= 0; i--) {
                String official = OFFICIAL_CLASSES.get(norm(tokens[i]));
                if (official != null) {
                    List<String> rest = new ArrayList<>(Arrays.asList(tokens));
                    rest.remove(i);
                    return new String[]{official, String.join(" ", rest).trim()};
                }
            }
            return new String[]{text, ""};
        }

        // ---- Caractéristiques ----

        private void readAbilities(JSONObject root) throws JSONException {
            JSONObject abilities = root.getJSONObject("abilities");
            Box[] labels = new Box[6];
            for (int i = 0; i < 6; i++) {
                labels[i] = findLabel(main, ABILITY_LABELS[i], 0f, 0.17f, 0.1f, 1f);
            }
            Box passive = findLabel(main, "SAGESSE PASSIVE", 0f, 0.4f, 0.3f, 1f);
            for (int i = 0; i < 6; i++) {
                String labelName = ABILITY_LABELS[i];
                if (labels[i] == null) {
                    warnings.add("Caractéristique " + labelName + " introuvable : affichée à 1 (minimum de l'app), à compléter.");
                    continue;
                }
                float yEnd = i < 5 && labels[i + 1] != null ? labels[i + 1].y0
                        : passive != null ? passive.y0 : labels[i].y1 + 0.1f;
                List<Integer> nums = intsTopDown(wordsIn(main, 0.015f, 0.155f, labels[i].y1, yEnd));
                if (nums.size() < 2) {
                    nums = intsTopDown(zoomOcr(new Box(0.015f, 0.155f, labels[i].y1, yEnd)));
                }
                // Gabarit : modificateur (grand chiffre) puis score (cercle) en dessous.
                if (nums.size() >= 2) {
                    int score = nums.get(nums.size() - 1);
                    if (score >= 1 && score <= 30) {
                        abilities.put(ABILITY_KEYS[i], score);
                        continue;
                    }
                }
                warnings.add("Score de " + labelName + " illisible : affiché à 1 (minimum de l'app), à compléter.");
            }
        }

        private List<Integer> intsTopDown(List<Word> words) {
            List<Integer> nums = new ArrayList<>();
            for (Word w : sortByY(words)) {
                float cx = (w.x0 + w.x1) / 2f;
                if (cx < 0.015f || cx >= 0.155f) continue;
                Integer v = parseIntToken(w.text);
                if (v != null) nums.add(v);
            }
            return nums;
        }

        // ---- Pastilles de maîtrise (jets de sauvegarde, compétences) ----

        private void readProficiencyDots(JSONObject root) throws JSONException {
            Box savesLbl = findLabel(main, "JETS DE SAUVEGARDE", 0.1f, 0.5f, 0.2f, 1f);
            Box skillsLbl = findLabel(main, "COMPETENCES", 0.1f, 0.5f, 0.3f, 1f);
            if (savesLbl == null || skillsLbl == null) {
                warnings.add("Zones « Jets de sauvegarde » / « Compétences » introuvables : maîtrises non lues.");
                return;
            }
            PageImage img = null;
            if (renderer != null) {
                try {
                    img = renderer.render(main.index);
                } catch (IOException | RuntimeException ignored) {
                    img = null;
                }
            }
            if (img == null) {
                warnings.add("Rendu de la page impossible : maîtrises (jets de sauvegarde et compétences) non lues.");
                return;
            }

            JSONObject saveProfs = root.getJSONObject("saveProfs");
            List<String> unreadable = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                Word w = findRowName(SAVE_NAMES[i], 0.1f, savesLbl.y0);
                Boolean filled = w != null ? readDot(img, w) : null;
                if (filled == null) unreadable.add("JdS " + SAVE_NAMES[i]);
                else saveProfs.put(ABILITY_KEYS[i], filled);
            }
            JSONObject skillProfs = root.getJSONObject("skillProfs");
            for (String[] sk : CharacterSheet.SKILLS_META) {
                Word w = findRowName(sk[1], savesLbl.y1, skillsLbl.y0);
                Boolean filled = w != null ? readDot(img, w) : null;
                if (filled == null) unreadable.add(sk[1]);
                else skillProfs.put(sk[0], filled ? 1 : 0);
            }
            if (!unreadable.isEmpty()) {
                warnings.add("Maîtrise illisible (considérée absente) : " + String.join(", ", unreadable) + ".");
            }
        }

        /** Mot portant le nom d'une ligne de jet/compétence (« Tromperie(Cha) » accepté). */
        private Word findRowName(String name, float yMin, float yMax) {
            String target = norm(name);
            for (Word w : wordsIn(main, 0.17f, 0.34f, yMin, yMax)) {
                String t = norm(w.text);
                int paren = t.indexOf('(');
                if (paren > 0) t = t.substring(0, paren);
                if (t.equals(target)) return w;
            }
            return null;
        }

        /** Pastille à gauche du bonus : pleine = maîtrise. null si illisible. */
        private Boolean readDot(PageImage img, Word name) {
            // Pastille centrée ~0,040 page à gauche du nom ; fenêtre étroite pour exclure le cadre et le bonus.
            float right = name.x0 - 0.028f;
            float yc = name.yc();
            for (Word w : wordsIn(main, name.x0 - 0.05f, name.x0, yc - 0.012f, yc + 0.012f)) {
                // Bonus imprimé juste avant le nom (pas la pastille, que l'OCR lit parfois « O0 »).
                if (w != name && parseIntToken(w.text) != null && w.x1 <= name.x0 + 0.001f && w.x0 >= name.x0 - 0.030f) {
                    right = Math.min(right, w.x0 - 0.003f);
                    yc = w.yc();
                }
            }
            int px0 = Math.round((name.x0 - 0.052f) * img.width());
            int px1 = Math.round(right * img.width());
            int py0 = Math.round((yc - 0.009f) * img.height());
            int py1 = Math.round((yc + 0.009f) * img.height());
            int minX = Integer.MAX_VALUE, maxX = -1, minY = Integer.MAX_VALUE, maxY = -1;
            for (int y = Math.max(0, py0); y <= Math.min(img.height() - 1, py1); y++) {
                for (int x = Math.max(0, px0); x <= Math.min(img.width() - 1, px1); x++) {
                    if (img.luminance(x, y) < 140) {
                        minX = Math.min(minX, x);
                        maxX = Math.max(maxX, x);
                        minY = Math.min(minY, y);
                        maxY = Math.max(maxY, y);
                    }
                }
            }
            int minSize = Math.max(3, Math.round(0.004f * img.width()));
            if (maxX < 0 || maxX - minX + 1 < minSize || maxY - minY + 1 < minSize) return null;
            int cx = (minX + maxX) / 2, cy = (minY + maxY) / 2;
            int rx = Math.max(1, (maxX - minX) * 15 / 100), ry = Math.max(1, (maxY - minY) * 15 / 100);
            int dark = 0, total = 0;
            for (int y = cy - ry; y <= cy + ry; y++) {
                for (int x = cx - rx; x <= cx + rx; x++) {
                    total++;
                    if (img.luminance(x, y) < 140) dark++;
                }
            }
            float ratio = total > 0 ? dark / (float) total : 0f;
            if (ratio >= 0.6f) return true;
            if (ratio <= 0.25f) return false;
            return null;
        }

        // ---- CA, vitesse, points de vie, dés de vie ----

        private void readCombatBlock(JSONObject root) throws JSONException {
            Box insp = findLabel(main, "INSPIRATION", 0.2f, 0.6f, 0.05f, 0.4f);
            Box hpMaxLbl = findLabel(main, "POINTS DE VIE MAX", 0.3f, 0.7f, 0.1f, 0.5f);
            Box hpCurLbl = findLabel(main, "POINTS DE VIE ACTUELS", 0.3f, 0.7f, 0.1f, 0.6f);
            Box hpTmpLbl = findLabel(main, "POINTS DE VIE TEMPORAIRES", 0.3f, 0.7f, 0.1f, 0.6f);
            Box atkHdr = findLabel(main, "DEGATS", 0.3f, 0.7f, 0.2f, 0.9f);

            if (insp != null && hpMaxLbl != null) {
                float y0 = insp.y1 - 0.01f, y1 = hpMaxLbl.y0 - 0.002f;
                Integer ac = firstInt(wordsIn(main, 0.35f, 0.45f, y0, y1));
                if (ac != null) root.put("ac", ac);
                else warnings.add("Classe d'armure illisible : valeur à 0, à compléter.");
                String speed = readSpeed(wordsIn(main, 0.54f, 0.66f, y0, y1));
                if (!speed.isEmpty()) root.put("speed", speed);
                else warnings.add("Vitesse illisible : à compléter.");
            } else {
                warnings.add("Zone CA / initiative / vitesse introuvable : valeurs non lues.");
            }

            if (hpMaxLbl != null) {
                Integer hpMax = firstInt(wordsIn(main, hpMaxLbl.x1, 0.66f, hpMaxLbl.y0 - 0.006f, hpMaxLbl.y1 + 0.006f));
                if (hpMax != null) root.put("hpMax", hpMax);
                else warnings.add("Points de vie max illisibles : valeur à 0, à compléter.");
                if (hpCurLbl != null) {
                    Integer cur = firstInt(wordsIn(main, 0.35f, 0.66f, hpMaxLbl.y1 + 0.002f, hpCurLbl.y0 - 0.001f));
                    if (cur != null) {
                        root.put("hpCurrent", cur);
                    } else if (hpMax != null) {
                        root.put("hpCurrent", hpMax);
                        warnings.add("Points de vie actuels non renseignés sur la fiche : initialisés aux PV max.");
                    } else {
                        warnings.add("Points de vie actuels illisibles : valeur à 0, à compléter.");
                    }
                } else {
                    warnings.add("Libellé « Points de vie actuels » introuvable : PV actuels à 0, à compléter.");
                }
                if (hpCurLbl != null && hpTmpLbl != null) {
                    Integer tmp = firstInt(wordsIn(main, 0.35f, 0.66f, hpCurLbl.y1 + 0.002f, hpTmpLbl.y0 - 0.001f));
                    root.put("hpTemp", tmp != null ? tmp : 0);
                }
            } else {
                warnings.add("Libellé « Points de vie max » introuvable : points de vie non lus.");
            }

            if (hpTmpLbl != null) {
                float yEnd = atkHdr != null ? atkHdr.y0 - 0.002f : hpTmpLbl.y1 + 0.12f;
                // Cadre « Dés de vie » : « Total N » en haut, dés restants éventuels en dessous.
                List<Integer> nums = new ArrayList<>();
                for (Line l : buildLines(wordsIn(main, 0.35f, 0.50f, hpTmpLbl.y1 + 0.002f, yEnd))) {
                    for (Word w : l.words) {
                        Integer v = parseIntToken(w.text);
                        if (v != null) nums.add(v);
                    }
                }
                if (!nums.isEmpty()) {
                    int dice = nums.get(0);
                    JSONArray cls = root.optJSONArray("classLevels");
                    Dnd5eCompendium.ClassDefinition def = cls != null && cls.length() == 1
                            ? Dnd5eCompendium.getClassDef(root.optString("clazz", "")) : null;
                    if (def != null) {
                        root.put("hitDiceTotal", dice + "d" + def.hitDieSides);
                    } else {
                        root.put("hitDiceTotal", String.valueOf(dice));
                        warnings.add("Dés de vie : la fiche indique seulement « Total " + dice + " », type de dé à compléter.");
                    }
                    if (nums.size() >= 2) {
                        root.put("hitDiceCurrent", String.valueOf(nums.get(1)));
                    } else {
                        root.put("hitDiceCurrent", String.valueOf(dice));
                        warnings.add("Dés de vie restants non renseignés sur la fiche : initialisés au total (" + dice + ").");
                    }
                } else {
                    warnings.add("Dés de vie illisibles : à compléter.");
                }
            } else {
                warnings.add("Libellé « Points de vie temporaires » introuvable : PV temporaires et dés de vie non lus.");
            }
        }

        private String readSpeed(List<Word> words) {
            for (Line line : buildLines(words)) {
                List<Word> sorted = line.words;
                for (int i = 0; i < sorted.size(); i++) {
                    String t = sorted.get(i).text.trim();
                    if (t.matches("^\\d+([.,]\\d+)?$")) {
                        if (i + 1 < sorted.size() && sorted.get(i + 1).text.trim().matches("(?i)^(m|ft|pi|pieds|mètres|cases)\\.?$")) {
                            return t + " " + sorted.get(i + 1).text.trim();
                        }
                        return t;
                    }
                    if (t.matches("(?i)^\\d+([.,]\\d+)?(m|ft)$")) return t;
                }
            }
            return "";
        }

        // ---- Autres maîtrises et langues ----

        private void readOtherProficiencies(JSONObject root) throws JSONException {
            Box passive = findLabel(main, "SAGESSE PASSIVE", 0f, 0.4f, 0.3f, 1f);
            Box other = findLabel(main, "AUTRES MAITRISES ET LANGUES", 0f, 0.4f, 0.3f, 1f);
            if (passive == null || other == null) {
                warnings.add("Zone « Autres maîtrises et langues » introuvable : non lue.");
                return;
            }
            StringBuilder sb = new StringBuilder();
            for (Line l : buildLines(wordsIn(main, 0f, 0.34f, passive.y1 + 0.002f, other.y0 - 0.001f))) {
                String t = l.text();
                if (t.isEmpty()) continue;
                if (sb.length() > 0) sb.append(t.matches("^[A-ZÀ-Ý' ]{3,}\\s*:.*") ? "\n" : " ");
                sb.append(t);
            }
            root.put("proficiencies", warnIfTruncated("Autres maîtrises et langues", sb.toString()));
        }

        // ---- Traits, idéaux, liens, défauts ----

        private void readPersonality(JSONObject root) throws JSONException {
            Box xp = findLabel(main, "POINTS D'EXPERIENCE", 0.35f, 1f, 0f, 0.2f);
            String[][] blocks = {
                    {"traits", "TRAITS DE PERSONNALITE", "Traits de personnalité"},
                    {"ideals", "IDEAUX", "Idéaux"},
                    {"bonds", "LIENS", "Liens"},
                    {"flaws", "DEFAUTS", "Défauts"}
            };
            float top = xp != null ? xp.y1 + 0.004f : 0.1f;
            for (String[] b : blocks) {
                Box lbl = findLabel(main, b[1], 0.66f, 1f, top, 1f);
                if (lbl == null) {
                    warnings.add("Zone « " + b[2] + " » introuvable : non lue.");
                    continue;
                }
                String text = paragraphs(buildLines(wordsIn(main, 0.66f, 1f, top, lbl.y0 - 0.001f)));
                root.put(b[0], warnIfTruncated(b[2], stripMarkdown(text)));
                top = lbl.y1 + 0.002f;
            }
        }

        // ---- Attaques et incantations ----

        private JSONArray readAttacks() throws JSONException {
            JSONArray out = new JSONArray();
            for (Page p : pages) {
                for (Box dmg : findLabels(p, "DEGATS")) {
                    Box att = findLabel(p, "ATT", dmg.x0 - 0.15f, dmg.x0, dmg.y0 - 0.006f, dmg.y1 + 0.006f);
                    if (att == null) continue;
                    Box hdr = findLabel(p, "NOM", att.x0 - 0.2f, att.x0, dmg.y0 - 0.006f, dmg.y1 + 0.006f);
                    if (hdr == null) continue;
                    Box end = null;
                    for (Box b : findLabels(p, "ATTAQUES ET INCANTATIONS")) {
                        if (b.y0 > hdr.y1 && (end == null || b.y0 < end.y0)) end = b;
                    }
                    float yEnd = end != null ? end.y0 - 0.001f : 1f;
                    float xEnd = hdr.x0 + 0.29f;
                    for (Line row : buildLines(wordsIn(p, hdr.x0 - 0.012f, xEnd, hdr.y1 + 0.002f, yEnd))) {
                        String name = "", bonus = "", damage = "";
                        for (Word w : row.words) {
                            if (w.x0 < att.x0 - 0.006f) name = append(name, w.text);
                            else if (w.x0 < dmg.x0 - 0.006f) bonus = append(bonus, w.text);
                            else damage = append(damage, w.text);
                        }
                        if (name.isEmpty() && bonus.isEmpty() && damage.isEmpty()) continue;
                        if (name.isEmpty()) {
                            warnings.add("Attaque sans nom ignorée (« " + row.text() + " »).");
                            continue;
                        }
                        warnIfTruncated("Attaque", name);
                        warnIfTruncated("Dégâts de « " + name + " »", damage);
                        JSONObject a = new JSONObject();
                        a.put("name", name);
                        a.put("bonus", bonus);
                        a.put("damage", damage);
                        out.put(a);
                    }
                }
            }
            return out;
        }

        // ---- Richesses (CP/SP/EP/GP/PP) et équipement ----

        private void readCoinsAndEquipment(JSONObject root) throws JSONException {
            JSONObject coins = root.getJSONObject("coins");
            JSONArray equipment = new JSONArray();
            boolean coinsRead = false;
            boolean headerFound = false;
            List<String> ignored = new ArrayList<>();

            for (Page p : pages) {
                for (Box[] hdr : findCoinHeaders(p)) {
                    headerFound = true;
                    Box cp = hdr[0], pp = hdr[4];
                    float bandX0 = cp.x0 - 0.045f, bandX1 = pp.x1 + 0.02f;

                    // L'en-tête peut être répété sur les pages de débordement : seule la 1re occurrence
                    // portant des valeurs fait foi.
                    if (!coinsRead) {
                        List<Word> vals = wordsIn(p, bandX0, bandX1, cp.y0 - 0.035f, cp.y0 - 0.001f);
                        boolean any = false;
                        for (Word w : vals) {
                            Integer v = parseIntToken(w.text);
                            if (v == null) {
                                warnings.add("Richesses : valeur illisible « " + w.text + " » ignorée (pièce à vérifier).");
                                continue;
                            }
                            for (int i = 0; i < 5; i++) {
                                float cellStart = i == 0 ? bandX0 : hdr[i - 1].x1;
                                if (w.x0 >= cellStart - 0.002f && w.x0 < hdr[i].x1) {
                                    coins.put(COIN_DEFS[i][0], v);
                                    any = true;
                                    break;
                                }
                            }
                        }
                        coinsRead = any;
                    }

                    Box end = null;
                    for (Box b : findLabels(p, "EQUIPEMENT")) {
                        if (b.y0 > cp.y1 && b.x0 > bandX0 - 0.05f && b.x0 < bandX1 && (end == null || b.y0 < end.y0)) end = b;
                    }
                    float yEnd = end != null ? end.y0 - 0.001f : 1f;
                    JSONObject previous = null;
                    for (Line row : buildLines(wordsIn(p, bandX0, bandX1, cp.y1 + 0.002f, yEnd))) {
                        String t = row.text();
                        Matcher m = Pattern.compile("^(\\d{1,5})\\s+(.+)$").matcher(t);
                        if (!m.find()) {
                            // Nom d'objet long renvoyé à la ligne : suite de l'objet précédent.
                            if (previous != null && !t.isEmpty() && row.x0 > bandX0 + 0.015f) {
                                previous.put("name", previous.getString("name") + " " + t);
                            } else if (!t.isEmpty()) {
                                ignored.add(t);
                            }
                            continue;
                        }
                        String itemName = m.group(2).trim();
                        if (!itemName.matches(".*\\p{L}.*")) {
                            ignored.add(t);
                            continue;
                        }
                        warnIfTruncated("Équipement", itemName);
                        JSONObject eq = new JSONObject();
                        eq.put("name", itemName);
                        eq.put("qty", parseIntSafe(m.group(1), 0));
                        equipment.put(eq);
                        previous = eq;
                    }
                }
            }
            if (!headerFound) {
                warnings.add("Tableau des richesses (CP SP EP GP PP) introuvable : pièces et équipement non lus.");
            }
            if (!ignored.isEmpty()) {
                warnings.add("Lignes d'équipement ignorées (sans nom d'objet lisible) : « " + String.join(" », « ", ignored) + " ».");
            }
            root.put("equipment", equipment);
        }

        /** En-têtes « CP SP EP GP PP » d'une page (boîtes des 5 libellés, dans l'ordre). */
        private List<Box[]> findCoinHeaders(Page p) {
            List<Box[]> out = new ArrayList<>();
            // 5 mots de 2 lettres régulièrement espacés sur une ligne ; l'OCR peut en déformer
            // jusqu'à 2 (« CE » pour CP, « FP » pour EP), le texte PDF doit être exact.
            int minExact = p.fromOcr ? 3 : 5;
            for (Line line : buildLines(p.words)) {
                List<Word> two = new ArrayList<>();
                for (Word w : line.words) if (w.text.trim().matches("^\\p{L}{2}$")) two.add(w);
                for (int i = 0; i + 5 <= two.size(); i++) {
                    int exact = 0;
                    boolean spaced = true;
                    for (int k = 0; k < 5; k++) {
                        if (norm(two.get(i + k).text).equals(COIN_DEFS[k][1])) exact++;
                        if (k > 0) {
                            float gap = two.get(i + k).x0 - two.get(i + k - 1).x0;
                            spaced &= gap > 0.03f && gap < 0.1f;
                        }
                    }
                    if (spaced && exact >= minExact) {
                        Box[] boxes = new Box[5];
                        for (int k = 0; k < 5; k++) {
                            Word w = two.get(i + k);
                            boxes[k] = new Box(w.x0, w.x1, w.y0, w.y1);
                        }
                        out.add(boxes);
                        break;
                    }
                }
            }
            return out;
        }

        // ---- Capacités et traits ----

        private int featureListLastPage = -1;

        private List<String> readFeatureNames() {
            List<String> names = new ArrayList<>();
            Box flaws = findLabel(main, "DEFAUTS", 0.66f, 1f, 0.2f, 1f);
            if (flaws == null) {
                warnings.add("Liste « Capacités et traits » introuvable : non lue.");
                return names;
            }
            List<String> ignored = new ArrayList<>();
            Box close = findLabel(main, "CAPACITES ET TRAITS", 0.66f, 1f, flaws.y1, 1f);
            addFeatureLines(names, ignored, wordsIn(main, 0.66f, 1f, flaws.y1 + 0.002f, close != null ? close.y0 - 0.001f : 1f));
            featureListLastPage = main.index;
            // Liste continuée sur la page suivante jusqu'au libellé de fermeture.
            int idx = pages.indexOf(main);
            while (close == null && idx + 1 < pages.size()) {
                Page next = pages.get(++idx);
                close = findLabel(next, "CAPACITES ET TRAITS", 0.66f, 1f, 0f, 1f);
                if (close == null) break;
                addFeatureLines(names, ignored, wordsIn(next, 0.66f, 1f, 0f, close.y0 - 0.001f));
                featureListLastPage = next.index;
            }
            if (!ignored.isEmpty()) {
                warnings.add("Capacités ignorées (sans nom lisible) : « " + String.join(" », « ", ignored) + " ».");
            }
            return names;
        }

        private void addFeatureLines(List<String> names, List<String> ignored, List<Word> words) {
            for (Line l : buildLines(words)) {
                String t = l.text();
                if (t.isEmpty()) continue;
                if (!t.matches(".*\\p{L}.*")) {
                    ignored.add(t);
                    continue;
                }
                warnIfTruncated("Capacité", t);
                names.add(t);
            }
        }

        private JSONArray buildFeatures(List<String> names, List<String> stream) throws JSONException {
            JSONArray out = new JSONArray();
            List<String> normNames = new ArrayList<>();
            for (String n : names) normNames.add(normKey(n));
            List<String> noDesc = new ArrayList<>();
            for (String name : names) {
                String key = normKey(name);
                String desc = "";
                for (int i = 0; i < stream.size(); i++) {
                    if (!matchesName(stream.get(i), key)) continue;
                    StringBuilder sb = new StringBuilder();
                    for (int j = i + 1; j < stream.size(); j++) {
                        String line = stream.get(j);
                        if (normNames.contains(normKey(line)) || isSpellHeader(line)
                                || (j + 1 < stream.size() && isSpellHeader(stream.get(j + 1)))) {
                            break;
                        }
                        sb.append(sb.length() > 0 ? " " : "").append(line);
                    }
                    desc = sb.toString().trim();
                    if (!desc.isEmpty()) break;
                }
                if (desc.isEmpty()) noDesc.add(name);
                JSONObject f = new JSONObject();
                f.put("name", name);
                f.put("source", "");
                f.put("desc", stripMarkdown(desc));
                out.put(f);
            }
            if (!noDesc.isEmpty()) {
                warnings.add("Description introuvable pour : " + String.join(", ", noDesc) + ".");
            }
            return out;
        }

        /**
         * Lignes des pages de description (capacités et sorts), colonne par colonne. Exclut les pages
         * d'en-tête, de débordement d'équipement et la page récapitulative des sorts.
         */
        private List<String> descriptionStream() {
            List<String> stream = new ArrayList<>();
            for (Page p : pages) {
                if (p.index <= Math.max(main.index, featureListLastPage)) continue;
                if (!findCoinHeaders(p).isEmpty() || findLabel(p, "TOURS DE MAGIE", 0f, 1f, 0f, 1f) != null) continue;
                float[][] cols = {{0f, 0.33f}, {0.33f, 0.65f}, {0.65f, 1.01f}};
                for (float[] c : cols) {
                    for (Line l : buildLines(wordsIn(p, c[0], c[1], 0f, 1f))) {
                        String t = l.text();
                        if (t.isEmpty() || norm(t).equals("CAPACITES ET TRAITS")) continue;
                        stream.add(t);
                    }
                }
            }
            return stream;
        }

        // ---- Sorts ----

        private void readSpells(JSONObject root, List<String> stream) throws JSONException {
            Map<String, JSONObject> spells = new LinkedHashMap<>();
            JSONArray slotsMax = root.getJSONArray("spellSlotsMax");
            JSONArray slotsUsed = root.getJSONArray("spellSlotsUsed");

            // 1) Page récapitulative : caractéristique d'incantation, emplacements, sorts par niveau.
            for (Page p : pages) {
                Box cantrips = findLabel(p, "TOURS DE MAGIE", 0f, 1f, 0f, 1f);
                if (cantrips == null) continue;
                readSpellAbility(root, p, cantrips);
                // Gabarit : colonne 1 = niveaux 0 à 2, colonne 2 = 3 à 5, colonne 3 = 6 à 9. Chaque
                // niveau commence par une ligne « <niveau> <emplacements> » (chiffre du niveau à
                // ~0,036 du bord de colonne, total à ~0,095), puis la liste de ses sorts.
                float[][] cols = {{0f, 0.33f}, {0.33f, 0.65f}, {0.65f, 1.01f}};
                int[] firstLevel = {0, 3, 6};
                boolean slotsUnsure = false;
                for (int ci = 0; ci < cols.length; ci++) {
                    float[] c = cols[ci];
                    int level = -1;
                    for (Line l : buildLines(wordsIn(p, c[0], c[1], cantrips.y0 - 0.01f, 1f))) {
                        if (norm(l.text()).contains("TOURS DE MAGIE")) {
                            level = 0;
                            continue;
                        }
                        // Libellés du fond (SLOTS TOTAL, SLOTS EXPENDED…) retirés de la ligne.
                        List<Word> kept = new ArrayList<>();
                        for (Word w : l.words) {
                            if (!isTemplateSpellWord(w.text, p.fromOcr)) kept.add(w);
                        }
                        if (kept.isEmpty()) continue;
                        boolean allInts = true;
                        for (Word w : kept) allInts &= parseIntToken(w.text) != null;
                        if (allInts) {
                            // En-tête de niveau : <niveau> <total> [<dépensés>] ; l'OCR peut perdre le niveau.
                            Integer lvl = null, total = null, used = null;
                            for (Word w : kept) {
                                int v = parseIntToken(w.text);
                                if (w.x0 - c[0] < 0.06f) lvl = v;
                                else if (total == null) total = v;
                                else if (used == null) used = v;
                            }
                            if (lvl != null && (lvl < 1 || lvl > 9)) {
                                // Pastille « préparé » lue comme un chiffre, ou niveau aberrant : ligne ignorée.
                                if (total == null) continue;
                                lvl = null;
                            }
                            if (lvl == null) {
                                if (total == null) continue;
                                lvl = level < 0 ? firstLevel[ci] : level + 1;
                                slotsUnsure = true;
                                if (lvl < 1 || lvl > 9) continue;
                            }
                            level = lvl;
                            if (total != null) slotsMax.put(level - 1, total);
                            else slotsUnsure = true;
                            if (used != null) slotsUsed.put(level - 1, used);
                            continue;
                        }
                        String t = joinWords(kept);
                        // Case « préparé » lue par l'OCR devant le nom (O, o, 0, •).
                        t = t.replaceFirst("^[Oo0•●○]\\s+(?=\\p{L})", "");
                        if (level >= 0) {
                            warnIfTruncated("Sort", t);
                            JSONObject sp = new JSONObject();
                            sp.put("level", level);
                            sp.put("name", t);
                            sp.put("school", "");
                            sp.put("notes", "");
                            spells.put(normKey(t), sp);
                        }
                    }
                }
                if (slotsUnsure) {
                    warnings.add("Emplacements de sorts partiellement illisibles : niveaux et totaux à vérifier.");
                }
                break;
            }

            // 2) Fiches détaillées : école, niveau, durée d'incantation, portée, etc.
            for (int i = 1; i < stream.size(); i++) {
                Matcher hdr = SPELL_HEADER.matcher(stream.get(i).trim());
                if (!hdr.find()) continue;
                String name = stream.get(i - 1).trim();
                int level = "cantrip".equalsIgnoreCase(hdr.group(2)) ? 0 : parseIntSafe(hdr.group(2), 0);
                List<String> notes = new ArrayList<>();
                String currentLabel = null;
                StringBuilder value = new StringBuilder();
                for (int j = i + 1; j < stream.size(); j++) {
                    if (j + 1 < stream.size() && isSpellHeader(stream.get(j + 1))) break;
                    String line = stream.get(j);
                    String[] field = matchSpellField(line);
                    if (field != null) {
                        if (currentLabel != null && !"Description".equals(currentLabel)) {
                            notes.add(currentLabel + " : " + value.toString().trim());
                        }
                        currentLabel = field[0];
                        value.setLength(0);
                        value.append(field[1]);
                        if ("Description".equals(currentLabel)) break;
                    } else if (currentLabel != null) {
                        value.append(' ').append(line);
                    }
                }
                if (currentLabel != null && !"Description".equals(currentLabel)) {
                    notes.add(currentLabel + " : " + value.toString().trim());
                }
                JSONObject sp = findSpell(spells, name);
                if (sp == null) {
                    sp = new JSONObject();
                    sp.put("name", name);
                    spells.put(normKey(name), sp);
                } else if (sp.optString("name").contains(TRUNCATION)) {
                    sp.put("name", name);
                }
                sp.put("level", level);
                sp.put("school", hdr.group(1).toLowerCase(Locale.ROOT));
                sp.put("notes", String.join(" • ", notes));
            }

            JSONArray arr = new JSONArray();
            for (JSONObject sp : spells.values()) {
                if (!sp.has("school")) sp.put("school", "");
                if (!sp.has("notes")) sp.put("notes", "");
                arr.put(sp);
            }
            root.put("spells", arr);
        }

        private void readSpellAbility(JSONObject root, Page p, Box cantrips) throws JSONException {
            for (Word w : wordsIn(p, 0.3f, 0.66f, 0f, cantrips.y0)) {
                String t = norm(w.text);
                for (int i = 0; i < 6; i++) {
                    if (t.equals(norm(ABILITY_LABELS[i]))) {
                        root.put("spellAbility", ABILITY_KEYS[i]);
                        return;
                    }
                }
                if (t.startsWith("AUCUN")) {
                    root.put("spellAbility", "none");
                    return;
                }
            }
            warnings.add("Caractéristique d'incantation illisible : à compléter.");
        }

        private JSONObject findSpell(Map<String, JSONObject> spells, String name) {
            String key = normKey(name);
            JSONObject exact = spells.get(key);
            if (exact != null) return exact;
            for (Map.Entry<String, JSONObject> e : spells.entrySet()) {
                String k = e.getKey();
                if (e.getValue().optString("name").contains(TRUNCATION) && key.startsWith(k)) return e.getValue();
            }
            return null;
        }

        // ---- Outils de signalement ----

        private String warnIfTruncated(String field, String value) {
            if (value != null && value.trim().endsWith(TRUNCATION)) {
                warnings.add(field + " tronqué par Roll20 : « " + value + " ».");
            }
            return value;
        }
    }

    // ------------------------------------------------------------------------------------------
    // Extraction des mots (texte PDF)
    // ------------------------------------------------------------------------------------------

    private static List<Word> extractTextWords(PDDocument doc, int pageIndex) throws IOException {
        final List<TextPosition> chars = new ArrayList<>();
        PDFTextStripper stripper = new PDFTextStripper() {
            @Override
            protected void writeString(String text, List<TextPosition> textPositions) {
                if (textPositions != null) chars.addAll(textPositions);
            }
        };
        stripper.setStartPage(pageIndex + 1);
        stripper.setEndPage(pageIndex + 1);
        stripper.setSortByPosition(true);
        stripper.getText(doc);

        PDRectangle box = doc.getPage(pageIndex).getCropBox();
        float pw = box != null && box.getWidth() > 0 ? box.getWidth() : 612f;
        float ph = box != null && box.getHeight() > 0 ? box.getHeight() : 792f;

        List<Word> words = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        float x0 = 0, x1 = 0, y0 = 0, y1 = 0, lastBase = 0, lastSize = 0;
        for (TextPosition tp : chars) {
            String u = tp.getUnicode();
            float x = tp.getXDirAdj();
            float base = tp.getYDirAdj();
            float hgt = Math.max(tp.getHeightDir(), 1f);
            float size = Math.max(tp.getFontSizeInPt(), hgt);
            boolean space = u == null || u.trim().isEmpty();
            boolean breakWord = sb.length() > 0 && (space
                    || Math.abs(base - lastBase) > 0.5f * lastSize
                    || x - x1 > 0.25f * size
                    || x < x1 - 0.5f * size);
            if (breakWord) {
                words.add(new Word(sb.toString(), x0 / pw, x1 / pw, y0 / ph, y1 / ph));
                sb.setLength(0);
            }
            if (space) continue;
            if (sb.length() == 0) {
                x0 = x;
                y0 = base - hgt;
                y1 = base;
            }
            sb.append(u);
            x1 = x + tp.getWidthDirAdj();
            y0 = Math.min(y0, base - hgt);
            y1 = Math.max(y1, base);
            lastBase = base;
            lastSize = size;
        }
        if (sb.length() > 0) words.add(new Word(sb.toString(), x0 / pw, x1 / pw, y0 / ph, y1 / ph));
        return words;
    }

    private static int countLetterWords(List<Word> words) {
        int n = 0;
        for (Word w : words) if (w.text.matches(".*\\p{L}.*")) n++;
        return n;
    }

    // ------------------------------------------------------------------------------------------
    // Géométrie : recherche de libellés, zones, lignes
    // ------------------------------------------------------------------------------------------

    /** Premier libellé (de haut en bas) dont le début est dans la zone donnée. */
    static Box findLabel(Page p, String phrase, float xMin, float xMax, float yMin, float yMax) {
        for (Box b : findLabels(p, phrase)) {
            if (b.x0 >= xMin && b.x0 <= xMax && b.y0 >= yMin && b.y0 <= yMax) return b;
        }
        return null;
    }

    /**
     * Occurrences d'un libellé : suite de mots voisins sur une même ligne dont la concaténation
     * (sans espaces, sans accents, en majuscules) égale le libellé. Tolère les découpages de l'OCR
     * et, sur les pages OCR, quelques lettres mal lues (« NTELLIGENCE », « POJNTS »).
     */
    static List<Box> findLabels(Page p, String phrase) {
        String target = norm(phrase).replace(" ", "");
        int tolerance = p.fromOcr && target.length() >= 5 ? Math.max(1, target.length() / 6) : 0;
        List<Box> out = new ArrayList<>();
        for (Word start : p.words) {
            String acc = norm(start.text).replace(" ", "");
            if (acc.isEmpty() || !prefixMatches(acc, target, tolerance)) continue;
            Word last = start;
            float x1 = start.x1, y0 = start.y0, y1 = start.y1;
            while (!labelMatches(acc, target, tolerance)) {
                Word next = null;
                for (Word w : p.words) {
                    if (w.x0 >= last.x0 + 0.001f && w.x0 - last.x1 < 0.06f
                            && Math.abs(w.yc() - last.yc()) < 0.6f * Math.max(w.h(), last.h())
                            && (next == null || w.x0 < next.x0)) {
                        next = w;
                    }
                }
                if (next == null) break;
                String cand = acc + norm(next.text).replace(" ", "");
                if (!prefixMatches(cand, target, tolerance)) break;
                acc = cand;
                last = next;
                x1 = Math.max(x1, next.x1);
                y0 = Math.min(y0, next.y0);
                y1 = Math.max(y1, next.y1);
            }
            if (labelMatches(acc, target, tolerance)) out.add(new Box(start.x0, x1, y0, y1));
        }
        Collections.sort(out, (a, b) -> Float.compare(a.y0, b.y0));
        return out;
    }

    /** Mot du fond de la page des sorts ; sur une page OCR, à une lettre près (« cLOTS »). */
    private static boolean isTemplateSpellWord(String text, boolean fromOcr) {
        String n = norm(text);
        if (TEMPLATE_SPELL_WORDS.matcher(n).matches()) return true;
        if (!fromOcr || n.length() < 4) return false;
        for (String t : TEMPLATE_SPELL_WORD_LIST) {
            if (Math.abs(t.length() - n.length()) <= 1 && editDistance(n, t) <= 1) return true;
        }
        return false;
    }

    private static boolean labelMatches(String acc, String target, int tolerance) {
        if (tolerance == 0) return acc.equals(target);
        return Math.abs(acc.length() - target.length()) <= tolerance && editDistance(acc, target) <= tolerance;
    }

    /** acc peut-il être le début du libellé (à la tolérance près) ? */
    private static boolean prefixMatches(String acc, String target, int tolerance) {
        if (tolerance == 0) return target.startsWith(acc);
        if (acc.length() > target.length() + tolerance) return false;
        int best = Integer.MAX_VALUE;
        for (int len = Math.max(0, acc.length() - tolerance); len <= Math.min(target.length(), acc.length() + tolerance); len++) {
            best = Math.min(best, editDistance(acc, target.substring(0, len)));
        }
        return best <= tolerance;
    }

    private static int editDistance(String a, String b) {
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return prev[b.length()];
    }

    /** Mots dont le centre est dans le rectangle donné. */
    static List<Word> wordsIn(Page p, float x0, float x1, float y0, float y1) {
        List<Word> out = new ArrayList<>();
        for (Word w : p.words) {
            float cx = (w.x0 + w.x1) / 2f;
            float cy = w.yc();
            if (w.x0 >= x0 && cx < x1 && cy >= y0 && cy < y1) out.add(w);
        }
        return out;
    }

    /** Regroupe des mots en lignes (de haut en bas, mots de gauche à droite). */
    static List<Line> buildLines(List<Word> words) {
        List<Word> sorted = sortByY(words);
        List<Line> lines = new ArrayList<>();
        Line cur = null;
        for (Word w : sorted) {
            if (cur == null || Math.abs(w.yc() - cur.yc()) > 0.5f * Math.max(w.h(), cur.y1 - cur.y0)) {
                cur = new Line();
                lines.add(cur);
            }
            cur.add(w);
        }
        for (Line l : lines) Collections.sort(l.words, (a, b) -> Float.compare(a.x0, b.x0));
        return lines;
    }

    private static List<Word> sortByY(List<Word> words) {
        List<Word> s = new ArrayList<>(words);
        Collections.sort(s, (a, b) -> Float.compare(a.yc(), b.yc()));
        return s;
    }

    private static List<Word> sortByX(List<Word> words) {
        List<Word> s = new ArrayList<>(words);
        Collections.sort(s, (a, b) -> Float.compare(a.x0, b.x0));
        return s;
    }

    private static String joinWords(List<Word> words) {
        StringBuilder sb = new StringBuilder();
        for (Line l : buildLines(words)) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(l.text());
        }
        return sb.toString().trim();
    }

    /** Lignes -> texte ; un interligne nettement plus grand que l'interligne médian marque un nouveau paragraphe. */
    private static String paragraphs(List<Line> lines) {
        List<Line> kept = new ArrayList<>();
        for (Line l : lines) if (!l.text().isEmpty()) kept.add(l);
        List<Float> pitches = new ArrayList<>();
        for (int i = 1; i < kept.size(); i++) pitches.add(kept.get(i).y0 - kept.get(i - 1).y0);
        Collections.sort(pitches);
        float median = pitches.isEmpty() ? 0f : pitches.get(pitches.size() / 2);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < kept.size(); i++) {
            if (i > 0) {
                float pitch = kept.get(i).y0 - kept.get(i - 1).y0;
                sb.append(pitch > 1.5f * median ? "\n\n" : " ");
            }
            sb.append(kept.get(i).text());
        }
        return sb.toString().trim();
    }

    private static Integer firstInt(List<Word> words) {
        for (Line l : buildLines(words)) {
            for (Word w : l.words) {
                Integer v = parseIntToken(w.text);
                if (v != null) return v;
            }
        }
        return null;
    }

    /** Entier signé isolé ; corrige les confusions courantes de l'OCR (O->0, l/I->1). */
    private static Integer parseIntToken(String raw) {
        if (raw == null) return null;
        String t = raw.trim().replace('−', '-').replace('–', '-');
        if (t.matches("^[+-]?[0-9OolI|]{1,7}$") && t.matches(".*\\d.*")) {
            t = t.replace('O', '0').replace('o', '0').replace('l', '1').replace('I', '1').replace('|', '1');
        }
        if (!INT_TOKEN.matcher(t).matches()) return null;
        return parseIntSafe(t, 0);
    }

    // ------------------------------------------------------------------------------------------
    // Texte
    // ------------------------------------------------------------------------------------------

    /** Majuscules, sans accents, apostrophes et points de suspension unifiés, espaces réduits. */
    static String norm(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        n = n.replace('’', '\'').replace('‘', '\'').replace("...", TRUNCATION);
        return n.toUpperCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    /** Clé de comparaison de noms : sans « … » final ni ponctuation. */
    private static String normKey(String s) {
        return norm(s).replace(TRUNCATION, "").replaceAll("[^A-Z0-9]", "");
    }

    private static boolean matchesName(String line, String key) {
        String k = normKey(line);
        return !k.isEmpty() && (k.equals(key) || (line.contains(TRUNCATION) && key.startsWith(k)));
    }

    private static boolean isSpellHeader(String line) {
        return SPELL_HEADER.matcher(line.trim()).find();
    }

    /** {libellé, valeur} si la ligne commence par un champ de fiche de sort. */
    private static String[] matchSpellField(String line) {
        String n = norm(line);
        for (String[] f : SPELL_FIELDS) {
            if (n.startsWith(f[0])) {
                String rest = n.substring(f[0].length()).trim();
                if (!rest.startsWith(":")) continue;
                int colon = line.indexOf(':');
                return new String[]{f[1], colon >= 0 ? line.substring(colon + 1).trim() : ""};
            }
        }
        return null;
    }

    private static String stripMarkdown(String s) {
        if (s == null) return "";
        return s.replace("**", "")
                .replaceAll("(?<=^|\\s)_(?=\\S)", "")
                .replaceAll("(?<=\\S)_(?=\\s|$|[.,;:!?])", "")
                .trim();
    }

    private static String append(String base, String add) {
        return base.isEmpty() ? add : base + " " + add;
    }

    private static String truncate(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }

    private static String dumpText(List<Page> pages) {
        StringBuilder sb = new StringBuilder();
        for (Page p : pages) {
            sb.append("=== PAGE ").append(p.index + 1).append(p.fromOcr ? " (OCR)" : "").append(" ===\n");
            for (Line l : buildLines(p.words)) sb.append(l.text()).append('\n');
            sb.append('\n');
        }
        return sb.toString().trim();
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

    // ------------------------------------------------------------------------------------------
    // Implémentations Android (hors ligne) : rendu PdfRenderer + OCR ML Kit embarqué
    // ------------------------------------------------------------------------------------------

    /** Largeur de rendu en pixels : assez fine pour l'OCR des petits caractères de la fiche. */
    private static final int RENDER_WIDTH_PX = 1800;
    private static final int RENDER_MAX_HEIGHT_PX = 1800 * 1414 / 1000;
    /** Zone agrandie pour l'OCR ciblé : facteur ×3 plafonné à ce nombre de pixels de côté. */
    private static final int ZOOM_MAX_SIDE_PX = 2400;
    private static final long OCR_TIMEOUT_S = 60;

    static final class BitmapPageImage implements PageImage {
        final Bitmap bitmap;

        BitmapPageImage(Bitmap bitmap) {
            this.bitmap = bitmap;
        }

        @Override public int width() { return bitmap.getWidth(); }
        @Override public int height() { return bitmap.getHeight(); }

        @Override
        public int luminance(int x, int y) {
            int c = bitmap.getPixel(x, y);
            return (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000;
        }
    }

    static final class AndroidPageRenderer implements PageRenderer {
        private final ParcelFileDescriptor fd;
        private final PdfRenderer pdfRenderer;
        private final Map<Integer, BitmapPageImage> cache = new LinkedHashMap<>();

        AndroidPageRenderer(File pdf) throws IOException {
            fd = ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY);
            try {
                pdfRenderer = new PdfRenderer(fd);
            } catch (IOException | RuntimeException e) {
                fd.close();
                throw e;
            }
        }

        @Override
        public synchronized PageImage render(int pageIndex) {
            BitmapPageImage cached = cache.get(pageIndex);
            if (cached != null) return cached;
            if (pageIndex < 0 || pageIndex >= pdfRenderer.getPageCount()) return null;
            try (PdfRenderer.Page page = pdfRenderer.openPage(pageIndex)) {
                if (page.getWidth() <= 0 || page.getHeight() <= 0) return null;
                // Échelle bornée en largeur et en hauteur (page très longue) : ~13 Mo max par page.
                float scale = Math.min(RENDER_WIDTH_PX / (float) page.getWidth(), RENDER_MAX_HEIGHT_PX / (float) page.getHeight());
                Bitmap bmp = Bitmap.createBitmap(
                        Math.max(1, Math.round(page.getWidth() * scale)),
                        Math.max(1, Math.round(page.getHeight() * scale)),
                        Bitmap.Config.ARGB_8888);
                bmp.eraseColor(Color.WHITE);
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                BitmapPageImage img = new BitmapPageImage(bmp);
                // Une seule page gardée en mémoire (la page principale est relue pour les pastilles).
                for (BitmapPageImage old : cache.values()) old.bitmap.recycle();
                cache.clear();
                cache.put(pageIndex, img);
                return img;
            }
        }

        @Override
        public synchronized void close() throws IOException {
            for (BitmapPageImage img : cache.values()) img.bitmap.recycle();
            cache.clear();
            try {
                pdfRenderer.close();
            } finally {
                fd.close();
            }
        }
    }

    /** OCR latin ML Kit, modèle embarqué dans l'APK (aucun téléchargement, aucun réseau). */
    static final class MlKitOcrEngine implements OcrEngine {
        private TextRecognizer recognizer;

        @Override
        public List<Word> recognize(PageImage image) throws IOException {
            if (!(image instanceof BitmapPageImage)) return Collections.emptyList();
            Bitmap bmp = ((BitmapPageImage) image).bitmap;
            return toPage(run(bmp), bmp.getWidth(), bmp.getHeight(), 0f, 0f, 1f, 1f);
        }

        @Override
        public List<Word> recognizeRegion(PageImage image, Box region) throws IOException {
            if (!(image instanceof BitmapPageImage)) return Collections.emptyList();
            Bitmap src = ((BitmapPageImage) image).bitmap;
            int x = Math.max(0, Math.round(region.x0 * src.getWidth()));
            int y = Math.max(0, Math.round(region.y0 * src.getHeight()));
            int w = Math.min(src.getWidth() - x, Math.round((region.x1 - region.x0) * src.getWidth()));
            int h = Math.min(src.getHeight() - y, Math.round((region.y1 - region.y0) * src.getHeight()));
            if (w < 4 || h < 4) return Collections.emptyList();
            float zoom = Math.min(3f, ZOOM_MAX_SIDE_PX / (float) Math.max(w, h));
            Bitmap crop = Bitmap.createBitmap(src, x, y, w, h);
            Bitmap zoomed = Bitmap.createScaledBitmap(crop, Math.max(1, Math.round(w * zoom)), Math.max(1, Math.round(h * zoom)), true);
            try {
                float fx = w / (float) src.getWidth(), fy = h / (float) src.getHeight();
                return toPage(run(zoomed), zoomed.getWidth(), zoomed.getHeight(),
                        x / (float) src.getWidth(), y / (float) src.getHeight(), fx, fy);
            } finally {
                if (zoomed != crop) zoomed.recycle();
                if (crop != src) crop.recycle();
            }
        }

        private Text run(Bitmap bmp) throws IOException {
            if (recognizer == null) {
                recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            }
            try {
                return Tasks.await(recognizer.process(InputImage.fromBitmap(bmp, 0)), OCR_TIMEOUT_S, TimeUnit.SECONDS);
            } catch (TimeoutException e) {
                throw new IOException("Reconnaissance de texte (OCR) trop longue : abandon de la page.", e);
            } catch (ExecutionException e) {
                throw new IOException("Échec de la reconnaissance de texte (OCR) : " + e.getMessage(), e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Reconnaissance de texte interrompue.", e);
            }
        }

        /** Boîtes en pixels de l'image OCR -> fractions de page (image = zone [ox, ox+sx] x [oy, oy+sy]). */
        private static List<Word> toPage(Text result, float w, float h, float ox, float oy, float sx, float sy) {
            List<Word> words = new ArrayList<>();
            for (Text.TextBlock block : result.getTextBlocks()) {
                for (Text.Line line : block.getLines()) {
                    for (Text.Element el : line.getElements()) {
                        Rect r = el.getBoundingBox();
                        if (r == null || el.getText().trim().isEmpty()) continue;
                        addOcrWord(words, el.getText().trim(),
                                ox + r.left / w * sx, ox + r.right / w * sx,
                                oy + r.top / h * sy, oy + r.bottom / h * sy);
                    }
                }
            }
            return words;
        }

        @Override
        public void close() {
            if (recognizer != null) recognizer.close();
        }
    }

    /**
     * Normalise un mot OCR : « .. » / « ... » final -> « … » ; un mot collé par la troncature Roll20
     * (« vi...Sage ») est séparé en deux, la position étant répartie au prorata des caractères.
     */
    static void addOcrWord(List<Word> out, String text, float x0, float x1, float y0, float y1) {
        Matcher m = Pattern.compile("^(.*?\\p{L})(\\.{2,3}|…)(\\p{L}.*)$").matcher(text);
        if (m.find()) {
            String left = m.group(1) + TRUNCATION;
            float split = x0 + (x1 - x0) * (m.group(1).length() + m.group(2).length()) / (float) text.length();
            out.add(new Word(left, x0, split, y0, y1));
            out.add(new Word(m.group(3), split, x1, y0, y1));
            return;
        }
        out.add(new Word(text.replaceAll("(\\p{L})\\.{2,3}$", "$1" + TRUNCATION), x0, x1, y0, y1));
    }
}
