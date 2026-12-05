# Prochaine session — état et priorités

## État actuel (v0.4.0)

- Branche de travail : `car-studio-next`.
- Design : Cuivre (défaut), Ivoire (clair), + 7 palettes. Police Sora. Accueil reconstruit.
- Réglages : profils nommés, recherche, aperçu, 3 matières de cartes, tokens avancés.
- Tests : 10 tests logiques, 3 tests profils, 17 captures, 2 smoke tests instrumentés.
- CI : 3 workflows (CI, captures, émulateurs).
- APK : `dist/car-studio-0.4.0-debug.apk`.

## Fait le 2026-12-05

- Réglages : grille en quinconce à deux colonnes dès 840 dp, aperçu compact et fidèle au thème
  (il restait sombre en mode clair), masqué sur les écrans bas. Palettes, choix et pastilles
  passent en `FlowRow` : plus rien n'est coupé à droite des cartes.
- Sélecteur d'apps : deux colonnes dès 840 dp (12 apps visibles sur autoradio), filtres
  Toutes / Favoris / Masquées avec compteurs, statut « Favori / Masquée » à la place du paquet.
- Météo : 4 jours récupérés, bandeau 3 jours quand la carte est haute ; contenu qui se compresse
  sur les cartes basses (les températures horaires étaient coupées sur l'autoradio).
- Média : réglage « Lecteur préféré » et prise en charge dans tout le pilotage.
- Écran de veille : horloge plein cadre après inactivité (2, 5 ou 10 min), captures
  `phone_idle` et `car_idle`.
- 24 captures Roborazzi (téléphone portrait/paysage, autoradio, veille).

## À faire en priorité

1. ~~Lancer les workflows et corriger ce qui casse.~~ Fait le 2026-11-30 :
   `Android CI`, `UI Screenshots`, `Android Emulator` (API 30 et 34) sont verts.
2. Vérifier le rendu sur un vrai appareil / émulateur (surtout le mode clair et le portrait).
3. Découper `SettingsScreen.kt` (1200+ lignes) :
   - `SettingsAppearance.kt`, `SettingsHome.kt`, `SettingsData.kt`, `SettingsSetup.kt`.
4. Migrer `CarState` vers `ViewModel` + `StateFlow` (sans changer l'API publique des écrans).
5. ~~Média : gérer plusieurs sessions~~ Fait (réglage « Lecteur préféré »).
6. Ajouter une capture des réglages défilés (section Média / Lecteur préféré) via
   `performScrollToNode` pour vérifier la nouvelle carte.
7. Prévoir un mode « capture » pour l'écran de veille (délai court) dans les tests instrumentés.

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
