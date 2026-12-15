# Récupération, arrêt d'urgence et désinstallation

CELLGUARD ne doit jamais pouvoir couper l'accès réseau de l'appareil de façon
irréversible. Trois mécanismes indépendants permettent de revenir à l'état normal.

---

## 1. Arrêt d'urgence depuis l'application

**Accueil → bouton « Urgence »**, ou **Réglages → Désactiver toutes les
restrictions** (confirmation demandée).

Ce que fait l'opération :

1. `cellguardctl panic` supprime les jumps CELLGUARD de `OUTPUT` (IPv4 et IPv6) ;
2. vide et supprime les quatre chaînes `CELLGUARD4_A/B`, `CELLGUARD6_A/B` ;
3. passe `enabled=0` dans `rules.conf` et supprime `applied.sig` ;
4. vérifie qu'aucun jump CELLGUARD ne subsiste et retourne `RESULT=ok` ;
5. l'application remet son propre drapeau `enabled` à `false` ;
6. une entrée `PANIC` est ajoutée au journal.

**Ne sont pas touchés** : les chaînes Android/netd, les règles d'autres modules,
les politiques SELinux, les partitions système.

---

## 2. Bouton d'action Magisk

Magisk → Modules → CELLGUARD → bouton **Action**.

Exécute `action.sh` → `cellguardctl panic`. Fonctionne même si l'application est
désinstallée ou ne démarre pas.

---

## 3. Ligne de commande (ADB ou terminal root)

```bash
# État complet
adb shell su -c '/data/adb/modules/cellguard/bin/cellguardctl status'

# Arrêt d'urgence
adb shell su -c '/data/adb/modules/cellguard/bin/cellguardctl panic'

# Désactiver puis réappliquer (retire les règles proprement)
adb shell su -c '/data/adb/modules/cellguard/bin/cellguardctl disable'
```

Vérification attendue après `panic` :

```
jump_v4=0
jump_v6=0
rules_v4=0
rules_v6=0
RESULT=ok
```

Un `.old` laissé par une installation interrompue n'est jamais détruit : il est
déplacé dans `/data/adb/cellguard/rescue/backup.<horodatage>.<pid>` (trois copies
les plus récentes conservées).

---

### 3.4 Verrou du moteur : « busy » n'est pas une panne

Le moteur protège ses décisions de verrou par un mutex noyau (`flock` sur
`/data/adb/cellguard/.mutex`), **éprouvé avant usage**. Si aucun mutex sûr n'est
disponible sur l'appareil (binaire absent, ou `flock` qui n'exclut pas
réellement), le moteur **refuse** de reprendre un verrou laissé par une instance
morte : la commande répond `RESULT=error` / `ERROR=busy`.

C'est volontaire : reprendre un verrou sans exclusion mutuelle peut déplacer le
verrou d'une instance vivante et lancer deux démons sur la même table. La
récupération reste alors manuelle et explicite :

```bash
su -c '/data/adb/modules/cellguard/bin/cellguardctl lock-state'
su -c '/data/adb/modules/cellguard/bin/cellguardctl daemon stop'
```

`lock-state` répond `free`, `live` ou `dead` avec l'identité du propriétaire
(`pid` + heure de démarrage). Un verrou n'est cassé que par `lock-break <pid>
<starttime>`, avec l'identité réellement affichée par `lock-state` — jamais par
un `rm` à l'aveugle.

## 4. Désinstallation complète

### 4.1 Module Magisk

1. Désactiver la protection (section 1 ou 2).
2. Magisk → Modules → CELLGUARD → **Supprimer**.
3. Redémarrer.

`uninstall.sh` exécute `panic`, arrête le démon, retire toute chaîne résiduelle
et supprime `/data/adb/cellguard` — mais **seulement s'il peut le prouver**.
Trois refus possibles, chacun laissant l'état intact pour le diagnostic :

| `ERROR=` | Signification | Que faire |
|---|---|---|
| `daemon_running` | le démon n'a pas pu être arrêté (il répond encore) | relancer `cellguardctl daemon stop`, puis réessayer |
| `cleanup_not_verified` | `bin/cellguard-proof.sh` ne prouve pas les deux familles `clean` (une famille illisible, un backend absent, ou une règle CELLGUARD restante) | inspecter `cellguardctl status`, `cellguardctl dump` |
| `state_not_removed` | le répertoire d'état existe encore après suppression | vérifier les droits de `/data/adb` |

La preuve est produite par `bin/cellguard-proof.sh`, indépendant de la logique de
nettoyage : `CLEAN_V4=clean|dirty|absent|unverified`, idem `CLEAN_V6`.

- `clean` : la famille a été relue, elle ne contient plus rien de CELLGUARD.
- `dirty` : des règles ou chaînes CELLGUARD subsistent.
- `absent` : la famille n'a **pas de backend** (binaire absent ou non
  exécutable). Ce n'est pas un nettoyage : rien n'a pu être vérifié.
- `unverified` : la réponse du moteur est incomplète, ambiguë ou instable
  (clé manquante ou dupliquée, ligne inconnue, `END=ok` absent, `snapshot=racy`).

Depuis la 1.0.12, seul `clean` autorise une conclusion : `absent` et `unverified`
sont traités comme des refus, jamais comme « probablement propre ».

Depuis la 1.0.13, le comptage est fait **par famille** par un analyseur de champs
et le code de sortie de `iptables -S` est vérifié : un listing en échec produit
`unverified` (`listing_failed_v4:1`), et un flux d'enregistrements incohérent
avec son marqueur de fin produit `record_malformed_v4` / `record_malformed_v6`.
Une famille ne peut donc plus être déclarée propre parce qu'une commande a
échoué silencieusement.

### 4.2 Application

```bash
adb uninstall dev.cellguard.app
```

Les règles et réglages (DataStore) et le journal sont supprimés avec l'application.

### 4.3 Vérification finale

```bash
adb shell su -c 'iptables -S OUTPUT | grep CELLGUARD'
adb shell su -c 'ip6tables -S OUTPUT | grep CELLGUARD'
```

Les deux commandes doivent ne rien retourner.

---

## 5. Dépannage

### « Je n'ai plus de réseau cellulaire après avoir bloqué une application »

- Vérifier qu'il ne s'agit pas d'un simple mode avion ou d'une perte de signal.
- Accueil → **Urgence**. Si l'accès revient, le blocage était bien en cause :
  vérifier ensuite quelle application a été bloquée et si son UID est partagé
  avec un composant système.
- En dernier recours : bouton d'action Magisk.

### « L'application ne détecte plus le module »

```bash
adb shell su -c 'ls -l /data/adb/modules/cellguard'
adb shell su -c '/data/adb/modules/cellguard/bin/cellguardctl version'
```

Si le répertoire manque : réinstaller le module (application ou Magisk).

### « Le démon est arrêté »

Réglages → **Redémarrer le démon**, puis Diagnostic. Si le redémarrage échoue,
consulter `/data/adb/cellguard/daemon.log` :

```bash
adb shell su -c 'tail -n 50 /data/adb/cellguard/daemon.log'
```

### « Les règles disparaissent après un redémarrage »

- Vérifier que le module n'est pas désactivé dans Magisk (`disable` présent).
- Vérifier `/data/adb/cellguard/boot.log`.
- `service.sh` attend `sys.boot_completed` + 8 s ; sur certains appareils la radio
  met plus longtemps. Le démon réapplique ensuite automatiquement.

### « Un autre module réseau entre en conflit »

CELLGUARD n'insère qu'un jump en tête de `OUTPUT`. Si un autre module insère son
propre jump avant, les deux s'appliquent (union). En cas de comportement
incohérent, lancer **Auto-test** puis **Appliquer**, et consulter le dump de
diagnostic (`iptables -S OUTPUT`, chaînes CELLGUARD).

### « Le téléphone démarre en boucle après installation »

Cela ne doit pas arriver : le module ne modifie aucun fichier système, seulement
`/data/adb`. Si cela se produit, démarrer en mode sans échec Magisk
(volume bas pendant le boot) pour désactiver les modules, puis retirer CELLGUARD.

### Réinitialisation complète de l'état du moteur

```bash
adb shell su -c '/data/adb/modules/cellguard/bin/cellguardctl panic'
adb shell su -c 'rm -rf /data/adb/cellguard'
adb shell su -c '/data/adb/modules/cellguard/bin/cellguardctl daemon restart'
```

Le moteur recrée son répertoire d'état avec une configuration vide (protection
désactivée).

---

## Désinstaller l'application sans perdre la protection

La configuration du pare-feu vit dans le module (`/data/adb/cellguard`), pas dans
l'application. Désinstaller l'APK (`adb uninstall dev.cellguard.app`) **ne retire
ni le module, ni les règles** : le filtrage continue.

Pour réinstaller ensuite (y compris la migration 1.0.0 → 1.0.1), la nouvelle
application relit la configuration du moteur au premier lancement et la reprend.
Pour tout retirer réellement, il faut supprimer le module Magisk (ou lancer
`cellguardctl panic` puis désactiver le module).
