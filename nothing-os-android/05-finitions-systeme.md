# Étape 5 — Finitions système

Dernière couche : fond d'écran, panneau de réglages rapides, barre d'état, écran de verrouillage.
Chaque réglage est réversible et se fait depuis une interface, sauf les commandes `adb` signalées.

Prérequis : étapes 2 (PixelXpert-Next + Iconify) et 3 faites.

---

## 5.1 Fond d'écran

Les cinq fichiers de `assets/wallpaper/` sont en 1344 × 2992, la résolution exacte de ton écran : ils
ne seront pas recadrés.

```bash
adb push assets/wallpaper/nothing-01-black-dotmatrix.png /sdcard/Pictures/
adb push assets/wallpaper/nothing-04-lockscreen-rings.png  /sdcard/Pictures/
```

Puis : *Paramètres → Fond d'écran et style* (ou appui long sur l'accueil → Fond d'écran) :

| Écran | Fichier | Pourquoi |
| :-- | :-- | :-- |
| Accueil | `nothing-01-black-dotmatrix.png` | noir pur : les widgets ressortent, l'AMOLED consomme moins |
| Verrouillage | `nothing-04-lockscreen-rings.png` | anneaux de points + un point rouge, lisible sous l'horloge |
| Variante « cartes visibles » | `nothing-02-anthracite-matrix.png` | si le noir pur te semble trop vide |
| Variante « verre dépoli » | `nothing-03-frosted-glass.png` | donne de la profondeur derrière le lecteur média |

Deux précautions :

- **Désactive le flou du fond d'écran** si ta build QPR le propose : combiné aux modules Xposed, c'est
  une source de saccades et de crashs de SystemUI.
- **Désactive l'effet de profondeur** (« depth ») : bug documenté d'Iconify sur A17 QPR2 (le wallpaper
  revient par défaut après un redémarrage de SystemUI).

Le thème sombre permanent est nécessaire pour que rien ne repasse en clair :

```bash
adb shell cmd uimode night yes
```

---

## 5.2 Panneau des réglages rapides (QS)

Propriétaire : **PixelXpert-Next** (voir §2.0). Iconify ne doit pas toucher à la forme des tuiles.

| Réglage | Valeur cible | Effet visuel |
| :-- | :-- | :-- |
| Forme des tuiles | **carré** (ou cercle — un seul choix, partout) | blocs modulaires Nothing |
| Rayon des coins | 20–24 dp | cohérent avec les widgets |
| Colonnes QS | 4 | grille lisible au pouce |
| Rangées visibles (déployé) | 4 | évite le défilement |
| Rangées en mode compact | 1 | panneau court, non intrusif |
| Libellés des tuiles | désactivés | épure |
| Fond des tuiles actives | `#1E2022` | conforme à la palette |
| Fond des tuiles inactives | `#141517` | contraste faible, hiérarchie claire |
| Icônes actives | `#FFFFFF` | lisibilité |
| Icône active « spéciale » | `#D71921` pour une seule tuile (torche ou batterie) | accent unique |
| Curseur de luminosité | visible, style fin | usage quotidien |
| Pied de page QS | texte court ou rien | évite le bruit |

Ordre des tuiles conseillé (huit premières) : Wi-Fi · Données mobiles · Bluetooth · Torche ·
Ne pas déranger · Rotation · Batterie · Mode avion.

---

## 5.3 Barre d'état

| Réglage | Valeur | Remarque |
| :-- | :-- | :-- |
| Horloge | à gauche, **sans secondes** | propriétaire : PixelXpert-Next |
| Icônes système | masquer alarme, Bluetooth, mode vibreur | moins de bruit |
| Batterie | icône seule, sans pourcentage permanent | pourcentage dans le widget batterie |
| Icônes de notification | 3 maximum | évite la surcharge |
| Espacement / padding | compact | symétrie |
| Pack d'icônes de barre d'état | **aucun** | bug « Wi-Fi fantôme » sur A17 QPR3 |
| Indicateur d'enregistrement / micro | laisser actif | sécurité : ne pas masquer les indicateurs de vie privée |

---

## 5.4 Écran de verrouillage

| Réglage | Valeur | Remarque |
| :-- | :-- | :-- |
| Style d'horloge | style **natif sobre** (pas de style exotique) | les styles personnalisés sont la cause connue du crash SystemUI sur QPR3 |
| Police de l'horloge | Doto si l'option est proposée, sinon natif | cohérence avec le widget d'accueil |
| Raccourcis en bas | **2 maximum** (Téléphone, Appareil photo) | style Nothing |
| Notifications | contenu masqué, icônes seules | épure |
| Affichage permanent (AOD) | activé, mode sobre | cohérence |
| Musique sur l'écran de verrouillage | désactivé si le lecteur média de l'accueil suffit | évite le doublon |
| Effet de profondeur | désactivé | cf. §5.1 |

> Si tu vois l'écran de verrouillage redémarrer en boucle après avoir choisi un style d'horloge :
> c'est le bug Iconify documenté. Ne cherche pas à corriger sur place — va directement en
> [`06-rollback-bootloop.md`](06-rollback-bootloop.md), section « SystemUI en boucle ».

---

## 5.5 Notifications et panneau

| Réglage | Valeur |
| :-- | :-- |
| Thème | sombre forcé (`cmd uimode night yes`) |
| Flou du panneau | **désactivé** (instabilité connue avec les hooks) |
| Coins des notifications | 20 dp |
| Fond des notifications | `#1E2022` |
| Accent des notifications | neutre ; rouge réservé aux alertes réelles |
| Heads-up | activé, mais sans flou |

---

## 5.6 Ce qui fait la différence entre « 80 % » et « 95 % »

Les détails qui produisent l'effet Nothing, dans l'ordre d'impact :

1. **Le vide.** Un écran d'accueil avec 8 icônes, 6 widgets et 40 % d'espace noir paraît plus
   « Nothing » qu'un écran rempli de 20 icônes parfaitement monochromes.
2. **Une seule famille d'accent.** Aucun bleu, aucun vert, aucun dégradé. Blanc + un rouge.
3. **La matrice de points réservée aux chiffres.** Doto (ou NDot) sur les horloges et les valeurs,
   Inter partout ailleurs. C'est exactement la logique de Nothing OS.
4. **Des rayons de coins cohérents.** 20–24 dp partout : tuiles QS, cartes de widgets, dossiers.
5. **Des animations vives.** `window_animation_scale` à 0.5 change la perception de fluidité plus
   que n'importe quel module.
6. **Zéro libellé sur l'accueil**, mais des libellés dans le drawer : l'épure ne doit pas coûter
   l'utilisabilité.

---

## 5.7 Contrôle final (grille de conformité au cahier des charges)

| # | Exigence | Vérification | Fait |
| :-: | :-- | :-- | :-: |
| 1 | Fond `#000000` / `#141517` | wallpaper + thème sombre forcé | ☐ |
| 2 | Cartes/widgets `#1E2022` | tuiles QS, cartes KWGT, dossiers | ☐ |
| 3 | Texte `#FFFFFF` | partout | ☐ |
| 4 | Rouge `#D71921` en accent uniquement | un seul élément rouge par écran | ☐ |
| 5 | Police point-matrix sur titres/chiffres | horloge accueil + lock screen | ☐ |
| 6 | Police géométrique pour le texte | Inter (widgets, drawer) | ☐ |
| 7 | Grille 5 × 6 (ou 4 × 6), marges aérées | lanceur | ☐ |
| 8 | Aucun libellé sous les icônes d'accueil | lanceur | ☐ |
| 9 | Dock 4 icônes, sans barre de recherche | lanceur | ☐ |
| 10 | 100 % icônes monochromes | Arcticons Black + repli + corrections manuelles | ☐ |
| 11 | Dossiers lisibles en un clic | 2 dossiers, style grille | ☐ |
| 12 | Horloge à points | widget A | ☐ |
| 13 | Météo minimaliste | widget D | ☐ |
| 14 | Podomètre | widget E (avec source de données) | ☐ |
| 15 | Boussole | widget C (ou substitution soleil) | ☐ |
| 16 | Batterie circulaire | widget B | ☐ |
| 17 | Lecteur média carré, pochette monochrome | widget F | ☐ |
| 18 | QS modulaires carrés/circulaires | PixelXpert-Next | ☐ |
| 19 | Barre d'état épurée | PixelXpert-Next + Iconify | ☐ |
| 20 | Lock screen : horloge + 2 raccourcis | PixelXpert-Next | ☐ |
| 21 | Fond sombre texturé / verre dépoli | `assets/wallpaper/` | ☐ |

Si 20 lignes sur 21 sont cochées, tu es au niveau demandé. La ligne qui restera probablement ouverte
est la 14 ou la 15 : ce sont les deux seules qui dépendent d'une source de données externe (capteur
de pas, magnétomètre), et KWGT ne les expose pas nativement — c'est une limite du moteur, pas de ton
installation.
