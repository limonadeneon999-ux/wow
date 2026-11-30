# Journal de développement

## 2026-11-25 — Reprise du projet

- Analyse du zip Mistral fourni : archive corrompue (4 Ko, tronquée). Seul le `README.md` a pu
  être lu. Les effets décrits ont été reconstruits à partir du texte, pas copiés.
- Décision : ne pas promettre le remplacement d'Android Auto. Documenter précisément ce qui
  marche (AAOS, autoradio Android, miroir sur téléphone rooté).

## 2026-11-26 — Première passe design (v0.3)

- Ajout de `glassIntensity`, `grain`, `shadowDepth`, `metalSheen`, `ambientLight`, `borderGlow`.
- Preset Néon, fonds à halos, maquette HTML de comparaison.
- Critique interne : trop proche d'un « dashboard générique », l'utilisateur n'était pas convaincu.

## 2026-11-29 — Trois directions artistiques

- Génération de trois concepts (Aurora, Cuivre, Ivoire) via Chromium headless.
- Choix : Cuivre par défaut (chaleur, matière), Ivoire pour le mode clair (lisibilité au soleil).
- Le mode clair n'est pas un simple inverse : surfaces blanches, ombres réduites, icônes saturées.

## 2026-11-30 — Reconstruction de l'accueil (v0.4)

- `HomeScreen.kt` réécrit : en-tête horloge, `MediaPanel`, `WeatherPanel`, `AppsPanel`, `DockBar`.
- Média : progression, seek, contrôles réels, état vide expliqué avec lien vers les réglages.
- Météo : prévisions horaires, min/max, icônes Material (les glyphes Unicode manquaient dans Sora).
- Apps : glyphes par catégorie, appui long pour épingler, disposition `SpaceEvenly`.
- Tailles responsives : `short` (< 560 dp), portrait, compact, ultra-large.
- Correction : les icônes étaient délavées en mode clair (facteur de mélange adapté à la luminance).

## 2026-11-30 — Réglages et profils

- Section **Profils** : enregistrer, appliquer, supprimer une configuration complète.
- Nouveaux réglages : couleur tertiaire, mode clair/sombre/auto, style de carte, taille des icônes,
  chiffres tabulaires.
- `GlassCard` gère trois matières (verre, plein, contour).

## 2026-11-30 — Tests et CI

- `PresetLogicTest` (4), `ProfileTest` (3), captures Roborazzi dans 4 formats (17).
- `SmokeTest` instrumenté (2).
- Trois workflows : CI, captures, émulateurs API 30 / 34.
- Wrapper Gradle 8.9 ajouté pour des builds reproductibles.

## 2026-11-30 — Première CI complète

- `Android CI` : succès (APK 15,7 Mo, tests logiques, lint).
- `UI Screenshots` : succès (17 captures, 34 Mo d'artefacts).
- `Android Emulator` : succès sur API 30 et API 34 (tests instrumentés).
- La capture `screencap` du premier passage montrait le launcher en ANR : remplacée par une
  capture Compose fiable (`captureToImage`) exportée depuis le test.

## 2026-11-30 — Corrections après capture sur émulateur

La capture réelle a révélé quatre défauts invisibles sur les rendus Robolectric :
- la barre d'état recouvrait l'en-tête → ajout de `WindowInsets.safeDrawing` ;
- le widget média vertical chevauchait la progression → disposition horizontale unique ;
- les libellés d'apps se coupaient en portrait → tuiles verticales, 3 colonnes, icônes 45 dp ;
- le dock débordait à droite sur téléphone → variante compacte en icônes seules.

Autres ajustements : « auto » respecte désormais l'intention de la palette (Ivoire et Jour
restent clairs, les palettes sombres restent sombres), accent assombri sur fond clair,
pochette de secours claire en mode jour.

## Décisions notables

- **Pas de dépendance de police téléchargée** : Sora est embarquée, OFF/Apache compatible.
- **Pas de ViewModel pour l'instant** : dette assumée, documentée, à traiter ensuite.
- **Roborazzi plutôt qu'émulateur** pour les captures : rapide et déterministe.
- **Icônes météo Material** plutôt qu'Unicode : rendu garanti sur toutes les polices.
