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

1. **Première lecture** : la valeur devient la référence, `delta = 0`. Aucun
   pas n'est inventé.
2. **Redémarrage détecté** (signature différente) : la référence est
   remplacée, `delta = valeur` (le capteur repart de zéro).
3. **Valeur inférieure à la référence** (remise à zéro du capteur) :
   `delta = valeur`, indicateur `sensorReset`.
4. **Valeur identique** : `delta = 0`.
5. **Valeur supérieure** : `delta = valeur - référence`.
6. **Plausibilité** : un delta supérieur à 45 000 pas est plafonné et la
   journée est marquée `approximate`.
7. Le total du jour et la durée active sont mis à jour, puis l'état est
   persisté.

Temps actif : le temps entre deux lectures est ajouté **uniquement** si la
cadence dépasse 55 pas/minute et si l'écart ne dépasse pas 15 minutes. Une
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
- Après un redémarrage du téléphone, la signature de démarrage
  (`SystemClock.elapsedRealtime()` au boot, mémorisée par `BootReceiver`)
  change : le moteur repart proprement de la nouvelle valeur du capteur.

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
- GPS : `LocationManager` (GPS + réseau), filtré (précision ≤ 35 m, points
  espacés d'au moins 2,5 m, maximum 3 000 points) ;
- distance : distance GPS cumulée si elle dépasse 5 m, sinon
  `pas × longueur de foulée` ;
- vitesse moyenne : distance / temps actif ;
- vitesse actuelle : lissée sur les derniers points GPS (expiration après
  8 s sans signal), ou estimée sur une fenêtre de 8 s de pas sans GPS.

`WalkSessionTracker` est un moteur pur, testé sur JVM.

### 3.2 Tracé

`RouteProjection` projette latitude/longitude vers l'écran :

- nord en haut ;
- échelle identique en X et Y, longitude corrigée par `cos(latitude)` ;
- marge de 18 dp, barre d'échelle métrique calculée à partir des mètres par
  pixel réels.

`RouteMap` dessine le tracé au Canvas : halo néon, dégradé cyan → violet →
turquoise, marqueur de départ, position actuelle pulsante, anneaux radar et
balayage rotatif. **Aucune tuile de carte n'est téléchargée** : l'application
reste hors ligne et ne contacte aucun serveur.

### 3.3 Persistance

À l'arrêt (bouton, notification ou destruction du service), la session est
enregistrée dans `walk_sessions` (durée, pas, distance, vitesse moyenne,
tracé encodé en texte compact). L'écran de marche liste les 8 dernières
marches avec une vignette du tracé.

---

## 4. Modèle de données (Room, version 2)

| Table | Rôle |
|---|---|
| `day_records` | une ligne par journée : pas, objectif, temps actif, estimation, date de mise à jour |
| `tracker_state` | état unique du moteur (journée, pas, dernière valeur capteur, signature de démarrage) |
| `achievement_unlocks` | date de déblocage de chaque réussite |
| `walk_sessions` | marches terminées avec tracé |

Migration `1 → 2` : ajout de `walk_sessions`, sans perte de l'historique.
Le SQL de migration correspond exactement au schéma généré par Room
(`app/schemas/.../2.json`).

Préférences (DataStore) : objectif, thème, notifications, longueur de
foulée, suivi suspendu.

---

## 5. Interface

- Thème maison (`OrbitTheme`) avec palette personnalisée exposée par
  `LocalOrbitPalette`, mode sombre par défaut, clair et automatique.
- Composants dessinés à la main : anneau orbital, odomètre, cartes verre,
  glyphes, graphiques en aires, donut, constellation, tracé GPS.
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

- `gradle :app:testDebugUnitTest` : **114 tests, 0 échec**.
- `gradle :app:assembleDebug` : APK produit et signé en debug.
- Audit de rendu : chaque écran rendu en 410 × 913 dp (Pixel 8), aucun
  débordement horizontal, zones tactiles conformes
  (`app/build/reports/ui-audit.txt`).
- Migration Room vérifiée contre le schéma généré.

Non vérifié dans ce sandbox : marche réelle avec GPS sur un Pixel 8 physique,
comportement écran éteint sur plusieurs heures, consommation batterie réelle.
