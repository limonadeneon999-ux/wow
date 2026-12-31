# État de l'appareil — relevé du 2026-12-31

Relevé fourni par l'utilisateur depuis Termux (sur l'appareil, sans adb).

## Identité

| Champ | Valeur |
| :-- | :-- |
| Modèle | Pixel 8 Pro |
| Nom de code | `husky` ✅ conforme au plan |
| Build | `CP4A.261205.008.B2` |
| Android | 17 (SDK 37) |
| Patch de sécurité | 2026-12-05 |
| Empreinte | `google/husky/husky:17/CP4A.261205.008.B2/16937301:user/release-keys` |
| Slot actif | `_a` |
| Root | Magisk **31.1** (`31.1:MAGISK:R`, code 31100) |
| Environnement de travail | **Termux sur l'appareil** (pas de PC connecté) |

## Lecture du build : très probablement Android 17 QPR2

Convention des identifiants Pixel : `<branche Android><n° trimestre>A.<date>.<révision>`. Android 16
suit exactement ce schéma — `BP2A` (version initiale), `BP3A` (QPR1), `BP4A` (QPR2) — et la date
encode la build.

Application à ton relevé : `CP4A` = Android 17 (`C`), 4ᵉ branche trimestrielle, build du 2026-12-05.
Cela correspond à **QPR2** (sortie de décembre 2026), et non à la version initiale de juin 2026.

Ce que ça change concrètement :

| Conséquence | Détail |
| :-- | :-- |
| PixelXpert-Next v6.1.7 | supporté (il liste explicitement « 17 QPR2 ») |
| Iconify v8.0.0 | supporté, **mais** bug connu QPR2 : le wallpaper « depth » revient par défaut après un redémarrage de SystemUI → ne pas l'activer |
| Bug QPR3 (boucle de crash SystemUI via horloge de lock screen) | **hors périmètre** : tu n'es pas sur QPR3 |
| Suffixe `.B2` | variante de build (canal/variant), sans incidence sur la procédure |

> Réserve honnête : je n'ai pas pu confirmer `CP4A` sur une source Google officielle depuis mon
> environnement (les pages Images/OTA sont rendues en JavaScript et l'index des bulletins s'arrête à
> 2025-12). L'inférence ci-dessus repose sur la convention des identifiants et sur la date du patch.
> Vérification définitive, si tu veux : la page Images de `husky` liste les builds par version —
> cherche `CP4A.261205.008` et regarde sous quelle section (17 / 17 QPR1 / 17 QPR2) il apparaît.

## Modules Magisk présents

| Module | Rôle | Impact sur le plan |
| :-- | :-- | :-- |
| `zygisk_vector` | **framework Xposed (Vector) déjà installé** | ✅ l'étape 2.1 est déjà faite, rien à installer |
| `zygisk_shamiko` | masquage du root | ne pas toucher ; à garder actif |
| `playintegrityfix` | correctif Play Integrity | ne pas toucher |
| `tricky_store` | keybox / attestation | **ne pas modifier** (perte d'intégrité difficile à récupérer) |
| `hosts` | blocage publicitaire par fichier hosts | sans lien avec l'UI |
| `cellguard` | **à identifier** | inconnu de mon côté |
| `pixel_cat_watch` | **à identifier** | inconnu de mon côté |

### Le point important

**Aucun module Magisk de la liste ne modifie la barre d'état.** Tes changements d'horloge et de
batterie viennent donc très probablement d'un module **Xposed actif dans Vector** (Pixel Xpert,
Iconify, ou un module d'icônes de barre d'état).

C'est décisif : si Pixel Xpert (original, dernière version v5.1.1 de décembre 2025, sans support A17)
est déjà actif, il faut le **désactiver avant** d'installer PixelXpert-Next ou Iconify. Empiler deux
hooks SystemUI sur A17 QPR2 est le scénario de crash le plus probable de tout ce projet.

### Chaîne de masquage du root

`shamiko` + `playintegrityfix` + `tricky_store` forment une chaîne d'attestation. Ajouter des modules
d'UI ne la casse pas en soi, mais :

- ne modifie pas `tricky_store` ni son keybox ;
- si une application (banque, paiement) se met à refuser après l'étape 2, c'est le premier endroit à
  regarder — pas la peine de tout désinstaller.

## Prochaine action

1. Identifier les deux modules inconnus (`cellguard`, `pixel_cat_watch`) :
   ```sh
   su -c 'for m in /data/adb/modules/*; do echo "== $(basename $m)"; grep -E "^(name|version|description)=" $m/module.prop; done'
   ```
2. Lister les modules Xposed actifs : ouvrir l'app **Vector** → onglet **Modules** (capture d'écran).
3. Sauvegarder l'`init_boot` : `sh scripts/01-backup-termux.sh` (sans PC).
4. Récupérer l'`init_boot.img` **usine** du build `CP4A.261205.008.B2` :
   https://developers.google.com/android/images#husky

Tant que le point 4 n'est pas fait, on n'installe aucun module d'interface.
