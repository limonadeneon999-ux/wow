# Installer ORBIT sur un Google Pixel 8 (standard)

ORBIT cible `minSdk 26` / `targetSdk 35`. Le Pixel 8 standard (Android 14 puis 15)
remplit ces conditions. Aucun compte, aucune connexion réseau n'est nécessaire.

## 1. Préparer le téléphone

1. Paramètres → À propos du téléphone → appuyer 7 fois sur « Numéro de build ».
2. Paramètres → Système → Options pour les développeurs → activer « Débogage USB ».
3. Brancher le câble USB, accepter « Autoriser le débogage USB » sur le téléphone.

Vérifier la détection et le modèle réel :

```bash
adb devices -l
adb shell getprop ro.product.model     # doit afficher "Pixel 8" (pas "Pixel 8 Pro")
adb shell getprop ro.build.version.sdk # 34 ou 35
```

## 2. Installer l'APK

```bash
adb install -r dist/ORBIT-Pedometer-debug.apk
```

L'APK est signé en debug (schéma v2). Pour vérifier l'intégrité avant installation :

```bash
sha256sum dist/ORBIT-Pedometer-debug.apk
cat dist/ORBIT-Pedometer-debug.apk.sha256
```

## 3. Première ouverture

1. ORBIT demande l'accès à l'activité physique (`ACTIVITY_RECOGNITION`).
   Sans cette permission, le compteur ne peut pas lire le capteur de pas :
   l'application affiche alors une explication, jamais des valeurs inventées.
2. Après acceptation, le service de premier plan démarre et la notification
   « Suivi des pas actif » apparaît.
3. Marcher une vingtaine de pas : le compteur doit augmenter.

## 4. Vérifier le comptage réel

```bash
# Valeur brute du capteur matériel, indépendante d'ORBIT
adb shell dumpsys sensorservice | grep -i "step counter" | head
```

Comparer avec le nombre affiché : les deux doivent progresser ensemble.

## 5. Désinstaller

```bash
adb uninstall com.orbit.pedometer.debug
```

L'historique local est supprimé avec l'application : exporter le CSV avant
(Paramètres → Exporter les statistiques).
