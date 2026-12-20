# FREE_HAND_REPORT — Carte blanche (branche `design`)

Date : 20/12/2026. Application **D&D Sheet**. Le package `com.roll20app.vttvault`, l'`applicationId` et les logos (`ic_launcher`, `ic_logo_dnd_sheet`) n'ont pas changé.

## 1. Améliorations et nouvelles fonctionnalités

| # | Fonctionnalité | Pourquoi | Où |
|---|---|---|---|
| 1 | **Épuisement par niveaux (1 à 6)**, règles 5e | Avant, l'épuisement n'était qu'une condition cochée, avec l'effet du niveau 1 seulement. Or c'est un effet très courant en campagne. | `RulesEngine` (`exhaustionEffects`, `speedWithExhaustion`, `conditionAdjust(..., niveau)`), `CharacterSheet` (`exhaustionLevel`, `setExhaustionLevel`, `normalizeExhaustion`, `rollAdjust`), `EffectsDialogs` (sélecteur − / +) |
| 2 | **Annulation de la dernière modification de PV** (bouton « ↶ ») | Une erreur de saisie de dégâts en plein combat (mauvais total, mauvais personnage) se corrige en un geste. Le retour arrière couvre les PV, les PV temporaires, les jets contre la mort et la concentration, sur 10 niveaux. | `HpHistory` (nouveau), `MainActivity.undoLastHpChange` / `markHpBaseline`, onglet Combat et HUD |
| 3 | **Encombrement** : poids porté / capacité (FOR × 15 lb), avec alerte « ⚠️ surchargé » ou « ⛔ immobilisé » | Le poids total s'affichait déjà, mais sans point de comparaison. | `InventoryRules.carryCapacity` / `encumbranceSuffix`, `CombatTabController.carriedSummary` |
| 4 | **Compendium paginé** : 40 cartes, puis « Afficher N de plus » | Le compendium construisait jusqu'à 150 cartes d'un coup à chaque filtre. | `CompendiumTabView` (`PAGE_SIZE`, `nextPageEnd`, `appendCards`, `renderList(keepLimit)`) |

### Détails de règles retenus

**Effets de l'épuisement.**
- Niveau 1 : désavantage aux tests de caractéristique.
- Niveau 3 : désavantage aussi aux attaques et aux jets de sauvegarde.
- Niveau 2 : vitesse divisée par deux, affichée dans le HUD (« 15 ft (÷2) »).
- Niveau 5 : vitesse 0.
- Niveau 4 (PV maximum divisés par deux) et niveau 6 (mort) : affichés comme rappels seulement. Ils ne modifient pas les PV maximum enregistrés, pour ne jamais corrompre la fiche.

**Comportement de l'épuisement.**
- Un **repos long retire un niveau** ; le journal de session l'indique.
- Le niveau et la condition « Épuisement » restent synchronisés :
  - cocher la condition sans niveau donne le niveau 1 ;
  - décocher la condition remet le niveau à 0.

**Annulation des PV.**
- L'historique est gardé **en mémoire seulement**. Le format de sauvegarde ne change pas, et l'historique repart à zéro au changement de fiche et après un repos long.
- Un repos long touche aussi aux emplacements et aux charges : une annulation partielle serait trompeuse.

**Encombrement.** Règle standard pour une créature de taille moyenne :
- capacité de charge = FOR × 15 lb ;
- au-delà, « surchargé (vitesse 5 ft) » ;
- au-delà de FOR × 30 lb, « immobilisé ».

**Choix délibérés.** Pas de variante d'encombrement par paliers de FOR × 5, et pas de nouvel onglet ni de nouvelle option.

## 2. Optimisations et mesures (émulateur `Medium_Phone_API_36.1`)

| Mesure | Avant | Après |
|---|---|---|
| Rendu du compendium (liste complète, 1 185 entrées) | 150 cartes, ≈ 170 ms | **40 cartes en 79 ms** (premier rendu, JIT froid) |
| Page suivante | — (rendu complet à chaque fois) | **+40 cartes en 73 ms**, sans reconstruire les cartes affichées (vérifié : `renderCount` est inchangé) |
| Favori basculé en bas de liste | retour aux 150 cartes | le nombre de cartes dépliées est conservé (`renderList(true)`) |
| Démarrage à froid (`am start -W`) | — | 2 675 / 3 721 / 3 272 ms. L'émulateur est chargé et ces valeurs bruitées ne sont **pas comparables**. Les journaux `VTTPerf` donnent : construction de l'UI 790 ms, liaison de la fiche 448 ms. |

Les nouveautés n'ajoutent rien au démarrage :
- `HpHistory` crée un petit objet par rafraîchissement de session ;
- l'épuisement ajoute un entier au JSON.

## 3. Contrôle anti-surcharge et thèmes

**La fiche principale n'a pas de nouveau bloc permanent.**
- Le bouton « ↶ » est **masqué** (`GONE`) tant qu'il n'y a rien à annuler.
- Le réglage de l'épuisement se trouve dans le panneau secondaire « ⚠️ Effets & Malus ».
- L'encombrement est un suffixe ajouté à la ligne de résumé de l'inventaire, qui existait déjà.

**Le HUD de combat garde sa règle « pas de malus listés ».** Seuls deux éléments y changent :
- la vitesse tient compte de l'épuisement ;
- le bouton « ↶ » apparaît après une modification des PV.

**Couleurs.**
- Toutes les couleurs ajoutées viennent de `Parchment` (`GOLD_INK`, `INK`, `SURFACE`, `BORDER`), donc elles suivent automatiquement les thèmes Sombre, Clair et Système.
- Aucune couleur n'est codée en dur.

**Accessibilité.** Chaque nouveau bouton a un `contentDescription` :
- « Annuler la dernière modification des PV » ;
- « Augmenter l'épuisement » et « Réduire l'épuisement » ;
- « Afficher plus d'entrées du compendium ».

**Taille tactile.** Le bouton « ↶ » respecte la taille tactile minimale (`TOUCH_DP`).

## 4. Rétrocompatibilité des données

**Nouveau champ JSON `exhaustionLevel`.**
- Lecture : `obj.isNull(...) ? 0 : optInt(..., 0)`, puis `normalizeExhaustion()`.
- Une ancienne sauvegarde où « Épuisement » est cochée passe au **niveau 1**, ce qui est exactement l'ancien comportement.
- Une valeur `JSONObject.NULL` est traitée comme absente.

**Pas de changement de `SCHEMA_VERSION` (toujours 2).** Le champ est purement additif, avec une valeur par défaut sûre. Une ancienne version de l'application ignore ce champ et garde la condition cochée.

**Signatures publiques conservées.** `RulesEngine.conditionAdjust(keys, kind, ability)` existe toujours avec le même comportement ; il délègue à la nouvelle surcharge avec le niveau 0.

## 5. Résultats exacts

| Commande | Résultat |
|---|---|
| `./gradlew :app:testDebugUnitTest` | **170 tests, 0 échec, 0 erreur** (156 avant, plus 14 dans `FreeHandFeaturesTest`) |
| `./gradlew :app:assembleDebug` | **BUILD SUCCESSFUL** |
| `./gradlew :app:lintDebug` | **No issues found.** |
| `./gradlew :app:connectedDebugAndroidTest` (emulator-5554) | **19 / 19 réussis**, 0 échec : `ExampleInstrumentedTest` 1, `MainFlowsInstrumentedTest` 18, dont 3 nouveaux (`hpUndo_restoresPreviousHpAndHidesButton`, `exhaustion_stepperInEffectsPanelDrivesRolls`, `compendium_rendersFirstPageThenMore`) |

Les animations ont été coupées pendant les tests instrumentés puis remises à 1. L'application a été réinstallée et relancée après les tests, car `connectedDebugAndroidTest` la désinstalle.

## 6. Statut adb

- **Émulateur `emulator-5554`** : APK installé et lancé. Logcat : **0 FATAL EXCEPTION, 0 ANR**.
- **Téléphone `adb-R3CXA0L462T-UIL9lk._adb-tls-connect._tcp`** : présent au début de la session, puis **déconnecté** (connexion adb sans fil perdue) au moment de l'installation. `adb devices` ne le liste plus ; l'installation est restée bloquée sur « waiting for device » et a été arrêtée. Rien n'a été installé sur le téléphone pendant cette passe ; la version précédente (message 16) y reste.

## 7. Écarts restants et pistes

- **Téléphone** : réinstaller après reconnexion du débogage sans fil :
  ```
  adb install -r app/build/outputs/apk/debug/app-debug.apk
  ```
- **Épuisement niveau 4** : la division par deux des PV maximum n'est pas appliquée automatiquement. C'est un choix de sécurité des données ; une implémentation possible serait un « PV max effectif » calculé, non enregistré.
- **Vitesse en mètres décimaux** (par exemple « 9,5 m ») : seule la partie entière est divisée par deux.
- **Encombrement** : la taille de la créature n'est pas prise en compte (Petite, Grande : capacité × 2, etc.).
- **Annulation des PV** : les saisies au clavier dans le champ PV ne créent pas d'étape à chaque frappe. Elles sont regroupées et deviennent l'état de référence de l'action suivante.
- **Démarrage à froid** : une mesure fiable demande l'appareil physique ; l'émulateur est trop bruité.
- **Aucun push** : les commits sont locaux sur `design`.

## 8. Adaptation à tous les téléphones (passe suivante)

**Principe** : un « budget texte » = largeur de l'écran (dp) ÷ échelle de police système. Un téléphone de 411 dp en police 200 % se comporte comme un écran de 205 dp ; la mise en page choisit ses colonnes d'après ce budget (`ResponsiveLayout`, règles pures testées).

| Problème constaté (captures émulateur) | Correction |
|---|---|
| Police 200 % : cartes du Résumé « Sagess/e passiv/e », « Maîtris/e » | 4 cartes → grille 2 × 2 sous 300 dp de budget |
| Boutons « Dégât/s », « PV temp. » coupés (onglet Combat et HUD) | 4 boutons → 2 × 2 sous 380 dp de budget (HUD : 3 → 2 colonnes) |
| 3ᵉ case des jets contre la mort rognée | Cartes dés de vie / jets contre la mort empilées sous 380 dp |
| Barre du bas : « Compend/ium », « Condi/tions (0) » | Libellés sur une ligne, taille plafonnée à 130 % (le contenu, lui, suit 100 % de la police) |
| « INITIA/TIVE » coupé | Légendes en capitales plafonnées à 115 % |
| 320 dp : titre « D&D / Sheet » sur 2 lignes | Logo seul quand le titre ne tient pas sur une ligne |
| Paysage : en-tête + onglets + barre du bas mangent l'écran | Écran court (< 480 dp de haut) : barre du bas en icônes seules (libellés gardés en description d'accessibilité), en-tête et onglets compactés |
| Sous-onglets Résumé/Combat/Bio à hauteur fixe | Hauteur minimale tactile, jamais rognée |

Gabarits vérifiés visuellement : 320 dp, 360 dp, 411 dp (police 100 / 130 / 200 %), paysage 914 dp, tablette 800 dp (6 colonnes d'attributs, contenu centré), téléphone réel 384 dp.

**Résultats** : `testDebugUnitTest` 179 tests, 0 échec (dont 9 nouveaux dans `ResponsiveLayoutTest`) ; `assembleDebug` OK ; `lintDebug` « No issues found » ; `connectedDebugAndroidTest` 19/19 ; émulateur et téléphone : installés et lancés, 0 crash / ANR (téléphone : premier affichage 928 ms).
