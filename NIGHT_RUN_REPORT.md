# NIGHT_RUN_REPORT — `com.roll20app.vttvault`

Journal tenu lot par lot (runbook de nuit, branche `new_features`).

> **Commits :** aucun. Le runbook n'autorise un commit atomique que si le périmètre du lot est propre
> dans Git. Ce n'est pas le cas : tous les fichiers touchés portent déjà des modifications non commitées
> des sessions précédentes (audit, spécifications avancées, sous-classes, message 7). Un commit
> « par lot » mélangerait donc ces travaux. Tout reste dans l'arbre de travail, pour revue.

---

## Lot 1 — schemaVersion, migrations JSON et normalisation partagée — **OK**

- Statut de départ : `CharacterSheet.SCHEMA_VERSION = 2`, `migrateFromJson` et l'enveloppe de cache
  versionnée (`schemaVersion`, `lastSyncTimestamp`, `source`, `entriesCountByCategory`) existaient déjà.
- **Nouveau `TextNormalizer.java`** : `fold` (minuscules `Locale.ROOT`, sans diacritiques, ligatures
  œ/æ, apostrophes typographiques, espaces insécables ; chemin rapide ASCII), `normalize` (+ espaces
  fusionnés), `canonicalSchool` (alias FR/EN des 8 écoles), `canonicalClassOrNull` (alias FR/EN des
  12 classes + Artificier), `keyName` (alias de classe appliqués aussi à la partie parente
  « Classe — Sous-classe »). Motifs regex précompilés (avant : `replaceAll` recompilait le motif à
  chaque appel).
- `CompendiumRepository.buildCanonicalKey` utilise `TextNormalizer.keyName` : « Boule de feu » =
  « BOULE  dé FEU », « Fighter » = « Guerrier » (catégorie Classes uniquement).
- `CompendiumRepository.fold` délègue à `TextNormalizer.fold`. `Dnd5eCompendium.canonicalClassName`
  passe d'abord par l'index d'alias (accès O(1)).
- **Migration des favoris** : `CompendiumStore.rekeyFavorites` réindexe à la lecture les favoris
  enregistrés sous l'ancienne forme de clé (aucune perte, pas de doublon).
- **Champs inconnus conservés** : `CharacterSheet` mémorise les champs de premier niveau inconnus
  (sauvegarde d'une version plus récente, outil externe) et les réécrit dans `toJson()`. Les anciens
  alias absorbés par la migration (`tempHp`, `concentratingSpellName`) ne sont pas réémis.
- Tests : `NormalizationAndMigrationTest` (6). `SubclassRulesTest` mis à jour : la clé attendue est
  désormais sans accent (changement voulu).
- Décision : le cache Open5e garde son `CACHE_SCHEMA_VERSION`. Le format des données n'a pas changé,
  seuls les compteurs ont été ajoutés (rétrocompatibles).
- Validation : `testDebugUnitTest` 66/66, `assembleDebug` OK.

## Lot 2 — Performances et rapidité — **OK**

Mesures sur le téléphone SM-S928B (`am start -W`, démarrage à froid, APK debug), plus marqueurs
internes `VTTPerf` (nouveau, voir `AppDiagnostics.startupBegin/Mark/End`).

| Mesure | Avant | Après |
|---|---|---|
| `TotalTime` démarrage à froid (médiane de 5 à 6) | **~1 410 ms** | **~780 ms** (−45 %) |
| Travail `onCreate` jusqu'au 1er affichage (VTTPerf) | ~1 110 à 1 210 ms | ~500 à 560 ms |
| Lecture du cache compendium (thread UI) | 160 à 260 ms | 0 ms (thread de fond) |
| Indexation du compendium (thread UI) | 145 à 215 ms | 0 ms au démarrage (préparée en fond, rendu différé) |
| Liaison de la fiche (`loadCharacterIntoUI`) | ~343 ms | ~30 ms |
| `Choreographer: Skipped frames` au lancement | 31 à 34 à chaque lancement | 0 sur 4 lancements, 40 à 47 sur 2 |
| Build `assembleDebug` à jour / après modification Java | 4,1 s / 5,5 s | 4,0 s / 3,8 s |

Émulateur (fraîchement démarré, peu fiable pour mesurer) : `TotalTime` 7,6 à 8,8 s avant, et une
centaine de frames sautées par lancement.

**Goulots corrigés**
1. **Sérialisation complète à chaque frappe (cause principale).** Chaque `setText` pendant la liaison,
   et chaque frappe, déclenchait le `TextWatcher`, puis `persistCurrentCharacter()`, qui resérialisait
   **toutes** les fiches, historiques d'annulation compris, des dizaines de fois au démarrage.
   Désormais : sauvegarde regroupée (400 ms après la dernière modification), cache JSON par fiche
   (seules les fiches modifiées sont resérialisées), écriture forcée dans `onPause` / `onStop`.
   L'écriture disque reste asynchrone (`apply()`).
2. **Cache compendium chargé et décodé sur le thread de fond** (`loadCompendiumCacheInBackground`),
   puis synchronisation Open5e lancée seulement ensuite.
3. **Préparation des entrées hors thread UI** : `CompendiumTabView.prepareBundle`, fonction pure, puis
   `applyPreparedBundle` sur le thread UI. Même chemin après une synchronisation Open5e
   (`applyBundleOffUiThread`, réponses périmées ignorées).
4. **Rendu différé de la liste du compendium** : aucune carte n'est construite tant que l'onglet est
   masqué ; une seule reconstruction quand il devient visible (`onVisibilityChanged`).
5. **Caches dans `CompendiumRepository.Entry`** (immuable) : texte de recherche normalisé, texte
   d'école, clé canonique, drapeaux rituel / concentration. `filter()` n'alloue plus six chaînes
   minuscules par entrée et par frappe. La recherche devient insensible aux accents.
6. **Regex précompilées** : `slugify` dans `CompendiumTabView` (8 appels `replaceAll("\\W+")`),
   `TextNormalizer`.
7. **Chargement des fiches** : préréglages construits seulement s'ils manquent ; clés JSON connues
   calculées une seule fois (`knownJsonKeys`).
8. **Réseau** : `NetIO.readBounded` (blocs de 8 Ko, plafond de 8 Mio par réponse, extrait d'erreur
   borné). Le gzip est déjà transparent avec `HttpURLConnection` sur Android : non forcé, car le
   forcer désactiverait le décodage automatique. `SpellEntry.rawJson` n'est plus rempli (jamais lu ;
   doublait la mémoire de chaque sort ; champ conservé pour la compatibilité).
9. **Gradle** : `org.gradle.caching=true`. Le cache de configuration a été essayé puis retiré : gain
   d'environ 0,1 s seulement, et risque pour la synchronisation de l'IDE.

**Non fait (décision)** : construction paresseuse des onglets Stats / Combat / Sorts (~180 ms au total,
réparties entre 25 et 47 ms par section). Il faudrait refondre la liaison des ~60 champs de
`MainActivity`, au risque de casser les flux existants.

- Tests : `PerformanceInvariantsTest` (4). Validation : `testDebugUnitTest` 70/70, `assembleDebug` OK.

## Lot 3 — Sorts de sous-classe, préparés et compteur — **OK**

- Déjà livré au message 7 : `SpellItem.alwaysPrepared / prepared / sourceSubclass (alias grantedBy) /
  ritual / concentration` ; sorts de sous-classe ajoutés en « toujours préparé » au bon niveau
  (`addSubclassBonusSpells`, appelé par `LevelUpDialog`) ; badges ; compteur « Préparés : X / Y » ;
  bouton « 📖 Repos long : changer les sorts préparés ».
- **Nouveau** : la logique de plafond est sortie de l'UI vers le modèle, ce qui la rend testable.
  `CharacterSheet.togglePrepared(SpellItem)` (badge cliquable) et
  `CharacterSheet.applyPreparedSelection(Collection<String>)` (sélecteur de repos long, refus
  atomique si la sélection dépasse le plafond, noms comparés après normalisation, entrée de journal).
  `MainActivity` et `SessionDialogs.showPreparedSpellsPicker` les utilisent.
- Tests : `PreparedSpellsTest` (3). Validation : `testDebugUnitTest` 73/73, `assembleDebug` OK.

## Lot 4 — Ressources, PV temporaires et concentration — **OK**

- Déjà livré au message 7 : `ResourcePool` (`SHORT_REST / LONG_REST / MANUAL / DAWN`,
  `sourceClassOrSubclass`) ; `Dnd5eCompendium.computeClassResources` (Inspiration bardique, Ki, Rage,
  Conduit divin, Points de sorcellerie, Imposition des mains, etc.) ; panneau Ressources ; PV
  temporaires non cumulatifs absorbés en premier. Le champ JSON reste `hpTemp`, avec migration de
  l'alias `tempHp`.
- **Nouveau** : le dialogue de concentration affiche « 🎲 JDS Constitution (DD X) » et une action
  rapide « ✋ Briser la concentration ». La logique passe dans le modèle :
  `CharacterSheet.isConcentrating()`, `breakConcentration(reason)` et
  `resolveConcentrationSave(total, autoFail, dc)` (égalité = réussite, l'échec automatique l'emporte).
- Tests : `CombatResourcesTest` (4 : DD 0 / 1 / 19 / 20 / 21 / 23 / 50 / négatif, absorption, résolution,
  ressources pré-mappées par classe). Validation : 77/77, `assembleDebug` OK.

## Lot 5 — Repos court et repos long guidés — **OK**

- Déjà livré : dialogue de repos court (un bouton par taille de dé en multiclasse, jet réel +
  mod. CON), `finishShortRest` (ressources `SHORT_REST`, pacte remis à 0) et `applyLongRest` (PV au
  maximum, emplacements remis à 0, ressources `SHORT / LONG / DAWN`, fin de concentration, journal de
  50 entrées).
- **Nouveau** : `CharacterSheet.spendHitDie(roll)`, logique sortie du dialogue (minimum 1 PV par dé,
  refus si plus de dé ou si les PV sont au maximum, et dans ce cas le dé n'est pas consommé). Le
  dialogue vérifie `alive()` avant `show()` et avant chaque `Toast`.
- **Écart assumé avec la spécification** (déjà signalé au message 7) : au repos long, la
  récupération des dés de vie suit la règle officielle D&D 5e, soit **la moitié du total des dés,
  minimum 1**, bornée au total. La formule `max(1, dépensés / 2)` proposée dans le runbook
  contredit la règle officielle, alors que le runbook demande aussi de respecter les règles 5e.
- Limite connue : en multiclasse, le nombre de dés disponibles est un compteur global
  (`hitDiceCurrent`), sans suivi par taille de dé. Changer ce format toucherait les sauvegardes.
- Tests : `RestRulesTest` (4). Validation : 81/81, `assembleDebug` OK.

## Lot 6 — Jets de dés contextuels — **OK**

- Déjà livré : `DiceTrayDialog.showContextualRoll(label, expr, RollMode, critThreshold[, RollAdjust])`,
  `rollD20(..., critThreshold)`, interrupteur avantage / désavantage du lanceur, caractéristiques /
  JDS / compétences (rangs maîtrise et expertise) / attaques (seuil du Champion) / sorts (sélecteur
  d'emplacement et surclassement), historique borné à 25, garde `isFinishing / isDestroyed` dans
  `show()` / `dismiss()`.
- **Nouveau** : `RulesEngine.rollExpression(DiceExpression, mode, critThreshold, Random)` et
  `ExpressionRoll`. L'évaluation est sortie du dialogue, avec un `Random` injectable, ce qui la rend
  testable de façon déterministe. `DiceTrayDialog` l'utilise ; son affichage est inchangé.
- Tests : `DiceRollsTest` (6 : normal / avantage / désavantage, groupes signés, critique 18 / 19 / 20
  et échec critique, groupes de plus de 12 dés, surclassement et tours de magie, annulation des
  modes). Validation : 87/87, `assembleDebug` OK.

## Lot 7 — Annulation de montée de niveau et correction de sous-classe — **OK**

- Déjà livré : historique de 3 instantanés (`captureLevelSnapshot / restoreLevelSnapshot`), action
  « ↩️ Annuler la dernière montée de niveau (n/3) » avec confirmation, correction explicite d'une
  sous-classe verrouillée (`SessionDialogs.showSubclassEditor`, `chooseSubclass(..., force=true)`).
- **Nouveau** : tests d'aller-retour exact. Montée de niveau simulée (niveau, verrouillage, PV, dés
  de vie, emplacements, capacités, sorts, ressources), puis annulation : le JSON est identique,
  journal exclu. Les fiches sans historique et l'ancien format à instantané unique restent gérés.
  Les instantanés ne s'imbriquent pas.
- Tests : `LevelUndoTest` (3). Validation : 90/90.

## Lot 8 — Compendium avancé — **OK**

- Déjà livré : filtres combinables (niveau, école, concentration, rituel, origine, favoris, classe
  compatible) persistés dans `compendiumState` ; recherche locale instantanée et appel Open5e différé
  (**350 ms**) ; indicateur de fraîcheur et bouton « Forcer la resynchronisation » ; éditeur homebrew
  (sort, capacité, objet, classe, sous-classe rattachée à une classe parente).
- **Nouveau** : `RequestGate` (jeton de génération thread-safe) remplace le compteur entier de
  `CompendiumTabView` pour ignorer les réponses Open5e périmées. `CompendiumRepository.mergeInto`
  (index par clé canonique, fusion sans perte) et `combineWithHomebrew` (le homebrew remplace la même
  clé, ordre conservé) sont sortis de la vue et deviennent testables.
- Tests : `CompendiumAdvancedTest` (5). Validation : 95/95, `assembleDebug` OK.

## Lot 9 — Revue d'import PDF, exports et multi-personnages — **OK**

- Déjà livré : revue d'import (avertissements et cases « Fiche » / « Compendium » par élément), export
  JSON complet (sélecteur de fichier), partage Markdown (`ACTION_SEND`), création / duplication /
  suppression / bascule de fiches, `compendiumState` propre à chaque fiche.
- **Nouveau** : `CharacterSheet.duplicate(newId)` (copie profonde isolée, historique vidé) et
  `rename(name)` ; actions rapides « ✏️ Renommer ce personnage » et « 📋 Copier le JSON complet
  (presse-papiers) » ; repli sur le presse-papiers si aucune application ne peut recevoir le partage
  Markdown.
- **Défaut corrigé, trouvé par le nouveau test d'aller-retour** (antérieur à cette nuit) :
  `fromJson` effaçait le libellé de sous-classe d'une fiche à classe unique dont l'entrée de classe
  n'a pas de sous-classe. Exemple : le préréglage Zurvek perdait « Pugiliste » à chaque
  rechargement. Le libellé enregistré est désormais conservé, pour l'affichage uniquement ; les
  entrées de classe ne sont pas modifiées.
- Tests : `PortabilityTest` (4 : aller-retour JSON sans perte, Markdown, isolation de la copie,
  renommage). Validation : 99/99, `assembleDebug` OK.

## Lot 10 — Réseau, cache indexé et diagnostics — **OK**

- Déjà livré : enveloppe du cache (`schemaVersion` 3, `lastSyncTimestamp`, `source`,
  `entriesCountByCategory`) ; dialogue « 🩺 État de l'app » (version du cache, compteurs, dernier
  import PDF, 10 dernières erreurs réseau) ; pagination bornée (`MAX_PAGES`), délais, `disconnect()`
  dans `finally`.
- **Nouveau** : « État de l'app » affiche le temps du dernier démarrage, phase par phase
  (`AppDiagnostics.getStartupSummary`). **StrictMode** est actif en build debug uniquement (accès
  réseau et appels lents sur le thread principal, objets refermables qui fuient, fuites d'activité),
  en journalisation seulement : voir les résultats au lot 12. Les lectures `SharedPreferences` au
  démarrage ne sont pas signalées : elles sont inévitables et bornées. Lecture réseau bornée
  (`NetIO`, lot 2).
- Tests : `CacheEnvelopeTest` (3 : métadonnées et compteurs, aller-retour, valeurs nulles,
  fraîcheur). Les erreurs HTTP et le dépassement de taille sont couverts par
  `PerformanceInvariantsTest`. Validation : 102/102.

## Lot 11 — Couverture de tests et analyse statique — **OK**

- Suite unitaire : **102 tests, 0 échec** (15 classes ; 10 classes, soit 42 tests, ajoutées cette
  nuit ; 60 tests existaient avant).
- `./gradlew lintDebug` : **0 erreur, 124 avertissements** (71 s). Avertissements corrigés :
  `DefaultLocale` (2, `toUpperCase(Locale.ROOT)` dans `Dnd5eCompendium`) et `ObsoleteSdkInt` (1,
  branche morte `SDK_INT >= M` dans `CompendiumStore.isOnline`, minSdk 24).
- Non corrigé (décision) : `SetTextI18n` (105), l'interface est construite en code, entièrement en
  français, sans ressources de chaînes, et l'extraire serait une refonte hors périmètre ;
  `GradleDependency` / `NewerVersionAvailable` / `OldTargetApi` (montées de version de
  dépendances : interdites sans justification par le runbook) ; `UnusedResources` (3).
  `TrustAllX509TrustManager` (3) concerne **BouncyCastle 1.72**, dépendance transitive de
  `pdfbox-android`, et non le code de l'application. Aucun `TrustManager` permissif dans
  `com.roll20app`.

## Lot 12 — Tests instrumentés et smoke tests sur émulateur — **OK**

- AVD `Medium_Phone_API_36.1` (`emulator-5554`), relancé cette nuit : la tâche de l'émulateur
  précédent avait atteint sa limite de durée.
- **Nouveau test** `recreate_keepsActiveSheetAndFlushesDebouncedSave` : modification non encore
  écrite, puis `scenario.recreate()` (équivalent d'une rotation). La fiche active est conservée et la
  modification est bien enregistrée par `onPause`. Les données de l'appareil sont restaurées ensuite.
- `./gradlew connectedDebugAndroidTest` : **7/7** (79 s) — `compendium_searchFiltersEntries`,
  `compendium_addSpellToSheet`, `diceTray_opensAndCloses`,
  `levelUp_previewThenConfirmAppliesAndAllowsUndo`, `levelUp_subclassIsMandatoryAtTierThenLocked`,
  `recreate_keepsActiveSheetAndFlushesDebouncedSave`, `useAppContext`.
- Incident d'environnement (deux fois) : boîte « System UI isn't responding » de l'émulateur. Elle a
  été fermée par « Wait » avant la campagne. Les animations de l'émulateur ont été coupées pendant
  les tests, puis **remises à 1**.
- Smoke test (navigation Combat → Bio → Sorts → Compendium → Stats) : **0 crash**, **0 ANR de
  l'application**, **0 violation StrictMode**. Compendium : 1 195 entrées, « Synchro à l'instant •
  En ligne ». Frames sautées sur l'émulateur : 34 à 100 au premier affichage et au premier rendu du
  compendium (émulateur sans accélération, voir les mesures).

## Lot 13 — Déploiement émulateur et téléphone — **OK**

| Cible | ID `adb` | Installation | Lancement | `TotalTime` démarrage à froid |
|---|---|---|---|---|
| Émulateur | `emulator-5554` | Success | OK, aucun crash | médiane ~5,8 s (5,5 à 7,2) ; avant : ~8,0 s (7,6 à 8,8) |
| Téléphone SM-S928B | `adb-R3CXA0L462T-UIL9lk._adb-tls-connect._tcp` (Wi-Fi) | Success | OK, aucun crash ni violation StrictMode | médiane **~779 ms** (742 à 798, hors 1er lancement après installation à 1 059 ms) ; avant : ~1 410 ms |

Mémoire sur le téléphone après le démarrage (`dumpsys meminfo`) : tas Java ≈ 20,5 Mo, tas natif ≈ 32,4 Mo,
PSS total ≈ 144 Mo (APK debug, dont ML Kit et PDFBox chargés).

---

# Synthèse finale

## 1. Résumé exécutif

- **État global : VERT.** Les 13 lots sont bouclés, sans lot bloqué. Chaque lot s'est terminé sur
  `testDebugUnitTest` et `assembleDebug` verts.
- Passes : 13 lots séquentiels, environ 25 cycles compilation / test, 3 campagnes de mesure sur le
  téléphone, 1 campagne instrumentée, 1 smoke test.
- **Commits créés : 0** (voir l'en-tête : périmètre non propre dans Git).
- Gains principaux : démarrage à froid **−45 %** sur le téléphone (~1,41 s → ~0,78 s), liaison de la
  fiche **÷11** (343 → 30 ms), plus aucune sérialisation de toutes les fiches à chaque frappe.
  **102 tests unitaires** (+42) et **7 tests instrumentés** (+1).

## 2. Tableau par lot

| Lot | Statut | Fichiers modifiés | Tests ajoutés | Décisions autonomes |
|---|---|---|---|---|
| 1 Fondations | OK | `TextNormalizer` (nouveau), `CompendiumRepository`, `Dnd5eCompendium`, `CompendiumStore`, `CharacterSheet`, `SubclassRulesTest` | `NormalizationAndMigrationTest` (6) | clés sans accents + alias de classes ; réindexation douce des favoris ; champs inconnus conservés |
| 2 Performances | OK | `MainActivity`, `CompendiumTabView`, `CompendiumRepository`, `CharacterSheet`, `AppDiagnostics`, `NetIO` (nouveau), `Open5eSpellImporter`, `OnlineCompendiumSync`, `gradle.properties` | `PerformanceInvariantsTest` (4) | sauvegarde regroupée de 400 ms + écriture forcée dans `onPause` ; pas de construction paresseuse des onglets ; cache de configuration retiré |
| 3 Sorts préparés | OK | `CharacterSheet`, `SessionDialogs`, `MainActivity` | `PreparedSpellsTest` (3) | refus atomique d'une sélection au-delà du plafond |
| 4 Ressources / concentration | OK | `CharacterSheet`, `SessionDialogs` | `CombatResourcesTest` (4) | égalité au DD = réussite ; l'échec automatique l'emporte |
| 5 Repos | OK | `CharacterSheet`, `SessionDialogs` | `RestRulesTest` (4) | règle officielle des dés de vie (moitié du total, minimum 1) |
| 6 Jets | OK | `RulesEngine`, `DiceTrayDialog` | `DiceRollsTest` (6) | `Random` injectable |
| 7 Annulation | OK | — (déjà livré) | `LevelUndoTest` (3) | — |
| 8 Compendium | OK | `RequestGate` (nouveau), `CompendiumRepository`, `CompendiumTabView` | `CompendiumAdvancedTest` (5) | le homebrew remplace la même clé |
| 9 Import / export / multi | OK | `CharacterSheet`, `MainActivity`, `SessionDialogs` | `PortabilityTest` (4) | correction du libellé de sous-classe effacé au rechargement |
| 10 Réseau / diagnostics | OK | `OnlineCompendiumSync`, `SessionDialogs`, `MainActivity` | `CacheEnvelopeTest` (3) | StrictMode en debug, journalisation seulement |
| 11 Tests / lint | OK | `Dnd5eCompendium`, `CompendiumStore` | — | `SetTextI18n` et montées de dépendances non traités |
| 12 Instrumentés | OK | `MainFlowsInstrumentedTest` | `recreate_keepsActiveSheetAndFlushesDebouncedSave` | animations coupées pendant les tests puis restaurées |
| 13 Déploiement | OK | `NIGHT_RUN_REPORT.md` | — | — |

## 3. Audit des classes

| Fichier | Statut | Nouvelles fonctions / champs (cette nuit) | Preuves |
|---|---|---|---|
| `TextNormalizer` | nouveau | `fold`, `normalize`, `canonicalSchool`, `canonicalClassOrNull`, `keyName` | `NormalizationAndMigrationTest` |
| `NetIO` | nouveau | `readBounded`, `snippet`, `MAX_RESPONSE_CHARS` | `PerformanceInvariantsTest` |
| `RequestGate` | nouveau | `next`, `current`, `isCurrent` | `CompendiumAdvancedTest` |
| `CharacterSheet` | modifié | `unknownFields` + `getUnknownFields`, `knownJsonKeys`, `togglePrepared`, `applyPreparedSelection`, `isConcentrating`, `breakConcentration`, `resolveConcentrationSave`, `spendHitDie`, `duplicate`, `rename` ; libellé de sous-classe conservé | 7 classes de tests |
| `CompendiumRepository` | modifié | caches de `Entry` (`searchText`, `canonicalKey`, école, rituel, concentration), `mergeInto`, `combineWithHomebrew` ; `filter` normalisé | `PerformanceInvariantsTest`, `CompendiumAdvancedTest` |
| `CompendiumTabView` | modifié | `PreparedBundle`, `prepareBundle`, `applyPreparedBundle`, rendu différé (`onVisibilityChanged`), `slugify`, `RequestGate` | tests unitaires + instrumentés compendium |
| `MainActivity` | modifié | `flushPendingSave`, `onPause` / `onStop`, cache JSON par fiche, `loadCompendiumCacheInBackground`, `applyBundleOffUiThread`, `enableStrictModeInDebug`, actions Renommer / Copier JSON | mesures VTTPerf, `recreate_…` |
| `AppDiagnostics` | modifié | `startupBegin`, `startupMark`, `startupEnd`, `getStartupSummary` | logcat `VTTPerf` |
| `SessionDialogs` | modifié | `showRenameDialog`, `copyJsonToClipboard`, repli presse-papiers, JDS / briser la concentration, temps de démarrage dans l'état de l'app | compilation + instrumentés |
| `RulesEngine` | modifié | `ExpressionRoll`, `rollExpression` | `DiceRollsTest` |
| `DiceTrayDialog` | modifié | délègue à `rollExpression` | `diceTray_opensAndCloses` |
| `Dnd5eCompendium` | modifié | `canonicalClassName` via l'index d'alias, `Locale.ROOT` | `SubclassRulesTest`, lint |
| `CompendiumStore` | modifié | `rekeyFavorites` ; branche SDK morte supprimée | `NormalizationAndMigrationTest`, lint |
| `OnlineCompendiumSync` | modifié | `NetIO`, `toJson` / `fromJson` accessibles aux tests | `CacheEnvelopeTest` |
| `Open5eSpellImporter` | modifié | `NetIO`, `rawJson` non rempli | compilation |

## 4. Optimisations et mesures

Voir le lot 2 (détail des goulots et tableau avant / après) et le lot 13 (mesures finales). En bref :
téléphone ~1 410 → **~779 ms** ; travail sur le thread UI avant le 1er affichage ~1,15 s → ~0,53 s ;
émulateur ~8,0 → ~5,8 s ; build à jour 4,1 → 4,0 s et incrémental 5,5 → 3,8 s ; frames sautées au
lancement sur le téléphone : 40 à 74 sur 4 des 6 derniers lancements ; mémoire réduite par la
suppression de la copie `rawJson` de chaque sort Open5e.

## 5. Cibles et tests

- `./gradlew testDebugUnitTest` : **BUILD SUCCESSFUL — 102 tests, 0 échec, 0 ignoré** (15 classes).
- `./gradlew assembleDebug` : **BUILD SUCCESSFUL**.
- `./gradlew lintDebug` : **BUILD SUCCESSFUL — 0 erreur, 124 avertissements**.
- `./gradlew connectedDebugAndroidTest` (`emulator-5554`) : **7/7**, logs sans crash ni violation
  StrictMode.
- Installation et lancement : **émulateur `emulator-5554` OK** ; **téléphone
  `adb-R3CXA0L462T-UIL9lk._adb-tls-connect._tcp` (SM-S928B) OK**.

## 6. Écarts restants et prochaines actions

1. **Aucun commit** : le périmètre n'est pas propre dans Git. Prochaine action proposée : un commit
   global (ou par thème) de `new_features`, après relecture par l'utilisateur.
2. **Dés de vie au repos long** : règle officielle appliquée (moitié du **total**), et non
   `max(1, dépensés / 2)` comme écrit dans le runbook. À arbitrer par l'utilisateur.
3. **Dés de vie multiclasse** : compteur global, sans suivi par taille de dé. Changer ce format
   demande une migration de sauvegarde.
4. **Construction des onglets** (~180 ms de démarrage) : la rendre paresseuse demande une refonte de
   la liaison des champs de `MainActivity`.
5. **Lint** : `SetTextI18n` (105, interface sans ressources de chaînes) et montées de dépendances
   (`GradleDependency`, `OldTargetApi`) laissées en l'état. `TrustAllX509TrustManager` provient de
   BouncyCastle, dépendance transitive de `pdfbox-android`.
6. **Fiche d'Esy** : « Préparés : 6 / 5 », conséquence attendue de la migration (anciens sorts marqués
   préparés). Un sort est à dépréparer avec 📖.


---

# Extension fonctionnalités — D&D Sheet (2026-12-20)

Toujours **aucun commit**, pour la même raison qu'en tête de ce rapport. Aucune signature publique
existante n'a été retirée. `showDamageDialog`, `showHealDialog`, `applyDamage` et `showSpellRoll`
gardent leurs signatures. Les nouveaux champs JSON sont tous optionnels (`optBoolean`, `optInt`,
`optJSONObject`), donc une ancienne sauvegarde se charge sans migration. Les tests d'aller-retour
« sans perte » de `PortabilityTest` et `LevelUndoTest` restent verts.

## Nouveaux fichiers

Fichiers purs (Java ou org.json, testés en JVM) :

- `CoinPurse`
- `InventoryRules`
- `CombatMath`
- `InitiativeTracker`
- `CampaignNotebook`
- `SpellCasting`

Fichiers Android :

- `BackupStore` : I/O disque, appelé uniquement depuis l'exécuteur d'arrière-plan.
- `DisplayProfile`
- `ExtensionDialogs`

## Combat

- **Tracker d'initiative.** Persisté dans le champ `initiativeTracker` de la fiche. Fonctions :
  - « 🎲 Mon init. » lance 1d20 + DEX ;
  - ajout de PNJ et d'alliés ; une initiative vide lance un d20 ;
  - tri décroissant ou croissant ; le tour courant suit le combattant lors d'un re-tri ou d'une suppression ;
  - bouton « Tour suivant ▶ » et compteur de rounds ;
  - boutons « Fin » et « Vider ».

  Accès : bouton ⚔ de l'en-tête, rangée 2 du bandeau d'état, menu ⋮.
- **Calculateur de dégâts et de soins.** Il remplace les boutons 💥 et 💚. Il accepte une valeur
  ou une formule : `-12`, `+8`, `2d6+3`. Les dés lancés sont ajoutés à l'historique du lanceur.
  - Modificateurs : résistance ×½ (arrondi inférieur), vulnérabilité ×2, immunité 0.
  - Les PV temporaires sont consommés avant `hpCurrent`.
  - JS de concentration proposé avec un DD de `max(10, dégâts effectifs / 2)`. La concentration est
    perdue à 0 PV.
  - Dégâts reçus à 0 PV : +1 échec, ou +2 sur un critique. Un excédent ≥ PV max tue sur le coup
    (PHB p. 197).
- **Jets contre la mort.** Le bouton « 🎲 Jet d20 » se trouve dans la boîte « Sauvegardes mort » et
  dans la rangée 2 du bandeau.
  - Barème : 1 = deux échecs, 2-9 = échec, 10-19 = succès, 20 = 1 PV et remise à zéro.
  - 3 succès = stabilisé ; 3 échecs = mort.
  - Remise à zéro automatique quand des soins font remonter au-dessus de 0 PV (`CharacterSheet.heal`)
    et au repos long.

## Magie

- **Sélecteur de niveau de lancement.** `SpellCasting.slotOptions` et `consumeSpellSlot` :
  - un emplacement standard incrémente `spellSlotsUsed[niv-1]` ;
  - un emplacement de pacte incrémente `pactSlotsUsed`, n'est utilisable que si `pactSlotLevel` ≥
    niveau du sort, et lance toujours au niveau du pacte ;
  - un refus ne modifie rien.

  Le premier niveau qui a encore un emplacement est présélectionné. Un rappel du surclassement
  s'affiche : dés estimés et texte « Aux niveaux supérieurs » des notes. Le dialogue permet
  désormais de lancer un sort **sans dés**.
- **Rituels.** Dialogue « 🕯 Rituels lançables sans emplacement », avec le rappel de la règle
  (+10 min, pas de surclassement). Le Magicien peut lancer tout rituel de son grimoire ; les autres
  classes seulement un sort préparé. L'option « Lancer en rituel » apparaît aussi dans le dialogue
  de lancement.
- **Composantes V/S/M.**
  - Nouveaux champs de sort : `components`, `materialText`, `materialCostGp`, `materialConsumed`,
    `higherLevels`.
  - Ils sont remplis automatiquement à l'ajout depuis le compendium. À défaut, ils sont lus dans
    les notes (FR et EN).
  - Badge « V, S, M 💎300 po (consommée) » ; un toucher ouvre l'infobulle (focaliseur insuffisant
    pour une composante à coût, composante à racheter si elle est consommée).

## Inventaire

- **Bourse.** Bouton « 💱 Bourse » ; résumé permanent (total en PO, poids en lb et en kg).
  - Conversion exacte : 10 PA → 1 PO ; 15 PA donnent 1 PO et il reste 5 PA.
  - Regroupement automatique : 10 PC → 1 PA, 10 PA → 1 PO.
  - Paiement avec rendu de monnaie, refusé si les fonds sont insuffisants.
  - Poids : 50 pièces = 1 lb.
- **Équipement étendu.** Nouveaux champs : `equipped`, `attuned`, `requiresAttunement`, `weight`,
  `category`, `armorType`, `acBase`, `acBonus`. Ils ne sont écrits que s'ils diffèrent de la valeur
  par défaut, donc les anciennes sauvegardes gardent un JSON identique.
  - L'éditeur s'ouvre avec ⚙ sur chaque objet.
  - Harmonisation **limitée à 3** (`InventoryRules.setAttuned`).
  - Indicateurs E / ✦ / ◇ / 🛡 sur chaque ligne.
- **Calcul de la CA.** Ligne « CA calculée … » et bouton « 🛡 CA » avec « Appliquer ».
  - Armure légère : base + DEX. Intermédiaire : base + DEX (max +2). Lourde : base, avec avertissement
    de Discrétion.
  - Bouclier +2. Bonus magiques « +1 » lus dans le nom. Les objets non-armure à bonus de CA ne
    comptent que s'ils sont harmonisés quand ils l'exigent.
  - Défense sans armure : Barbare (+CON), Moine sans bouclier (+SAG). Lignée draconique : 13 + DEX.
  - Les armures SRD (FR et EN) sont reconnues **à la volée** d'après le nom, sans rien écrire dans la
    sauvegarde.
- **Recherche dans l'inventaire.** Filtre insensible aux accents sur le nom et la catégorie ; tri
  par ordre d'origine, nom, poids total ou catégorie.

## Campagne

- **Carnet de session.** Persisté dans le champ `campaign`. Accès : 📓 de l'en-tête ou menu ⋮.
  - Notes datées (200 au maximum), PNJ et lieux épinglés (« Nom — description »), quêtes à cocher.
  - Appui long sur un élément pour le supprimer.
  - « Nouvelle séance » démarre une nouvelle séance.
  - « 📤 Récapitulatif » partage en Markdown (repli presse-papiers) : notes de la séance dans
    l'ordre chronologique, quêtes actives et terminées, épingles, état du personnage.
- **Mode lecture rapide.** 👁 dans l'en-tête et dans le bandeau. Plein écran noir, grand texte :
  CA, PV + PV temporaires (couleur selon l'état), Perception passive (`getPassivePerception`),
  initiative, concentration, emplacements restants (y compris pacte), ressources et charges,
  conditions, jets contre la mort à 0 PV. Il maintient l'écran allumé (`FLAG_KEEP_SCREEN_ON`) et
  s'affiche par-dessus l'écran verrouillé (`setShowWhenLocked`, API 27+, rétabli à la fermeture).

## Ergonomie

- **Profils d'affichage.** Standard, Compact (texte ×0,9), Confort (×1,15), Contraste élevé (×1,15
  + matrice de contraste 1,35 sur une couche matérielle).
  - Appliqués via `attachBaseContext` ; un changement passe par `recreate()` après écriture forcée
    de la sauvegarde.
  - Hors Standard, les boutons gardent une zone tactile d'au moins **48 dp**. La barre de l'en-tête
    l'impose dans tous les profils.
- **Sauvegarde anti-perte (`BackupStore`).**
  - Instantané horodaté de toutes les fiches avant chaque import (PDF ou fichier) et avant chaque
    restauration ; les 5 derniers sont conservés.
  - Menu ⋮ → « 🗂 Sauvegardes automatiques » pour restaurer.
  - Au démarrage, un JSON illisible (entier, ou certaines fiches seulement) n'efface plus rien : les
    fiches lisibles sont chargées, une copie brute est conservée et la restauration est proposée.
- **Pack homebrew.** Export JSON `vttvault-homebrew-pack` (partage ou copie) et import par collage,
  fusionné par id dans `CompendiumStore`. L'onglet Compendium est rechargé (`refreshHomebrew`).
  Toutes les I/O passent par l'exécuteur d'arrière-plan.
- **Barre d'actions de l'en-tête.** 🎲 dés, ☕ repos court, 🏕 repos long, 📖 compendium,
  👁 lecture rapide, ⚔ initiative, 📓 carnet. Chaque bouton a une description d'accessibilité et un
  appui long affiche son libellé.

## Tests et validation

| Contrôle | Résultat |
|---|---|
| `testDebugUnitTest` | **120 / 120** (102 avant ; +18 dans `ExtensionFeaturesTest`) |
| `assembleDebug` / `assembleDebugAndroidTest` | OK |
| `connectedDebugAndroidTest` (emulator-5554 uniquement, `ANDROID_SERIAL`) | **9 / 9** (+2 nouveaux tests) |
| `lintDebug` | 0 erreur, 137 avertissements (`SetTextI18n` 121) |
| `adb devices` | `emulator-5554` et téléphone `SM-S928B` (Wi-Fi) **connectés** |
| Déploiement | APK installé et lancé sur les deux appareils |

Les tests instrumentés ont tourné uniquement sur l'émulateur ; le téléphone n'a reçu qu'une
installation et un lancement, sans aucun toucher. Logcat : 0 crash et 0 violation StrictMode sur
les deux appareils. Démarrage à froid sur l'émulateur : 4,8 s (`am start -W`).

Tests unitaires demandés, tous couverts :

- absorption des PV temporaires avec résistance, vulnérabilité et immunité ;
- conversion des devises, rendu de monnaie et poids des pièces ;
- plafond d'harmonisation à 3 ;
- décrément des emplacements standard contre pacte (pacte trop faible, épuisement, niveau trop bas).

Tests supplémentaires : jets contre la mort, dégâts à 0 PV et dégâts massifs, analyse `-12` / `+8`
/ `2d6+3`, initiative (tri, tours, rounds, aller-retour JSON), composantes, rituels et rappel de
surclassement, CA (légère, intermédiaire, lourde, bouclier, Barbare), rétrocompatibilité de
l'équipement, recherche et tri, carnet et récapitulatif, Perception passive, pack homebrew.

## Écarts et limites

1. Le calcul de la CA **n'écrase jamais** la CA saisie : il faut appuyer sur « Appliquer ». Les sorts
   (Armure du mage, Bouclier), le style de combat Défense et les dons restent à saisir à la main.
2. Le rappel de surclassement estime +1 dé par niveau. Le texte « Aux niveaux supérieurs » fait foi
   quand il est présent dans les notes.
3. L'affichage par-dessus l'écran verrouillé ne s'applique que pendant le mode lecture rapide.
   Android ne permet pas de le garder une fois l'activité en arrière-plan.
4. L'import d'un fichier JSON lit toujours le fichier sur le thread principal, comme avant. Seul
   l'instantané qui le précède est écrit en arrière-plan.
