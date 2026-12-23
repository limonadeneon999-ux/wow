# Documentation technique — ORBIT

Ce document décrit le fonctionnement réel du compteur de pas, la gestion des
journées, le service d'arrière-plan, le mode marche et les décisions
techniques prises.

---

## 1. Comptage des pas

### 1.1 Capteur utilisé

`Sensor.TYPE_STEP_COUNTER` : capteur matériel basse consommation présent sur
le Pixel 8. Il fournit un **total cumulé depuis le dernier démarrage du
téléphone**, en `Float`, et continue de compter écran éteint.

`TYPE_STEP_DETECTOR` n'est pas utilisé : il émet un événement par pas, mais
impose un réveil du processeur à chaque pas et ne fournit aucun total
récupérable après une interruption. Le compteur cumulé est plus économe et
plus robuste.

### 1.2 Algorithme (`StepCounterEngine`)

Pour chaque lecture `(valeur, date de l'événement, signature de démarrage)` :

1. **Lecture invalide** (valeur non finie, négative, ou supérieure à
   20 000 000) : elle est ignorée, le compteur ne bouge pas.
2. **Première lecture** : la valeur devient la référence, `delta = 0`. Aucun
   pas n'est inventé.
3. **Valeur inférieure à la référence** (le capteur est reparti de zéro) :
   `delta = valeur`, indicateur `sensorReset`, journée marquée `approximate`.
4. **Valeur identique** : `delta = 0`.
5. **Valeur supérieure** : `delta = valeur - référence`. Une valeur cumulée
   élevée est **normale** après quelques semaines d'allumage : elle n'est
   jamais interprétée comme un redémarrage.
6. **Plausibilité** : un delta supérieur à 45 000 pas par jour d'écart (plafond
   500 000) est ramené à cette limite et la journée est marquée `approximate`.
7. **Plafond quotidien** : le total du jour est borné à 200 000 pas ; au-delà,
   la journée est marquée `approximate`.
8. Le total du jour et la durée active sont mis à jour, puis l'état est
   persisté.

La signature de démarrage (`now - elapsedRealtime`) reste enregistrée pour le
diagnostic, mais elle **ne déclenche plus** de remise à zéro : une correction
d'heure par le réseau ferait sinon passer des milliers de pas cumulés pour des
pas du jour.

Temps actif : si l'écart entre deux lectures ne dépasse pas 2 minutes, le temps
n'est ajouté que si la cadence atteint 55 pas/minute. Au-delà (jusqu'à 6 h), on
estime 1 seconde par pas, borné par l'écart réel et par 4 h pour une seule
lecture. Au-delà de 6 h sans lecture, la journée est marquée `approximate`. Une
nuit ou une interruption n'est donc jamais comptée comme de l'activité.

### 1.3 Changement de journée

À chaque lecture, la date locale est comparée à `TrackerState.day`.

- Si elle change, la journée en cours est clôturée avec son objectif et son
  état, puis l'état repart à zéro pour la nouvelle journée.
- Une seule journée est clôturée par lecture (pas de boucle), mais
  `closeDayIfNeeded()` (appelé au retour au premier plan et par le service)
  rattrape le cas d'une application restée fermée plusieurs jours.
- Un retour en arrière de l'horloge (fuseau, heure manuelle) ne détruit
  jamais la journée en cours : elle continue de s'accumuler.

### 1.4 Interruptions et redémarrage

- L'état du moteur est enregistré dans `tracker_state` à chaque lecture.
- Après une mort du processus, la première lecture reprend la référence
  enregistrée : **les pas accumulés entre-temps sont récupérés** puisque le
  capteur fournit un total cumulé.
- Après un redémarrage du téléphone, le capteur cumulé repart de zéro : la
  première lecture est inférieure à la référence, donc `delta = valeur`, et la
  journée est marquée estimée. Les pas faits entre le redémarrage et cette
  première lecture sont ainsi récupérés. Si le téléphone redémarre et que la
  nouvelle valeur dépasse l'ancienne référence, le delta est sous-estimé —
  jamais inventé.
- À l'arrêt du service, le dernier lot de pas (jusqu'à 5 s) est écrit de façon
  synchrone avant la destruction : la fermeture de l'interface, un arrêt par
  Android ou la fin d'une session ne perdent pas de pas.

### 1.5 Ce qui n'est pas promis

Si le capteur matériel cesse d'émettre (économiseur extrême, capteur
défaillant), ORBIT ne peut pas compter. L'application n'utilise ni
l'accéléromètre en continu ni de réveils artificiels pour contourner le
système.

---

## 2. Service de premier plan (suivi quotidien)

`StepTrackingService` :

- type `health` (Android 14+), permission `FOREGROUND_SERVICE_HEALTH` et
  `ACTIVITY_RECOGNITION` ;
- notification permanente silencieuse, actions Pause / Reprendre / Arrêter ;
- enregistre le capteur, écrit chaque lecture dans Room via
  `StepsRepository` (mutex + transaction), met à jour la notification toutes
  les 5 pas ;
- programmé pour se relancer après redémarrage (`BootReceiver`, si la
  permission est accordée et le suivi non suspendu).

Batterie : un seul capteur matériel, aucun GPS, aucun wakelock, aucune
animation en arrière-plan. Le service est arrêté si l'utilisateur suspend le
suivi.

---

## 3. Mode marche

### 3.1 Session

`WalkSessionService` (type `location`, ou `health` si la localisation est
refusée) démarre une session :

- pas : delta du podomètre depuis le début de la session (le total du jour
  reste la source de vérité) ;
- chrono : temps actif, pauses exclues ;
- GPS : `LocationManager` (GPS + réseau), filtré :
  - précision ≤ 35 m ;
  - points espacés d'au moins 2,5 m (anti-doublon) ;
  - saut impliquant plus de 8 m/s rejeté **sans ajouter de distance** : le
    point devient la nouvelle référence (resynchronisation après perte de
    signal), comptée dans `resyncs` ;
  - maximum 3 000 points ;
  - GPS coupé pendant les pauses (aucun point accepté, aucune batterie
    consommée pour rien) ;
- distance : distance GPS cumulée si elle dépasse 5 m, sinon
  `pas × longueur de foulée` ;
- vitesse moyenne : distance / temps actif ;
- vitesse actuelle : lissée sur les derniers points GPS (expiration après
  8 s sans signal), ou estimée sur une fenêtre de 8 s de pas sans GPS ;
- temps en mouvement : intervalles crédités uniquement quand la vitesse
  dépasse 0,35 m/s (GPS) ou qu'un pas est détecté (plafonné à 5 s par
  intervalle) ;
- vitesse maximale : maximum des vitesses lissées, plafonné à 8 m/s.

`WalkSessionTracker` est un moteur pur, testé sur JVM.

### 3.2 Carte réelle (V1.1)

`OrbitWalkMap` (MapLibre 11.13.5) affiche le parcours sur de vraies tuiles
OpenStreetMap :

- style raster construit par `OsmMapStyle` : HTTPS uniquement, zoom maximal
  19, attribution obligatoire, réglages d'assombrissement en mode sombre ;
- `MapLibre.getInstance()` et l'intercepteur OkHttp (User-Agent
  `ORBIT-Pedometer/1.1`) sont installés dans `OrbitApplication` ;
- sources GeoJSON : tracé, point de départ, position courante ; couches
  ligne (halo + trait) et cercle ;
- caméra suiveuse : zoom 15,5 à 18,5, déplacement limité à une animation
  toutes les 2,5 s ; un geste de l'utilisateur désactive le suivi et un
  bouton « Recentrer » le réactive ;
- cycle de vie complet (`onStart/onResume/onPause/onStop/onDestroy`) ;
- carte statique (résumé, détail) : gestes désactivés pour ne pas voler le
  défilement.

Hors ligne (ou si le réseau manque), `WalkScreen` bascule sur le radar local
et l'indique. Le mode « Radar » des paramètres n'effectue aucune requête.

Conformité politique OSM : HTTPS, User-Agent applicatif, attribution
permanente, aucun préchargement, aucune clé, aucun usage hors marche.

### 3.2 bis Tracé radar (repli hors ligne)

`RouteProjection` projette latitude/longitude vers l'écran :

- nord en haut ;
- échelle identique en X et Y, longitude corrigée par `cos(latitude)` ;
- marge de 18 dp, barre d'échelle métrique calculée à partir des mètres par
  pixel réels.

`RouteMap` dessine le tracé au Canvas : halo néon, dégradé cyan → violet →
turquoise, marqueur de départ, position actuelle pulsante, anneaux radar et
balayage rotatif. Ce mode ne contacte aucun serveur.

### 3.3 Persistance

À l'arrêt (bouton confirmé, notification ou destruction du service), la
session est enregistrée dans `walk_sessions` (durée, temps en mouvement,
pas, distance, vitesses moyenne et maximale, tracé horodaté).

Filet de sécurité : `WalkDraftStore` ajoute chaque point GPS dans
`filesDir/walk_draft_route.csv` et réécrit les totaux toutes les 5 s. Si le
processus est tué, `OrbitViewModel` reconstitue la marche au démarrage
suivant, l'enregistre et prévient l'utilisateur. Seules les dernières
secondes peuvent manquer.

L'écran de marche liste les dernières marches ; chaque carte ouvre un écran
de détail (carte statique, métriques, fractions kilométriques calculées à
partir des horodatages réels — aucune allure inventée).

---

## 4. Modèle de données (Room, version 3)

| Table | Rôle |
|---|---|
| `day_records` | une ligne par journée : pas, objectif, temps actif, estimation, date de mise à jour |
| `tracker_state` | état unique du moteur (journée, pas, dernière valeur capteur, signature de démarrage) |
| `achievement_unlocks` | date de déblocage de chaque réussite |
| `walk_sessions` | marches terminées : tracé horodaté, temps en mouvement, vitesse maximale |

Migrations :
- `1 → 2` : ajout de `walk_sessions`, sans perte de l'historique ;
- `2 → 3` : ajout de `movingMillis` et `maxSpeedMps` (valeurs par défaut 0,
  donc les marches existantes restent lisibles).

Le SQL de migration correspond exactement au schéma généré par Room
(`app/schemas/.../3.json`).

Préférences (DataStore) : objectif, thème, notifications, longueur de
foulée, suivi suspendu, fond de marche (carte / radar), dernier jour du
bilan notifié.

---

## 5. Interface

- Thème maison (`OrbitTheme`) avec palette personnalisée exposée par
  `LocalOrbitPalette`, mode sombre par défaut, clair et automatique.
- Composants dessinés à la main : anneau orbital, odomètre, cartes verre,
  glyphes, graphiques en aires, donut, constellation, tracé GPS.

### Comment le service de suivi est testé sans appareil

`StepTrackingServiceTest` construit le service avec `Robolectric.buildService`,
lui fournit de vrais `SensorEvent` via `ShadowSensorManager.createSensorEvent`,
puis observe des signaux concrets : écouteur enregistré, notification de
premier plan, texte de notification, lignes en base, notifications d'objectif.

Deux règles rendent ces tests fiables :

- attendre un signal observable plutôt que dormir un temps fixe
  (`await { ... }` avec plafond de 5 s) ;
- passer par `runBlocking(Dispatchers.IO)` pour Room et DataStore, car
  Robolectric exécute les tests sur le fil principal.

`BootReceiverTest` envoie une vraie diffusion `BOOT_COMPLETED` : c'est le
récepteur déclaré dans le manifeste qui répond, et le service relancé est lu
dans `ShadowApplication`.

`WalkSessionServiceTest` démarre le service de marche, lui livre une position
via `ShadowLocationManager`, lui injecte de vrais pas par `StepsRepository` et
vérifie l'enregistrement final dans `walk_sessions`.

Invariant vérifié par les tests et par le code : **une marche en pause ne
demande jamais le GPS**. `startLocationUpdates()` sort immédiatement si la
session est en pause, mémorise l'écouteur avant les demandes, puis revérifie
l'état : une pause concurrente l'emporte toujours.

### Permissions et démarrage du suivi

`ActivityRecognitionPermission` centralise les décisions, testables sans
appareil :

- `firstRequest(sdkInt)` : `ACTIVITY_RECOGNITION` depuis Android 10 (API 29),
  rien avant ;
- `followUp(sdkInt, activityGranted)` : `POST_NOTIFICATIONS` depuis Android 13
  (API 33), seulement si la reconnaissance d'activité vient d'être accordée ;
- `canPostNotifications(context)` : état courant, pour l'écran Paramètres.

`MainActivity` se contente de lancer la permission indiquée ; le rappel du
lanceur enchaîne la suivante. La localisation n'est demandée qu'au lancement
d'une marche, jamais à l'ouverture de l'application.

### Anneau de progression

`OrbitRing` empile cinq couches dans un seul `Canvas`, dans cet ordre :

1. graduations (ticks) et deux satellites en orbite ;
2. piste : `stroke × 0,42`, capuchon droit, opacité 0,55 — une piste de
   l'épaisseur de l'arc se lisait comme une pilule grise sur la portion
   non parcourue ;
3. halo de progression : `stroke × 1,95`, alpha 0,18, capuchon droit,
   tronqué de 6° pour ne pas dépasser la tête de l'arc ;
4. arc de progression : dégradé cyan → violet → turquoise ;
5. tête lumineuse : disque blanc et son dégradé radial.

Le centre est contraint à 62 % de la largeur : l'odomètre et le libellé
« sur N pas » restent lisibles à 200 % de police (`HomeResponsiveTest`).
- Edge-to-edge : `enableEdgeToEdge()` + `Scaffold(contentWindowInsets = safeDrawing)`.
  Le fond couvre tout l'écran, le contenu respecte les encoches, la barre
  d'état et la barre de navigation gestuelle.
- Micro-interactions : rebond élastique (`pressScale`) sur boutons, cartes et
  onglets ; pilule de navigation qui glisse ; retour haptique sur les actions
  importantes.
- Accessibilité : descriptions pour TalkBack sur le compteur, les boutons
  d'objectif et les onglets, cibles tactiles ≥ 48 dp vérifiées par test,
  contrastes AA en mode clair et sombre.
- Réduction des animations : si l'utilisateur désactive les animations dans
  Android, les animations décoratives (nébuleuses, poussière d'étoiles) sont
  figées via `LocalReduceMotion`.

### Performance

- Les animations sont lues dans la phase de dessin (Canvas, `graphicsLayer`)
  pour éviter de recomposer à chaque image.
- Une seule animation infinie par zone (fond, anneau, carte) : aucun cumul
  coûteux.
- `remember` sur les calculs lourds (projections, échantillons d'étoiles).
- Aucune lecture de flux par élément de liste ; collecte unique au niveau
  écran.

---

## 6. Décisions techniques

| Décision | Raison |
|---|---|
| `TYPE_STEP_COUNTER` plutôt que détecteur | économie de batterie, total récupérable |
| Moteur pur sans Android | testabilité complète, zéro faux positif |
| Service de premier plan | seul moyen fiable et conforme de compter écran éteint |
| Room + DataStore | persistance locale robuste, pas de réseau |
| Tracé dessiné au Canvas | hors ligne, aucune dépendance, aucun pistage |
| Aucun `fallbackToDestructiveMigration` | ne jamais effacer les données de l'utilisateur |
| `allowBackup=false` | confidentialité par défaut |

---

## 7. Vérifications effectuées

- `gradle :app:testDebugUnitTest --rerun` : **179 tests, 0 échec** (23 classes).
- `gradle :app:assembleDebug` : APK produit et signé en debug, `apksigner
  verify` OK (schéma v2), `zipalign -c` OK.
- Audit de rendu : 14 passes (7 écrans × clair/sombre) rendues en 410 × 913 dp
  (Pixel 8), aucun débordement horizontal, aucune zone tactile sous 48 dp,
  aucune action muette pour TalkBack (`app/build/reports/ui-audit.txt`).
- Migration Room vérifiée contre le schéma généré.

Non vérifié dans ce sandbox : marche réelle avec GPS sur un Pixel 8 physique,
rendu visuel des tuiles MapLibre, comportement écran éteint sur plusieurs
heures, consommation batterie réelle, widget sur un lanceur réel.

## 8. Widget et notifications (V1.1)

- `OrbitWidgetProvider` : widget 4 × 2 (pas du jour, objectif, jauge,
  distance estimée). Lecture de la base locale via `goAsync`, aucune donnée
  réseau. Rafraîchi par `StepTrackingService` à chaque mise à jour de
  notification (au plus toutes les 15 s) et par Android toutes les 30 min.
- `TrackingNotifications.dailySummary` : bilan du soir (canal `orbit_summary`,
  importance basse), posté au plus une fois par jour après 20 h, seulement si
  les notifications sont activées et que des pas ont été mesurés. Le jour du
  dernier envoi est mémorisé dans DataStore : pas de doublon après
  redémarrage.

---

## 9. Fiabilité (V1.2 — durcissement)

Cette passe ne change aucune promesse fonctionnelle : elle supprime des cas
où l'application pouvait afficher un chiffre faux ou perdre une marche.

### 9.1 Temps en mouvement sans double compte

`WalkSessionTracker` créditait le temps en mouvement à la fois depuis les pas
et depuis le GPS. Comme les deux décrivent les mêmes secondes, le total
pouvait dépasser la durée réelle de la marche. Le tracker n'a plus qu'un seul
repère, `lastCreditAt` : chaque crédit ajoute uniquement l'intervalle écoulé
depuis le dernier instant déjà compté. Les pas effectués pendant une pause
avancent la référence du capteur sans être comptés, pour qu'ils ne
réapparaissent pas au moment de la reprise.

### 9.2 Redémarrage du téléphone = données estimées

Après un redémarrage, la valeur cumulée de `TYPE_STEP_COUNTER` ne dit pas
quand les pas ont eu lieu. `StepCounterEngine` les attribue à la journée en
cours mais lève le drapeau `approximate` : l'interface affiche alors
« estimé » au lieu de laisser croire à une mesure exacte.

### 9.3 Brouillon de marche atomique

`WalkDraftStore` écrit les totaux dans `orbit-walk.tmp` puis renomme : une
panne de batterie au mauvais moment ne peut plus laisser un fichier à moitié
écrit. L'enregistrement d'une marche récupérée est **idempotent**
(`WalkRepository.saveRecovered`) : si le processus meurt entre l'écriture en
base et l'effacement du brouillon, la même marche est remplacée au démarrage
suivant au lieu d'être dupliquée. `begin()` repart d'un état propre (tracé et totaux), `clear()` supprime
aussi le `.tmp`. La relecture ignore un brouillon illisible plutôt que de
planter, et `recoverDraft()` lit le disque sur `Dispatchers.IO`.

### 9.4 Lectures de capteur redondantes ignorées

`StepTrackingService` mémorise la dernière valeur brute (`@Volatile`). Le
capteur répète souvent la même valeur, surtout écran éteint : ces événements
n'ouvrent plus de transaction Room. La référence est remise à zéro à chaque
reprise, pour qu'un redémarrage du capteur soit toujours détecté.

### 9.5 Décisions de notification testables

La règle du bilan du soir est sortie du service dans `SummaryPolicy` : heure,
pas nuls, notifications coupées, un seul envoi par jour. Elle est couverte par
`SummaryPolicyTest`, au lieu d'être noyée dans le cycle de vie du service.

### 9.6 Widget économe

`OrbitWidgetProvider.requestUpdate` ignore les rafraîchissements demandés à
moins de 60 s d'intervalle (`SystemClock.elapsedRealtime`, insensible aux
changements d'heure). Le service met la notification à jour toutes les 15 s,
donc le widget ne rate rien d'utile tout en restant discret.

### 9.7 Réseau et accessibilité

`NetworkStatus` observe la connectivité : la carte prévient quand les tuiles
ne peuvent pas descendre et bascule sur le radar sans échouer silencieusement.
Côté interface :

| Correction | Détail |
|---|---|
| Boutons icône 48 dp | `OrbitIconButton` remplace les `IconButton` Material (40 dp de large) : retour des paramètres, flèches de mois |
| Calendrier | la zone tactile couvre toute la colonne (48,4 dp), le retrait de 3 dp ne concerne que le dessin |
| Puces d'objectif | `minHeight = 48 dp`, libellé centré |
| Sélecteur Carte/Radar | 64 × 48 dp minimum |
| Interrupteurs | toute la ligne bascule (`toggleable`, `Role.Switch`) et TalkBack annonce le libellé avec l'état |

Ces règles sont vérifiées automatiquement : `UiAuditTest` échoue si une zone
tactile visible descend sous 48 dp ou si une action n'annonce rien.

### 9.8 Batterie — ce qui est vérifié, ce qui ne l'est pas

La consommation réelle ne peut pas être mesurée dans ce conteneur (aucun
appareil, aucun émulateur, pas de Batterystats). Ce qui est vérifié, en
revanche, est le budget statique :

| Contrôle | Résultat |
|---|---|
| Réveils programmés (`AlarmManager`, `setRepeating`, `JobScheduler`, `WorkManager`) | aucun |
| `WakeLock` (`PARTIAL_WAKE_LOCK`, `newWakeLock`) | aucun |
| Attente active (`Thread.sleep`, boucle de polling) | aucune ; les deux `while (true)` de `HistoryStats` sortent dès qu'une journée manque ou n'a pas de pas |
| Capteur | un seul enregistrement en production : `TYPE_STEP_COUNTER`, `SENSOR_DELAY_NORMAL` ; le détecteur n'est écouté qu'en debug (contrôle croisé), désenregistré à l'arrêt |
| Écritures de pas | regroupées : une transaction Room par cinq secondes, ou dès cinquante pas accumulés (`ReadingCoalescer`) |
| Vérification de la date | deux fois par jour (minuit et heure du bilan), et sans aucune lecture de base quand rien n'a changé (`DayBoundary`) |
| Accéléromètre | jamais lu (aucun `TYPE_ACCELEROMETER`, aucune intégration logicielle) |
| GPS | uniquement pendant une marche : GPS 1 000 ms / 1 m, réseau 2 000 ms / 3 m, `removeUpdates` à la fin |
| Rafraîchissements | notification 15 s ou 100 pas, widget 60 s, brouillon de marche 5 s (pendant la marche seulement) |
| Journal de capteur | debug uniquement, une ligne toutes les vingt détections |

Commande de contrôle :

```bash
grep -rn "AlarmManager\|WakeLock\|JobScheduler\|WorkManager\|Thread.sleep\|TYPE_ACCELEROMETER" app/src/main/java
```

Elle ne renvoie que l'enregistrement du `TYPE_STEP_COUNTER` et sa libération.

## 10. Lecture de la journée (V1.3)

Trois briques, toutes calculées à partir des journées réellement enregistrées.

### 10.1 `Insights` — analyses pures

`domain/Insights.kt` ne lit ni base ni horloge : il reçoit des `DaySteps`.
Cela le rend testable sans Robolectric (12 tests JVM).

- `greeting(hour)` : quatre plages (nuit, matin, après-midi, soir), heure
  bornée à 0–23.
- `trendPercent(current, previous)` : `null` quand `previous == 0`, pour ne
  jamais afficher « +∞ % ».
- `level(steps, goal)` : 0 (rien), 1 (< 25 %), 2 (< 50 %), 3 (< 80 %),
  4 (objectif atteint). Objectif nul → niveau 1 dès qu'il y a des pas.
- `constancy(days, today, weeks)` : colonnes lundi → dimanche, dernière
  colonne contenant `today`; les jours à venir sont omis, les jours absents
  restent vides (`hasData = false`).
- `monthSummary(stats, month)` : total, moyenne (jours mesurés du mois),
  record, objectifs atteints. Mois vide → zéros et `bestDay = null`.

### 10.2 Horloge vivante

Le `combine` principal ne se déclenche que sur un changement de données. Un
minuteur d'une minute y est donc ajouté :

```kotlin
private val minuteTicks = flow { while (true) { emit(Unit); delay(clockTickMillis) } }
uiState = combine(...cinq flux...)
    .combine(minuteTicks) { state, _ -> state.refreshedAt(clock) }
```

`refreshedAt` est une fonction pure (`internal`) qui :

- relit l'heure locale et la met dans `OrbitUiState.hour` ;
- si la date a changé, reconstruit `HistoryStats` **à partir des jours déjà en
  mémoire** (aucun accès disque) et remet `todaySteps` à zéro ;
- retourne l'instance d'origine quand rien ne change, pour éviter toute
  recomposition inutile.

Coût : aucune lecture disque, aucune alarme système. Le flux n'est actif que
pendant que l'interface collecte (`WhileSubscribed(5_000)`).

### 10.3 Interface

- `StreakPill` : pastille « Série de N jours » avec le glyphe `FLAME`, masquée
  sous deux jours.
- `ConstancyGrid` : 12 colonnes `weight(1f)`, 7 cases `aspectRatio(1f)`,
  légende à 5 niveaux, résumé `contentDescription` pour TalkBack.
- `ThinProgress` : barre dégradée cyan → violet, `snap()` au lieu de `tween()`
  quand `LocalReduceMotion` est actif.
- L'historique affiche un bandeau du mois (total, moyenne, objectifs) juste
  sous le nom du mois ; un mois sans donnée affiche « — ».

Tests : `InsightsTest` (12), `UiStateRefreshTest` (3), `InsightsUiTest` (6),
plus deux passes d'audit d'interface à police 1,3× et 2,0×.

## 11. Profil de la semaine et repères (V1.4)

- `Insights.medianSteps(days)` : médiane, insensible à une journée
  exceptionnelle ; `null` sans mesure (l'écran affiche alors « Aucune donnée »).
- `Insights.weekdayProfile(days, today)` : sept entrées lundi → dimanche avec
  moyenne des seules journées mesurées, nombre de jours et indicateur
  « aujourd'hui ». Les jours vides restent à zéro avec `hasData = false`.
- `Insights.remainingToGoal` / `goalPercent` : jamais négatifs, jamais plafonnés.
- `Fr.signedPercent` : « +12 % », « −8 % » (moins typographique), « — » si non
  comparable.
- Interface : `WeekdayProfileChart` (7 barres, hauteur relative, aujourd'hui en
  cyan, jours sans mesure en tiret de 3 dp) ; légende « Encore N pas » +
  « vs hier » ; pastille « Objectif atteint » ; ligne « Meilleur jour du mois » ;
  pastille « Presque » ; bouton « Rétablir 0,72 m ».
- Accessibilité : `heading()` sur les titres des cinq écrans, description
  fusionnée par carte de réussite.

## 12. Mesure et accessibilité (V1.5)

- `Insights.topDays(days, n)` : top des journées mesurées (pas > 0), triées par
  pas décroissants puis par date croissante.
- `Insights.activeDays(days, today, n)` / `regularityPercent` : jours actifs sur
  une fenêtre glissante ; 0 si la fenêtre est vide.
- `Insights.monthOverMonth(stats, month)` : écart de total avec le mois
  précédent, `null` si le mois précédent n'a aucune mesure.
- `Insights.daysSinceFirst(days)` : ancienneté du suivi (première → dernière
  mesure, bornes incluses).
- `Insights.dailySummaryText(...)` : texte de partage ; aucune valeur inventée,
  la série n'est citée que si elle dépasse un jour.
- `Fr.compactNumber` : « 9 800 », « 12,4 k », « 1,3 M ».
- `PaletteContrastTest` : contraste WCAG calculé sur `background`, `surface` et
  `surfaceHigh` pour les deux thèmes (texte ≥ 4,5:1, principal ≥ 7:1).
- `OrbitButton` porte `defaultMinSize(48.dp)` : plus aucun bouton sous la cible
  tactile recommandée.

## 13. Repères hebdomadaires et projection (V1.6)

- `Insights.weekSummary(days, today)` : phrase sur la fenêtre de sept jours
  close à aujourd'hui ; `null` si la fenêtre est vide.
- `Insights.bestWeekRange(days, 7)` : parcourt toutes les fenêtres de sept jours
  entre la première et la dernière mesure, retourne les bornes du meilleur total.
- `Insights.mostActiveWeekday(days, today)` : meilleure moyenne par jour de
  semaine, uniquement parmi les jours mesurés.
- `Insights.monthProjection(stats, month, today)` : moyenne des journées
  mesurées × longueur du mois écoulé ; `null` sous sept journées mesurées.
- `Insights.stepVariability(days)` : écart-type d'échantillon arrondi ; `null`
  sous deux mesures.
- `Insights.goalBands(days, goal)` : quatre tranches (< 25 %, < 50 %, < 100 %,
  ≥ 100 %), les journées vides étant ignorées.

## 14. Objectifs et lisibilité (V1.7)

- `UserSettings.weeklyGoal` : objectif hebdomadaire, borné à 3 500–420 000 pas,
  multiples de 3 500 dans l'interface. Indépendant de l'objectif quotidien.
- `Insights.weeklyProgress(days, today)` : somme des journées du lundi courant
  jusqu'à aujourd'hui ; les jours vides comptent pour zéro.
- `Insights.weeklyPercent(steps, goal)` : pourcentage non plafonné (permet
  d'afficher 120 %), 0 si l'objectif est nul.
- `Insights.goalBands(days, goal)` : quatre tranches (< 25 %, 25–49 %, 50–99 %,
  ≥ 100 %), les journées sans mesure étant ignorées ; l'interface masque la
  carte quand toutes les tranches sont vides.
- `OrbitTheme(highContrast = true)` : sélectionne les palettes
  `HighContrastDarkOrbitPalette` / `HighContrastLightOrbitPalette`, texte
  ≥ 7:1 sur `background`, `surface` et `surfaceHigh`.
- Le réglage `highContrast` est persisté et lu par `MainActivity` au démarrage :
  aucune activité n'est recréée, la palette suit l'état.

## 15. Repères du mois et FAQ (V1.8)

- `Insights.newRecordsIn(days, month)` : parcourt les journées triées ; une
  journée est un record si elle dépasse strictement le maximum de toutes les
  journées antérieures. Les journées à zéro pas sont ignorées. Le comptage ne
  dépend donc pas de l'ordre d'affichage.
- Les repères n'affichent la ligne des records que si le compte est non nul, et
  la ligne du total que si des pas existent : aucune ligne à « 0 ».
- `HistoryScreen` : le bouton « Aujourd'hui » n'apparaît que si le mois affiché
  ou la journée sélectionnée diffère du jour courant.
- FAQ : composant privé `FaqRow`, état local, aucune persistance ; le texte des
  réponses est identique à celui de la documentation utilisateur.

## 16. Raccourcis, tuile et couleurs du système (V1.9)

### 16.1 Raccourcis construits à l'exécution

Les raccourcis sont publiés par `ui/shortcuts/OrbitShortcuts` au démarrage, et non
par un fichier `shortcuts.xml` : une variante de build suffixée (`.debug`) rendrait
un `targetPackage` statique faux, et le raccourci ne lancerait rien. Chaque intent
est explicite (`ComponentName` de `MainActivity`), porte le paquet réel et un extra :

- `orbit.tab=statistiques` ou `orbit.tab=historique` : ouvre l'onglet demandé ;
- `orbit.action=toggle_pause` : inverse l'état de suivi.

`MainActivity` reçoit l'intent au lancement **et** dans `onNewIntent`, le publie
dans `incomingIntent`, et un `LaunchedEffect` le traite une seule fois puis le
consomme. Chaque usage reconnu est signalé à `ShortcutManagerCompat.reportShortcutUsed`,
ce qui permet au lanceur de classer les raccourcis par fréquence réelle. Un extra
inconnu est ignoré (`tabFrom` ne reconnaît que les routes
réelles) : aucune navigation improvisée.

### 16.2 Tuile de réglages rapides

`PauseTileService` lit la préférence réelle à chaque `onStartListening` et écrit
`trackingPaused` au clic : aucun état dupliqué, la tuile ne peut donc pas mentir.
Elle est déclarée avec `android.permission.BIND_QUICK_SETTINGS_TILE`, ce que
`OrbitShortcutsTest` vérifie en interrogeant le `PackageManager`, et l'APK livré a
été contrôlé avec `aapt2 dump xmltree` (service, permission et action `QS_TILE`).

### 16.3 Matériau You sans perdre l'identité

`OrbitTheme(dynamicColor = true)` (Android 12+) ne remplace **que** les trois
accents par `primary`, `secondary` et `tertiary` du système ; les fonds, surfaces,
textes et contours restent ceux de la palette ORBIT, dont les contrastes sont
mesurés par `PaletteContrastTest`. `resolvePalette` et `withDynamicAccents` sont
des fonctions pures couvertes par `ThemeResolutionTest`.

### 16.4 Mesures consignées (JVM, pas un appareil)

| Mesure | Valeur | Où |
|---|---|---|
| Agrégats sur 10 000 journées | **32 ms** (seuil du test : 400 ms) | `RobustnessTest` |
| Insertion groupée de 5 000 journées Room | **363 ms** | `SchemaIntegrityTest` |
| Suite complète | **687 tests / 96 classes, 0 échec, 0 ignoré** | `testDebugUnitTest --rerun` |

Ces durées viennent d'une JVM de bureau sous Robolectric : elles prouvent l'ordre
de grandeur des algorithmes, pas la fluidité sur un Pixel 8. Aucune mesure
`batterystats`, `gfxinfo` ou Macrobenchmark n'a été exécutée, faute d'appareil
connecté dans cet environnement.

## 17. Fiabilité de l'horloge et coût des agrégats (V1.9.7)

### 17.1 Voyage, fuseau horaire et très longue absence

L'heure locale peut changer sans que l'instant change (avion) ou reculer
(retour vers l'ouest). `StepsRepository.ingest` compare `clock.today()` à la
journée mémorisée :

- **date en avance** : la journée précédente est clôturée avec ses pas réels,
  puis la nouvelle journée démarre à zéro. Le delta du capteur est attribué à la
  nouvelle journée : aucun pas n'est perdu ni compté deux fois ;
- **date en retard** : aucune journée n'est créée en double ; le delta continue
  d'alimenter la journée mémorisée, et aucun total ne devient négatif ;
- **absence de six mois** : la journée quittée est conservée telle quelle. Le
  rattrapage du capteur (600 pas sur six mois) est compté mais **signalé comme
  estimé**, car le capteur ne dit pas quand ces pas ont eu lieu.

Règle ajoutée en 1.9.7 : un rattrapage inter-journées n'est marqué estimé que
s'il dépasse `crossDayGapMinSteps` (500 pas). En dessous, le badge
apparaîtrait chaque matin pour quelques pas et perdrait tout sens. La limite
documentée reste : les pas effectués entre un redémarrage du téléphone et la
première lecture suivante ne sont pas récupérables.

Preuves : `StepsClockShiftTest` (fuseau en avance, fuseau en retard, six mois
avec et sans nouveaux pas), `StepCounterEngineTest` (rattrapage massif marqué,
reprise matinale non marquée).

### 17.2 Agrégats d'historique en O(log n)

`HistoryStats` trie une fois les journées et construit un tableau de sommes
cumulées. `totalBetween(from, to)` devient deux recherches binaires et une
soustraction, au lieu de parcourir toute la liste ; `bestWeek()` et
`weekTotal` en profitent directement. `HistoryStatsPrefixTest` compare la
version optimisée à un calcul naïf sur 400 journées aléatoires (sept fenêtres,
dont fenêtres vides et inversées), vérifie l'insensibilité à l'ordre d'entrée,
et mesure 4 000 agrégats sur 1 830 journées en moins d'une seconde.

### 17.3 Mesures consignées (JVM, pas un appareil)

| Mesure | Valeur | Où |
|---|---|---|
| Agrégats sur 1 830 journées (4 000 appels) | **< 1 s** (seuil du test : 1 s) | `HistoryStatsPrefixTest` |
| Suite complète | **368 tests / 46 classes, 0 échec, 0 ignoré** | `testDebugUnitTest --rerun` |

Comme au point 16.4, ces durées proviennent d'une JVM de bureau : elles
valident l'ordre de grandeur, pas la fluidité sur un Pixel 8.

## 18. Transparence, stockage et fraîcheur (V1.9.8)

Cette version ajoute quatre blocs indépendants, tous couverts par des tests.

### 18.1 Politique de confidentialité et journal des versions

`domain/Privacy.kt` et `domain/Changelog.kt` contiennent du texte embarqué,
sans aucun accès réseau. Les écrans `InfoScreen` et `ChangelogScreen`
(`ui/screens/InfoScreen.kt`) les affichent depuis les paramètres, avec retour
système et défilement. `ChangelogTest` vérifie que la première entrée
correspond à `BuildConfig.VERSION_NAME` : une version livrée sans note de
version fait échouer la suite.

### 18.2 Fraîcheur de la mesure et durée de la pause

`DaySteps.updatedAtMillis` expose l'horodatage de la dernière écriture d'une
journée. `Fr.trackingLine` en déduit une ligne d'état sous le message
d'accueil :

- suivi actif : « Dernière mesure : il y a 2 min » (silence sous la minute) ;
- suivi en pause : « Suivi en pause depuis 5 h » grâce à
  `UserSettings.pausedAtMillis`, effacé à la reprise.

La ligne n'affiche jamais de pas : elle décrit uniquement la fraîcheur de la
donnée, pour éviter de faire croire à un comptage actif quand il ne l'est pas.

### 18.3 Stockage et empreinte de l'APK

Les paramètres affichent « N journées enregistrées · X Ko utilisés »
(`StorageInfo`, `formatFileSize`). L'empreinte SHA-256 de l'APK installé est
calculée une fois, hors du fil principal (`core/ApkFingerprint.kt`), puis
affichée en forme courte (`BA78 16BF 8F01 CFEA`). Un utilisateur peut ainsi
comparer l'empreinte affichée avec celle du fichier distribué.

### 18.4 Pagination et écriture groupée

`DayRecordDao.page(limit, offset)` trie du plus récent au plus ancien et
`StepsRepository.historyPage` normalise les bornes (limite nulle → liste vide,
décalage négatif → 0). `StepsRepository.importDays` écrit une liste de
journées en une seule transaction, déduplique par date en gardant la valeur la
plus haute et borne les valeurs négatives : utile pour une restauration ou un
import futur, sans multiplier les accès disque.

### 18.5 Notifications bloquées par Android

`OrbitUiState.systemNotificationsEnabled` reflète
`NotificationManagerCompat.areNotificationsEnabled()`. Si l'utilisateur a
activé les notifications dans ORBIT mais les a coupées au niveau système, un
avertissement explicite s'affiche sous le commutateur au lieu de laisser
croire que le suivi en arrière-plan fonctionne.

## 14. Budget énergétique (V1.12)

ORBIT ne tient aucun wakelock, ne programme aucune alarme et n'interroge jamais
l'accéléromètre. Toute la consommation vient de trois sources, chacune bornée :

| Source | Réglage | Coût |
| --- | --- | --- |
| `TYPE_STEP_COUNTER` | latence 0 écran allumé, 10 s écran éteint | un réveil par pas, ou un toutes les 10 s |
| Écriture Room | lot de 5 s ou 50 pas | au plus 12 transactions par minute |
| Notification de suivi | 15 s écran allumé, 60 s écran éteint | au plus 4 puis 1 mise à jour par minute |
| Widget | diffusion seulement écran allumé | 0 écran éteint, 1 par minute sinon |
| Vérification du jour | `postDelayed` vers minuit et l'heure du bilan | 2 par jour |

Le regroupement matériel (`maxReportLatencyUs`) laisse le coprocesseur de
capteurs accumuler les événements et réveiller l'application par lots. Il est
volontairement désactivé écran allumé : l'utilisateur regarde le compteur et
verrait des sauts de dix secondes.

Le changement de mode passe par les diffusions `ACTION_SCREEN_ON` /
`ACTION_SCREEN_OFF` (récepteur dynamique, aucune permission). Le compteur étant
cumulatif, le réenregistrement ne perd rien : la valeur suivante inclut tous les
pas marchés entre-temps.

Deux garde-fous de fiabilité complètent le dispositif : une nouvelle tentative
d'enregistrement du capteur avec délai croissant (30 s → 5 min) si Android le
refuse, et un `ServiceSafety.run` autour de chaque coroutine du service, pour
qu'une erreur de base de données n'arrête jamais le suivi.

Mesure sur appareil : `tools/battery-report.sh`.
