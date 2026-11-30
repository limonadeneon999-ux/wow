# Architecture

## Vue d'ensemble

Car Studio est une application Android mono-module, écrite en Kotlin avec Jetpack Compose
(Material 3). Le code est organisé en quatre zones :

```
app/src/main/java/com/carstudio/app/
├── MainActivity.kt            # point d'entrée, edge-to-edge, insets
├── CarState.kt                # état applicatif observable + actions
├── data/
│   ├── CarSettings.kt         # modèle sérialisable de toute la configuration
│   ├── ThemeSpec.kt           # moteur de thème + presets + wallpapers
│   ├── SettingsRepository.kt  # persistance JSON (SharedPreferences)
│   ├── ProfileStore.kt        # profils nommés
│   ├── Weather.kt             # Open-Meteo, cache, prévisions horaires
│   ├── Media.kt               # MediaSession : snapshot + contrôles
│   ├── AppLoader.kt           # PackageManager : apps + couleur dominante
│   └── DemoApps.kt            # jeu d'apps factices pour le mode démo
├── media/MediaListenerService.kt
└── ui/
    ├── CarStudioApp.kt        # navigation Accueil / Réglages / Apps
    ├── HomeScreen.kt          # accueil + 4 dispositions + widgets
    ├── SettingsScreen.kt      # réglages expliqués, recherche, profils
    ├── AppPickerScreen.kt     # favoris / visibilité des apps
    ├── components/            # GlassCard, AppIcon, StatusPill, Background
    └── theme/                 # CarTheme, couleurs, typographie, formes
```

## Flux de données

```
SettingsRepository ──load──▶ CarState.settings ──▶ CarTheme ──▶ tous les composables
        ▲                        │
        │                        ├─ save() à chaque update
        └────save────────────────┘

ProfileStore ──▶ CarState.profiles ──▶ SettingsScreen (liste, appliquer, supprimer)

WeatherRepository ──cache/refresh──▶ HomeScreen.rememberWeather ──▶ WeatherPanel
MediaRepository   ──snapshot 1 s──▶ HomeScreen.rememberMediaSnapshot ──▶ MediaPanel
AppLoader         ──IO──────────▶ CarState.apps ──▶ AppsPanel / AppPicker
```

`CarState` est un objet unique créé dans `CarStudioApp` et passé aux écrans. Il expose
`settings: CarSettings` (immuable, remplacé à chaque modification) et des actions
(`update`, `updateTheme`, `launch`, `toggleFavorite`, `saveProfile`…). Ce n'est pas un
ViewModel : c'est volontaire pour garder le projet lisible sans framework. La contrepartie
est que l'état survit à la rotation uniquement parce qu'il est rechargé depuis le disque.

## Persistance

| Donnée | Fichier | Format |
|---|---|---|
| Configuration (thème, disposition, apps, météo, mode conduite) | `car_studio_settings` | JSON |
| Profils nommés | `car_studio_profiles` | JSON (liste) |
| Cache météo + géocodage | `car_studio_weather` | JSON |
| Favoris / masqués | dans la configuration | listes de packages |

`SettingsRepository` utilise `Json { ignoreUnknownKeys = true }` : un JSON plus ancien reste
lisible après ajout de champs, et un JSON plus récent ne casse pas une version antérieure.

## Threads

- Le chargement des apps et l'extraction des couleurs se font sur `Dispatchers.IO`.
- Les appels réseau météo sont sur `Dispatchers.IO`, avec timeouts de 8 s.
- Les snapshots média sont lus sur `Dispatchers.IO` toutes les 1 s (lecture en cours) ou 2,5 s.
- L'horloge se met à jour toutes les 20 s (1 s en mode analogique), la batterie toutes les 60 s.
- Aucune animation ni calcul lourd sur le thread principal au-delà du rendu Compose.

## Dispositions

`HomeScreen` mesure l'écran avec `BoxWithConstraints` :

- `portrait` (`maxHeight > maxWidth`) → colonne média / météo / apps / dock.
- `layout = "split"` → deux colonnes.
- `layout = "focus"` → grande horloge + widgets + grille.
- `layout = "dock"` (défaut) → bandeau média/météo, grille, dock.
- `maxWidth < 700.dp` → tuiles verticales et 3 colonnes ; `maxWidth < 620.dp` → dock compact.
- `maxHeight < 560.dp` → hauteurs réduites, tuiles denses, lecteur sans sous-titre.
- La grille d'apps mesure sa hauteur et ne devient défilante que si elle déborde.

## Décisions et compromis

- **Pas de DI** (Hilt/Koin) : le graphe est petit, les dépendances sont créées à la main.
- **Pas de bibliothèque réseau** : `HttpURLConnection` + `org.json` suffisent pour deux endpoints.
- **Pas de ViewModel** : état porté par `CarState`, persisté à chaque changement.
- **Pas de base de données** : la configuration tient dans quelques kilo-octets de JSON.
- **Roborazzi plutôt qu'un émulateur pour les captures** : rapide, déterministe, gratuit en CI.
- **Sora embarquée en 5 poids statiques** : rendu identique partout, pas de téléchargement.

## Faiblesses connues

- `SettingsScreen.kt` et `HomeScreen.kt` sont longs (> 1000 lignes pour les réglages) : à découper.
- `CarState` mélange état et actions ; un passage à `StateFlow` + ViewModel est prévu.
- Les tailles de widgets sont des constantes en dp, pas encore un système de grille complet.
- Le mode conduite verrouille l'interface mais ne détecte pas encore le mouvement réel.
