# Audit Car Studio — 26 novembre 2026

Branche auditée : `design-preview` (commit `4044ea5`), comparée à `car-studio` (`364e8f3`).
`design-preview` contient tout `car-studio` plus les tokens premium et les maquettes.
Aucune branche n'est supprimée. La branche de travail est `car-studio-next`.

## 1. Inventaire réel

| Élément | État |
| --- | --- |
| Langage / UI | Kotlin 2.0.21, Jetpack Compose (BOM 2024.10.01), Material 3 |
| minSdk / targetSdk | 26 / 35 |
| Version affichée | 0.1.0 (incohérente avec les fonctions livrées) |
| Code source | 3 724 lignes de Kotlin, 19 fichiers |
| Tests | 3 tests logiques, 6 captures Roborazzi (un seul format) |
| CI | 1 workflow, build + tests logiques, déclenché uniquement sur `car-studio` |
| Docs | ANALYSE, ROADMAP, DESIGN_BRIEF, PREVIEW, CHATGPT_PACK |

### Fonctionnalités réellement opérationnelles

- Météo actuelle Open-Meteo (géocodage + cache + erreur réseau), rafraîchissement Wi-Fi.
- Média via `NotificationListenerService` + `MediaSessionManager` : titre, artiste, pochette, play/pause, précédent/suivant.
- Liste réelle des applications installées avec icônes et couleur dominante (`AppLoader`).
- Favoris, applications masquées, sélecteur d'apps avec recherche.
- 3 dispositions (Dock, Split, Focus), mode jour/nuit automatique.
- Thème : accent, secondaire, fond, surface, rayon, halo, échelle UI, police, forme d'icône, wallpaper.
- Réglages persistés en JSON, export/import, réinitialisation.
- Mode démo, verrouillage conduite (visuel), grosses cibles tactiles, réduction des animations.

## 2. Défauts constatés

### Design

1. **Grille de cartes uniforme** : même rayon, même poids visuel partout, aucune hiérarchie.
2. **Zones vides** : carte média et météo trop hautes pour leur contenu ; colonne droite du Split vide au milieu.
3. **Typographie par défaut** (Roboto) : aucune identité, horloge peu affirmée.
4. **Icônes d'apps en mode démo** = lettres colorées, ce qui donne l'impression d'un mockup.
5. **Réglages = longue liste** de 10 sections et ~1 060 lignes dans un seul fichier.
6. **Palette par défaut bleu/violet**, contraire à la demande d'explorer d'autres directions.
7. **Pas d'états** : chargement météo, absence de réseau, refus de permission média, app introuvable.

### Fonctionnel

1. **Média** : pas de barre de progression, pas de durée, pas de seek, pas de choix du lecteur, pas de gestion d'erreur.
2. **Météo** : actuelle seulement, pas d'horaires ni de prévisions journalières.
3. **Apps** : pas de catégories, dossiers, tri personnalisé ni historique.
4. **Profils** : les presets changent le thème, pas la disposition ni les widgets.
5. **Responsive** : seul un seuil `maxWidth < 720.dp` est géré ; portrait, ultra-large et tablettes non testés.
6. **Root/Magisk** : aucune intégration, même optionnelle (mode immersif, démarrage auto).
7. **Mode HOME** : la catégorie `HOME` est déclarée mais aucun parcours d'activation n'est expliqué dans l'app.

### Technique

1. `rememberClock()` met à jour un état **toutes les secondes** → recomposition de tout l'écran chaque seconde.
2. `rememberMedia()` interroge le `MediaSessionManager` **toutes les 2 s** depuis la composition.
3. `CarState` est instancié dans `remember` sans ViewModel : perte d'état au processus, pas de `SavedStateHandle`.
4. Fichiers trop gros : `SettingsScreen.kt` 1 060 lignes, `HomeScreen.kt` 826 lignes.
5. Aucune séparation repository/interface, aucun modèle d'erreur, aucun logging.
6. `QUERY_ALL_PACKAGES` est déclaré (acceptable en sideload, bloquant sur Play Store).
7. Tests limités à un format ; pas de lint, pas de tests instrumentés, pas d'émulateur en CI.
8. APK committé dans Git (`dist/`), ce qui alourdit l'historique.

## 3. Risques et contraintes

- **Android Auto** : impossible de remplacer l'app Google ou de signer avec le certificat Google.
  Car Studio reste une interface autonome (téléphone, autoradio Android, miroir).
- **Root** : toutes les fonctions root doivent être optionnelles et désactivées par défaut.
- **Sécurité routière** : pas de vidéo ni d'interaction complexe en conduite ; cibles ≥ 56 dp.
- **Permissions** : accès notifications (média) et paquets (apps) expliqués dans l'app.

## 4. Décision

La branche `car-studio-next` repart de `design-preview` et applique :

1. une direction artistique unique et testable (3 pistes explorées, une retenue) ;
2. une architecture `ViewModel + UiState + repositories` ;
3. des fonctionnalités réelles supplémentaires (progression média, météo horaire, profils) ;
4. un responsive paysage/portrait/ultra-large ;
5. une CI complète (lint, tests, captures, émulateur) et des artefacts.
