# Car Studio

**Une interface de voiture que tu dessines toi-même.**

Car Studio est une app Android native (Kotlin + Jetpack Compose) conçue pour l'écran d'une voiture :
un accueil par widgets, un moteur de thème très poussé, des profils, et des réglages expliqués un par un.

![Accueil Cuivre](docs/screenshots/home_dock.jpg)

## Android Auto : ce qui est possible, et ce qui ne l'est pas

Il faut être clair, parce que c'est le cœur du projet.

**On ne peut pas remplacer l'app Android Auto de Google sur un autoradio d'origine.** Android Auto
est un système fermé : côté voiture, l'autoradio n'accepte que des composants signés par Google.
Modifier l'APK ne suffit pas — sans la signature Google, l'autoradio refuse la connexion. Aucune
app tierce, rootée ou non, ne peut contourner ça sur un head unit d'origine.

**Ce qui marche vraiment :**

| Contexte | Ça marche ? | Comment |
|---|---|---|
| Autoradio Android aftermarket, Android Automotive (AAOS) | **Oui, nativement** | Installer l'APK, la définir comme écran d'accueil |
| Téléphone rooté + autoradio d'origine | **Oui, via miroir d'écran** | Une app de miroir (Screen2Auto, ScreenOnAuto, KM Auto…) affiche Car Studio en plein écran dans Android Auto |
| Autoradio d'origine, sans root | Non | Seules les apps qui implémentent les modèles Android Auto (média, messagerie, navigation) sont affichées |
| Raspberry Pi + Crankshaft / OpenAuto | Oui (récepteur ouvert) | Ces récepteurs acceptent un certificat non-Google |

**Ce que Car Studio apporte :** une interface qui ressemble à ce que tu veux, qui affiche **toutes**
les apps installées, qui lit la vraie météo et le vrai lecteur média, et qui se règle dans les moindres
détails — sans passer par les restrictions d'Android Auto. Sur un autoradio Android ou via un miroir,
c'est un vrai launcher. Voir [`docs/DEVICE_COMPATIBILITY.md`](docs/DEVICE_COMPATIBILITY.md).

## Aperçu

| Cuivre (défaut) | Ivoire (clair) | Aurore |
|---|---|---|
| ![Cuivre](docs/screenshots/home_dock.jpg) | ![Ivoire](docs/screenshots/home_ivoire.jpg) | ![Aurore](docs/screenshots/home_split.jpg) |

| Focus | Néon | Braise |
|---|---|---|
| ![Focus](docs/screenshots/home_focus.jpg) | ![Néon](docs/screenshots/home_neon.jpg) | ![Braise](docs/screenshots/home_ember.jpg) |

| Portrait | Ultra-large | Compact 960×540 |
|---|---|---|
| ![Portrait](docs/screenshots/matrix_portrait_dock.jpg) | ![Ultra-large](docs/screenshots/matrix_ultrawide_dock.jpg) | ![Compact](docs/screenshots/matrix_compact_dock.jpg) |

Réglages et sélecteur d'applications, rendus aux trois tailles de référence :

| Téléphone portrait | Téléphone paysage | Autoradio 1280 × 720 |
|---|---|---|
| ![Réglages](docs/screenshots/phone_settings.jpg) | ![Réglages paysage](docs/screenshots/phone_settings_land.jpg) | ![Réglages autoradio](docs/screenshots/car_settings.jpg) |
| ![Apps](docs/screenshots/phone_picker.jpg) | ![Apps paysage](docs/screenshots/phone_picker_land.jpg) | ![Apps autoradio](docs/screenshots/car_picker.jpg) |

Captures prises sur émulateur (Pixel 6, Android 11 et 14) par la CI, à chaque changement d'interface :

| ![Android 11](docs/screenshots/emulator_api_30.jpg) | ![Android 14](docs/screenshots/emulator_api_34.jpg) |
|---|---|

| Réglages | Applications | Mode jour |
|---|---|---|
| ![Réglages](docs/screenshots/settings.jpg) | ![Applications](docs/screenshots/app_picker.jpg) | ![Jour](docs/screenshots/home_day.jpg) |

Toutes ces images sont générées par les tests, à partir du vrai code Compose
(`./gradlew recordRoborazziDebug`) — aucune maquette.

## Ce qu'il y a dedans (v0.4)

### Accueil
- **Trois dispositions** : `Dock` (média + grille + dock d'actions), `Split` (grille + infos),
  `Focus` (grande horloge + widgets). Une disposition portrait automatique.
- **Horloge** lisible à distance, chiffres tabulaires, date en français, salutation selon l'heure.
- **Widget média réel** : pochette, titre, artiste, progression, lecture/pause, précédent/suivant,
  lecture d'une position précise. Source : `MediaSession` du téléphone.
- **Widget météo réel** : température, ressenti, min/max, prévisions horaires puis trois jours, icônes dessinées.
- **Écran de veille** : après inactivité, une horloge plein cadre avec la météo et la piste en cours ; un contact ramène au tableau de bord.
- **Lecteur préféré** : quand Spotify et YouTube Music tournent en même temps, Car Studio pilote celui que tu choisis.
  Source Open-Meteo, cache local, rafraîchissement réglable, option Wi-Fi uniquement.
- **Toutes les apps installées** : icône réelle (couleur dominante extraite), nom ; appui long pour
  épingler aux favoris ; grille qui s'adapte au nombre d'apps.
- **Dock d'actions** : Navigation, Musique, Téléphone, Toutes les apps. Chaque action ouvre la
  première app compatible réellement installée.

### Design
- **Neuf palettes** prêtes à l'emploi : Cuivre, Ivoire, Aurore, Forêt, Néon, Graphite, Braise,
  Océan, Jour.
- **Moteur de thème** : accent, secondaire, tertiaire, fond, surface, texte, angles, halos, échelle
  d'interface, police (Sora par défaut), forme des icônes, mode clair/sombre/auto.
- **Effets premium** : verre, grain, profondeur d'ombre, reflet métallique, lumière ambiante,
  bordure lumineuse, style de carte (verre / plein / contour).
- **Typographie éditoriale** : échelle construite sur Sora (300 → 700), titres serrés, libellés
  espacés, chiffres tabulaires.

### Réglages et personnalisation
- **Chaque option est expliquée** : titre, description en français simple, valeur en temps réel.
- **Recherche instantanée** dans tous les réglages (titre + description + mots-clés).
- **Aperçu en direct** en haut de l'écran de réglages.
- **Profils nommés** : enregistrer, appliquer, supprimer une configuration complète (thème,
  disposition, apps, météo). Persistants entre les lancements.
- **Export / import JSON** du thème, réinitialisation.
- **Mode démo** : des apps factices pour juger le rendu sans voiture.
- **Mode conduite** : verrouillage des interactions, cibles tactiles larges.

### Technique
- Kotlin, Jetpack Compose Material 3, aucune dépendance lourde (pas de DI, pas de réseau tiers).
- Persistance locale JSON via `SharedPreferences`.
- Interface adaptative : paysage large, portrait, 960×540, 1600×720, toutes densités.
- Tests : logique (JVM) + captures UI (Roborazzi, 4 formats) + tests instrumentés (émulateur).
- CI GitHub Actions vérifiée : build + tests + lint, 17 captures, tests instrumentés API 30 et 34.

## Installer

Télécharger l'APK le plus récent dans les artefacts GitHub Actions (`car-studio-debug-apk`) ou dans
[`dist/`](dist/), puis :

```bash
adb install -r car-studio-debug.apk
```

Au premier lancement :
1. Accorder l'accès aux notifications (nécessaire pour lire le lecteur média).
2. Choisir une ville dans **Réglages → Météo**.
3. Dans **Réglages → Applications**, épingler les apps utiles.
4. Sur un autoradio Android : définir Car Studio comme écran d'accueil.

## Compiler et tester

Prérequis : JDK 21, Android SDK (compileSdk 35), Gradle 8.9 (le wrapper est fourni).

```bash
./gradlew assembleDebug              # APK debug
./gradlew testDebugUnitTest          # tests logiques + captures Roborazzi
./gradlew recordRoborazziDebug       # régénère les captures dans app/build/screenshots
./gradlew lintDebug                  # lint Android
./gradlew connectedDebugAndroidTest  # tests instrumentés (émulateur/appareil)
```

La CI couvre tout cela automatiquement : voir [`.github/workflows/`](.github/workflows).

## Documentation

- [Architecture](docs/ARCHITECTURE.md) — couches, flux de données, décisions.
- [Design system](docs/DESIGN_SYSTEM.md) — concept, jetons, composants, typographie.
- [Feuille de route](docs/DEVELOPMENT_ROADMAP.md) — fait / en cours / ensuite.
- [Journal de développement](docs/DEVELOPMENT_LOG.md) — décisions datées.
- [Tests](docs/TESTING.md) — ce qui est couvert, ce qui ne l'est pas encore.
- [Compatibilité appareils](docs/DEVICE_COMPATIBILITY.md) — AA, AAOS, miroir, root.
- [Sécurité et vie privée](docs/SECURITY.md) — permissions, données, réseau.
- [Analyse du projet](docs/ANALYSIS.md) — pourquoi cette approche.

## Limites connues

- L'app n'a pas été testée sur un véhicule réel ni sur un Pixel 8 Pro physique. Elle est validée
  par les tests instrumentés sur émulateurs API 30 et 34 (CI verte), pas en conditions routières.
- La météo dépend d'Open-Meteo (gratuit, sans clé) et du réseau.
- Le média dépend de l'accès aux notifications et d'un lecteur compatible.
- Le mode jour utilise des surfaces claires ; certains fonds très colorés restent à affiner.
- Android Auto d'origine ne peut pas être remplacé (voir plus haut).

## Licence

Voir [LICENSE](LICENSE).
