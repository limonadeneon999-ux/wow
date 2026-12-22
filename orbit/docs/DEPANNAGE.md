# Guide de dépannage

## Le compteur reste à 0

1. Vérifier la permission « Activité physique » : Paramètres Android →
   Applications → ORBIT → Autorisations. Sans elle, ORBIT affiche un bandeau
   explicite et ne compte rien.
2. Vérifier que le téléphone possède bien le capteur :
   `adb shell dumpsys sensorservice | grep -i step`. Un appareil sans
   `TYPE_STEP_COUNTER` affiche « capteur indisponible » : c'est honnête, pas un bogue.
3. Vérifier que le suivi n'est pas suspendu (bandeau « Suivi suspendu » ou tuile
   de réglages rapides).
4. Après un redémarrage, les pas effectués avant la première lecture ne peuvent
   pas être récupérés : le capteur ne les expose qu'en valeur cumulée.

## Les pas semblent trop élevés

Le capteur matériel cumule tous les pas détectés, y compris en voiture sur route
dégradée. ORBIT plafonne une journée à 45 000 pas et marque la journée comme
« estimée » quand une interruption a eu lieu : l'annotation est visible sur
l'accueil et dans le CSV.

## La notification de suivi disparaît

Android peut arrêter un service de premier plan si l'utilisateur retire
l'application des applications récentes sur certains appareils. ORBIT redémarre
au prochain déverrouillage ou au prochain démarrage (BootReceiver). Aucun
redémarrage forcé n'est tenté : les réveils programmés sont interdits par choix
(tests `StaticAuditTest`).

## L'export CSV échoue

Le sélecteur de fichiers Android doit recevoir une destination accessible en
écriture. Choisir « Téléchargements » ou un dossier local, pas une source cloud
en lecture seule.

## L'application consomme trop de batterie

Le suivi utilise uniquement les événements du capteur matériel
(`TYPE_STEP_COUNTER`) : aucune lecture périodique de l'accéléromètre, aucun
réveil programmé, aucun verrou d'écran. Si la consommation paraît anormale :

```bash
adb shell dumpsys batterystats --charged com.orbit.pedometer.debug | head -60
```

Comparer la ligne « Sensor » : seuls les événements de pas doivent apparaître.

## Signaler un problème

Fournir : modèle exact (`adb shell getprop ro.product.model`), version Android,
version ORBIT (Paramètres → À propos) et la sortie de `adb logcat -d | grep Orbit`.
