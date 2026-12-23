# Rapport de livraison — ORBIT 1.11.6 (chasse aux défauts)

Date : 23 décembre 2026
Branche : `feature/orbit-v1.1-map-reliability`
versionCode 29 · versionName 1.11.6

## 1. Méthode

Revue complète du code existant, puis écriture de tests **avant** correction :
chaque défaut retenu a d'abord été reproduit par un test qui échouait. Aucun
défaut n'a été corrigé sans preuve d'échec préalable, et aucun test n'a été
assoupli pour faire passer une correction.

Environnement de compilation reconstruit de zéro dans ce conteneur
(`tooling/installer-env.sh`) : JDK 17, SDK Android 35, build-tools 35.0.0.
Aucun appareil physique n'était connecté : **rien n'a été testé sur un Pixel 8
réel**, seulement en tests JVM/Robolectric et par compilation.

## 2. Défauts réels corrigés

### 2.1 Faux pas après une correction d'heure réseau (gravité : haute)

`StepCounterEngine` traitait tout changement de signature de démarrage
(`now - elapsedRealtime`) supérieur à 60 s comme un redémarrage du téléphone,
et attribuait alors **toute la valeur cumulée du capteur** à la journée en
cours. Une correction NTP de quelques minutes suffisait donc à transformer
5 000 pas cumulés en 5 000 pas du jour. Reproduit :
`un ajustement de l heure systeme ne cree pas de faux pas` (5 001 pas au lieu
de 1).

Correction : seule une valeur **inférieure** à la référence indique une remise
à zéro. La signature de démarrage reste enregistrée pour le diagnostic mais ne
déclenche plus aucun crédit de pas.

### 2.2 45 000 faux pas par lecture après quelques semaines d'allumage (gravité : critique)

`ClockCoherence.isImpossibleReading` considérait toute valeur cumulée
supérieure à 400 000 comme impossible et la traitait comme une remise à zéro.
Or le compteur `TYPE_STEP_COUNTER` cumule depuis le démarrage : un téléphone
allumé depuis quarante jours à 10 000 pas/jour dépasse 400 000. Chaque lecture
ajoutait alors `min(valeur, 45 000)`, soit **45 000 pas par lot de cinq
secondes**, sans plafond. Reproduit :
`une valeur cumulee enorme mais croissante n est pas traitee comme une remise a zero`.

Correction : une valeur élevée est normale ; seules les lectures non finies,
négatives ou supérieures à 20 000 000 (plafond physique) sont ignorées
(`IgnoreReason.INVALID_VALUE`, compteur inchangé).

### 2.3 Aucun plafond quotidien

Le commentaire promettait un plafond, le code n'en avait pas : `todaySteps`
pouvait croître sans borne. Le total est désormais borné à
`StepCounterEngine.MAX_STEPS_PER_DAY` (200 000) et la journée est marquée
`approximate` si le plafond est atteint. Test :
`le total du jour ne depasse jamais le plafond humain`.

### 2.4 Pas perdus à l'arrêt du service

`onDestroy()` appelait `flushPending(force = true)`, qui publiait l'écriture sur
`lifecycleScope` — annulé avec le service. Le dernier lot (jusqu'à 5 s de pas)
était donc perdu à chaque arrêt. Pire, `unregisterSensor()` appelait lui-même
`flushPending()`, ce qui vidait `pendingValue` avant l'arrêt.

Correction : `unregisterSensor()` ne s'occupe plus que du capteur ; le dernier
lot est écrit **de façon synchrone** dans `onDestroy()` (`runBlocking` borné à
3 s), et la mise en pause écrit toujours son lot avant de retirer le capteur.
Test : `le lot en attente est ecrit quand le service s arrete`.

### 2.5 La tuile « Réglages rapides » et les paramètres ne suspendaient rien

`PauseTileService` (et `OrbitViewModel`) écrivaient `trackingPaused` dans
DataStore, mais le service ne lisait les préférences qu'au démarrage : le
capteur continuait de compter alors que l'interface annonçait « en pause ».
Test : `mettre en pause depuis les reglages arrete vraiment le capteur`
(échoue sans la correction, passe avec).

Correction : le service observe `settingsRepository.settings` et applique tout
changement de pause, d'objectif ou de notifications (capteur, notification).

### 2.6 Une pause temporaire ne reprenait qu'à minuit

La branche `ACTION_SNOOZE_PAUSE` ne replanifiait pas la vérification
quotidienne : après « suspendre 1 h », la reprise pouvait attendre le prochain
minuit. Test : `une pause temporaire programme sa reprise sans attendre minuit`.

Correction : `scheduleDayCheck()` est appelé après la pause programmée et à
chaque changement de pause ; le délai est déjà borné par `pausedUntilMillis`.

### 2.7 Permissions réseau implicites

`INTERNET` et `ACCESS_NETWORK_STATE` n'arrivaient que par fusion du manifeste
de MapLibre. Elles sont maintenant déclarées par l'application, avec un
commentaire qui explique l'usage (tuiles OSM à l'affichage d'une marche,
état du réseau pour choisir entre carte et radar).

## 3. Points vérifiés sans défaut

- `PendingIntent` : 13 créations, toutes avec `FLAG_IMMUTABLE`.
- Aucun `registerReceiver` dynamique, aucun `AlarmManager`, aucun wakelock.
- `WalkSessionService.onDestroy()` persiste la marche sur la portée de
  l'application (survit à `scope.cancel()`).
- Export CSV : BOM UTF-8, séparateur `;`, virgule décimale — lisible dans un
  Excel français.
- Rétention : purge uniquement au-delà de N années, jamais la journée courante.
- Assertions non nulles restantes (`maxByOrNull!!` après `groupBy`,
  `Extras.stepsDelta`) protégées par la structure : aucune action.

## 4. Vérifications exécutées

| Vérification | Résultat |
| --- | --- |
| `./gradlew :app:testDebugUnitTest` | **696 tests, 0 échec, 97 classes** |
| `./gradlew :app:ktlintCheck` | conforme |
| `./gradlew :app:lintDebug` | 0 erreur |
| `./gradlew :app:assembleRelease :app:bundleRelease :app:assembleDebug` | voir `dist/MANIFESTE-VERSION.json` |
| Tests physiques sur Pixel 8 | **non réalisés** (aucun appareil connecté) |

## 5. Limites assumées

- Redémarrage du téléphone : si la nouvelle valeur cumulée dépasse l'ancienne,
  le delta est sous-estimé (jamais inventé).
- Les pas faits capteur éteint par le système restent hors de portée : ORBIT
  n'utilise ni accéléromètre continu ni réveils artificiels.
- Le comportement écran éteint, en mode avion et après suppression de la tâche
  récente n'a pas été observé sur un Pixel 8 réel.
