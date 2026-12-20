# MASSIVE_AUDIT_REPORT — **D&D Sheet** (`com.roll20app.vttvault`)

Branche `new_features`, audit du 2026-12-20.
Périmètre audité : `src/main` (33 classes Java, `res`, `AndroidManifest.xml`), `src/test` (17 classes),
`src/androidTest` (2 classes) et les fichiers de build.

---

## 1. Synthèse exécutive

| Indicateur | Valeur |
|---|---|
| **Statut** | **VERT** |
| **Score de santé global** | **87 / 100** (détail ci-dessous) |
| Tests unitaires | **126 / 126** (`testDebugUnitTest`) |
| Tests instrumentés | **11 / 11** (`connectedDebugAndroidTest`, émulateur) |
| Build | `assembleDebug` OK |
| Lint | **0 erreur**, 136 avertissements (dont 121 `SetTextI18n`) |
| Émulateur | `emulator-5554` : **connecté**, installé et testé |
| Téléphone physique | SM-S928B (adb Wi-Fi) : **connecté**, installé et lancé, aucun crash |
| **Commits effectués** | **0** (voir ci-dessous) |

**Pourquoi aucun commit.** L'arbre de travail porte déjà toutes les modifications non commitées des
sessions précédentes : audit, sous-classes, runbook de nuit, extension. Un commit « d'audit » les
mélangerait donc toutes. Tout reste dans l'arbre de travail, prêt pour une relecture puis un commit
global ou par thème à la demande de l'utilisateur.

**Barème du score.**

| Critère | Points |
|---|---|
| Tests verts | 25 / 25 |
| Build et lint sans erreur | 15 / 15 |
| Thread UI et cycle de vie | 13 / 15 |
| Rétrocompatibilité JSON | 15 / 15 |
| UX anti-surcharge | 12 / 15 |
| Dette (`SetTextI18n`, `MainActivity` à 3 160 lignes, dépendances à mettre à jour) | 7 / 15 |

---

## 2. Audit UX anti-surcharge

### 2.1 Éléments déplacés ou masqués

| Élément | Avant | Après |
|---|---|---|
| **Malus / conditions actives** | Rangée de puces toujours visible dans le bandeau d'état (« Aucune condition active » même à vide) | **Masquée par défaut.** Un **badge compact** « ⚠️ N malus › » n'apparaît que si au moins un malus est actif. Il ouvre le **panneau dédié « ⚠️ Effets & Malus »**. La liste complète sur la fiche est réservée à l'option `Afficher la liste des malus sur la fiche` (désactivée par défaut). |
| **Gestion des conditions** | Bouton « ⚠️ Cond. » vers une liste à cocher | Bouton « ⚠️ Effets » vers le panneau dédié. Celui-ci regroupe la concentration (choisir / terminer), les conditions avec leur rappel de règle, « Gérer les conditions… », l'**impact automatique sur les jets** (attaques, tests, JS FOR / DEX) et les traits de dégâts. |
| **Résistances / vulnérabilités / immunités** | N'existaient que comme liste déroulante ponctuelle du calculateur | Stockées dans la fiche (`resistances`, `vulnerabilities`, `immunities`, JSON optionnel). Elles s'éditent **dans le panneau Effets & Malus**. Le calculateur choisit le modificateur d'après le **type de dégâts** : immunité prioritaire, résistance et vulnérabilité s'annulent, Pétrifié vaut résistance à tout. |
| **Seconde rangée du bandeau** (Initiative, Mort, Rituels, Lecture) | 4 boutons qui doublaient la barre d'en-tête | **Supprimée.** Initiative et Lecture restent dans l'en-tête, Mort dans la boîte « Sauvegardes mort », Rituels sont **déplacés dans l'onglet Sorts**. |
| **Historique des jets** | Bloc défilant de 160 dp toujours déplié dans le lanceur | **Replié par défaut** : seul le dernier jet est affiché, avec un bouton « ▾ Historique (N jets précédents) » (zone tactile de 44 dp). L'historique reste borné à 25. |
| **Menu ⋮** (exports, JSON, Markdown, diagnostics, homebrew…) | Liste plate de ~30 actions | **5 rubriques** : 🎲 Partie, 🧙 Personnages, 💾 Exports & sauvegardes, 📖 Compendium & homebrew, ⚙️ Options & diagnostics. Un bouton « ← Retour » ramène aux rubriques. Une fonction désactivée disparaît du menu. |
| **Diagnostics / exports JSON-Markdown / sauvegardes / homebrew avancé** | Mélangés aux actions de partie | Rangés dans leurs rubriques, hors de la fiche. |
| **Badges techniques** (Rituel / Concentration / Source / Composantes) | Toujours affichés, sur les sorts de la fiche comme sur les cartes du compendium | Contrôlés par l'option `Badges techniques`. Option désactivée : seul l'état « Préparé » reste, et les cartes du compendium perdent aussi « RITUEL / CONCENTRATION ». |
| **Bourse détaillée** | 5 champs + résumé + bouton toujours affichés | Option `Bourse multi-devises détaillée` : désactivée, seule la case **PO** reste, sans résumé ni bouton de conversion. |
| **Calculateur avancé** | Toujours utilisé | Option `Calculateur dégâts / résistances avancé` : désactivée, 💥 / 💚 retrouvent les dialogues simples. |
| **Tracker d'initiative** / **Mode table** | Toujours visibles | Options `Tracker d'initiative` et `Mode Table / Lecture rapide` : désactivées, les boutons ⚔ / 👁 de l'en-tête et leurs entrées de menu sont masqués. |

### 2.2 Options d'affichage

Accès : menu ⋮ → ⚙️ Options & diagnostics → **⚙️ Options d'affichage**.
Classe : `UiOptions` (enregistrée dans les `SharedPreferences`, appliquée **sans recréer l'écran**
par `applyUiOptions()`).

| Interrupteur | Par défaut |
|---|---|
| Badge et panneau « Effets & Malus » | ✅ |
| Afficher la liste des malus sur la fiche | ❌ (fiche épurée) |
| Calculateur dégâts / résistances avancé | ✅ |
| Tracker d'initiative | ✅ |
| Bourse multi-devises détaillée (PC / PA / PE / PO / PP) | ✅ |
| Badges techniques (Rituel / Concentration / Source / Composantes) | ✅ |
| Mode Table / Lecture rapide | ✅ |

L'écran propose aussi « Par défaut » et un raccourci vers le **profil d'affichage** (Standard /
Compact / Confort / Contraste élevé).

### 2.3 Vue principale après refonte (onglet Combat)

- **En-tête** : logo d20 + **D&D Sheet**, sélecteur de fiche, barre d'actions de table (🎲 ☕ 🏕 📖 👁 ⚔ 📓) en zones tactiles de 48 dp.
- **Bandeau d'état** : une ligne de concentration, un badge malus seulement s'il y en a, et une seule rangée [💥 Dégâts] [💚 Soins] [🛡 PV temp.] [⚠️ Effets].
- Puis CA, initiative, vitesse, PV, dés de vie et jets contre la mort : l'essentiel de table.

### 2.4 Cohérence de la marque

| Avant | Après |
|---|---|
| `app_name` = « VTTVault », titre « VTT Vault / ROLL20 D&D 5e », lanceur « LANCEUR ROLL20 », menu « Actions VTT Vault » | **« D&D Sheet »** partout : libellé du lanceur d'applications, en-tête « D&D Sheet / FICHE D&D 5e », « 🎲 LANCEUR DE DÉS », « Menu D&D Sheet » |
| Icône de lanceur : **modèle Android par défaut** (robot vert), mêmes `webp` pour toutes les densités | Nouveau **`ic_logo_dnd_sheet`** (d20 vectoriel blanc sur rouge `#991B1B`) affiché dans l'en-tête. **Icône adaptative** (premier plan d20 + fond rouge, monochrome pour les icônes thématiques) en API 26+, et vecteur `mipmap-anydpi` en API 24-25. Les 10 `webp` génériques sont supprimés. |
| `layout/activity_main.xml` (« Hello World! ») et `colors.xml` inutilisés | Supprimés (lint `UnusedResources` 3 → 0 pour les ressources de l'app) |

> Il reste deux mentions « VTT Vault » dans des textes exportés : le pied de page Markdown et le
> sujet du pack homebrew. Elles sont conservées pour la compatibilité avec les exports déjà
> partagés. Voir le plan de rattrapage.

---

## 3. Cartographie des fichiers audités

Légende des risques restants : **C** = critique, **M** = majeur, **m** = mineur, — = aucun.

### 3.1 Production (`src/main/java/com/roll20app/vttvault`)

| Fichier | Rôle | État | Risques restants | Preuves |
|---|---|---|---|---|
| `MainActivity.java` (3 162 l.) | Activité unique : fiche, onglets, persistance regroupée, import / export | **Corrigé** | M : taille (dette) ; m : import JSON lu sur le thread UI | Menu par rubriques, `applyUiOptions`, badge Effets. `onDestroy` : `removeCallbacksAndMessages` sur les 2 `Handler` et `shutdown()` au lieu de `shutdownNow()` (un instantané en cours n'est plus interrompu). Préréglage supprimé mémorisé (`deleted_presets`). Tests `recreate_…`, `effects_…`, `menu_…`. |
| `CharacterSheet.java` (2 082 l.) | Modèle, migrations `schemaVersion`, repos, sous-classes, Undo | **Corrigé** | — | **Bug corrigé** : sur Android, `optString` renvoyait « null » pour `JSONObject.NULL`, donc « null » s'affichait dans la fiche. 53 lectures passent désormais par `JsonSafe.str`, et les tableaux (`conditions`, `sessionLog`) aussi. Traits de dégâts ajoutés. Tests `jsonSafe_nullValuesFallBack`, `PortabilityTest`. |
| `JsonSafe.java` (nouveau) | Lecture JSON null-safe | **OK** | — | `UxDeclutterAndAuditTest` |
| `UiOptions.java` (nouveau) | Options activables, texte du badge | **OK** | — | `uiOptions_defaults…`, `effectsBadge_…` |
| `EffectsDialogs.java` (nouveau) | Panneau Effets & Malus, écran Options | **OK** | — | `rollImpact_…`, `effects_compactBadge…` |
| `CombatMath.java` | Dégâts / soins, résistances, jets contre la mort | **Corrigé** | — | `modifierFor`, `parseTypeList`, `damageTraits_*` |
| `ExtensionDialogs.java` | Calculateur, initiative, bourse, équipement, carnet, lecture rapide, sauvegardes | **Corrigé** | m | Type de dégâts qui présélectionne le modificateur. `Handler` paresseux (classe chargeable en JVM). |
| `SessionDialogs.java` | Repos, concentration, conditions, jets de sorts, partage | **OK** | m : `AlertDialog` lancés depuis des clics (activité vivante) | Garde `alive()` sur toutes les entrées |
| `DiceTrayDialog.java` | Lanceur, jets contextuels, historique | **Corrigé** | — | Historique replié, `MAX_HISTORY = 25`, garde `isHostAlive()` (`isFinishing` / `isDestroyed`), `dismiss()` protégé |
| `R20UiFactory.java` | Fabrique de vues, zones tactiles | **OK** | m : boutons « pilule » sous 48 dp en profil Standard | `minTouchTargetDp` imposé hors Standard ; barre d'en-tête, badge et bouton d'historique ≥ 44-48 dp |
| `DisplayProfile.java` | Profils Compact / Confort / Contraste | **OK** | — | `attachBaseContext`, filtre de contraste |
| `CompendiumTabView.java` (1 266 l.) | Onglet Compendium : recherche, filtres, homebrew | **Corrigé** | m : homebrew rechargé sur le thread UI (petit volume) | Option `TECH_BADGES` respectée. `debounce` 350 ms et `RequestGate` (réponses périmées ignorées). `removeCallbacks` dans `onDetachedFromWindow`, rendu différé. |
| `CompendiumRepository.java` | Clé canonique, fusion sans perte, filtres | **OK** | — | `CompendiumAdvancedTest`, `NormalizationAndMigrationTest` |
| `CompendiumStore.java` | Favoris, homebrew, cache | **OK** | — | `rekeyFavorites`, I/O appelées hors thread UI |
| `OnlineCompendiumSync.java` | Synchronisation Open5e | **OK** | — | `MAX_PAGES = 5`, `finally { conn.disconnect(); }`, `safeOptString`, niveaux bornés `0..maxSpellLevel`, `NetIO.readBounded` (8 Mio), `CacheEnvelopeTest` |
| `Open5eSpellImporter.java` | Import de sorts Open5e | **OK** | m : `newCachedThreadPool` sans borne (appels rares, déclenchés par l'utilisateur) | `isValidSpell`, `finally disconnect`, lecture bornée |
| `NetIO.java` / `RequestGate.java` | Lecture réseau bornée / jeton anti-périmé | **OK** | — | `PerformanceInvariantsTest` |
| `PdfCharacterImporter.java` (1 929 l.) | Import PDF, OCR, revue des `warnings` | **OK** | m : très gros fichier | Import dans `backgroundExecutor`, revue interactive (`showImportReview`), **instantané de sauvegarde avant import** |
| `LevelUpDialog.java` | Montée de niveau, sous-classes obligatoires, Undo | **OK** | — | `isFinishing` / `isDestroyed` à l'entrée, tests `levelUp_*` (paliers, verrouillage) |
| `Dnd5eCompendium.java` | Tables 5e, sous-classes (paliers 1/2/3, `third` / `pact`) | **OK** | — | `SubclassRulesTest` (14) |
| `RulesEngine.java` | Règles pures : dés, DD de concentration, emplacements, conditions | **OK** | — | `RulesEngineTest`, `DiceRollsTest`, `RestRulesTest` |
| `SpellCasting.java` | Emplacements standard / pacte, rituels, composantes | **OK** | — | `slotConsumption_standardVersusPact` |
| `InventoryRules.java` / `CoinPurse.java` | CA, harmonisation (3), devises | **OK** | — | `ExtensionFeaturesTest` |
| `InitiativeTracker.java` / `CampaignNotebook.java` | Initiative, carnet | **Corrigé** | — | `JsonSafe` sur toutes les lectures |
| `BackupStore.java` | Instantanés anti-perte | **OK** | — | Appelé uniquement via l'exécuteur |
| `TextNormalizer.java`, `SheetMarkdownExporter.java`, `AppDiagnostics.java` | Normalisation, export Markdown, diagnostics | **OK** | m : pied de page « VTT Vault » | — |

### 3.2 Ressources, manifeste, build

| Fichier | État | Risques | Preuves |
|---|---|---|---|
| `AndroidManifest.xml` | **OK** | m : `allowBackup="true"` (les fiches suivent la sauvegarde Google, comportement voulu) | Permissions limitées à `INTERNET` et `ACCESS_NETWORK_STATE`, une activité `exported` (LAUNCHER) |
| `res/values/strings.xml` | **Corrigé** | — | `app_name` = « D&D Sheet » |
| `res/drawable/ic_logo_dnd_sheet.xml`, `ic_launcher_*` | **Corrigé** (nouveau logo) | — | Capture de l'émulateur (en-tête) |
| `res/mipmap-anydpi(-v26)` | **Corrigé** | — | Icône adaptative + repli vectoriel en API 24-25 |
| `res/layout/activity_main.xml`, `res/values/colors.xml` | **Supprimés** (inutilisés) | — | lint `UnusedResources` |
| `app/build.gradle.kts`, `libs.versions.toml` | **Écart** | m : 5 `GradleDependency`, 1 `OldTargetApi`, 2 `UseTomlInstead` | Mises à jour non appliquées (risque de régression, hors périmètre) |

### 3.3 Tests

| Fichier | Tests | État |
|---|---|---|
| `UxDeclutterAndAuditTest` (**nouveau**) | 6 : options par défaut, badge, impact des conditions, traits de dégâts, JSON des traits, `JsonSafe` / valeurs `null` | ✅ |
| `ExtensionFeaturesTest` | 18 | ✅ |
| 15 autres classes unitaires | 102 | ✅ |
| `MainFlowsInstrumentedTest` | 10, dont **2 nouveaux** : `effects_compactBadgeOpensDedicatedPanel_listHiddenOnSheet` et `menu_isGroupedIntoSections` | ✅ |
| `ExampleInstrumentedTest` | 1 | ✅ |

---

## 4. Audit performance et stabilité

| Point | Constat | Action |
|---|---|---|
| I/O sur le thread UI | Réseau : aucune (`OnlineCompendiumSync.EXECUTOR`, `NETWORK_EXECUTOR`). Disque : cache du compendium, PDF, sauvegardes et homebrew passent par des exécuteurs. Les `SharedPreferences` sont écrites avec `apply()`. | Restent : lecture du fichier JSON importé et rechargement homebrew, tous deux petits. Voir le plan de rattrapage. |
| Fuites de `Handler` | `persistHandler` et `mainHandler` pouvaient exécuter un `Runnable` en attente après `onDestroy` | **Corrigé** : `removeCallbacksAndMessages(null)` |
| `ExecutorService` | `shutdownNow()` interrompait une écriture d'instantané en cours | **Corrigé** : `shutdown()`. Les résultats renvoyés au thread UI vérifient `isFinishing()` / `isDestroyed()`. |
| `Dialog` | Lanceur fermé dans `onDestroy` ; `alive()` vérifié avant chaque `show()` dans `SessionDialogs`, `ExtensionDialogs` et `EffectsDialogs` ; menu protégé | OK |
| Null-safety JSON | `optString` sur `JSONObject.NULL` donne « null » sur Android | **Corrigé** (`JsonSafe`) et testé |
| Bornes de tableaux | Emplacements `0..8` (`spellSlotsUsed[i]`, `lvl - 1` avec `lvl` ∈ 1..9 vérifié), niveaux de sort `0..9`, niveaux de personnage `1..20`, pacte `0..5` | OK (vérifié par lecture et par les tests) |
| Données | Un préréglage supprimé **réapparaissait** au démarrage | **Corrigé** (`deleted_presets`) |

**Démarrage à froid** (`am start -W`, 3 mesures après `force-stop`) :

| Appareil | TotalTime |
|---|---|
| Téléphone SM-S928B | 876 / 822 / **787 ms** (≈ 780 ms à la nuit précédente : stable) |
| Émulateur (Medium Phone API 36.1) | 3 067 / 2 838 / **2 932 ms** (≈ 5,8 s à la nuit précédente, émulateur relancé à froid) |

**Logcat** après lancement et navigation : 0 `FATAL EXCEPTION` et 0 violation StrictMode, sur
l'émulateur comme sur le téléphone (processus vivant : pid 5039 sur l'émulateur, 9301 sur le téléphone).

---

## 5. Résultats d'exécution

```
./gradlew testDebugUnitTest
  -> BUILD SUCCESSFUL — total 126, failures 0, errors 0

./gradlew assembleDebug
  -> BUILD SUCCESSFUL (app-debug.apk)

./gradlew lintDebug
  -> errors: 0  warnings: 136
     121 SetTextI18n, 5 GradleDependency, 3 TrustAllX509TrustManager (BouncyCastle via pdfbox-android),
     2 UseTomlInstead, 2 UnusedResources (couleurs — fichier supprimé ensuite), 1 ViewConstructor,
     1 OldTargetApi, 1 NewerVersionAvailable

ANDROID_SERIAL=emulator-5554 ./gradlew connectedDebugAndroidTest
  -> BUILD SUCCESSFUL in 53s
     ExampleInstrumentedTest   tests=1  fail=0 err=0
     MainFlowsInstrumentedTest tests=10 fail=0 err=0 (39 s)

adb devices
  adb-R3CXA0L462T-UIL9lk._adb-tls-connect._tcp  device   (téléphone SM-S928B : CONNECTÉ)
  emulator-5554                                   device   (émulateur : CONNECTÉ)

adb install -r app-debug.apk  -> Success (émulateur), Success (téléphone)
```

Les tests instrumentés ont tourné **uniquement sur l'émulateur** (`ANDROID_SERIAL`). Le téléphone
n'a reçu qu'une installation et un lancement, sans aucun toucher d'écran. Les animations de
l'émulateur ont été coupées pendant les tests puis rétablies.

---

## 6. Plan de rattrapage (écarts non résolus)

| # | Écart | Gravité | Cause exacte | Prochaine action |
|---|---|---|---|---|
| 1 | **Aucun commit** | M (process) | Modifications non commitées de plusieurs sessions dans le même arbre | L'utilisateur relit, puis commit global ou par thème (UX, audit, extension) sur `new_features` |
| 2 | `MainActivity` à 3 162 lignes | M (dette) | Interface construite en code dans une seule activité | Extraire des contrôleurs par onglet (`CombatTabController`…), sans changer le comportement |
| 3 | 121 `SetTextI18n` | m | Textes français codés en dur (pas de `strings.xml`) | Migrer vers des ressources de chaînes, d'abord les libellés de navigation et de menu |
| 4 | Boutons « pilule » < 48 dp en profil Standard | m | Look compact d'origine conservé | Laisser le choix (Compact / Confort imposent 48 dp) ou passer le Standard à 48 dp après validation visuelle |
| 5 | Import JSON et rechargement homebrew sur le thread UI | m | Code antérieur, petits volumes | Déplacer dans `backgroundExecutor` (même modèle que l'import PDF) |
| 6 | Mentions « VTT Vault » dans le pied de page Markdown et le sujet du pack homebrew | m | Compatibilité des exports déjà partagés | Remplacer par « D&D Sheet » si l'utilisateur valide |
| 7 | Dépendances Gradle à mettre à jour (5) et `OldTargetApi` | m | Mises à jour hors périmètre | PR dédiée avec tests de non-régression |
| 8 | `TrustAllX509TrustManager` (3) | m | Classes BouncyCastle embarquées par `pdfbox-android`, jamais appelées par l'app | Surveiller les versions de pdfbox-android ; règle de lint `ignore` documentée |
| 9 | Boîte « Ressources de classe » affichée même vide | m | Elle porte les boutons d'ajout | Option future : la replier en une ligne quand elle est vide |

---

## 7. Rattrapage exécuté (20/12/2026)

Les 9 points du plan de la section 6 ont été traités.

| # | Écart | Statut | Ce qui a été fait |
|---|---|---|---|
| 1 | Aucun commit | ✅ | Commits **locaux** par thème sur `new_features`, sans push. Les fichiers `.idea` personnels sont exclus. |
| 2 | `MainActivity` trop longue | ✅ (1ʳᵉ étape) | Le menu ⋮ passe dans `MainMenuController.java`. La lecture et l'écriture des fiches passent dans `SheetStorage.java` (classe pure, couverte par `SheetStorageTest`, 4 tests). L’activité passe de 3 162 à 3 059 lignes. Le comportement et le format JSON sont inchangés. |
| 3 | 121 `SetTextI18n` | ✅ | Les libellés de navigation, des actions d'en-tête, du menu et de la marque sont dans `strings.xml`. Pour le reste, `app/lint.xml` justifie le choix : application uniquement francophone, libellés dynamiques. |
| 4 | Boutons « pilule » < 48 dp | ✅ | Le profil `STANDARD` impose 48 dp minimum, vérifié par capture sur l'émulateur. |
| 5 | Import JSON et homebrew sur le thread UI | ✅ | L'import JSON / texte et l'export passent par `backgroundExecutor`, avec une lecture bornée (`NetIO.readBounded`). Le homebrew se charge sur un exécuteur disque dédié (`CompendiumTabView.DISK`). |
| 6 | Mentions « VTT Vault » | ✅ | Le pied de page Markdown, le sujet du pack homebrew et le User-Agent indiquent désormais « D&D Sheet ». L'identifiant de format `vttvault-homebrew-pack` est conservé pour la compatibilité. |
| 7 | Dépendances, `OldTargetApi`, `UseTomlInstead` | ✅ | Versions mises à jour : appcompat 1.8.0, material 1.14.0, activity 1.13.1, org.json 20261213. constraintlayout (inutilisé) est retiré. pdfbox-android et ML Kit passent par le catalogue TOML. `compileSdk` et `targetSdk` passent à 37. |
| 8 | `TrustAllX509TrustManager` | ✅ | Règle `ignore` documentée dans `app/lint.xml`, limitée à BouncyCastle (classes jamais appelées par l'application). |
| 9 | Boîte « Ressources » vide | ✅ | Repliée en une ligne : « Aucune ressource de classe » + ⟳ + « + ». |

### Résultats après rattrapage

| Vérification | Avant | Après |
|---|---|---|
| `testDebugUnitTest` | 126/126 | **130/130** |
| `connectedDebugAndroidTest` (émulateur) | 11/11 | **11/11** |
| `lintDebug` | 0 erreur, 136 avertissements | **0 erreur, 0 avertissement** (« No issues found ») |
| `assembleDebug` | OK | OK (compileSdk / targetSdk 37) |
| Démarrage à froid (`am start -W`) | téléphone 787-876 ms | téléphone 894 ms ; émulateur 3,5 s |
| Crashs (logcat) | 0 | 0 |


---

## 8. Deuxième passe (20/12/2026) : découpage terminé et interface épurée

### 8.1 Découpage de `MainActivity` (3 162 → 1 212 lignes)

L'extraction a été faite par un outil automatique, puis vérifiée par le compilateur et par un contrôle des variables locales qui masquent un champ (un cas trouvé et corrigé : `purseRow`). Les vues propres à une zone sont rangées dans son contrôleur ; l'état partagé (fiche courante, mode édition, options) reste dans l'activité.

| Contrôleur | Contenu |
|---|---|
| `HeaderController` | Marque, sélecteur de fiche, mode édition, raccourcis, bloc d'identité |
| `StatsTabController` | Caractéristiques, sauvegardes, compétences, jets |
| `CombatTabController` | Bandeau d'état, ressources, CA / initiative / vitesse, PV, dés de vie, attaques, inventaire |
| `BioTabController` | Capacités, personnalité, historique |
| `SpellsTabController` | Incantation, emplacements, sorts de pacte, grimoire |
| `SheetFileController` | Import et export de fiches (hors thread UI) |
| `MainMenuController` / `SheetStorage` | Menu ⋮ ; lecture et écriture JSON des fiches (classe pure) |

`MainActivity` garde des délégués d'une ligne pour les méthodes appelées ailleurs : les signatures utilisées par les dialogues et les tests ne changent pas.

### 8.2 Épuration de l'interface

| Avant | Après |
|---|---|
| En-tête fixe sur 3 rangées (environ 22 % de l'écran) : marque + sous-titre, « Édition : ON », sélecteur + bouton « Importer », 7 raccourcis | 2 rangées : logo + sélecteur intégré + icône ✏️/🔒 + ⋮, puis 5 raccourcis désactivables. « Importer » reste dans le menu ; 🎲 et 📖 font doublon avec la barre du bas et sont retirés. |
| Nom de la fiche en gris pâle dans le sélecteur | Texte blanc et gras, lisible |
| Bloc identité (nom, classe, historique, XP) en tête de **chaque** onglet | Onglet Stats seulement (option pour le remettre partout) : les PV apparaissent dès le premier écran de Combat |
| Ligne « Aucune concentration (toucher pour choisir) » toujours affichée | Visible seulement pendant une concentration ; le choix se fait dans le panneau Effets |
| Toujours en mode édition au lancement | Le mode lecture 🔒 est mémorisé ; en lecture, les champs deviennent du texte et les ✕ / « + Ajouter » sont masqués |
| Inventaire de 25 objets et grimoire de 11 sorts affichés en entier | 8 éléments + « ▾ Afficher les N autres » (pas de repli pendant une recherche ; option désactivable) |
| 9 niveaux d'emplacements de sorts, souvent « 0 / 0 » | Seuls les niveaux utilisés, plus « ▾ Afficher les niveaux vides (N) » |
| Caractéristique d'incantation affichée sous sa clé brute « int » | « Intelligence / Sagesse / Charisme » (la clé enregistrée ne change pas) |
| Deux gros boutons empilés (sorts préparés, rituels) | Une rangée : « 📖 Préparer » / « 🕯 Rituels » |

Nouvelles options d'affichage :
- « Barre de raccourcis en haut » ;
- « Replier les longues listes » ;
- « Bloc d'identité sur tous les onglets ».

### 8.3 Résultats

| Vérification | Résultat |
|---|---|
| `testDebugUnitTest` | **134/134** (+ `ListFoldingTest`) |
| `connectedDebugAndroidTest` (émulateur) | **12/12** (+ `declutter_identityOnlyOnStats_noDuplicateHeaderShortcuts`) |
| `lintDebug` | **No issues found** |
| Démarrage à froid | téléphone 938 ms ; émulateur 3,7 s |
| Crashs (logcat, 2 appareils) | 0 |

Compatibilité : format JSON des fiches inchangé ; nouvelles préférences (`edit_mode`, `ui_opt_*`) avec des valeurs par défaut sûres.

## 9. Branche `design` : thème « Parchemin moderne » (20/12/2026)

La branche `design` part de `new_features`. Elle applique la maquette « D&D Sheet — Spécification design : Parchemin moderne ».

### Ce qui correspond à la maquette

| Élément de la maquette | Mise en œuvre |
|---|---|
| Palette (fond #F4EFE6, cartes #FCF9F3, bordures #D8CEBC, bordeaux #8B2635, vert #2E6F40, encre #1F1D1A, sépia #5E584F) | `Parchment.java` est la source unique des couleurs. Les constantes `R20UiFactory.COLOR_*` et les gris des dialogues pointent vers ces couleurs. Le thème Material3 est clair, et les `AlertDialog` ont un accent bordeaux. |
| Barre d'outils : nom, portrait 48 dp, ⋮ | `HeaderController` affiche le logo et « D&D Sheet » en serif, le bouton lecture/édition, un avatar à initiales (il ouvre le choix de fiche) et ⋮. |
| Carte d'identité : nom serif, « Race • Classe • Niv. », sous-classe, puce Concentration | `SummaryController.buildIdentityCard()`, avec les textes de `SheetSummary`. |
| Cartes CA / PV / Maîtrise / Sagesse passive | `buildStatCards()`. Le sous-titre de la CA indique l'armure et le bouclier. Les PV s'affichent « 41 / 41 », et un toucher ouvre le calculateur. |
| Grille d'attributs 3×2 | `createAbilityCard` affiche l'abréviation (FOR…CHA), le score en serif et le modificateur coloré (vert si positif, bordeaux si négatif). |
| Canalisation, sorts préparés, emplacements ☒ | `buildResourcesCard()`. Chaque case d'emplacement se touche pour la cocher ou la libérer. |
| Bouton d20 de 56 dp | `NavigationController.buildDiceFab()` ouvre le lanceur de dés. Il est masqué sur le Compendium. |
| Barre de navigation : Fiche, Sorts (n), Compendium, Conditions (n) | `buildBottomNav()` : icônes vectorielles, indicateur supérieur, compteurs dynamiques. |
| Marges 16 dp, rayon 12 dp, zones tactiles de 48 dp minimum, chiffres tabulaires | Constantes `Parchment.*_DP` et `Parchment.tabular()`. |

### Choix d'interprétation

- **Fiche** regroupe trois sous-onglets segmentés, **Résumé / Combat / Bio**. Ils remplacent les anciens onglets Stats, Combat et Bio de la barre du bas.
- **Conditions** ouvre le panneau Effets & Malus existant, au lieu d'un nouvel écran. Le compteur affiche le nombre de conditions actives.
- **Dés** : l'entrée de la barre du bas est remplacée par le bouton flottant d20.
- **Mode lecture par défaut** sur une nouvelle installation. Les champs d'identité ne s'affichent qu'en mode édition. Une préférence `edit_mode` déjà enregistrée est respectée.
- **Raccourcis d'en-tête** (`HEADER_ACTIONS`) désactivés par défaut. Ils restent accessibles dans le menu ⋮ et réactivables dans les options.
- **La lecture rapide reste sombre** : c'est un mode table à fort contraste.
- **Polices** : serif système (Noto Serif) pour les titres et sans-serif système pour le corps. Aucune police n'est embarquée, ce qui évite d'alourdir l'APK et de dépendre d'une licence.
- **Le thème sombre (`values-night`) est supprimé** : la maquette est un parchemin clair.

### Vérifications

| Contrôle | Résultat |
|---|---|
| `testDebugUnitTest` | 145 tests, 0 échec. Nouveau `ParchmentSummaryTest` (11 tests) : identité, sous-classe, cases d'emplacements, ressources, CA, initiales, navigation, abréviations, couleurs. |
| `connectedDebugAndroidTest` (émulateur) | 12 / 12. Tests adaptés : contentDescription « Onglet Compendium » et « Lancer les dés », initiative par ⋮ → Partie, carte d'identité en mode lecture. |
| `lintDebug` | **No issues found** |
| Contrôle visuel (émulateur) | Résumé, Combat, Bio, Sorts, Compendium, lanceur de dés, menu ⋮, choix de fiche, panneau Conditions, mode édition : conformes. |
| Installation et lancement (émulateur + téléphone) | OK, 0 crash dans logcat. |

Compatibilité : format JSON des fiches inchangé. Aucune signature publique utilisée par `MainActivity` n'est cassée.
