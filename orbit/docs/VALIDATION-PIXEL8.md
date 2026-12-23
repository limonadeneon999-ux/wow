# Protocole de validation sur Google Pixel 8 standard

Ce document décrit les vérifications qui **exigent un appareil physique**. Il
n'a pas été exécuté par l'agent : aucun Pixel 8 n'était connecté au conteneur
de compilation. Les cases de la section 8 sont à remplir avec les résultats
réellement observés — ne cocher que ce qui a été vu à l'écran.

## 1. Vérifier le modèle exact avant tout

```bash
adb devices
adb shell getprop ro.product.model          # doit afficher : Pixel 8
adb shell getprop ro.product.device         # doit afficher : shiba
adb shell getprop ro.build.version.release  # Android 14 ou 15
```

- Pixel 8 standard : `Pixel 8` / `shiba` — c'est la cible d'ORBIT.
- Pixel 8 Pro : `Pixel 8 Pro` / `husky` — **ne pas** consigner un test Pixel 8.
- Émulateur : `sdk_gphone64_*` — les capteurs y sont simulés, aucune conclusion
  matérielle n'est possible.

## 2. Installer

```bash
adb install -r dist/ORBIT-Pedometer-debug.apk
adb shell am start -n com.orbit.pedometer.debug/com.orbit.pedometer.MainActivity
```

Attendu : l'écran de lancement (logo ORBIT sur fond sombre) puis l'accueil, sans
animation saccadée. Le compteur affiche **0** tant que le capteur n'a rien
fourni : c'est normal et voulu.

## 3. Capteur et permissions

| Vérification | Comment | Attendu |
| --- | --- | --- |
| Capteur présent | Paramètres → À propos → diagnostic capteur | « Compteur de pas matériel » |
| Permission refusée | Refuser la reconnaissance d'activité à la première ouverture | Bandeau explicatif, aucun pas inventé, bouton pour redemander |
| Permission accordée | Accepter | Le compteur démarre à la valeur réelle du capteur, sans bond |
| Capteur absent | (autre appareil) | Message « Aucun capteur de pas », pas de chiffres |

```bash
adb shell dumpsys sensorservice | grep -i "step"   # step_counter présent
```

## 4. Comptage réel

1. Marcher 100 pas comptés à voix haute, téléphone en poche.
2. Attendu : écart ≤ 3 pas (le capteur matériel du Pixel 8 est fiable ; ORBIT
   ne fait qu'additionner ses deltas).
3. Vérifier que la valeur ne double pas : rester immobile 30 s, le compteur ne
   doit pas bouger.

## 5. Écran éteint, arrière-plan, tâche supprimée

| Scénario | Protocole | Attendu |
| --- | --- | --- |
| Écran éteint | Verrouiller, marcher 200 pas, rallumer | Les 200 pas sont là |
| Autre application | Ouvrir Chrome, marcher 200 pas, revenir | Les 200 pas sont là |
| Tâche supprimée des récents | Glisser ORBIT hors des récents, marcher 200 pas, relancer | Les pas sont récupérés (le capteur est cumulé) |
| Service tué | `adb shell am force-stop com.orbit.pedometer.debug`, marcher 100 pas, relancer | Les pas sont récupérés au redémarrage du suivi |

```bash
adb shell dumpsys activity services com.orbit.pedometer.debug | grep -i foreground
```

## 6. Redémarrage et minuit

| Scénario | Protocole | Attendu |
| --- | --- | --- |
| Redémarrage | Noter les pas, redémarrer le téléphone, rouvrir ORBIT | La journée reprend, les pas d'avant sont conservés, aucun bond |
| Minuit | Passer minuit (ou régler l'heure à 23:58), marcher | La veille est clôturée dans l'historique, la nouvelle journée part de 0 |
| Changement de jour app fermée | Ne pas ouvrir ORBIT pendant 2 jours | Les deux journées apparaissent dans l'historique |

## 7. Batterie

```bash
adb shell dumpsys batterystats --reset      # avant une journée de test
# … 24 h d'usage normal …
adb shell dumpsys batterystats | grep -A3 "com.orbit.pedometer"
adb shell dumpsys batterystats | grep -i "mobile radio\|wake_lock"
```

Attendu : ORBIT doit apparaître avec une part faible de la consommation
(quelques pour cent), **aucun wakelock** tenu, aucune alarme répétée. Le suivi
utilise le capteur matériel et un service au premier plan ; il ne réveille pas
le processeur à chaque pas.

## 8. Feuille de résultats (à remplir sur l'appareil)

| # | Test | Résultat observé | Conforme |
| --- | --- | --- | --- |
| 1 | Modèle = Pixel 8 (`shiba`) | | ☐ |
| 2 | Compteur à 0 au premier lancement | | ☐ |
| 3 | Permission refusée : aucun faux pas | | ☐ |
| 4 | 100 pas → écart ≤ 3 | | ☐ |
| 5 | Immobile 30 s → aucun pas | | ☐ |
| 6 | Écran éteint 200 pas | | ☐ |
| 7 | Autre app 200 pas | | ☐ |
| 8 | Tâche supprimée 200 pas | | ☐ |
| 9 | `force-stop` puis 100 pas | | ☐ |
| 10 | Redémarrage : pas conservés | | ☐ |
| 11 | Passage de minuit | | ☐ |
| 12 | Batterie : part faible, aucun wakelock | | ☐ |
| 13 | Pause par la tuile « Réglages rapides » | | ☐ |
| 14 | Reprise automatique après « suspendre 1 h » | | ☐ |
| 15 | TalkBack : compteur et boutons annoncés | | ☐ |

## 9. Ce que ce protocole ne peut pas prouver

- Le comportement exact de l'économiseur de batterie extrême du Pixel 8
  (Android peut couper un service au premier plan).
- Le comptage pendant une coupure du capteur matériel : ORBIT ne comble pas les
  trous et ne les invente pas.
- Les performances d'animation sur un écran 120 Hz réel (les tests JVM ne
  mesurent pas les images par seconde).

## Batterie : mesurer, pas supposer

Sur l'appareil, avec ORBIT installé et le suivi actif :

```bash
tools/battery-report.sh reset     # remet les statistiques Android à zéro
# ... une journée d'usage normal, téléphone en poche ...
tools/battery-report.sh           # part de batterie, wakelocks, état du service
```

Ce qu'il faut voir :

- la part de batterie d'ORBIT reste faible (quelques pour cent sur 24 h) ;
- **aucun wakelock tenu en permanence** : ORBIT n'en demande aucun, seul le
  capteur matériel est utilisé ;
- le service apparaît `isForeground=true` avec le type `health`.

Ce qu'il ne faut pas voir : un wakelock permanent, ou une part de batterie qui
dépasse celle de l'écran. Dans ce cas, joindre la sortie du script à un rapport
de bogue.

