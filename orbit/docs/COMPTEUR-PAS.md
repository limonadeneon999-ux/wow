# Le compteur de pas d'ORBIT

Ce document explique, en français, comment ORBIT compte les pas, comment il
range les journées et ce qu'il refuse de faire.

## 1. Ce que le capteur fournit réellement

Android expose deux capteurs de pas :

| Capteur | Valeur | Usage dans ORBIT |
| --- | --- | --- |
| `TYPE_STEP_COUNTER` | total de pas **depuis le dernier démarrage** du téléphone, en `Float` | source principale |
| `TYPE_STEP_DETECTOR` | un événement par pas | secours, quand le compteur est absent |

Le compteur ne repart **jamais** de zéro au minuit : il repart de zéro au
**redémarrage**. La valeur brute n'est donc pas « les pas du jour ». ORBIT
conserve la dernière valeur vue (`lastSensorValue`) et ne compte que la
différence.

### Détection des remises à zéro

Une lecture est traitée comme une remise à zéro quand :

- la valeur est inférieure à la précédente (redémarrage, capteur réinitialisé) ;
- la valeur est négative, `NaN` ou absurde par rapport au temps écoulé ;
- l'identifiant de démarrage (`bootMarker`) a changé.

Dans ce cas, la valeur courante est considérée comme les pas effectués depuis
le démarrage : elle est ajoutée **une seule fois**, puis le suivi reprend
normalement. Aucun pas n'est inventé, aucun pas n'est compté deux fois.

### Valeurs identiques et rafales

- Deux lectures identiques : différentiel nul, rien n'est ajouté.
- Rafales de lectures : les écritures disque sont regroupées (fenêtre de
  quelques secondes) pour épargner la batterie et la mémoire flash.

## 2. Changement de journée

La journée est calculée dans le fuseau horaire de l'appareil, à l'instant de
la lecture. Quand la date change :

1. la journée précédente est **close** avec ses pas réels ;
2. un nouvel enregistrement est ouvert pour la nouvelle date ;
3. `todaySteps` repart de zéro, sans toucher à l'historique.

Si l'application n'est pas ouverte à minuit, le changement est appliqué à la
première lecture suivante : la journée close est celle du jour où les pas ont
été mesurés, jamais une journée inventée.

## 3. Interruptions, ardoise et redémarrage

Le service de suivi (`StepTrackingService`, service au premier plan de type
`sensor`) :

- enregistre son état dans Room après chaque lot de lectures ;
- reprend au démarrage du téléphone (`BootReceiver`) ;
- récupère l'état après un `kill` du processus sans double comptage.

Après un redémarrage, la première lecture peut être inférieure à la valeur
précédente : ORBIT compte alors uniquement les pas effectués depuis le
démarrage et marque la journée comme « approximative » si la continuité n'est
pas garantie. L'interface affiche alors une mention explicite.

## 4. Données produites

Une seule table fait foi : `day_records`.

| Colonne | Sens |
| --- | --- |
| `date` | jour local, `AAAA-MM-JJ` |
| `steps` | pas réels mesurés ce jour |
| `goal` | objectif en vigueur ce jour |
| `activeMillis` | temps d'activité mesuré |
| `approximate` | vrai si la mesure a été interrompue |
| `updatedAt` | horodatage de la dernière écriture |

Aucune ligne n'est créée pour un jour sans mesure : la lecture d'un jour vide
donne « aucune donnée », pas « 0 pas mesuré ».

## 5. Ce qu'ORBIT ne fait pas

- Pas de valeurs simulées en production : le mode démonstration est
  techniquement impossible sur une version release (`DemoMode.isAvailable`).
- Pas de comptage par accéléromètre « maison » pour deviner des pas.
- Pas de position GPS pour estimer la distance : seule la longueur de foulée
  configurée est utilisée, et elle est annoncée comme une estimation.
- Pas de promesse de continuité parfaite : les limitations Android
  (optimisation de batterie, arrêt forcé par l'utilisateur) sont documentées
  dans `docs/DEPANNAGE.md`.

## 6. Vérifications automatisées

| Sujet | Test |
| --- | --- |
| première lecture, valeurs identiques, valeurs croissantes | `StepsRepositoryTest` |
| redémarrage, reprise après `kill`, changement d'objectif | `RecoveryAndEdgeCaseTest` |
| changement de journée et horloge décalée | `StepsClockShiftTest` |
| migrations Room 1 → 4 | `MigrationTest` |
| absence de capteur / permission refusée | `RecoveryAndEdgeCaseTest`, `HomeEdgeCaseUiTest` |

## 7. Protocole de mesure de la longueur de foulée

La longueur de foulée n'est jamais devinée : elle est configurée, et
l'utilisateur peut la mesurer lui-même.

1. Choisir un terrain plat et sec, mesurer 20 mètres au ruban.
2. Marcher les 20 mètres à allure normale, en partant du premier contact du
   talon jusqu'au dernier.
3. Compter les pas effectués (un pied = un pas).
4. Longueur de foulée = 20 ÷ nombre de pas.
   Exemple : 27 pas → 20 ÷ 27 ≈ 0,74 m.
5. Répéter trois fois et retenir la moyenne des trois essais.

Valeurs de repère : 0,60 m à 0,65 m pour une personne de petite taille,
0,70 m à 0,80 m pour la moyenne, jusqu'à 0,85 m pour une foulée longue. ORBIT
accepte une plage volontairement large et n'impose aucune valeur « médicale ».

La distance affichée reste une **estimation** : elle vaut pas × longueur de
foulée, arrondie. Elle est toujours présentée comme telle dans l'interface.
