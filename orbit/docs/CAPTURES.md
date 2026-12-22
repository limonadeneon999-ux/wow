# Captures de référence d'ORBIT

Ces images ne sont pas des captures d'un Pixel 8 : elles sont **rendues hors
appareil** par `ScreenshotTest` (Robolectric, graphismes natifs, qualificateurs
`w411dp-h914dp-xxhdpi`, soit la largeur logique du Pixel 8 standard) avec un jeu
de données fixe. Elles servent de preuve visuelle reproductible : relancer les
tests régénère exactement les mêmes écrans.

## Régénérer

```bash
cd orbit
./gradlew :app:testDebugUnitTest --tests "com.orbit.pedometer.ui.ScreenshotTest"
python3 tools/screenshots.py   # convertit build/screenshots/*.png en docs/captures/*.webp
```

## Jeu de données

Semaine du 16 au 22 décembre 2026 : 3 100, 12 400, 9 050, 4 800, 11 500,
7 200 pas et 8 400 pas aujourd'hui, objectif 10 000. Aucune donnée n'est
inventée à l'exécution : ce jeu de données n'existe que dans les tests.

## Images

| Image | Écran | Ce qu'elle vérifie |
|---|---|---|
| ![Accueil sombre](captures/01-accueil-sombre.webp) | Accueil, thème sombre | Anneau de progression, date, pastille de série, trois tuiles, semaine |
| ![Accueil clair](captures/02-accueil-clair.webp) | Accueil, thème clair | Contraste du thème clair sur le même contenu |
| ![Accueil 200 %](captures/03-accueil-police-200.webp) | Accueil, police 200 % | Aucun texte tronqué : en-tête empilé, tuiles empilées |
| ![Statistiques](captures/04-statistiques.webp) | Statistiques | Cartes, régularité 30 jours, donut objectifs, fenêtres 7/30/90 |
| ![Historique](captures/05-historique.webp) | Historique | Calendrier réel, intensité, raccourcis de période sur une ligne |
| ![Réussites](captures/06-reussites.webp) | Réussites | Progression et réussites débloquées par les données réelles |
| ![Paramètres](captures/07-parametres.webp) | Paramètres | Objectifs, apparence, carte/radar, suivi, empreinte de l'APK |

## Ce que ces images ne prouvent pas

- Le rendu exact d'un Pixel 8 physique (densité réelle, sous-pixels, HDR).
- Les animations en mouvement (les captures figent la fin des transitions).
- Le comportement du capteur de pas, qui n'existe pas sur un émulateur.

Les tests matériels restent décrits dans `docs/TEST-MATERIEL.md`.
