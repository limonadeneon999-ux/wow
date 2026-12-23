# Rapport de livraison — ORBIT 1.11.5 (batterie)

Date : 23 décembre 2026
Branche : `feature/orbit-v1.1-map-reliability`
versionCode 28 · versionName 1.11.5

## 1. Ce qui consommait la batterie

Trois défauts réels, trouvés en lisant le service de suivi :

1. **Une vérification lourde toutes les quinze minutes.** `scheduleDayCheck()`
   bornait volontairement le délai à quinze minutes
   (`coerceIn(60_000, 15 * 60_000)`), donc la vérification tournait 96 fois par
   jour, jour et nuit. Chaque tour ouvrait DataStore, écrivait dans Room
   (`closeDayIfNeeded`), relisait les pas, reconstruisait la notification et
   **forçait** une mise à jour du widget, même quand la date n'avait pas changé.
2. **Une transaction Room par lecture de capteur.** `onSensorChanged` lançait
   `ingest()` à chaque événement, et `ingest()` fait une lecture de
   préférences, trois requêtes et deux écritures. Pendant une marche, le
   compteur livre un événement par seconde environ : plusieurs milliers de
   transactions par jour.
3. **Une notification mise à jour tous les cinq pas.** À 100 pas/min, cela
   faisait une vingtaine de mises à jour par minute de la barre d'état, chacune
   déclenchant un redessin du système.

S'y ajoutaient deux coûts plus discrets : le capteur `TYPE_STEP_DETECTOR` était
écouté en production alors que son seul usage (le contrôle croisé) n'est publié
qu'en debug, et le journal de capteur écrivait une ligne dans un fichier à
chaque pas détecté — coûteux si vous installez l'APK **debug**.

## 2. Ce qui a changé

| Correctif | Avant | Après |
|---|---|---|
| Vérification de la date | 96 tours/jour, chacun avec base + widget + notification | 2 tours/jour (minuit, heure du bilan) ; un tour inutile ne touche ni disque ni widget |
| Écriture des pas | 1 transaction par événement du capteur | 1 transaction par 5 s, ou dès 50 pas |
| Notification de suivi | tous les 5 pas (~3 s) | toutes les 15 s, ou 100 pas |
| Capteur détecteur | écouté en production | debug uniquement |
| Journal de capteur | 1 ligne par pas | 1 ligne sur 20 détections |

Le calcul de minuit est isolé dans `DayBoundary`, le regroupement dans
`ReadingCoalescer` : deux classes pures, sans Android, donc testables et
vérifiables. Le service ne fait plus que les appeler.

Point important : le compteur matériel est **cumulatif**. Regrouper les
lectures ne perd aucun pas — la dernière valeur contient tout le trajet
parcouru — et le premier pas de la journée déclenche de toute façon la bascule
si la vérification de minuit a été retardée par le système.

Aucun `AlarmManager`, aucun `WakeLock`, aucun `JobScheduler` n'a été ajouté :
les deux audits statiques du projet interdisent ces réveils, et ils restent
verts. La vérification de minuit utilise le `Handler` existant, qui ne réveille
pas le processeur : elle s'exécute quand l'appareil est déjà éveillé.

## 3. Preuves

| Contrôle | Résultat |
|---|---|
| `:app:testDebugUnitTest` | **687 tests, 96 classes, 0 échec, 0 ignoré** (669 avant) |
| `ReadingCoalescerTest` | 8 tests : première lecture immédiate, petits deltas différés, lot de 50 pas, échéance de 5 s, delta négatif ignoré, 100 lectures → 20 écritures |
| `DayBoundaryTest` | 8 tests : minuit local, après minuit, changement d'heure, délai plancher, 24 h → 2 vérifications |
| `StepTrackingServiceTest` | 13 tests : dont « trois lectures rapprochées ne font qu'une écriture, sans perdre de pas » et « un bond de 200 pas est écrit tout de suite » |
| `:app:ktlintCheck` | aucune violation (main + test) |
| `:app:lintDebug` | 0 erreur, 147 avertissements (inchangé) |
| `:app:assembleDebug` / `assembleRelease` / `bundleRelease` | BUILD SUCCESSFUL |

## 4. Ce que je n'ai pas pu mesurer

Je n'ai **aucun appareil physique** : je ne peux pas affirmer « vous gagnerez
X % de batterie ». Ce qui est mesurable ici, ce sont les compteurs ci-dessus ;
le reste dépend du matériel et de votre usage.

Protocole pour le vérifier vous-même sur le Pixel 8 :

```bash
# 1. remettre les compteurs à zéro
adb shell dumpsys batterystats --reset

# 2. laisser tourner une journée normale (écran éteint l'essentiel du temps)

# 3. relever la part d'ORBIT
adb shell dumpsys batterystats | grep -A6 "com.orbit.pedometer"

# 4. compter les réveils et les capteurs
adb shell dumpsys sensorservice | grep -i orbit
```

Repères attendus : « CPU time » de quelques minutes par jour, aucune ligne
d'alarme, un seul capteur enregistré (`step counter`).

Si la consommation reste anormale, deux causes possibles et honnêtes :

- **Une marche en cours** garde le GPS à 1 Hz : c'est le seul poste vraiment
  coûteux, et il n'est actif que pendant une marche déclarée. Le mode économie
  (6 s / 6 m) s'active après une heure ou sous 15 % de batterie.
- **L'APK debug** ajoute les journaux et le contrôle croisé des capteurs. Pour
  un usage quotidien, prenez l'APK release.
