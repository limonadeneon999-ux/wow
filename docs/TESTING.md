# Tests

## Ce qui est testé

| Niveau | Fichier | Contenu |
|---|---|---|
| Logique JVM | `LogicTest` | météo, sérialisation, clés inconnues |
| Logique JVM | `PresetLogicTest` | unicité des palettes, Ivoire clair, contraste, parsing horaire |
| Robolectric | `ProfileTest` | enregistrer / appliquer / supprimer, persistance, nom vide |
| Captures UI | `ScreenshotTest` | 11 rendus : dock, split, focus, jour, ivoire, braise, néon, premium, picker, réglages |
| Captures UI | `ScreenshotMatrixTest` | portrait, compact 960×540, ultra-large 1600×720 |
| Instrumenté | `SmokeTest` | l'accueil affiche la grille ; les réglages s'ouvrent |

## Commandes

```bash
./gradlew testDebugUnitTest                 # tout (logique + captures)
./gradlew recordRoborazziDebug              # régénère app/build/screenshots
./gradlew connectedDebugAndroidTest         # appareil ou émulateur
```

Les captures sont écrites dans `app/build/screenshots/` et versionnées dans
`docs/screenshots/` (JPEG compressés) pour la documentation.

## CI

- `android-ci.yml` : `assembleDebug`, tests logiques, lint, artefacts APK + rapports.
- `ui-screenshots.yml` : `recordRoborazziDebug`, artefact des 17 captures.
- `android-emulator.yml` : tests instrumentés sur API 30 et 34, capture d'écran de l'émulateur.

## Ce qui n'est pas testé (honnêtement)

- **Aucun test sur véhicule réel** ni sur Pixel 8 Pro physique dans cette session.
- **Aucun test de performance** (temps de démarrage, mémoire, fluibilité sur autoradio lent).
- **Aucun test TalkBack** ni des tailles de police système.
- **Aucun test de la lecture média réelle** (dépend d'un appareil avec un lecteur actif).
- **Les workflows d'émulateur n'ont pas encore été exécutés** au moment d'écrire ces lignes ;
  ils sont prêts, leur premier passage validera la configuration.

## Bonnes pratiques

- Toute nouvelle palette doit passer `everyPresetHasContrastingText`.
- Tout nouveau champ de `ThemeSpec` doit avoir une valeur par défaut et rester sérialisable.
- Toute nouvelle disposition doit avoir au moins une capture dans `ScreenshotTest`.
- Les tests ne doivent pas dépendre du réseau : la météo est injectée par un cache factice.
