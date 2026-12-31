# Nothing OS sur Pixel 8 Pro — Android 17 + Magisk 31.1

Plan complet, ordonné et vérifié pour transformer un Pixel 8 Pro (Android 17, Pixel UI stock,
Magisk 31.1, bootloader déverrouillé) en interface de type Nothing OS : noir AMOLED, matrice de
points, widgets haute densité, QS modulaires, barre d'état épurée.

> **Ce dépôt ne contient aucun binaire propriétaire.** Les polices NDot / Nothing Sans et les packs
> d'icônes « Nothing » sont des actifs de Nothing Technology. Le plan explique comment appliquer des
> fichiers que **tu** possèdes, et fournit des équivalents libres (SIL OFL) pour tout le reste.

---

## 1. Périmètre réel de mon intervention

Je tourne dans un conteneur Linux isolé : pas d'`adb`, pas de `fastboot`, aucun appareil attaché.
Je **ne peux pas** exécuter les commandes sur ton téléphone ni te demander une validation avant un
redémarrage — cette partie du protocole n'est pas réalisable depuis ici.

Ce que je fais à la place :

| Rôle | Concrètement |
| :-- | :-- |
| Vérification de compatibilité | versions réelles des modules et statut Android 17, sources datées dans [`00-COMPATIBILITE.md`](00-COMPATIBILITE.md) |
| Scripts prêts à l'emploi | `scripts/00-preflight.sh`, `scripts/01-backup.sh`, `scripts/02-restore-init-boot.sh` (PC + adb) et `scripts/*-termux.sh` (sur le téléphone, sans PC) |
| Fichiers d'assets | 5 fonds d'écran 1344×2992 générés (palette imposée), `assets/palette.json` |
| Template de module | module Magisk de police système, à remplir avec tes fichiers |
| Relecture | tu colles la sortie d'une étape, je valide ou je corrige avant l'étape suivante |

Le mode de travail qui évite le bootloop : **une étape = une commande = une sortie collée ici.**

---

## 2. Ordre d'exécution

| # | Étape | Document | Bloquant ? |
| :-: | :-- | :-- | :-- |
| 0 | Vérifier la compatibilité de ton build exact | [`00-COMPATIBILITE.md`](00-COMPATIBILITE.md) | oui |
| 1 | Sécurité : preflight, `init_boot.img` d'origine, sauvegardes, test de rollback | [`01-securite-backup.md`](01-securite-backup.md) | **oui** |
| 2 | Modules Root : PixelXpert-Next, Iconify, police système | [`02-modules-root-police.md`](02-modules-root-police.md) | oui |
| 3 | Lanceur & icônes : Lawnchair 16, pack monochrome, grille, dossiers | [`03-lanceur-icones.md`](03-lanceur-icones.md) | non |
| 4 | Widgets : KWGT, 6 widgets, disposition chiffrée | [`04-widgets.md`](04-widgets.md) | non |
| 5 | Finitions système : QS, barre d'état, lock screen, wallpaper | [`05-finitions-systeme.md`](05-finitions-systeme.md) | non |
| — | Filet de sécurité permanent | [`06-rollback-bootloop.md`](06-rollback-bootloop.md) | à lire avant l'étape 2 |
| — | Relevé de ton appareil | [`docs/ETAT-APPAREIL.md`](docs/ETAT-APPAREIL.md) | mis à jour à chaque relevé |

---

> **Séquençage recommandé** (voir [`docs/ETAT-APPAREIL.md`](docs/ETAT-APPAREIL.md)) : les étapes 3, 4 et 5
> ne demandent aucun root et aucun PC. Tu peux les faire tout de suite pour obtenir l'essentiel du
> rendu, et ne passer à l'étape 2 (modules système) qu'une fois la sauvegarde de l'étape 1 terminée.

## 3. Matrice de compatibilité Android 17 — résumé

Détail, versions exactes et liens dans [`00-COMPATIBILITE.md`](00-COMPATIBILITE.md). Vérifié le
**2026-12-31** via les API GitHub (releases, README, issues) des projets concernés.

| Composant | Version retenue | Statut Android 17 |
| :-- | :-- | :-- |
| Magisk | **v31.1** (2026-10-25) | installé chez toi ; Zygisk intégré fonctionne sur A17 (correctifs A17 QPR2 mergés en août 2026) |
| Vector (successeur de LSPosed) | **v2.2 canary-3120** (2026-11-30) | support déclaré « Android 8.1 → Android 17 Beta » |
| NeoZygisk (si Zygisk intégré échoue) | **v2.4** (2026-08-08) | support A17 explicite (signatures zygote `useFifoUi`, `cgroupUid` QPR2) |
| Pixel Xpert (original, siavash79) | v5.1.1 (2025-12-17) | **non** — s'arrête avant A17 |
| PixelXpert-Next (fork) | **v6.1.7** (2026-12-06) | oui : Pixel stock 17, 17 QPR1 (limité), QPR2, QPR3 beta |
| Iconify | **v8.0.0** (2026-05-23) | oui : README = « Android 16 QPR1 et ultérieurs » ; bugs A17 connus (voir §4) |
| Lawnchair | **16 Beta 1 / nightly 16-dev** | fonctionne, mais QuickSwitch limité à A15-16 |
| Pack d'icônes monochrome | **Arcticons Black** (F-Droid 16.0.0) | indépendant de la version d'Android |
| Police titre point-matrix libre | **Doto** (Google Fonts, OFL) | remplace NDot 57 sans risque légal |

---

## 4. Les trois risques réels sur ton build

1. **Le niveau QPR de ton build Android 17 change tout.** Les rapports de bugs Iconify sur A17 QPR3
   incluent une *boucle de crash SystemUI / redémarrage RescueParty après avoir choisi un style
   d'horloge d'écran de verrouillage*. Sur A17 QPR2 : wallpaper « depth » qui se réinitialise après
   un redémarrage de SystemUI. → Donne-moi `ro.build.id` (étape 0) avant de toucher à l'horloge du
   lock screen.
2. **Magisk 31 a supprimé les demandes de root interactives.** L'accès superutilisateur doit être
   accordé **à l'avance** depuis l'onglet Superutilisateur, y compris pour `shell` (UID 2000), sinon
   `adb shell su` échoue et tes scripts de sauvegarde ne fonctionnent pas.
3. **Iconify et PixelXpert-Next se disputent SystemUI.** Les deux hookent barre d'état, horloge et
   QS. Un seul propriétaire par fonctionnalité, installés **un par un**, avec redémarrage et test
   entre chaque.

---

## 5. Palette imposée (verrouillée dans tous les fichiers)

| Rôle | Hex | Usage |
| :-- | :-- | :-- |
| Fond AMOLED | `#000000` | fond principal, écrans, drawer |
| Anthracite | `#141517` | surfaces secondaires, fond alternatif |
| Carte / widget | `#1E2022` | tuiles QS, cartes, fonds de widgets |
| Texte | `#FFFFFF` | texte principal |
| Accent | `#D71921` | **uniquement** alertes, états actifs, un seul point d'accent par écran |

Format machine : [`assets/palette.json`](assets/palette.json).

---

## 6. Fonds d'écran fournis

Générés par [`assets/wallpaper/gen_wallpapers.py`](assets/wallpaper/gen_wallpapers.py), 1344×2992
(résolution native du Pixel 8 Pro), déterministes, sans dépendance à un asset propriétaire.

| Fichier | Intention | Écran conseillé |
| :-- | :-- | :-- |
| `nothing-01-black-dotmatrix.png` | noir pur + matrice de points très discrète | accueil (défaut) |
| `nothing-02-anthracite-matrix.png` | anthracite + grille hairline + halo | accueil si tu préfères les cartes visibles |
| `nothing-03-frosted-glass.png` | verre dépoli (nappes floutées + grain) | accueil derrière widgets |
| `nothing-04-lockscreen-rings.png` | anneaux de points + un point rouge | écran de verrouillage |
| `nothing-05-black-dense-red-accent.png` | matrice dense + filet rouge vertical | accueil « accent » |

![aperçu](assets/wallpaper/preview.png)

Régénérer : `pip install pillow && python3 assets/wallpaper/gen_wallpapers.py --scale 2`

---

## 7. Arborescence

```
nothing-os-android/
├── README.md                      ← ce fichier
├── 00-COMPATIBILITE.md            ← versions, sources, risques par QPR
├── 01-securite-backup.md          ← étape 1 (à faire en premier, en entier)
├── 02-modules-root-police.md      ← étape 2
├── 03-lanceur-icones.md           ← étape 3
├── 04-widgets.md                  ← étape 4
├── 05-finitions-systeme.md        ← étape 5
├── 06-rollback-bootloop.md        ← procédures d'urgence
├── scripts/
│   ├── 00-preflight.sh            ← PC + adb : lit le device, n'écrit rien
│   ├── 01-backup.sh               ← PC + adb : dumps + empreintes SHA-256
│   ├── 02-restore-init-boot.sh    ← PC + fastboot : rollback, confirmation obligatoire
│   ├── 00-preflight-termux.sh     ← sur le téléphone, sans PC
│   └── 01-backup-termux.sh        ← sur le téléphone, sans PC
├── modules/font-nothing-template/ ← module Magisk de police système
└── assets/
    ├── palette.json
    └── wallpaper/                 ← 5 PNG + générateur + aperçu
```

---

## 8. Checklist de progression

- [ ] Étape 0 : `ro.build.id` communiqué, QPR identifié
- [ ] Étape 1.1 : `00-preflight.sh` exécuté, sortie collée
- [ ] Étape 1.2 : `init_boot.img` **d'origine** (image usine) récupéré + SHA-256 noté
- [ ] Étape 1.3 : `01-backup.sh` exécuté, manifeste vérifié
- [ ] Étape 1.4 : `su` accordé à `shell` (UID 2000) dans l'onglet Superutilisateur
- [ ] Étape 1.5 : procédure de rollback testée à blanc (commandes connues, pas exécutées)
- [ ] Étape 2 : Vector → PixelXpert-Next → Iconify, un par un, avec redémarrage
- [ ] Étape 3 : Lawnchair + Arcticons Black + grille 5×6 + labels off
- [ ] Étape 4 : 6 widgets KWGT placés selon la grille
- [ ] Étape 5 : QS, barre d'état, lock screen, wallpaper
