# Étape 0 — Vérification de compatibilité Android 17

**Vérifié le 2026-12-31** par lecture directe des métadonnées de release (API GitHub), des README et
des issues des projets. Ce document remplace toute supposition : chaque ligne a une source et une date.

Appareil cible : **Pixel 8 Pro** (nom de code `husky`), **Android 17** (API 37), **Pixel UI stock**,
**Magisk 31.1**, bootloader déverrouillé, root sur `init_boot.img`.

---

## 0.1 Contexte de version

| Élément | Valeur | Source |
| :-- | :-- | :-- |
| Android 17 | API **37**, nom de code « Cinnamon Bun », sortie **2026-06-16** | `endoflife.date/api/android.json` |
| Successeur de LSPosed | Le projet s'appelle désormais **Vector** (`JingMatrix/Vector`) ; `JingMatrix/LSPosed` publie les builds `Vector-v2.2-*` | release `canary-3120`, 2026-11-30 |
| Partition root du Pixel 8 Pro | `init_boot` (pas `boot`) — confirmé par ta configuration | doc Google Pixel / ton retour |

> Conséquence directe : toute la littérature « LSPosed 1.9.x » que tu trouveras en ligne est
> obsolète pour ton build. Sur A17, le framework à installer est **Vector**, pas l'ancien LSPosed.

---

## 0.2 Matrice de décision

| Composant | Version vérifiée | Preuve de support A17 | Verdict |
| :-- | :-- | :-- | :-- |
| **Magisk** | v31.1 (2026-10-25) | Zygisk intégré : correctifs spécifiques A17 QPR2 mergés (issues `closed` du 2026-08-12 et 2026-08-04) | **GO** (déjà installé) |
| **Vector** (Xposed) | v2.2 canary-3120 (2026-11-30) | README : « Vector supports devices running **Android 8.1 through Android 17 Beta** » | **GO** |
| **NeoZygisk** (Zygisk alternatif) | v2.4 (2026-08-08) | Notes de version : « adds **Android 17** support », signatures zygote `useFifoUi` + `cgroupUid` (QPR2) | **GO en secours** — seulement si l'injection Zygisk intégrée échoue |
| **PixelXpert** original (siavash79) | v5.1.1 (2025-12-17) | Dernière release antérieure à A17 ; aucune mention A17 | **NO-GO** |
| **PixelXpert-Next** (fork) | v6.1.7 (2026-12-06) | Notes de version, section *Compatibility* : « Pixel Stock Rom : **17**, 17 QPR1 (support limité), 17 QPR2, 17 QPR3 Beta » | **GO** |
| **Iconify** | v8.0.0 (2026-05-23) | README, section *Requirements* : « Android 16 QPR1 and later → use v8.0.0 and later » ; branche `beta` active (commits du 2026-12-28) | **GO avec précautions** (voir §0.3) |
| **Lawnchair** | 16 Beta 1 (2026-12-23) / nightly 16-dev (2026-12-30) | Basé sur Launcher3 **Android 16** ; README : QuickSwitch limité à « Android 15-16 » | **GO**, sauf intégration Récents |
| **Arcticons Black** | F-Droid 16.0.0 (`com.donnnno.arcticons`) | pack d'icônes = aucun hook système | **GO** |
| **Doto** (police point-matrix) | Google Fonts, licence **OFL** | fichier de police, aucune dépendance système | **GO** |
| **KWGT Pro** | boutique Play, version non vérifiable depuis ici | app autonome, pas de hook | **GO**, à jour depuis le Play Store |
| **« Everything Widgets »** | — | **aucune source crédible trouvée** lors de mes vérifications (recherche web bloquée + aucun dépôt correspondant) | **NO-GO tant que non identifié** — voir §0.5 |

---

## 0.3 Risques connus d'Iconify sur Android 17

Relevés dans les issues du dépôt `Mahmud0808/Iconify` (recherche « Android 17 », 20 résultats) :

| Symptôme | Build concerné | Gravité | Mitigation |
| :-- | :-- | :-- | :-- |
| **Boucle de crash SystemUI / redémarrage RescueParty** après sélection d'un style d'horloge d'écran de verrouillage | A17 **QPR3** | **critique** | ne pas toucher aux styles d'horloge du lock screen sur QPR3 ; si ça arrive → [`06-rollback-bootloop.md`](06-rollback-bootloop.md) |
| Wallpaper « depth » remis par défaut après redémarrage de SystemUI | A17 **QPR2** | moyen | désactiver l'effet depth, ou l'accepter comme non persistant |
| Horloge/AOD personnalisée qui disparaît à l'arrivée d'une notification | A17 **QPR3** | moyen | ne pas empiler horloge Iconify + horloge PixelXpert |
| Icône Wi-Fi fantôme dans l'en-tête QS avec un pack d'icônes Wi-Fi | A17 **QPR3** | faible | ne pas appliquer de pack d'icônes Wi-Fi |
| « Hide battery » inopérant | Pixel 11 Pro, 2026-12-18 | faible | utiliser PixelXpert-Next pour la batterie |

**Conclusion** : le niveau QPR de ton build décide de ton niveau de risque. C'est la première
information que je te demande (étape 0.4).

---

## 0.4 Ce qu'il me faut avant de continuer

Colle la sortie de ces trois commandes (ou une capture de **Paramètres → À propos du téléphone →
Numéro de build**) :

```bash
adb shell getprop ro.build.id
adb shell getprop ro.build.version.security_patch
adb shell getprop ro.build.version.incremental
```

Lecture du résultat :

| `ro.build.id` | Interprétation | Risque Iconify |
| :-- | :-- | :-- |
| commence par `CP1A` / `CP2A` (A17 initial) | Android 17, sans QPR | faible |
| contient un suffixe QPR (build publié après sept. 2026) | A17 QPR1/QPR2 | moyen |
| build le plus récent (QPR3 / beta) | A17 QPR3 | **élevé** : pas d'horloge de lock screen |

Et confirme deux points, car ils changent l'ordre des opérations :

1. **LSPosed / Vector est-il déjà installé ?** (onglet Modules de Magisk → un module nommé
   `Vector`, `LSPosed`, ou un module d'icônes de barre d'état). Tu as déjà modifié horloge et
   batterie : soit c'est un module Xposed, soit un module de resources. Il faut l'identifier avant
   d'empiler quoi que ce soit.
2. **`su` est-il accordé à `shell` (UID 2000) ?** Depuis Magisk 31, il n'y a plus de popup de
   demande : si `shell` n'est pas pré-autorisé, **tous** les scripts de sauvegarde échoueront.
   Magisk → onglet **Superutilisateur** → ajouter `Shell` / UID 2000.

---

## 0.5 Sur « Everything Widgets »

Je n'ai trouvé aucune trace vérifiable d'une application Android maintenue portant ce nom exact
(les moteurs de recherche web étaient bloqués depuis mon environnement, et aucun dépôt GitHub ne
correspond). Je ne vais donc pas te faire installer un APK non identifié avec accès aux widgets et
aux notifications : c'est exactement le profil d'une application malveillante.

Alternative vérifiée et supérieure pour ton besoin : **KWGT Pro** (moteur de widgets, presets
importables, formules, aucune dépendance à un module). Le plan de l'étape 4 est écrit pour KWGT.

Si tu as le lien Play Store exact de « Everything Widgets », envoie-le : je vérifie l'éditeur, les
permissions et la date de dernière mise à jour avant de l'intégrer.

---

## 0.6 Décisions d'architecture prises pour ton build

1. **Un seul propriétaire par zone de l'interface.** PixelXpert-Next possède QS + barre d'état +
   lock screen (module natif Pixel, mis à jour pour A17). Iconify possède icônes, thème, couleur,
   style de tuiles. Aucune fonctionnalité activée dans les deux.
2. **Vector, pas LSPosed.** L'ancien dépôt ne reçoit plus de builds compatibles A17.
3. **Zygisk intégré d'abord.** NeoZygisk seulement si les modules Xposed ne s'injectent pas
   (`Vector` affiche « module loaded » mais aucun hook n'agit).
4. **Police : trois niveaux, du plus sûr au plus risqué.** Widgets (KWGT) → lanceur → système
   complet. On ne monte au niveau système qu'après l'étape 1 validée.
5. **Aucun asset propriétaire dans ce dépôt.** Si tu possèdes les TTF NDot/Nothing Sans, tu les
   appliques toi-même avec le template fourni ; sinon Doto (OFL) donne le rendu point-matrix.
