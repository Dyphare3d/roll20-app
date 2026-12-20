package com.roll20app.vttvault;

import android.app.AlertDialog;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Menu ⋮ de {@link MainActivity}, extrait de l'activité pour l'alléger : construction des
 * rubriques (Partie, Personnages, Exports, Compendium, Options) et dialogue à deux niveaux.
 */
final class MainMenuController {

    private MainMenuController() {
    }

    /** Une entrée du menu ⋮ (libellé + action). */
    static final class MenuItem {
        final String label;
        final Runnable action;

        MenuItem(String label, Runnable action) {
            this.label = label;
            this.action = action;
        }
    }

    /**
     * Menu ⋮ organisé par rubriques (au lieu d'une liste plate de ~30 actions) : Partie,
     * Personnage, Exports & sauvegardes, Compendium & homebrew, Options & diagnostics.
     * Les fonctions désactivées dans les Options d'affichage n'y apparaissent plus.
     */
    static Map<String, List<MenuItem>> buildMenuSections(MainActivity a) {
        Map<String, List<MenuItem>> m = new java.util.LinkedHashMap<>();
        List<MenuItem> game = new ArrayList<>();
        game.add(new MenuItem("☕ Repos court (dés de vie)",
                () -> SessionDialogs.showShortRest(a, a.currentCharacter, a.diceTray, a::refreshAfterSession)));
        game.add(new MenuItem("🏕️ Repos long (avec montée de niveau)", a::performLongRest));
        if (a.currentCharacter != null && a.currentCharacter.hasLevelSnapshot()) {
            game.add(new MenuItem("↩️ Annuler la dernière montée de niveau (" + a.currentCharacter.getLevelSnapshotCount()
                    + "/" + CharacterSheet.LEVEL_SNAPSHOT_MAX + ")", a::confirmUndoLevelUp));
        }
        game.add(a.playMode == PlayMode.COMBAT_HUD
                ? new MenuItem("📋 Quitter le mode Combat (fiche complète)", () -> a.setPlayMode(PlayMode.STANDARD))
                : new MenuItem("⚔️ Mode Combat — HUD minimal", () -> a.setPlayMode(PlayMode.COMBAT_HUD)));
        game.add(new MenuItem(EffectsDialogs.PANEL_TITLE + " (conditions, concentration, résistances)",
                () -> EffectsDialogs.showEffectsPanel(a, a.currentCharacter, a::refreshAfterSession)));
        game.add(new MenuItem("📖 Changer les sorts préparés", () -> SessionDialogs.showPreparedSpellsPicker(a, a.currentCharacter, () -> {
            a.renderSpellsList();
            a.persistCurrentCharacter();
        })));
        game.add(new MenuItem("🕯 Rituels lançables sans emplacement",
                () -> ExtensionDialogs.showRitualCaster(a, a.currentCharacter, a::refreshAfterSession)));
        if (a.uiOptions.isEnabled(UiOptions.Flag.INITIATIVE)) {
            game.add(new MenuItem("⚔️ Initiative (tracker de combat)",
                    () -> ExtensionDialogs.showInitiativeTracker(a, a.currentCharacter, a.diceTray, a::refreshAfterSession)));
        }
        if (a.uiOptions.isEnabled(UiOptions.Flag.QUICK_VIEW)) {
            game.add(new MenuItem("👁 Mode table / lecture rapide", () -> ExtensionDialogs.showQuickView(a, a.currentCharacter)));
        }
        if (a.uiOptions.isEnabled(UiOptions.Flag.DETAILED_PURSE)) {
            game.add(new MenuItem("💰 Bourse (conversion, paiements)",
                    () -> ExtensionDialogs.showCoinPurse(a, a.currentCharacter, a::refreshAfterSession)));
        }
        game.add(new MenuItem("📓 Carnet de session (notes, PNJ, quêtes, récap)",
                () -> ExtensionDialogs.showCampaignNotebook(a, a.currentCharacter, a::persistCurrentCharacter)));
        game.add(new MenuItem("📜 Journal de session",
                () -> SessionDialogs.showSessionLog(a, a.currentCharacter, a::persistCurrentCharacter)));
        m.put(a.getString(R.string.menu_section_game), game);

        List<MenuItem> chars = new ArrayList<>();
        chars.add(new MenuItem("📄 Nouvelle fiche vierge", () -> a.loadCharacterIntoUI(new CharacterSheet("char_" + System.currentTimeMillis()))));
        chars.add(new MenuItem("✏️ Renommer ce personnage",
                () -> SessionDialogs.showRenameDialog(a, a.currentCharacter, () -> a.loadCharacterIntoUI(a.currentCharacter))));
        chars.add(new MenuItem("🧬 Sous-classes (choix / correction)", a::openSubclassEditor));
        chars.add(new MenuItem("🧬 Dupliquer ce personnage", a::duplicateCurrentCharacter));
        chars.add(new MenuItem("🔮 Charger Esy Allah Lekalbar (préréglage)", () -> a.loadCharacterIntoUI(CharacterSheet.createEsyPreset())));
        chars.add(new MenuItem("⚔️ Charger Zurvek Voidcarve (préréglage)", () -> a.loadCharacterIntoUI(CharacterSheet.createZurvekPreset())));
        chars.add(new MenuItem("✨ Charger Maelor (préréglage)", () -> a.loadCharacterIntoUI(CharacterSheet.createMaelorPreset())));
        chars.add(new MenuItem("🗑️ Supprimer ce personnage", a::confirmDeleteCurrentCharacter));
        m.put(a.getString(R.string.menu_section_characters), chars);

        List<MenuItem> io = new ArrayList<>();
        io.add(new MenuItem("📥 Importer une fiche (PDF, JSON, texte)", a::triggerImportPicker));
        io.add(new MenuItem("💾 Exporter la fiche en JSON complet", a::triggerExportPicker));
        io.add(new MenuItem("📤 Partager le résumé Markdown (Discord)", () -> SessionDialogs.shareMarkdown(a, a.currentCharacter)));
        io.add(new MenuItem("📋 Copier le JSON complet (presse-papiers)", () -> SessionDialogs.copyJsonToClipboard(a, a.currentCharacter)));
        io.add(new MenuItem("🗂 Sauvegardes automatiques (restaurer)",
                () -> ExtensionDialogs.showBackups(a, a.backgroundExecutor, a::restoreSheetsFromJson)));
        m.put(a.getString(R.string.menu_section_io), io);

        List<MenuItem> comp = new ArrayList<>();
        comp.add(new MenuItem("📖 Ouvrir l'onglet Compendium", () -> a.switchMobileTab("compendium")));
        comp.add(new MenuItem("🌐 Synchroniser Open5e (classes, races, sorts)", () -> a.startCompendiumSync(true)));
        comp.add(new MenuItem("📦 Exporter le pack homebrew (JSON)", () -> ExtensionDialogs.exportHomebrewPack(a, a.backgroundExecutor)));
        comp.add(new MenuItem("📥 Importer un pack homebrew (JSON)", () -> ExtensionDialogs.showHomebrewImport(a, a.backgroundExecutor, () -> {
            if (a.sectionCompendium != null) a.sectionCompendium.refreshHomebrew();
        })));
        m.put(a.getString(R.string.menu_section_compendium), comp);

        List<MenuItem> opts = new ArrayList<>();
        opts.add(new MenuItem(EffectsDialogs.OPTIONS_TITLE + " (afficher / masquer)", a::openUiOptions));
        opts.add(new MenuItem("🔠 Densité d'affichage (Compact / Confort / Texte agrandi)",
                () -> ExtensionDialogs.showDisplayProfilePicker(a, a::flushPendingSave)));
        opts.add(new MenuItem("🩺 État de l'app (diagnostics)",
                () -> SessionDialogs.showDiagnostics(a, a.compendiumBundle, a.sectionCompendium, a.savedCharacters.size())));
        m.put(a.getString(R.string.menu_section_options), opts);
        return m;
    }

    static void show(MainActivity a) {
        if (a.isFinishing() || a.isDestroyed()) return;
        Map<String, List<MenuItem>> sections = buildMenuSections(a);
        String[] titles = new String[sections.size()];
        int i = 0;
        for (Map.Entry<String, List<MenuItem>> e : sections.entrySet()) {
            titles[i++] = e.getKey() + "  (" + e.getValue().size() + ")";
        }
        List<List<MenuItem>> lists = new ArrayList<>(sections.values());
        new AlertDialog.Builder(a)
                .setTitle(R.string.menu_title)
                .setItems(titles, (d, which) -> {
                    if (which < 0 || which >= lists.size()) return;
                    List<MenuItem> items = lists.get(which);
                    String[] labels = new String[items.size()];
                    for (int k = 0; k < items.size(); k++) labels[k] = items.get(k).label;
                    if (a.isFinishing() || a.isDestroyed()) return;
                    new AlertDialog.Builder(a)
                            .setTitle(titles[which])
                            .setItems(labels, (d2, w2) -> {
                                if (w2 >= 0 && w2 < items.size()) items.get(w2).action.run();
                            })
                            .setNegativeButton(R.string.menu_back, (d2, w2) -> show(a))
                            .show();
                })
                .show();
    }
}
