# 06 — Rollback et sortie de bootloop

À lire **avant** l'étape 2. Garde ce document ouvert pendant toute la phase de modules.

Principe : on ne répare pas un système qui ne démarre pas depuis l'intérieur. On le répare depuis
l'extérieur — ADB, Safe Mode, ou fastboot.

---

## 6.0 Arbre de décision

| Symptôme | Gravité | Aller à |
| :-- | :-- | :-- |
| Le téléphone démarre, SystemUI redémarre en boucle (écran noir clignotant, barre d'état qui disparaît) | élevée | §6.1 |
| Le téléphone démarre, une fonctionnalité précise est cassée (horloge absente, tuile figée) | faible | §6.2 |
| Le téléphone reste sur le logo Google / animation de démarrage | **critique** | §6.3 |
| Le téléphone redémarre tout seul après quelques secondes, en boucle | **critique** | §6.3 |
| Rien ne répond, écran noir même en bootloader | critique matériel/logiciel | §6.4 |

---

## 6.1 SystemUI en boucle (le système démarre encore)

Cause typique sur ton build : style d'horloge de verrouillage Iconify sur A17 QPR3 (bug documenté,
voir `00-COMPATIBILITE.md` §0.3).

### Méthode rapide : désactiver le module fautif, pas tous

```bash
adb devices                                  # vérifier que l'appareil répond
adb shell su -c 'ls /data/adb/modules'       # retrouver l'identifiant exact
adb shell su -c 'touch /data/adb/modules/<id>/disable'
adb reboot
```

Le fichier `disable` neutralise le module au démarrage suivant sans le désinstaller. Une fois le
système stable, ouvre le module et désactive **la seule fonctionnalité fautive** (par exemple
« lockscreen clock »), puis supprime le fichier `disable` et redémarre.

### Méthode « je ne sais pas quel module »

```bash
adb shell magisk --remove-modules     # supprime TOUS les modules et redémarre
```

C'est brutal mais déterministe. Tu réinstalles ensuite un par un, en redémarrant entre chaque.

### Vérifier après redémarrage

```bash
adb shell pidof com.android.systemui
adb logcat -d -b crash | tail -50
```

SystemUI doit tenir plus de deux minutes sans nouveau crash.

---

## 6.2 Fonctionnalité cassée, système stable

Exemple : horloge qui disparaît quand une notification arrive, tuile QS figée, icône Wi-Fi fantôme.

1. Note la fonctionnalité exacte.
2. Désactive-la dans **le module propriétaire** (tableau §2.0), pas dans les deux.
3. Redémarre.
4. Si le problème persiste, c'est un conflit : désactive la même fonctionnalité dans l'autre module.

Rappel : sur ton build, deux modules ne doivent jamais gérer la même zone (barre d'état, QS, horloge
de verrouillage).

---

## 6.3 Bootloop (logo, animation, ou redémarrages en série)

### Étape 1 — Laisser Magisk travailler

Magisk détecte deux échecs de démarrage consécutifs (`boot_completed` absent) et passe
automatiquement en **Safe Mode** au troisième essai : il crée un fichier `disable` dans chaque module
et **désactive Zygisk**. Attends trois cycles complets avant d'intervenir.

### Étape 2 — ADB, si le débogage USB était activé

```bash
adb devices
adb shell magisk --remove-modules
```

La commande supprime tous les modules et redémarre. C'est la voie la plus rapide quand elle marche.

### Étape 3 — Boutons, si ADB n'est pas disponible

| Timing | Résultat |
| :-- | :-- |
| Volume bas maintenu **quelques secondes avant** l'animation, relâché **au début** de l'animation | Safe Mode **Magisk** seul (modules désactivés, réglages système intacts) — c'est ce que tu veux |
| Volume bas maintenu jusqu'au bout du démarrage | Safe Mode Magisk **et** Safe Mode Android (paramètres système partiellement réinitialisés) |

Le timing précis vient de la FAQ officielle Magisk : appuyer trop tard n'active que le Safe Mode
Android, sans désactiver les modules — le piège classique.

### Étape 4 — Si le système démarre en Safe Mode

1. Magisk → Modules : tous les modules ont un point désactivé.
2. Réactive **un seul** module (Vector d'abord), redémarre, teste.
3. Continue un par un. Le module qui fait boucler est identifié au premier redémarrage qui échoue.

### Étape 5 — Fastboot, dernier recours

```bash
adb reboot bootloader        # ou Volume bas + Power si le système ne répond plus
fastboot devices
fastboot getvar current-slot
fastboot flash init_boot init_boot.img     # init_boot.img USINE (étape 1.2)
fastboot reboot
```

Ou, avec le script fourni :

```bash
cd scripts
./02-restore-init-boot.sh --image /chemin/vers/init_boot.img
```

Conséquences : le root est perdu (c'est le but), **les données sont conservées**.

### Étape 6 — Re-rooter proprement

1. Ouvre l'app Magisk → *Installer* → *Sélectionner et patcher un fichier* → choisis l'`init_boot.img`
   **usine**.
2. Récupère l'image patchée (`magisk_patched-*.img`).
3. `fastboot flash init_boot magisk_patched-*.img` puis `fastboot reboot`.

---

## 6.4 Rien ne répond

1. Forcer l'extinction : **Power + Volume haut** maintenus ~10 s.
2. Redémarrer en bootloader : **Power + Volume bas**.
3. `fastboot devices` doit répondre. Sinon :
   - changer de câble (câble de données, pas de charge seule) ;
   - changer de port USB (port arrière sur un PC de bureau) ;
   - Windows : réinstaller le pilote Google USB Driver ;
   - Linux : vérifier `lsusb` et les règles udev.
4. Si `fastboot` répond, restaure l'`init_boot` usine (§6.3 étape 5).
5. Si le flash échoue et que tu veux repartir de zéro **en perdant les données** : image usine
   complète, `flash-all.sh` **sans** retirer le `-w`. À ne faire qu'en connaissance de cause.

---

## 6.5 Cas particulier : mise à jour OTA sur appareil rooté

Sur Pixel, une OTA s'installe sur le slot inactif, puis bascule. Avec Magisk sur `init_boot`, l'ordre
correct est :

1. Magisk → *Désinstaller Magisk* → **Restaurer les images** (restaure l'`init_boot` stock de ton build) ;
2. installer l'OTA complète (Paramètres → Système → Mise à jour) **sans redémarrer** ;
3. retourner dans Magisk → *Installer* → **Installer dans le slot inactif** ;
4. redémarrer.

Ne saute pas l'étape 1 : une OTA sur un `init_boot` patché échoue à la vérification.

---

## 6.6 Ce qu'il faut toujours avoir sous la main

| Élément | Emplacement |
| :-- | :-- |
| `init_boot.img` usine de ton build | PC + cloud + clé USB |
| `magisk_patched-*.img` correspondant | PC |
| `magisk-state.tgz` (modules + base Magisk) | PC |
| `MANIFEST.txt` avec les empreintes SHA-256 | PC |
| Sauvegarde Neo Backup / Swift Backup | support externe |
| Codes de secours 2FA | hors du téléphone |
| Ce document | PC ou impression |
