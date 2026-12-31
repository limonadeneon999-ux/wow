# Étape 3 — Lanceur et icônes

Objectif : grille aérée sans libellés, dock minimal, 100 % d'icônes monochromes, dossiers lisibles
en un clic.

Prérequis : étapes 1 et 2 faites (au minimum Vector + Iconify, si tu veux les icônes thématiques
système). Aucune de ces manipulations n'exige le root : tu peux toutes les défaire.

---

## 3.0 Contexte d'écran (pour dimensionner juste)

| Élément | Valeur |
| :-- | :-- |
| Résolution physique | 1344 × 2992 px |
| Densité par défaut | 480 dpi (3×) |
| Surface logique | ≈ 448 × 997 dp |
| Zone utile accueil (barre d'état + dock déduits) | ≈ 416 × 830 dp |

D'où les tailles de cellules utilisées plus bas. Ce sont des ordres de grandeur : le lanceur applique
ses propres marges, à ±5 dp près.

---

## 3.1 Choisir et installer le lanceur

| Option | Statut A17 | Pourquoi |
| :-- | :-- | :-- |
| **Lawnchair 16 Beta 1** (recommandé) | fonctionne ; QuickSwitch limité à A15-16 → pas d'intégration Récents | open source, grille et libellés très configurables, icônes thématiques |
| Nova Launcher | fonctionne | très complet, mais fermé ; certaines fonctions sont passées en payant |
| Pixel Launcher (stock) | ne permet pas de supprimer les libellés | à écarter pour ce cahier des charges |

Installation de Lawnchair :

- Play Store : `app.lawnchair.play`
- ou IzzyOnDroid : `app.lawnchair`
- ou Obtainium pointé sur https://github.com/LawnchairLauncher/lawnchair/releases (nightly `16-dev`)

Puis **Paramètres → Applications → Application d'accueil par défaut → Lawnchair**.

> Si Lawnchair 16 devient instable sur ton build QPR (crash à l'ouverture du drawer, widgets qui
> disparaissent), garde-le comme référence esthétique et bascule sur Nova : les réglages ci-dessous
> ont un équivalent dans les deux.

---

## 3.2 Grille et géométrie

| Réglage | Valeur | Effet |
| :-- | :-- | :-- |
| Grille accueil | **5 colonnes × 6 rangées** | densité Nothing ; 4×6 si tu veux des icônes plus grosses |
| Grille du drawer | 5 × 6 | cohérence |
| Taille des icônes | 52–58 % | respiration autour du glyphe |
| Libellés d'accueil | **désactivés** | exigence du cahier des charges |
| Libellés du drawer | activés (petits) | sinon le drawer devient inutilisable |
| Marge horizontale | 16 dp | bords aérés |
| Marge verticale haute | 24 dp | respiration sous la barre d'état |
| Barre de recherche | **désactivée** | pas de barre intrusive |
| Indicateur de pages | désactivé | épure |
| Fond du dock | transparent / désactivé | le dock flotte sur le wallpaper |
| Dock | **4 icônes**, pas de dossier dans le dock | règle Nothing |

Chemin indicatif dans Lawnchair : *Paramètres du lanceur → Accueil* (grille, marges, libellés),
*Accueil → Dock*, *Drawer*. Les libellés de menu varient légèrement d'une build à l'autre ; si une
option n'est pas là, cherche-la dans *Apparence*.

Cellules résultantes (grille 5 × 6, pour placer les widgets de l'étape 4) :

| Mesure | Valeur approximative |
| :-- | :-- |
| Largeur de cellule | ≈ 76 dp |
| Hauteur de cellule | ≈ 130 dp |
| Écart entre cellules | ≈ 8 dp |

---

## 3.3 Icônes monochromes à 100 %

### Pack principal : Arcticons Black

- Source : F-Droid, `com.donnnno.arcticons` (version vérifiée : **16.0.0**), variante **Black**
  (glyphes blancs sur fond transparent, aucune couleur).
- Couverture : plusieurs milliers d'applications, mise à jour continue.
- Aucune dépendance à la version d'Android ni au root.

Application : *Lawnchair → Apparence → Pack d'icônes → Arcticons Black*.

### Les trois leviers pour atteindre réellement 100 %

1. **Icônes thématiques système** : dans Lawnchair, active le thème monochrome
   (*Apparence → Icônes thématiques*). Les apps qui déclarent une icône monochrome passent en blanc.
2. **Repli du pack** : pour les apps non couvertes, le pack fournit une icône générique. Vérifie dans
   *Apparence → Pack d'icônes → Comportement des icônes manquantes* que le repli est bien le pack
   (et non « icône système »).
3. **Correction manuelle** : pour les 5 à 15 apps exotiques restantes, appui long sur l'icône →
   *Modifier* → choisir une icône dans Arcticons (ou une icône générique blanche). C'est du travail
   une seule fois, et Lawnchair conserve ça dans sa sauvegarde.

> Aucun pack ne couvre 100 % des applications du monde : les packs « Nothing Adaptive » ou
> « Lux Nothing » du Play Store promettent la couverture totale, mais je ne peux pas vérifier leur
> éditeur ni leurs mises à jour depuis mon environnement. Si tu veux les essayer, installe-les et
> vérifie : éditeur identifiable, dernière mise à jour < 12 mois, aucune permission inhabituelle.
> Arcticons Black reste le choix sûr, open source et vérifiable.

### Forme des icônes

| Réglage | Valeur | Raison |
| :-- | :-- | :-- |
| Forme d'icône | **adaptative d'origine** (pas de masque forcé) | les glyphes Arcticons sont déjà dessinés pour leur forme |
| Échelle d'icône dans le masque | 100 % | ne pas rogner le glyphe |

---

## 3.4 Dossiers « géants » à la Nothing

Objectif : un dossier qui montre une grille d'aperçu, s'ouvre en un clic, et reste lisible sur fond noir.

| Réglage | Valeur |
| :-- | :-- |
| Style de dossier | **grille** (aperçu 2×2 ou 3×3), pas « pile » |
| Fond du dossier | `#1E2022` |
| Rayon des coins | 24–28 dp (cohérent avec les widgets) |
| Libellé du dossier | masqué si possible, sinon 1 mot en majuscules |
| Animation d'ouverture | fondu court (150–200 ms) |

Deux dossiers seulement, sinon la page d'accueil redevient chargée :

1. **SYSTÈME** : Paramètres, Fichiers, Horloge, Calculatrice, Batterie.
2. **OUTILS** : appareil photo, scanner, enregistreur, Torche.

Le reste des applications vit dans le drawer : c'est le principe d'épure de Nothing OS.

---

## 3.5 Gestes (le « fluide » perçu)

| Geste | Action |
| :-- | :-- |
| Glissement vers le haut | ouvrir le drawer |
| Double tap sur l'accueil | verrouiller l'écran (nécessite l'accessibilité ou le root ; sinon laisser vide) |
| Glissement vers le bas | dérouler les notifications (désactive la recherche) |
| Appui long sur l'accueil | personnalisation (pas de menu contextuel d'app) |

Réglages système associés, facultatifs mais très visibles sur la sensation de fluidité :

```bash
# Vitesses d'animation (0.5 = plus vif ; 1.0 = valeur par défaut pour revenir en arrière)
adb shell settings put global window_animation_scale 0.5
adb shell settings put global transition_animation_scale 0.5
adb shell settings put global animator_duration_scale 0.5
```

Retour aux valeurs stock : remplace `0.5` par `1.0`.

---

## 3.6 Sauvegarder la configuration du lanceur

Avant de continuer, exporte la configuration (Lawnchair : *Paramètres → Sauvegarde et restauration*).
Tu obtiens un fichier que tu peux réimporter après une réinstallation ou un changement de build —
c'est le seul moyen de ne pas refaire 40 réglages à la main.

Note aussi, dans un coin, la liste des applications dont tu as corrigé l'icône manuellement.

---

## 3.7 Contrôle de l'étape 3

| # | À vérifier | Attendu |
| :-: | :-- | :-- |
| 1 | Aucun libellé sous les icônes de l'accueil | oui |
| 2 | Dock = 4 icônes, fond transparent | oui |
| 3 | Aucune barre de recherche visible | oui |
| 4 | Toutes les icônes sont blanches sur fond noir | oui |
| 5 | Les deux dossiers s'ouvrent en un clic et restent lisibles | oui |
| 6 | Le drawer reste utilisable (libellés présents) | oui |
| 7 | Configuration exportée | fichier présent hors du téléphone |
