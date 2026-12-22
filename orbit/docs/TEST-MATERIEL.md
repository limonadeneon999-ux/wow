# Procédure de test matériel (Pixel 8 standard) et protocole de foulée

Ce document décrit ce qu'il faut faire **sur un appareil physique** et ce qui a
réellement été vérifié dans cet environnement (voir la section « État réel »).

## A. Préparation

```bash
adb shell getprop ro.product.model      # "Pixel 8" attendu
adb shell getprop ro.build.version.release
adb install -r dist/ORBIT-Pedometer-debug.apk
adb shell pm grant com.orbit.pedometer.debug android.permission.ACTIVITY_RECOGNITION
```

## B. Comptage réel

| Test | Méthode | Résultat attendu |
|---|---|---|
| Comptage de base | marcher 100 pas, comparer au compteur système | écart ≤ 3 pas |
| Écran éteint | éteindre l'écran, marcher 100 pas, rallumer | les 100 pas sont comptés |
| Autre application | passer sur Maps, marcher 100 pas | le compteur continue |
| Verrouillage | verrouiller, marcher 100 pas | le compteur continue |
| Retour après 2 h | laisser le téléphone, revenir | aucun pas inventé pendant l'immobilité |
| Retrait des récents | balayer l'application, marcher 50 pas | reprise au prochain démarrage, pas perdus documentés |
| Redémarrage | redémarrer, marcher 50 pas | pas d'écrasement de l'historique, journée marquée estimée si intervalle long |
| Minuit | attendre 00:00 ou régler l'heure | nouvelle journée à 0, la veille conservée |
| Capteur absent | appareil sans `TYPE_STEP_COUNTER` | message « capteur indisponible » |

Commande de comparaison du capteur brut :

```bash
adb shell dumpsys sensorservice | grep -A3 -i "step counter"
```

## C. Batterie

```bash
adb shell dumpsys batterystats --reset
# utiliser le téléphone 6 h normalement
adb shell dumpsys batterystats --charged com.orbit.pedometer.debug > batterie.txt
grep -E "Sensor|Wake lock|ms partial" batterie.txt | head -20
```

Attendu : aucune ligne « Wake lock » imputable à ORBIT, et seuls les événements
de pas dans la section capteurs. Aucune valeur chiffrée n'est promise ici :
elle doit être relevée sur l'appareil.

## D. Rendu et fluidité

```bash
adb shell dumpsys gfxinfo com.orbit.pedometer.debug framestats | head -40
adb shell settings put system font_scale 1.3   # puis 2.0 pour l'audit police
```

Vérifier : anneau fluide, aucune saccade à l'ouverture des onglets, textes non
tronqués à 1,3× et 2,0×, zones tactiles ≥ 48 dp.

## E. Protocole de mesure de la foulée (sans GPS)

1. Choisir un parcours mesuré (piste d'athlétisme : 100 m exactement).
2. Mettre ORBIT à zéro en notant le nombre de pas avant le départ.
3. Marcher les 100 m à allure normale, compter les pas (ORBIT les compte aussi).
4. Foulée = 100 / nombre de pas. Exemple : 125 pas → 0,80 m.
5. Répéter 3 fois, retenir la moyenne, l'entrer dans Paramètres → Longueur de foulée.
6. Documenter la valeur retenue : la distance affichée reste une **estimation**
   (l'application l'indique explicitement).

## F. État réel dans cet environnement

- Aucun appareil physique connecté (`adb devices` vide) : les tests B, C, D et E
  **n'ont pas été exécutés**.
- Ce qui est vérifié automatiquement : 300+ tests JVM/Robolectric, audit de
  sémantique au format 411 × 914 dp, audits statiques (aucune alarme, aucun
  verrou de réveil, journal muet en release), compilation APK signée v2.
- Toute affirmation de test matériel dans ce dépôt doit citer la sortie de
  commande correspondante ; aucune ne le fait aujourd'hui, par honnêteté.
