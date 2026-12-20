package com.roll20app.vttvault;

import android.net.Uri;
import android.widget.Toast;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Import (PDF, JSON, texte) et export de fiches via le sélecteur de documents, hors du thread UI.
 * Extrait de {@link MainActivity} : l'état partagé (fiche courante, mode édition…) reste dans
 * l'activité, les vues propres à cette zone vivent ici.
 */
final class SheetFileController {

    private final MainActivity a;

    SheetFileController(MainActivity a) {
        this.a = a;
    }

    void importFileFromUri(Uri uri) {
        String mimeType = a.getContentResolver().getType(uri);
        String pathLower = uri.toString().toLowerCase(Locale.ROOT);
        boolean isPdf = "application/pdf".equalsIgnoreCase(mimeType) || pathLower.endsWith(".pdf");
        a.snapshotSheetsAsync(isPdf ? "avant import PDF" : "avant import fichier");

        if (isPdf) {
            Toast.makeText(a, "Lecture du fichier PDF en cours...", Toast.LENGTH_SHORT).show();
            a.backgroundExecutor.execute(() -> {
                try {
                    PdfCharacterImporter.ImportResult res = PdfCharacterImporter.importFromPdfUri(a, uri);
                    a.mainHandler.post(() -> {
                        if (a.isFinishing() || a.isDestroyed()) return;
                        // Équivalent de CharacterSheet.fromJson(res.jsonPayload) : fiche déjà construite par l'import.
                        CharacterSheet importedSheet = res.sheet != null
                                ? res.sheet
                                : PdfCharacterImporter.buildSheetFromJson(res.jsonPayload, null);
                        if (a.sectionCompendium != null) {
                            // La nouvelle fiche hérite des filtres actifs (pas de réinitialisation).
                            a.sectionCompendium.exportStateToSheet(importedSheet);
                        }
                        a.loadCharacterIntoUI(importedSheet);
                        AppDiagnostics.recordPdfImport(a, importedSheet.name, res.pageCount,
                                res.warnings.size(), res.usedOcr);
                        Toast.makeText(
                                a,
                                "PDF \"" + importedSheet.name + "\" importé (" + res.pageCount + " p.)"
                                        + (res.usedOcr ? " par OCR." : "."),
                                Toast.LENGTH_LONG
                        ).show();
                        // Revue : points à vérifier + choix de ce qui part dans le Compendium.
                        SessionDialogs.showImportReview(a, res, a.sectionCompendium, () -> {
                            a.loadCharacterIntoUI(a.currentCharacter);
                            a.persistCurrentCharacter();
                        });
                    });
                } catch (IOException | RuntimeException | OutOfMemoryError e) {
                    a.mainHandler.post(() -> {
                        if (!a.isFinishing() && !a.isDestroyed()) {
                            Toast.makeText(
                                    a,
                                    "Erreur de lecture PDF : " + e.getMessage(),
                                    Toast.LENGTH_LONG
                            ).show();
                        }
                    });
                }
            });
            return;
        }

        // Lecture (bornée) et décodage hors du thread UI ; la fiche est liée à l'écran ensuite.
        a.backgroundExecutor.execute(() -> {
            String raw;
            JSONObject json = null;
            CharacterSheet parsed = null;
            String error = null;
            try (InputStream is = a.getContentResolver().openInputStream(uri)) {
                if (is == null) return;
                raw = NetIO.readBounded(is, NetIO.MAX_RESPONSE_CHARS).trim();
                if (raw.startsWith("{")) {
                    json = new JSONObject(raw);
                    parsed = CharacterSheet.fromJson(json);
                } else {
                    parsed = new CharacterSheet("import_" + System.currentTimeMillis());
                    parsed.backstory = raw.substring(0, Math.min(raw.length(), 4000));
                }
            } catch (IOException | JSONException | RuntimeException e) {
                error = e.getMessage();
            }
            final JSONObject fJson = json;
            final CharacterSheet fSheet = parsed;
            final String fError = error;
            a.mainHandler.post(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                if (fSheet == null) {
                    Toast.makeText(a, "Erreur d'importation" + (fError != null ? " : " + fError : ""), Toast.LENGTH_SHORT).show();
                    return;
                }
                if (fJson == null) {
                    a.loadCharacterIntoUI(fSheet);
                    Toast.makeText(a, "Texte importé dans l'historique", Toast.LENGTH_SHORT).show();
                    return;
                }
                fSheet.id = "import_" + System.currentTimeMillis();
                if (a.sectionCompendium != null && !fJson.has("compendiumState")) {
                    // Fiche sans état de compendium : elle hérite des filtres actifs.
                    a.sectionCompendium.exportStateToSheet(fSheet);
                }
                a.loadCharacterIntoUI(fSheet);
                if (a.sectionCompendium != null) {
                    a.sectionCompendium.appendFromCharacterSheet(fSheet);
                }
                Toast.makeText(a, "Fiche \"" + fSheet.name + "\" importée et ajoutée au Compendium", Toast.LENGTH_SHORT).show();
            });
        });
    }

    void writeTextToUri(Uri uri, String content) {
        // Écriture hors du thread UI (le JSON est déjà sérialisé par l'appelant).
        a.backgroundExecutor.execute(() -> {
            boolean ok = false;
            try (OutputStream os = a.getContentResolver().openOutputStream(uri)) {
                if (os != null) {
                    os.write(content.getBytes(StandardCharsets.UTF_8));
                    ok = true;
                }
            } catch (IOException e) {
                ok = false;
            }
            final boolean fOk = ok;
            a.mainHandler.post(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                Toast.makeText(a, fOk ? "Fiche exportée en JSON" : "Erreur d'exportation", Toast.LENGTH_SHORT).show();
            });
        });
    }
}
