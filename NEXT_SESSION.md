# Prochaine session — état et priorités

## État actuel (v0.4.0)

- Branche de travail : `car-studio-next`.
- Design : Cuivre (défaut), Ivoire (clair), + 7 palettes. Police Sora. Accueil reconstruit.
- Réglages : profils nommés, recherche, aperçu, 3 matières de cartes, tokens avancés.
- Tests : 10 tests logiques, 3 tests profils, 17 captures, 2 smoke tests instrumentés.
- CI : 3 workflows (CI, captures, émulateurs).
- APK : `dist/car-studio-0.4.0-debug.apk`.

## À faire en priorité

1. Lancer les workflows sur GitHub et corriger ce qui casse.
   - `Android CI` doit produire l'APK et les tests.
   - `UI Screenshots` doit produire les 17 images.
   - `Android Emulator` doit passer sur API 30 et 34 (première exécution à valider).
2. Vérifier le rendu sur un vrai appareil / émulateur (surtout le mode clair et le portrait).
3. Découper `SettingsScreen.kt` (1060+ lignes) :
   - `SettingsAppearance.kt`, `SettingsHome.kt`, `SettingsData.kt`, `SettingsSetup.kt`.
4. Migrer `CarState` vers `ViewModel` + `StateFlow` (sans changer l'API publique des écrans).
5. Média : gérer plusieurs sessions (choix du lecteur actif).

## Commandes utiles

```bash
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
export ANDROID_HOME=/workspace/android-sdk
./gradlew assembleDebug
./gradlew recordRoborazziDebug
./gradlew testDebugUnitTest --tests "com.carstudio.app.LogicTest"
```

## Pièges connus

- `docs/screenshots/` est en JPEG ; les captures brutes restent dans `app/build/screenshots/`.
- `dist/*.apk` et `app/build/` sont ignorés par git : utiliser `git add -f` pour l'APK.
- Robolectric : `ScreenshotBase` injecte un cache météo factice ; ne pas dépendre du réseau.
- Les workflows installent `platforms;android-35` ; le projet compile en 35.
