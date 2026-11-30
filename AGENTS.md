# AGENTS.md — mémoire du projet

## Identité

- **Projet** : Car Studio, une interface de voiture Android (Kotlin + Jetpack Compose).
- **Dépôt** : `limonadeneon999-ux/wow`, branche de travail **`car-studio-next`**.
  La branche `car-studio` est l'arbre orphelin autonome d'origine ; `car-studio-next` reprend
  le travail en cours. Toujours pousser sur GitHub (règle permanente de l'utilisateur).
- **Utilisateur** : francophone. Interface, documentation et messages en français.
- **But** : un vrai launcher d'écran de voiture, très personnalisable, qui remplace
  *l'expérience* Android Auto (et non l'app Google).

## Contrainte structurante (ne pas oublier)

Android Auto côté autoradio n'accepte que des composants signés par Google. On ne peut pas
remplacer l'app Google sur un autoradio d'origine. Les voies réelles sont :
1. miroir d'écran sur téléphone rooté (Screen2Auto, ScreenOnAuto, KM Auto…) ;
2. autoradio Android aftermarket / Android Automotive (AAOS) : installation native ;
3. récepteur ouvert type Crankshaft / OpenAuto (Raspberry Pi).

Ne jamais promettre un remplacement de l'app Google sur un autoradio de série.

## Compiler et tester

Le wrapper Gradle 8.9 est fourni (`./gradlew`).

```bash
export ANDROID_HOME=/workspace/android-sdk
export ANDROID_SDK_ROOT=/workspace/android-sdk
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64

./gradlew assembleDebug             # APK debug
./gradlew testDebugUnitTest         # logique + captures Roborazzi
./gradlew recordRoborazziDebug      # app/build/screenshots/
./gradlew lintDebug
./gradlew connectedDebugAndroidTest # émulateur / appareil
```

Le JDK peut manquer après un redémarrage du bac à sable :
`sudo apt-get install -y openjdk-21-jdk-headless`.

Versions : AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.10.01, compileSdk 35, minSdk 26,
versionName 0.4.0.

## Architecture

- `data/ThemeSpec.kt` : modèle de thème, 9 presets, fonds d'écran.
- `data/CarSettings.kt` : réglages complets (JSON).
- `data/SettingsRepository.kt` : persistance SharedPreferences + kotlinx.serialization.
- `data/ProfileStore.kt` : profils nommés (configuration complète).
- `data/AppLoader.kt` : apps installées via PackageManager, couleur dominante.
- `data/Weather.kt` : Open-Meteo, cache, prévisions horaires, option Wi-Fi uniquement.
- `data/Media.kt` + `media/MediaListenerService.kt` : média via MediaSession.
- `CarState.kt` : état observable + actions (update, launch, favoris, profils, import/export).
- `ui/theme/CarTheme.kt` : ColorScheme, Typography (Sora), Shapes, `LocalThemeSpec`.
- `ui/HomeScreen.kt` : en-tête, MediaPanel, WeatherPanel, AppsPanel, DockBar, 4 dispositions.
- `ui/SettingsScreen.kt` : sections expliquées, recherche, aperçu, profils, import/export.
- `ui/AppPickerScreen.kt` : favoris et visibilité des apps.
- `ui/components/` : GlassCard (3 matières), AppIcon, StatusPill, Background.

## Conventions

- Textes visibles en français, ton direct, chaque réglage = titre + explication + valeur.
- Pas de dépendance hors androidx + kotlinx.serialization.
- Couleurs stockées en `Long` ARGB (0xAARRGGBB), converties via `Color(long)`.
- Éviter les API Material3 expérimentales : boutons et chips dessinés à la main.
- Un nouveau champ de `ThemeSpec` doit avoir une valeur par défaut et un contrôle dans les réglages.
- Vérifier compilation **et** tests avant tout commit.
- Les captures brutes (`app/build/screenshots/`) sont copiées en JPEG dans `docs/screenshots/`.

## Pièges connus

- `dist/*.apk` et `build/` sont dans `.gitignore` : `git add -f` pour l'APK.
- Roborazzi : `ScreenshotBase` injecte un cache météo factice ; pas de réseau dans les tests.
- Les glyphes Unicode météo ne sont pas dans Sora : utiliser les icônes Material.
- Les icônes d'apps doivent rester saturées en mode clair (facteur basé sur `luminance()`).
- `SettingsScreen.kt` est long (> 1000 lignes) : découpage prévu, ne pas l'allonger sans raison.

## État (v0.4.0)

- Design refait : Cuivre par défaut, Ivoire clair, Sora, accueil reconstruit, cartes 3 matières.
- Profils nommés opérationnels, nouveaux réglages (tertiaire, schéma, style de carte, icônes).
- Tests : 10 logiques, 3 profils, 17 captures, 2 instrumentés.
- CI : `android-ci.yml`, `ui-screenshots.yml`, `android-emulator.yml`.
- Prochaines étapes : exécuter/valider la CI, découper les écrans, ViewModel + StateFlow.

## Pièges de la CI visuelle

- `reactivecircus/android-emulator-runner` exécute le `script` **ligne par ligne** : pas de
  continuation `\` sur plusieurs lignes, tout tenir sur une ligne.
- Maven Central renvoie parfois `429` : `connectedDebugAndroidTest` a une seconde tentative.
- Après les tests, Gradle désinstalle l'app : le workflow la réinstalle, ferme le launcher
  (ANR fréquent sur l'émulateur) puis capture l'écran.
- `enableEdgeToEdge()` avec les styles par défaut applique un voile blanc sous la barre de
  navigation quand le système est en mode clair. Utiliser des scrims transparents et piloter
  `isAppearanceLight{Status,Navigation}Bars` depuis la luminance du fond de l'app.
- Les rendus Robolectric (1280×720, 960×540, 1080×2200) ne montrent ni les insets ni les vraies
  densités : toujours confirmer un changement de mise en page sur la matrice d'émulateurs.
