# Design system — « Atelier »

## Concept

Car Studio ne cherche pas à imiter Android Auto. Le parti pris est celui d'un **objet usiné** :
des surfaces sombres et chaudes, une lumière rasante, une typographie éditoriale, et surtout
de l'information lisible d'un coup d'œil à 80 cm.

Trois directions ont été explorées avant de retenir la paire **Cuivre / Ivoire** :

| Direction | Intentions | Fichier |
|---|---|---|
| Aurora | Verre froid, bleu nuit, néon maîtrisé | [`design/aurora.png`](design/aurora.png) |
| Cuivre | Nuit ambrée, cuivre brossé, chaleur | [`design/cuivre.png`](design/cuivre.png) |
| Ivoire | Papier clair, terracotta, lisibilité au soleil | [`design/ivoire.png`](design/ivoire.png) |

Aurora reste disponible comme palette « Aurore ». Cuivre est le défaut, Ivoire le mode clair.

## Principes

1. **Une seule couleur forte.** L'accent porte l'action et l'attention ; tout le reste est neutre.
2. **La lumière avant les bordures.** La profondeur vient des halos, des ombres et du verre, pas
   d'un empilement de traits.
3. **Le texte est un matériau.** Les grands chiffres sont fins et serrés ; les libellés sont petits,
   espacés, en majuscules.
4. **Rien ne clignote.** Les animations signalent un état (survol, lecture), elles ne décorent pas.
5. **Chaque réglage est explicable.** Un titre, une phrase, une valeur. Jamais un curseur muet.

## Jetons de thème (`ThemeSpec`)

| Jeton | Rôle | Plage / valeurs |
|---|---|---|
| `preset` | palette de départ | cuivre, ivoire, midnight, forest, neon, mono, ember, ocean, daylight |
| `accent` | actions, halos, éléments actifs | couleur ARGB |
| `secondary` | dégradés, reflets | couleur ARGB |
| `tertiary` | accent discret, pochette | couleur ARGB |
| `background` | fond derrière les cartes | couleur ARGB |
| `surface` | base des cartes | couleur ARGB |
| `onSurface` | texte principal | couleur ARGB |
| `corner` | rayon des cartes | 0 – 48 dp |
| `glow` | intensité des halos de fond | 0 – 1 |
| `uiScale` | échelle globale du texte | 0,8 – 1,35 |
| `font` | famille | sora, sans, mono, serif, cursive |
| `iconShape` | forme des icônes | squircle, circle, rounded, square |
| `gradient` | dégradé de fond | booléen |
| `animated` | animations | booléen |
| `wallpaper` | fond | cuivre, ivoire, aurora, ember, ocean, forest, mono, daylight, neon, theme |
| `clockStyle` | horloge | digital, minimal, analog |
| `glassIntensity` | profondeur du verre | 0,4 – 1 |
| `grain` | grain argentique | 0 – 0,3 |
| `shadowDepth` | profondeur des ombres | 0,4 – 2 |
| `metalSheen` | reflet diagonal | 0 – 1 |
| `ambientLight` | lueur centrale | 0 – 0,6 |
| `borderGlow` | liseré des contours | 0 – 0,6 |
| `scheme` | clair / sombre | auto, day, night |
| `cardStyle` | matière des cartes | glass, solid, outline |
| `iconSize` | taille des icônes d'apps | 0,7 – 1,3 |
| `tabular` | chiffres tabulaires | booléen |

## Typographie

Police : **Sora** (SIL OFL), embarquée en 5 poids statiques (300, 400, 500, 600, 700).

| Style | Taille | Graisse | Usage |
|---|---|---|---|
| displayLarge | 92 sp | Light | horloge héros |
| displayMedium | 68 sp | Light | horloge d'en-tête |
| displaySmall | 46 sp | Light | température, horloge compacte |
| titleLarge | 22 sp | SemiBold | titre de média |
| bodyLarge | 17 sp | Regular | texte courant |
| bodyMedium | 14 sp | Regular | libellés d'apps |
| labelSmall | 11 sp | Medium, +0,6 sp | sections, métadonnées |

Les chiffres de l'horloge utilisent `fontFeatureSettings = "tnum"` quand `tabular` est actif :
la largeur ne change pas quand les minutes défilent.

## Composants

- **`GlassCard`** — la surface de base. Trois matières : `glass` (dégradé translucide + liseré),
  `solid` (opaque, ombre franche), `outline` (fond quasi transparent, bordure 1,5 dp, sans ombre).
- **`AppIcon`** — icône réelle si disponible ; sinon glyphe Material choisi par catégorie de package.
  En mode clair, le dégradé est plus saturé pour rester lisible.
- **`StatusPill`** — petite pastille d'état (Wi-Fi, batterie) sur fond translucide.
- **`DockBar`** — quatre actions : Navigation, Musique, Téléphone, Toutes les apps.
- **`MediaPanel`** — pochette, métadonnées, progression, contrôles ; disposition horizontale ou
  verticale selon la largeur disponible.
- **`WeatherPanel`** — température, conditions, min/max, quatre prévisions horaires.
- **`AppsPanel`** — grille adaptative, appui long pour épingler, compteur, aide en pied de carte.

## Adaptation aux écrans

| Largeur | Grille | Tuiles | Dock |
|---|---|---|---|
| ≥ 700 dp (autoradio, paysage) | 4 colonnes | icône + libellé sur une ligne | libellés visibles |
| 620 – 700 dp | 3 colonnes | icône au-dessus du libellé | icônes seules |
| < 620 dp (téléphone) | 3 colonnes | icône au-dessus, libellé 2 lignes | icônes seules, 58 dp |

La grille mesure sa hauteur : si toutes les rangées tiennent, elles sont réparties
(`SpaceEvenly`) ; sinon la grille devient défilante. En dessous de 560 dp de haut, les tuiles
passent en mode dense (icône 36 dp, libellé 11 sp) et le sous-titre du lecteur est masqué.

## Mouvement

- Transitions d'écran : fondu + léger glissement (300 ms).
- Pression sur une tuile : échelle 0,96 (120 ms).
- Aucune animation en boucle, aucun parallaxe.

## Accessibilité

- Cibles tactiles ≥ 48 dp ; dock 56 dp ; bouton lecture 54 dp.
- Contraste texte/fond vérifié par test sur chaque palette.
- Texte redondant avec les icônes (content descriptions en français).
- Chiffres tabulaires pour éviter le tremblement de l'horloge.
