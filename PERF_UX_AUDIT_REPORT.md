# Rapport : optimisation et ergonomie / thèmes — D&D Sheet

Branche `design` · 20/12/2026 · package `com.roll20app.vttvault` (inchangé).
Le format JSON des fiches et les signatures publiques utilisées par `MainActivity` sont inchangés. Les nouvelles préférences (`theme_mode`, `play_mode`, `ui_opt_conditions_tab`, `ui_opt_header_effects_badge`) ont des valeurs par défaut sûres.

## 1. Synthèse

| Objectif | Résultat |
|---|---|
| Démarrage | Téléphone : `am start -W` passe d'environ 779 ms à 704 ms en moyenne (**≈ −10 %**). Premier affichage interne : 420 → 373 ms. Le décodage JSON des fiches est sorti du chemin critique (59–69 ms → 0 ms). |
| Recherche compendium | **1 rendu par rafale de frappes** au lieu d'un par caractère. « boule de feu » coûtait jusqu'à 12 rendus de 40 à 170 ms chacun sur le thread UI ; il n'en reste plus qu'un. |
| Thèmes | Sombre (« Table sombre », défaut), Clair (« Parchemin moderne ») et Suivre le système, appliqués à chaud. |
| Modes | Standard, ou Combat / HUD minimal. Densité : Compact / Confort / Texte agrandi (+ contraste élevé). |
| Anti-surcharge | Malus hors de l'écran principal : onglet Conditions dédié, badge d'en-tête masqué sans malus, liste sur la fiche désactivée par défaut. |
| Qualité | 156 tests unitaires, 16 tests instrumentés : tout passe. `lintDebug` : **No issues found**. 0 crash ou ANR sur les deux appareils. |

## 2. Optimisations

### 2.1 Démarrage et cycle de vie (`MainActivity`)
- **Fiches décodées en parallèle de la construction de l'UI.** `readSheets()` (lecture des préférences + `SheetStorage.parseSheets`) est soumis à l'exécuteur d'arrière-plan avant `buildRootLayout()`. Le résultat est récupéré juste avant la liaison. Le comportement reste synchrone pour le reste du code et pour les tests ; il y a un repli en lecture directe si l'exécuteur est arrêté.
- **Résumé rafraîchi une seule fois.** La liaison d'une fiche déclenchait 5 rafraîchissements complets (PV, sorts, ressources, statistiques, bandeau), chacun reconstruisant la carte des ressources. `SummaryController.refresh()` regroupe désormais ces demandes en une seule passe, postée avant la prochaine image (`refreshNow()` reste disponible pour un rafraîchissement immédiat).
- **Options appliquées avant la liaison.** Auparavant, `applyUiOptions()` relançait le rendu des listes de sorts et d'équipement juste après la liaison.
- **HUD de combat construit à la première ouverture** seulement.
- **Bascule lecture / édition sans travail inutile.** Le cadre des champs est enfin mis à jour à la bascule (c'était un bug : il restait figé), mais seulement s'il change d'état. Cela évite environ 150 nouveaux fonds et relayouts par liaison.
- Déjà en place et conservés : cache compendium chargé hors du thread UI, sauvegarde par instantané en arrière-plan avec `apply()`, StrictMode en debug, `alive()` (`isFinishing()` / `isDestroyed()`) avant chaque `show()`, nettoyage des `Handler` dans `onDestroy`.

### 2.2 Compendium (`CompendiumTabView`, `CompendiumRepository`)
- **Rendu local regroupé (120 ms).** Une frappe reporte le rendu au lieu de reconstruire immédiatement jusqu'à 150 cartes. La persistance de l'état de recherche suit le même regroupement (plus d'écriture à chaque frappe).
- **Une seule préférence lue par rendu** (badges techniques) au lieu de recharger toutes les options.
- Mesure intégrée : `VTTPerf` journalise le nombre de cartes et la durée de chaque rendu ; `renderCount` sert au diagnostic et au test.
- Déjà en place et conservés : texte normalisé mis en cache par entrée (`searchText()`, sans accents, `Locale.ROOT`), caches concentration / rituel, debounce réseau de 350 ms avec génération de requête (`searchGate`) qui ignore les réponses Open5e périmées, annulation au détachement, `buildCanonicalKey`, `putEntry`, `syncStateFromSheet`.

### 2.3 Réseau et import
Inchangés et vérifiés : timeouts explicites, `MAX_PAGES`, `finally { conn.disconnect(); }`, `safeOptString` / `isValidSpell`.

### 2.4 Build
- `org.gradle.configuration-cache=true` et `org.gradle.parallel=true`, en plus de `org.gradle.caching=true` déjà présent. Toutes les tâches utilisées (tests, assemble, lint, tests instrumentés) passent avec le cache de configuration.
- Build incrémental sans modification (`assembleDebug`) : 3 148 → 2 922 ms.
- Aucune dépendance ajoutée.

## 3. Ergonomie et options d'affichage

### 3.1 Panneau « ⚙️ Options & Affichage »
Accès : menu ⋮ → Options & diagnostics, ou **appui long sur ⋮** dans l'en-tête. Les choix sont mémorisés dans les préférences. Le panneau regroupe :

| Rubrique | Choix |
|---|---|
| 🎨 Thème visuel | 🌙 **Sombre — Table sombre** (défaut) · ☀️ Clair — Parchemin moderne (#F4EFE6 / #FCF9F3 / #D8CEBC / #8B2635) · 📱 Suivre le système |
| 🎲 Mode de jeu | 📋 Standard (fiche complète) · ⚔️ Combat — HUD minimal |
| 🔠 Densité | Confort (défaut) · Compact (texte −10 %, zones tactiles de 48 dp conservées) · Texte agrandi (+15 %) · Texte agrandi + contraste élevé |
| 🧹 Anti-surcharge | Badge Effets & Malus (onglet Combat) · **Onglet Conditions dédié** · **Badge malus dans l'en-tête** · liste des malus sur la fiche (désactivée) · calculateur dégâts / résistances · tracker d'initiative · bourse multi-devises · badges techniques · lecture rapide · raccourcis d'en-tête · repli des longues listes · identité sur tous les onglets |

- Le thème s'applique à chaud. `AppCompatDelegate.setDefaultNightMode` recrée l'activité seulement si la palette change ; la fiche est enregistrée avant.
- Pour l'UI construite en code, `Parchment.apply(dark)` choisit la palette alignée sur la configuration jour / nuit résolue. Les ressources XML (`values/colors.xml` et `values-night/colors.xml`) pilotent la fenêtre et les dialogues.
- Les couleurs codées en dur ont été remplacées par des teintes sémantiques communes aux deux thèmes : ambre (avertissement), bleu (information), violet (magie), étoile (favori), `ACCENT_INK`. Cela corrige au passage deux défauts de lisibilité du thème clair : statut Open5e en jaune sur ivoire, et origine des entrées en pastel sur ivoire.
- Un test unitaire vérifie les contrastes WCAG dans les deux thèmes : texte ≥ 7:1, texte secondaire et teintes ≥ 4,5:1.

### 3.2 Mode Combat / HUD minimal
Un seul écran, ouvert par l'entrée Fiche quand le mode est actif. Il contient :
- PV actuels / max en grand et PV temporaires, avec les boutons 💥 Dégâts / 💚 Soins / 🛡 PV temp. ;
- CA, Initiative (toucher pour lancer), Vitesse ;
- Concentration et rappel du DD du jet de sauvegarde (10, ou ½ dégâts si plus élevé, calculé automatiquement par « Dégâts »), avec les boutons Choisir / Terminer ;
- jets contre la mort : 3 succès et 3 échecs en cases de 48 dp, et le jet d20 ; la carte est mise en évidence à 0 PV ;
- actions clés : Dés, Initiative, Repos court, Repos long.

On en sort par « 📋 Fiche complète », ou par ⋮ → Partie.

### 3.3 Anti-surcharge (confirmation)
Aucun malus ne s'affiche sur l'écran principal par défaut :
- la liste détaillée reste dans le panneau Effets, ouvert depuis l'onglet **Conditions (n)** ;
- le badge d'en-tête « ⚠️ n » n'apparaît que lorsqu'au moins un malus est actif ;
- le HUD n'affiche aucun malus.

### 3.4 Responsive et lisibilité
- Moins de 600 dp : pile épurée, attributs en 3 × 2. À partir de 600 dp : attributs en 6 × 1. Au-delà de 872 dp, la largeur de lecture est bornée à 840 dp et centrée (`ResponsiveLayout`).
- Zones tactiles ≥ 48 dp : nouvelles cases, boutons du HUD, badge, boutons radio et cases à cocher des options.
- Chiffres tabulaires sur PV, CA et compteurs. Les boutons de dialogue tiennent sur une ligne (« Défauts / Annuler / Appliquer »).
- Nom, logo et icônes inchangés.

## 4. Validation

| Commande / contrôle | Résultat exact |
|---|---|
| `./gradlew testDebugUnitTest` | **156 tests, 0 échec, 0 erreur** (11 nouveaux dans `ThemeAndModesTest`) |
| `./gradlew assembleDebug` | OK |
| `./gradlew lintDebug` | **No issues found** (aucun avertissement restant) |
| `./gradlew connectedDebugAndroidTest` (emulator-5554) | **16 / 16** (4 nouveaux : HUD de combat, palette ↔ mode nuit, badge d'en-tête, rafale de frappes → 1 rendu). Le test « ajout d'un sort depuis le compendium » était intermittent juste après une installation fraîche (cache encore en chargement) : il attend maintenant la carte, jusqu'à 10 s. |
| `adb devices` | `emulator-5554` (AVD Medium_Phone_API_36.1) et le téléphone physique (connexion adb TLS) |
| Émulateur : installation, lancement, logcat | OK, 0 crash / ANR |
| Téléphone physique : installation, lancement, logcat | OK, 0 crash / ANR, aucun toucher d'écran |

### Mesures

**Démarrage à froid, téléphone physique** (`am start -W`, `force-stop` entre chaque lancement) :

| | TotalTime (ms) | Moyenne | Premier affichage interne | Phase « fiches » |
|---|---|---|---|---|
| Avant (`design` 6e8d4b2) | 876 · 714 · 736 · 789 | **779** | 405 · 434 ms | 59–69 ms |
| Après | 721 · 689 · 696 · 733 · 684 · 698 | **704** | 360–391 ms (moy. 373) | 0–1 ms |

**Émulateur.** La version de référence a été compilée dans un worktree temporaire (supprimé depuis), puis les séries avant / après ont été alternées, 12 lancements chacune. Médianes : 2,82 s avant, 2,91 s après, pour une variation de ±20 % d'une série à l'autre (une valeur aberrante à 11,9 s). La différence n'est pas significative et **aucun gain n'est revendiqué sur l'émulateur**. Seule la disparition de la phase « fiches » (73–136 ms → 0–1 ms) y est nette.

**Compendium** (émulateur, journal `VTTPerf`) :

| Saisie | Avant (1 rendu par frappe) | Après |
|---|---|---|
| « b » → 150 cartes / 894 | 171 ms | regroupé |
| « bo » → 150 cartes / 195 | 170 ms | regroupé |
| « bou » → 23 cartes | 40 ms | regroupé |
| « boule de feu » tapé d'un trait (12 frappes) | jusqu'à 12 rendus (≈ 40–170 ms chacun) | **1 rendu (117 ms)** |

**Build incrémental sans modification** : 3 148 → 2 922 ms (cache de configuration).

## 5. Limites et suites possibles
- Construire l'UI reste le poste principal au démarrage (≈ 140–150 ms sur le téléphone). On peut aller plus loin en construisant à la demande les onglets non visibles (Sorts, Combat, Bio), à condition de revoir les références directes aux champs de saisie dans `MainActivity`.
- La « Lecture rapide » reste volontairement sombre (mode table à fort contraste), quel que soit le thème.
- Mettre l'émulateur sous charge maîtrisée (ou utiliser Macrobenchmark) donnerait des mesures de démarrage plus fiables que `am start -W` sur un hôte partagé.
