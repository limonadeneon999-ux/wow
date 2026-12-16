# Installation, mise à jour et compilation

## 1. Prérequis

| Élément | Valeur |
|---|---|
| Appareil de référence | Google Pixel 8 Pro (ARM64) |
| Android | 12 minimum, cible Android 17 (API 37) |
| Root | Magisk 26+ (référence 31.0), bootloader déverrouillé |
| Noyau | `iptables` et `ip6tables` disponibles |
| Compilation | JDK 21, Android SDK platform 37 / build-tools 37, Gradle 9 |

L'application demande `QUERY_ALL_PACKAGES` (lister les applications) et
`ACCESS_NETWORK_STATE` (identifier le réseau). Elle ne demande **pas** `INTERNET`.

---

## 2. Installer l'application

```bash
adb install -r dist/cellguard-1.0.7.apk      # dernière version publiée
```

Ou copier l'APK sur le téléphone et l'ouvrir.

> La 1.0.8 n'a pas encore d'APK signé publié (clé absente de l'environnement de
> build) : voir [SECURITY.md](SECURITY.md#9-publier-une-version-quand-la-clé-est-absente).

**Migration depuis la 1.0.0** : la 1.0.0 est signée avec une clé compromise et les
versions 1.0.1 et suivantes avec une nouvelle identité. Android refuse donc la mise à jour en place ; il
faut désinstaller l'application puis installer la 1.0.7. Les règles ne sont pas
perdues : elles vivent dans le module, et l'application les ré-adopte au premier
lancement. Procédure détaillée : [SECURITY.md](SECURITY.md#4-procédure-de-migration-100--101).

Au premier lancement, Magisk affiche une demande `su` : accorder l'accès
**permanent** à CELLGUARD.

---

## 3. Installer le moteur

### 3.1 Depuis l'application (recommandé)

1. Accueil → carte **Installer le moteur** → **Installer maintenant**.
2. L'application :
   - extrait `assets/cellguard-module.zip` dans son cache,
   - calcule son SHA-256,
   - l'installe dans `/data/adb/modules/cellguard`,
   - démarre `cellguardd`,
   - applique immédiatement la configuration.
3. Le bouton disparaît une fois le module détecté ; l'accueil affiche
   « Moteur opérationnel ».

### 3.2 Via Magisk

1. Copier `dist/cellguard-module.zip` sur l'appareil.
2. Magisk → **Modules** → **Installer depuis un fichier** → sélectionner le ZIP.
3. Redémarrer.
4. Ouvrir CELLGUARD : le module doit être détecté.

### 3.3 Vérification

```bash
adb shell su -c '/data/adb/modules/cellguard/bin/cellguardctl status'
```

Attendu :

```
RESULT=ok
proto=2
version=1.0.16
module=1
daemon=1
daemon_state=alive
enabled=0
mode=reject
cell_ifaces=…
iptables=1
ip6tables=1
rules_dump_4=1
rules_dump_6=1
snapshot=stable
interfaces_source=app
…
END=ok
RESULT=ok
```

`daemon=1` n'est qu'un raccourci de `daemon_state=alive` : un fichier PID
illisible, un fichier réduit au PID ou un battement de cœur illisible donnent
`daemon_state=unknown` et `daemon=0` (voir [LIMITES.md](LIMITES.md)).

Puis dans l'application : **Réglages → Diagnostic complet**.

---

## 4. Première configuration

1. **Applications** : bloquer une application de test (ex. YouTube).
2. Vérifier le bandeau de confirmation et l'entrée dans **Activité**.
3. Accueil : le compteur « Bloquées » augmente, l'anneau se remplit.
4. Test fonctionnel : couper le Wi-Fi, ouvrir l'application bloquée → pas de réseau ;
   réactiver le Wi-Fi → elle fonctionne à nouveau.

---

## 5. Mise à jour

### Application

```bash
adb install -r dist/cellguard-1.0.7.apk
```

Les données (règles, réglages, journal) sont conservées.

Un module **antérieur à la 1.0.6** ne fournit ni `snapshot` ni
`interfaces_source` : l'application 1.0.8 le signale (`PROTOCOL_INCOMPLETE`) et
refuse d'afficher `ACTIVE`. Installer le module livré avec l'application.

### Moteur

- Depuis l'application : Réglages → **Installer le moteur** (si une nouvelle
  version est proposée), ou
- via Magisk avec le nouveau ZIP.

L'installeur intégré remplace l'ancien module de façon transactionnelle
(`cellguard.new` → `cellguard`), sans laisser de résidu.

---

## 6. Désinstallation

### Retirer la protection uniquement

Accueil → **Urgence**, ou Réglages → **Désactiver toutes les restrictions**.

### Désinstaller le module

Magisk → Modules → CELLGUARD → **Supprimer**, puis redémarrer.
`uninstall.sh` retire les chaînes CELLGUARD et `/data/adb/cellguard`.

### Désinstaller l'application

```bash
adb uninstall dev.cellguard.app
```

Si le module est encore présent, le désinstaller d'abord (sinon les règles
restent actives jusqu'au retrait du module).

---

## 7. Compilation depuis les sources

```bash
cd cellguard
export ANDROID_HOME=/chemin/vers/android-sdk
./gradlew :app:testDebugUnitTest :app:assembleRelease :app:collectDist
```

Tâches utiles :

| Tâche | Résultat |
|---|---|
| `:app:testDebugUnitTest` | tests unitaires JVM (35) |
| `:app:assembleDebug` | APK debug (`dev.cellguard.app.debug`) |
| `:app:assembleRelease` | APK release signé |
| `:app:packageMagiskModule` | `build/outputs/module/cellguard-module.zip` |
| `:app:collectDist` | copie APK + ZIP dans `dist/` |

Le ZIP du module est généré de façon déterministe (horodatage fixe, ordre trié :
deux builds donnent un fichier identique). L'APK, lui, n'est pas reproductible
octet pour octet (horodatage de signature) : seules les empreintes publiées dans
`dist/SHA256SUMS` font foi pour les fichiers livrés.
puis embarqué dans les assets de l'APK : l'application peut toujours réinstaller
exactement le moteur correspondant à sa version.

### Signature

**Aucune clé privée n'est versionnée.** Le build lit la clé dans l'environnement
ou dans un fichier local ignoré par Git :

```bash
export CELLGUARD_KEYSTORE=/chemin/hors/depot/cellguard-release.jks
export CELLGUARD_KEYSTORE_PASSWORD='…'
export CELLGUARD_KEY_ALIAS=cellguard
export CELLGUARD_KEY_PASSWORD='…'
```

ou `signing/keystore.properties` (même format, ajouté au `.gitignore`). Sans clé,
`tools/build-all.sh` refuse de produire une release : il n'y a **aucun repli sur
la clé de debug**.

Générer une nouvelle identité :

```bash
keytool -genkeypair -keystore /chemin/hors/depot/cellguard-release.jks \
        -alias cellguard -keyalg RSA -keysize 4096 -validity 10000
```

Vérifier l'APK produit :

```bash
apksigner verify --print-certs dist/cellguard-1.0.7.apk
# SHA-256 attendu : 6e69a381b65d925b967b22b782579eaca0a569f7c9223923d7b7291690fd92be
```

Historique : la clé de la 1.0.0 a été publiée par erreur et est considérée comme
compromise. Voir [SECURITY.md](SECURITY.md).

---

## 8. Dépannage d'installation

| Symptôme | Cause probable | Solution |
|---|---|---|
| « Accès root refusé » | `su` non accordé | Magisk → Superuser → CELLGUARD → autoriser |
| « Module absent » | module non installé | Accueil → Installer le moteur |
| Installation du moteur : `no_unzip` | ni `unzip` ni busybox Magisk | installer via Magisk à la place |
| `checksum_mismatch` | APK modifié / ZIP corrompu | réinstaller l'APK officiel |
| `no_iptables` | noyau sans iptables | appareil non compatible |
| Le moteur reste « Arrêté » | `cellguardd` tué | Réglages → Redémarrer le démon |
| Règles absentes après boot | `service.sh` trop tôt | attendre ~10 s, puis Synchroniser |
