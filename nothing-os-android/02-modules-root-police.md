# Étape 2 — Modules Root et polices

Prérequis : étape 1 terminée (checklist §1.8 validée). Chaque sous-étape se termine par un
**redémarrage** et un **contrôle**. On n'installe jamais deux modules d'affichage dans le même passage.

Versions exactes et justifications : [`00-COMPATIBILITE.md`](00-COMPATIBILITE.md).

---

## 2.0 Règle d'or : un propriétaire par zone de l'interface

Iconify et PixelXpert-Next hookent tous les deux SystemUI. Sur Android 17, les deux actifs en même
temps sur la même fonctionnalité = crash de SystemUI ou réglage qui « revient tout seul ». Répartition
imposée :

| Fonction | Propriétaire | À ne **pas** activer dans l'autre |
| :-- | :-- | :-- |
| Forme des tuiles QS (carré / cercle) | **PixelXpert-Next** | Iconify |
| Nombre de colonnes / rangées QS | **PixelXpert-Next** | Iconify |
| Horloge de la barre d'état (position, secondes) | **PixelXpert-Next** | Iconify |
| Icônes Wi-Fi / batterie / signal | **Iconify** | PixelXpert-Next |
| Horloge de l'écran de verrouillage | **PixelXpert-Next** (testé A17) | Iconify (**crash connu QPR3**) |
| Raccourcis en bas du lock screen | **PixelXpert-Next** | Iconify |
| Icônes thématiques / monochrome | **Iconify** | PixelXpert-Next |
| Thème, couleurs d'accent, profondeur du wallpaper | **Iconify** | PixelXpert-Next |

Rappel de ton point de départ : tu as **déjà** des modifications d'horloge et de batterie. Avant
d'installer quoi que ce soit, identifie ce qui les produit (`ls /data/adb/modules` de l'étape 1) :

- si c'est un module de type « status bar icons », il entre en conflit avec Iconify → à désactiver ;
- si c'est PixelXpert / Iconify déjà installé, on met à jour au lieu d'empiler ;
- si c'est un module de resources compilées (genre overlay APK), il faut le retirer, car Android 17 a
  changé les identifiants de ressources de SystemUI.

---

## 2.1 Vector — le framework Xposed (obligatoire pour la suite)

**Pourquoi Vector et pas LSPosed :** le dépôt `JingMatrix/LSPosed` publie désormais des builds nommés
`Vector-v2.2-*`, et le README de Vector annonce le support « Android 8.1 → Android 17 Beta ». Les
tutoriels LSPosed 1.9.x que tu trouveras en ligne ne s'appliquent pas à ton build.

### Installation

1. Télécharge **`Vector-v2.2-3120-Release.zip`** sur
   https://github.com/JingMatrix/Vector/releases (prends `-Debug` seulement si on doit diagnostiquer
   un problème : il journalise beaucoup plus).
2. Vérifie que **Zygisk est activé** dans Magisk 31.1 (Paramètres → Zygisk). Vector en a besoin.
3. Magisk → **Modules** → *Installer depuis le stockage* → le zip → redémarrer.
4. Après redémarrage, ouvre la notification « Vector » ou l'app associée : le framework doit indiquer
   qu'il est actif.

### Contrôle

```bash
adb shell pidof com.android.systemui          # doit renvoyer un PID
adb logcat -d | grep -iE "vector|lsposed" | tail -30
adb shell su -c 'ls -d /data/adb/lspd 2>/dev/null || echo "pas de /data/adb/lspd"'
```

Attendu : pas de `FATAL EXCEPTION` liée à Vector, SystemUI toujours vivant après 2 minutes.

### Si les modules Xposed ne s'injectent pas

Symptôme : Vector dit « actif », mais aucun module n'agit. Sur Android 17 QPR2, des signatures zygote
ont changé. Solution : **NeoZygisk v2.4** (2026-08-08), qui documente explicitement le support A17
(signatures `useFifoUi`, `cgroupUid`).

1. Magisk → Paramètres → **désactive le Zygisk intégré** (NeoZygisk est un remplacement, pas un
   complément).
2. Installe `NeoZygisk` v2.4 depuis https://github.com/JingMatrix/NeoZygisk/releases → redémarre.
3. Laisse **`Enforce DenyList` désactivé** dans Magisk : le README de NeoZygisk précise que les deux
   mécanismes de masquage entrent en conflit.
4. Re-teste l'injection (relance Vector, puis un module simple).

---

## 2.2 PixelXpert-Next v6.1.7 — QS, barre d'état, lock screen

**Pourquoi le fork et pas l'original :** l'original (`siavash79/PixelXpert`) s'arrête à v5.1.1
(2025-12-17), avant Android 17. Le fork `anirudhgupta109/PixelXpert-Next` v6.1.7 (2026-12-06) liste
explicitement : Pixel stock **17**, 17 QPR1 (support limité), 17 QPR2, 17 QPR3 Beta.

### Installation

1. Télécharge la release v6.1.7 : https://github.com/anirudhgupta109/PixelXpert-Next/releases
2. Installe le **zip** via Magisk (Modules → Installer depuis le stockage), pas l'APK seule.
3. Redémarre, ouvre l'app, accorde le root (pré-autorisé depuis l'onglet Superutilisateur de Magisk 31).
4. Vérifie que le module est bien listé dans Vector (il doit apparaître comme module Xposed actif).

### Réglages à appliquer pour le rendu Nothing

| Réglage | Valeur cible | Effet |
| :-- | :-- | :-- |
| QS tile shape | **carré** (ou cercle, mais un seul des deux partout) | blocs modulaires |
| QS columns / rows | 4 colonnes, 2–3 rangées visibles | densité Nothing |
| QS tile label | désactivé | épure |
| QS background | thème sombre, sans transparence excessive | lisibilité sur noir |
| Status bar clock | à gauche ou centré, secondes **off** | propreté |
| Status bar icons padding | compact | symétrie |
| Battery style | icône seule, sans pourcentage permanent | épure |
| Lock screen shortcuts | 2 raccourcis max en bas | style Nothing |
| Lock screen clock | style sobre (pas de style exotique) | éviter les hooks fragiles |

> Sur QPR3, reste sur les styles d'horloge **natifs** proposés par le module. Les styles d'horloge
> personnalisés sont la cause documentée du crash SystemUI d'Iconify ; le même terrain est fragile
> côté PixelXpert.

### Contrôle

```bash
adb shell pidof com.android.systemui
adb logcat -d -b crash | tail -40
adb shell settings get secure systemui_qs_tiles >/dev/null && echo "QS accessible"
```

---

## 2.3 Iconify v8.0.0 — icônes, thème, tuiles

Le README d'Iconify est explicite : « Android 16 QPR1 and later → use v8.0.0 and later ». Ton A17 est
donc dans le périmètre officiel.

### Installation

1. APK depuis https://github.com/Mahmud0808/Iconify/releases (v8.0.0 ou plus récent).
2. Ouvre l'app, accorde le root.
3. Laisse-la **générer son module spécifique à ta ROM** (elle lit les ressources de ton build), puis
   redémarre quand elle le demande.
4. Dans Vector, vérifie que le module Iconify est bien activé.

### Réglages à appliquer

| Réglage Iconify | Valeur | Remarque |
| :-- | :-- | :-- |
| Themed / monochrome icons | activé | base du rendu Nothing |
| Status bar icon pack | **aucun** | évite le bug « icône Wi-Fi fantôme » sur QPR3 |
| Hide battery | **non** | bug connu sur Pixel récents ; gère la batterie via PixelXpert-Next |
| Depth wallpaper | désactivé si tu es sur QPR2 | se réinitialise après redémarrage de SystemUI |
| Lockscreen clock style | **ne pas y toucher** | crash SystemUI documenté sur QPR3 |
| Accent color | `#FFFFFF` par défaut, `#D71921` pour l'accent | respecte ta palette |

### Contrôle

```bash
adb shell pidof com.android.systemui
adb logcat -d -b crash | grep -iE "systemui|iconify" | tail -30
```

Si SystemUI redémarre en boucle : [`06-rollback-bootloop.md`](06-rollback-bootloop.md), puis reviens
ici en désactivant la fonctionnalité fautive (pas tout le module).

---

## 2.4 Polices — trois niveaux, du plus sûr au plus risqué

### Cadre légal, à lire une fois

**NDot 57 et Nothing Sans sont des actifs propriétaires de Nothing Technology.** Je ne les fournis pas
et je ne te donnerai pas de lien de téléchargement non officiel. Deux cas :

- **tu possèdes déjà les fichiers** (extraits d'un appareil que tu possèdes, ou fournis par Nothing) :
  tu les appliques toi-même avec le template de ce dépôt, c'est ton droit d'usage personnel ;
- **tu ne les as pas** : utilise **Doto** (Google Fonts, licence SIL OFL), police point-matrix libre
  qui donne le rendu NDot sans risque juridique. Alternative : **Handjet** (OFL, plus condensée).

### Niveau A — Widgets uniquement (aucun risque système) ✅ recommandé pour commencer

1. Télécharge `Doto` (variable, OFL) : https://fonts.google.com/specimen/Doto
2. Copie le `.ttf` dans `Kustom/fonts/` sur le stockage interne
   (`/sdcard/Kustom/fonts/`).
3. Dans KWGT, chaque widget peut choisir sa police : **Doto** pour l'horloge et les chiffres,
   **Inter** pour les libellés.
4. Redémarrage inutile. Rollback = changer la police du widget.

C'est aussi la seule méthode qui respecte la logique de Nothing OS : chez Nothing, NDot sert aux
chiffres et aux titres, pas au texte courant (illisible en matrice de points sur du texte long).

### Niveau B — Lanceur (risque nul, effet immédiat)

Lawnchair 16 permet de choisir la police des libellés et de l'horloge d'accueil (voir
[`03-lanceur-icones.md`](03-lanceur-icones.md)). Utilise **Inter** pour les libellés d'applications
(lisibilité) et **Doto** pour l'horloge d'accueil si l'option existe dans ta version.

### Niveau C — Système complet via module Magisk (risque réel, à faire en dernier)

À n'exécuter qu'après validation des étapes 1 à 4, avec l'`init_boot.img` usine à portée de main.

1. **Inventaire des fichiers réels** — ne devine jamais les noms :
   ```bash
   adb shell ls -l /system/fonts | head -60
   adb shell ls /system/etc/fonts.xml
   ```
2. **Remplissage du template** fourni dans `modules/font-nothing-template/` (voir son README).
   Règle : tu remplaces **les fichiers TTF existants par des TTF du même nom**, tu ne modifies
   **pas** `fonts.xml` dans un premier temps.
3. **Construction du zip** : `cd modules/font-nothing-template && ./build.sh`
4. **Installation** : Magisk → Modules → zip → redémarrage.
5. **Vérification** :
   ```bash
   adb shell su -c 'ls -l /system/fonts/Roboto-Regular.ttf'   # doit montrer le montage du module
   adb shell su -c 'magisk --path'                            # confirme le point de montage
   ```
6. **Rollback** : `adb shell su -c 'touch /data/adb/modules/<id>/remove'` puis redémarrage, ou
   `adb shell magisk --remove-modules` en cas de bootloop.

Recommandation d'architecte : en système complet, mets une police **géométrique neutre** (Inter, ou
Nothing Sans si tu la possèdes), pas la police à points. Une matrice de points appliquée à tout le
système dégrade la lisibilité des réglages, des notifications et des listes — l'inverse du « minimal
et propre » recherché.

---

## 2.5 Ordre d'exécution récapitulatif

| # | Action | Redémarrage | Contrôle |
| :-: | :-- | :-: | :-- |
| 1 | Désactiver/retirer l'ancien module d'horloge-batterie identifié en étape 1 | oui | barre d'état revenue au style stock |
| 2 | Installer **Vector** | oui | `pidof com.android.systemui` stable 2 min |
| 3 | Installer **PixelXpert-Next v6.1.7**, régler QS + barre d'état | oui | QS s'ouvre, pas de crash |
| 4 | Installer **Iconify v8.0.0**, régler icônes/thème | oui | pas de boucle SystemUI |
| 5 | (si besoin) **NeoZygisk v2.4** | oui | injection Xposed fonctionnelle |
| 6 | Police niveau A (KWGT), puis B (lanceur) | non | rendu visuel |
| 7 | Police niveau C (module système) — optionnel | oui | `/system/fonts` monté |

Après chaque ligne : colle-moi `adb logcat -d -b crash | tail -40` et `adb shell pidof com.android.systemui`.
Je valide avant la ligne suivante.
