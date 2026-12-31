# Étape 1 — Sécurité et sauvegarde (à faire en entier avant tout module)

Objectif : à la fin de cette étape, tu peux **revenir à un Pixel 8 Pro stock qui démarre**, même si
le téléphone ne boote plus. Tant que ce n'est pas vrai, on n'installe rien.

Durée : 30 à 45 min. Prérequis matériels : câble USB de données (pas un câble de charge seule),
PC avec `adb`/`fastboot`, batterie > 60 %.

---

## 1.0 Pourquoi cette étape n'est pas optionnelle sur ton build

Trois particularités de ta configuration rendent le rollback plus délicat que sur un Android 14 :

1. **Le root est sur `init_boot`, pas sur `boot`.** L'`init_boot.img` présent sur ton téléphone est
   déjà **patché par Magisk**. Le sauvegarder ne te rend pas un appareil stock : ça te rend un
   appareil rooté. Le seul vrai filet de sécurité est l'`init_boot.img` **extrait de l'image usine**
   de ton build exact.
2. **Magisk 31.1 a supprimé les popups de demande de root.** L'accès doit être pré-accordé dans
   l'onglet Superutilisateur — sinon `adb shell su` renvoie un refus et tes sauvegardes échouent
   silencieusement (elles semblent réussir, les fichiers sont vides).
3. **Android 17 est récent.** Les modules système qui hookent SystemUI (Iconify, PixelXpert-Next)
   sont la principale cause de boucle de démarrage sur les builds QPR. Le rollback doit être prêt
   *avant* l'étape 2, pas après.

---

## 1.1 Preflight — lecture seule, aucun risque

```bash
cd nothing-os-android/scripts
chmod +x 00-preflight.sh
./00-preflight.sh
```

Le script :

- vérifie `adb` et le nombre d'appareils connectés ;
- refuse de continuer si le nom de code n'est pas `husky` (protection anti-commande-sur-le-mauvais-téléphone) ;
- lit `ro.build.id`, `ro.build.version.release`, `ro.build.version.sdk`, `ro.build.fingerprint`, `ro.build.version.security_patch` ;
- détecte le niveau QPR en cherchant les propriétés contenant `qpr` ;
- lit la version Magisk (`magisk -v`, `magisk -V`), l'état du ramdisk, la présence de Zygisk ;
- liste `/data/adb/modules` avec leur état (`disable`, `remove`, `update`) ;
- teste `su` sur l'UID shell et signale explicitement s'il n'est pas autorisé ;
- affiche l'espace libre sur `/data` ;
- écrit un rapport daté dans `scripts/reports/preflight-<horodatage>.txt`.

**Si `su` est refusé** : Magisk → onglet **Superutilisateur** → ajouter l'entrée `Shell` (UID 2000),
puis relancer. Sans ça, l'étape 1.3 est impossible.

Colle-moi le rapport : je vérifie le QPR, la version de Magisk et la liste des modules avant qu'on
touche à quoi que ce soit.

---

## 1.2 Récupérer l'`init_boot.img` **d'origine** (le seul vrai filet de sécurité)

### a) Identifier ton build exact

```bash
adb shell getprop ro.build.id
adb shell getprop ro.build.fingerprint
```

Exemple de ce que tu vas voir : `CP2A.260905.007` / `google/husky/husky:17/CP2A.260905.007/...`.

### b) Télécharger l'image usine correspondante

| Ressource | Adresse |
| :-- | :-- |
| Images usine Pixel 8 Pro (`husky`) | https://developers.google.com/android/images#husky |
| OTA complètes Pixel 8 Pro | https://developers.google.com/android/ota#husky |

Choisis **exactement** le numéro de build lu en (a). Vérifie le SHA-256 affiché sur la page contre
celui du fichier téléchargé :

```bash
sha256sum husky-<build>-factory-<hash>.zip
```

### c) Extraire l'image

```bash
unzip husky-<build>-factory-<hash>.zip          # donne image-husky-<build>.zip
unzip image-husky-<build>.zip                   # donne init_boot.img, boot.img, etc.
sha256sum init_boot.img | tee init_boot-stock.sha256
```

Contenu attendu : `boot.img`, `init_boot.img`, `vendor_boot.img`, `bootloader-*.img`, `radio-*.img`,
`super_empty.img`, `system.img`, `vbmeta*.img`, `flash-all.sh`.

### d) Stocker trois copies

- PC (dossier de travail),
- stockage cloud,
- clé USB ou carte SD.

**Une sauvegarde présente uniquement sur le téléphone ne sert à rien** : en cas de bootloop, tu ne
peux plus la lire. C'est l'erreur la plus fréquente.

---

## 1.3 Sauvegarder l'`init_boot` actuel (patché), les deux slots

Utile pour revenir à *l'état rooté actuel* sans reflasher, et pour comparer les empreintes.

```bash
adb shell su -c 'ls -l /dev/block/by-name/ | grep init_boot'
adb shell su -c 'dd if=/dev/block/by-name/init_boot_a of=/data/local/tmp/init_boot_a.img'
adb shell su -c 'dd if=/dev/block/by-name/init_boot_b of=/data/local/tmp/init_boot_b.img'
adb pull /data/local/tmp/init_boot_a.img .
adb pull /data/local/tmp/init_boot_b.img .
sha256sum init_boot_a.img init_boot_b.img
adb shell su -c 'rm /data/local/tmp/init_boot_a.img /data/local/tmp/init_boot_b.img'
```

Notes :

- `init_boot` fait ~8 Mo sur Pixel 8 Pro : le `dd` est instantané.
- Le lien `/dev/block/by-name/init_boot` pointe vers le slot actif ; on lit `_a` et `_b`
  explicitement pour ne pas dépendre du slot courant.
- L'empreinte de `init_boot_a.img` ou `_b` **doit différer** de celle de l'`init_boot.img` usine
  (l'un est patché, l'autre non). Si elles sont identiques, ton root n'est pas où tu crois : arrête
  et signale-le.

Tout est automatisé dans `scripts/01-backup.sh`.

---

## 1.4 Sauvegarder l'état root

```bash
adb shell su -c 'magisk -v; magisk -V; magisk --path'
adb shell su -c 'ls -la /data/adb/modules'
adb shell su -c 'tar -czf /data/local/tmp/magisk-state.tgz -C /data/adb magisk.db modules'
adb shell su -c 'tar -czf /data/local/tmp/xposed-state.tgz -C /data/adb lspd 2>/dev/null || true'
adb pull /data/local/tmp/magisk-state.tgz .
adb pull /data/local/tmp/xposed-state.tgz .
adb shell getprop > props-backup.txt
```

Ce que contiennent ces fichiers :

| Fichier | Contenu | Pourquoi c'est important |
| :-- | :-- | :-- |
| `magisk.db` | politiques superutilisateur, denylist, réglages MagiskSU | reconstruire ton root à l'identique |
| `modules/` | tous tes modules actuels (y compris celui qui modifie déjà ta barre d'état) | identifier le coupable en cas de conflit |
| `lspd/` | base de données du framework Xposed (si présent) | retrouver la liste des modules Xposed activés |

`scripts/01-backup.sh` fait tout ça et génère un `MANIFEST.txt` avec les empreintes SHA-256.

---

## 1.5 Sauvegarder les données utilisateur

Le système ne sera pas effacé, mais un rollback raté peut l'être (voir `06-rollback-bootloop.md`,
section `flash-all` sans `-w`).

| Donnée | Méthode recommandée |
| :-- | :-- |
| Photos / vidéos | Google Photos (synchronisé) ou copie USB |
| SMS, journal d'appels, APK + données | **Neo Backup** (open source, root, GitHub `NeoApplications/Neo-Backup`) ou Swift Backup (Play Store) |
| Applications + données | idem, export sur stockage externe |
| **Graines 2FA / codes de secours** | **export manuel obligatoire** avant toute modification système : si le téléphone ne démarre plus, tu perds l'accès à tes comptes |
| Clés d'authentification matérielle / passkeys | vérifier qu'un second facteur existe ailleurs |

Point sécurité : ces sauvegardes contiennent des données personnelles. Garde-les sur un support
chiffré, ne les mets pas dans un dossier synchronisé public, et supprime les exports temporaires
laissés dans `/data/local/tmp`.

---

## 1.6 Tester le chemin de rollback (à blanc, sans rien flasher)

Objectif : vérifier que `fastboot` voit le téléphone **avant** d'en avoir besoin.

```bash
adb reboot bootloader
fastboot devices                      # doit afficher le numéro de série
fastboot getvar current-slot          # a ou b
fastboot getvar unlocked              # doit répondre: unlocked: yes
fastboot reboot
```

Ne flashe rien à cette étape. Retiens simplement la commande de restauration :

```bash
# restauration de l'image usine sur le slot actif
fastboot flash init_boot init_boot.img
fastboot reboot
```

Le script `scripts/02-restore-init-boot.sh` encapsule cette opération avec vérification d'empreinte
et confirmation manuelle obligatoire.

---

## 1.7 Connaître les protections déjà en place

Magisk intègre une protection anti-bootloop. D'après la FAQ officielle
(https://topjohnwu.github.io/Magisk/faq.html) :

- si l'appareil échoue **deux fois de suite** à terminer le démarrage (`boot_completed`), Magisk
  passe automatiquement en **Safe Mode** au démarrage suivant : il crée un fichier `disable` dans
  chaque dossier de module et **désactive Zygisk** ;
- en mode Safe Mode, **tous** les modules sont désactivés, y compris ceux dont tu as besoin : c'est
  un état de secours, pas un état d'usage.

Trois façons de déclencher la récupération :

| Méthode | Quand | Commande / geste |
| :-- | :-- | :-- |
| Automatique | 2 échecs de boot consécutifs | rien à faire |
| ADB | téléphone visible en `adb devices` | `adb shell magisk --remove-modules` (supprime **tous** les modules puis redémarre) |
| Application | le système démarre encore | Magisk → menu Redémarrer (icône power) → **Safe Mode** |
| Boutons | système bloqué, pas d'ADB | Volume bas **quelques secondes avant** l'animation de boot, relâché **au début** de l'animation → Safe Mode Magisk uniquement |

Détail complet et cas dégradés : [`06-rollback-bootloop.md`](06-rollback-bootloop.md).

---

## 1.8 Checklist de sortie de l'étape 1

Tu ne passes à l'étape 2 que si **les six lignes** sont vraies.

| # | Condition | Comment le vérifier |
| :-: | :-- | :-- |
| 1 | `init_boot.img` **usine** présent sur PC + cloud + support externe | `ls -l` sur les trois emplacements |
| 2 | Empreinte SHA-256 de l'image usine notée et identique aux trois copies | `sha256sum` |
| 3 | `init_boot_a.img` / `init_boot_b.img` sauvegardés, empreintes différentes de l'usine | `sha256sum` |
| 4 | `magisk-state.tgz` + `MANIFEST.txt` générés et relus | `tar -tzf` |
| 5 | `fastboot devices` répond, `current-slot` et `unlocked` connus | étape 1.6 |
| 6 | `su` fonctionne depuis `adb shell` (UID shell autorisé) | `adb shell su -c id` → `uid=0` |

---

## 1.9 Ce que tu me renvoies

1. La sortie complète de `00-preflight.sh`.
2. Le `ro.build.id` et le niveau QPR détecté.
3. Les deux empreintes : `init_boot.img` (usine) et `init_boot_a.img` (patché).
4. `ls /data/adb/modules` (pour identifier le module qui modifie déjà ta barre d'état).
5. Une capture de l'écran d'accueil de l'app Magisk (version, Zygisk, Ramdisk).

Avec ça, je valide l'étape 1 et on enchaîne sur l'étape 2 avec les versions exactes de modules
adaptées à ton QPR.
