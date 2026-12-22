# Journal de mission — ORBIT V1.1 « The Night Shift »

Branche : `feature/orbit-v1.1-map-reliability` (depuis `feature/pixel8-pedometer`).
Environnement : conteneur Linux, **pas de KVM**, donc **aucun émulateur** et
**aucun téléphone connecté**. Tout ce qui est écrit ici a réellement été
exécuté ; rien n'est simulé.

## Phase 0 — Inspection (réel)

- Dépôt `limonadeneon999-ux/wow`, HEAD `e1d887f` sur
  `feature/pixel8-pedometer`, aucune modification locale non commitée.
- `main` intacte (`578431f`), jamais touchée.
- Réseau sortant disponible : Maven Central, tuiles OSM (HTTP 200).
- Aucun `/dev/kvm` → décision : tests JVM/Robolectric, audit d'arbre de
  sémantique, pas de capture GPU (déjà constaté à la mission précédente).
- SDK 35, AGP 8.7.3, Kotlin 2.0.21, Gradle 8.11.1.

## Phase 1 — Carte géographique réelle (réalisé)

Dépendance ajoutée : `org.maplibre.gl:android-sdk:11.13.5` (BSD-2, sans clé),
`okhttp:4.12.0` (transitif, utilisé pour le User-Agent).

Fichiers créés :
- `ui/map/OsmMapStyle.kt` : style raster OSM, HTTPS, attribution obligatoire,
  réglages d'assombrissement pour le thème sombre.
- `ui/map/OrbitWalkMap.kt` : `MapView` MapLibre dans Compose, cycle de vie
  complet, source GeoJSON pour le tracé, halos et marqueurs (couches ligne et
  cercle), caméra suiveuse avec throttle 2,5 s, détection du geste utilisateur.
- `ui/map/NetworkStatus.kt` : détection réseau pour basculer en radar.
- `OrbitApplication` : `MapLibre.getInstance` + intercepteur OkHttp posant
  `User-Agent: ORBIT-Pedometer/1.1 (...)`.

Conformité politique OSM :
- HTTPS uniquement, aucun préchargement, aucune fonction hors ligne,
  attribution « © OpenStreetMap contributors » affichée en permanence ;
- User-Agent applicatif explicite ;
- aucune clé d'API, aucun compte, aucun envoi du parcours.

Le radar ORBIT existant est conservé : bascule Carte / Radar pendant la
marche et dans les paramètres.

## Phase 2 — Mode marche V2 (réalisé)

Moteur (`WalkSessionTracker`) :
- rejet des sauts GPS impliquant plus de 8 m/s, avec réancrage sans distance
  inventée (compteur `resyncs`) ;
- rejet des points de précision > 35 m et des points trop proches ;
- temps en mouvement réel, vitesse maximale, précision GPS exposée ;
- vitesse instantanée lissée, remise à zéro après 8 s sans point.

Données : Room v3 (`movingMillis`, `maxSpeedMps`) avec migration 2 → 3
vérifiée ; tracé horodaté (`lat,lng,temps`) rétrocompatible avec l'ancien
format.

Interface :
- tableau de bord : durée, temps en mouvement, distance, pas, vitesse
  actuelle, vitesse moyenne, vitesse max, allure moyenne ;
- pastille GPS avec précision réelle, état « recherche du signal » ;
- bascule Carte / Radar, bouton recentrer, attribution ;
- confirmation avant de terminer ;
- écran de résumé après la marche (carte + métriques) ;
- écran de détail d'une marche passée avec fractions kilométriques calculées
  sur les horodatages réels.

Fiabilité :
- GPS coupé pendant les pauses (batterie) ;
- notification de marche limitée à une mise à jour toutes les 5 s ;
- brouillon de marche écrit sur disque (tracé en ajout, totaux toutes les
  5 s) et **récupéré au démarrage** si le processus a été tué.

## Phase 3 — Records, widget, bilan du soir (réalisé)

- `WalkStats` : marches totales, distance totale, plus longue marche,
  meilleure vitesse moyenne (référence exigeant ≥ 10 min et ≥ 300 m).
- `HistoryStats` : comparaison avec la **semaine précédente** (pas de
  pourcentage inventé si la semaine précédente est vide).
- Carte « Records de marche » dans Statistiques, comparaison hebdomadaire
  sur l'accueil.
- Widget d'écran d'accueil 4 × 2 : pas, objectif, jauge, distance, appui
  pour ouvrir l'application.
- Bilan du soir : un seul message par jour après 20 h, canal dédié,
  mémorisé dans DataStore (aucun doublon après redémarrage).
- Durcissement : `usesCleartextTraffic="false"`.

## Phase 4 — Tests (réel)

`gradle :app:testDebugUnitTest` : **146 tests, 0 échec**.

Nouveaux tests :
- `WalkGpsQualityTest` (8) : saut aberrant, resynchronisation, doublon,
  précision insuffisante, perte de signal, plafond de vitesse, temps en
  mouvement, cohérence des totaux ;
- `WalkSplitsTest` (5) : fractions réelles, absence d'horodatage, tracé court,
  allure nulle, encodage rétrocompatible ;
- `OsmMapStyleTest` (8) : attribution, HTTPS, absence de clé, conformité,
  substitution d'URL, styles clair/sombre, zoom maximal, User-Agent ;
- `WalkStatsTest` / `WeeklyComparisonTest` (10) : records de marche,
  références minimales, comparaison hebdomadaire, fenêtres de dates ;
- `WalkScreenTest` (+1) : rendu du résumé de marche avec les valeurs réelles.

## Phase 5 — APK (réel)

`gradle :app:assembleDebug` → BUILD SUCCESSFUL.

- Fichier : `dist/ORBIT-Pedometer-debug.apk`
- Version : 1.1.0 (code 2), `minSdk` 26, `targetSdk` 35
- Taille : 37 Mo, ABIs `arm64-v8a` + `x86_64`, `libmaplibre.so` présent
- Signature : clé de debug Android (`apksigner verify` : OK)
- SHA-256 : `29d8cc06cbea90e5f42c0379ab44a1459f14802fee1e97668e27d4c4964c0bc9`
- Permissions : ACTIVITY_RECOGNITION, localisation, services de premier plan
  (health/location), notifications, boot, INTERNET et ACCESS_NETWORK_STATE
  (tuiles), `usesCleartextTraffic=false`.

## Limites honnêtes

- Aucun test sur appareil physique ni émulateur : le rendu réel de la carte,
  la consommation GPS et le comportement écran éteint restent à valider sur
  un Pixel 8.
- Les tuiles OSM nécessitent un réseau ; hors ligne, ORBIT bascule sur le
  radar et le dit.
- Si OpenStreetMap limite le débit (politique d'usage), la carte peut
  afficher des tuiles manquantes ; l'application reste fonctionnelle.
