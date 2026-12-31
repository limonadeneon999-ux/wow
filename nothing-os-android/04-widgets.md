# Étape 4 — Widgets haute densité

Objectif : six widgets fonctionnels, alignés sur la grille 5 × 6 de l'étape 3, dans la palette
imposée, avec une composition équilibrée et beaucoup de vide (le vide fait partie du style Nothing).

Moteur retenu : **KWGT Pro**. Voir [`00-COMPATIBILITE.md`](00-COMPATIBILITE.md) §0.5 pour la raison
pour laquelle je n'ai pas retenu « Everything Widgets » (application non identifiable de mon côté).

---

## 4.0 Préparation

1. Installe **KWGT** puis l'achat **KWGT Pro** (l'export/import de presets et les widgets
   personnalisés exigent Pro).
2. Autorisations à accorder :
   - **Localisation** : météo.
   - **Accès aux notifications** : titre/artiste/pochette du lecteur média.
   - **Batterie sans restriction** : sinon Android gèle les mises à jour du widget.
3. Dans KWGT : *Settings → Weather → provider* (choisis-en un, puis force une mise à jour).
4. Copie les polices dans `/sdcard/Kustom/fonts/` :
   - **Doto** (chiffres, horloges) — https://fonts.google.com/specimen/Doto
   - **Inter** (libellés) — https://fonts.google.com/specimen/Inter
5. Dans le lanceur, place un widget KWGT de la taille voulue : appui long sur l'accueil → *Widgets* →
   KWGT → glisse, puis redimensionne à la taille cible avant d'assigner le preset.

---

## 4.1 Plan de composition (page 1)

Grille 5 colonnes × 6 rangées. Cellule ≈ 76 × 130 dp (voir §3.2).

```
        col 1     col 2     col 3     col 4     col 5
      ┌───────────────────────────────┬─────────────┐
row 1 │                               │  BATTERIE   │
      │        HORLOGE  —  4 × 2      │    1 × 1    │
row 2 │                               ├─────────────┤
      │                               │  BOUSSOLE   │
      ├───────────────┬───────────────┴─────────────┤
row 3 │  MÉTÉO 2 × 1  │        PODOMÈTRE 3 × 1      │
      ├───────────────────────────────┬─────────────┤
row 4 │                               │             │
      │       LECTEUR MÉDIA 2 × 2     │   (vide)    │
row 5 │                               │             │
      ├───────────────────────────────┴─────────────┤
row 6 │              (vide — respiration)           │
      └─────────────────────────────────────────────┘
                      dock : 4 icônes
```

Tailles en dp (à redimensionner à la main, KWGT s'aligne sur la grille du lanceur) :

| Widget | Cellules | Taille cible |
| :-- | :-- | :-- |
| Horloge | 4 × 2 | ≈ 328 × 268 dp |
| Batterie | 1 × 1 | ≈ 76 × 130 dp |
| Boussole | 1 × 1 | ≈ 76 × 130 dp |
| Météo | 2 × 1 | ≈ 160 × 130 dp |
| Podomètre | 3 × 1 | ≈ 244 × 130 dp |
| Lecteur média | 2 × 2 | ≈ 160 × 268 dp |

Règle de composition : **un seul accent rouge par écran**, et seulement s'il porte une information
(par exemple le point de charge de la batterie). Sinon, aucun rouge.

---

## 4.2 Spécifications widget par widget

### A. Horloge — 4 × 2

| Élément | Valeur |
| :-- | :-- |
| Texte principal | `$df(HH:mm)$` |
| Police / taille / couleur | **Doto** · 92 · `#FFFFFF` |
| Interlettrage | +6 |
| Sous-titre | `$df(EEE d MMM)$` en majuscules |
| Police / taille / couleur | **Inter Medium** · 12 · `#FFFFFF` à 55 % d'opacité |
| Fond | aucun (transparent sur le wallpaper) |
| Accent | barre verticale 2 × 24 dp `#D71921` à gauche, optionnelle |

Astuce : si tu possèdes **NDot 57**, remplace Doto par NDot 57 dans ce seul widget. C'est là que la
matrice de points est la plus juste, et c'est sans risque système.

### B. Batterie circulaire — 1 × 1

| Élément | Valeur |
| :-- | :-- |
| Forme | *Progress* en cercle, 360°, départ à -90° |
| Valeur | `$bi(level)$` (0–100) |
| Épaisseur du trait | 6 dp |
| Couleur du trait | `#FFFFFF` |
| Piste de fond | `#1E2022` |
| Texte central | `$bi(level)$` · Doto · 24 · `#FFFFFF` |
| État | `$if(bi(charging), "⚡", "")$` — remplace l'icône par un point `#D71921` quand la charge est active |

### C. Boussole — 1 × 1

**Limite technique à connaître** : KWGT n'expose pas le magnétomètre comme source de données directe.
Deux solutions :

1. **Pont Tasker/MacroDroid** (recommandé) : une tâche lit le capteur d'orientation et pousse la
   valeur dans KWGT via l'action plugin « KWGT → Send variable » (nom exact variable selon la version
   de KWGT). Le widget lit alors `$gv(heading)$` et fait tourner une aiguille :
   - aiguille = forme triangle 6 × 22 dp `#FFFFFF`, rotation `$gv(heading)$`
   - texte = `$gv(heading)$` · Doto · 20, suffixe `°`
2. **Widget d'une application dédiée** : place un widget boussole minimaliste d'une app météo/boussole
   dont tu contrôles la source, plutôt que de bricoler le capteur.

Si tu ne veux pas installer Tasker, **remplace la boussole par un widget « lever/coucher du soleil »**
(`$ws(rise)$` / `$ws(set)$`) : même gabarit 1 × 1, même rendu, données natives KWGT.

### D. Météo — 2 × 1

| Élément | Valeur |
| :-- | :-- |
| Température | `$wi(temp)$` · Doto · 40 · `#FFFFFF` |
| Condition | `$wi(cond)$` en majuscules · Inter · 10 · `#FFFFFF` à 55 % |
| Icône | `$wi(icon)$` · 22 dp · monochrome |
| Ville | `$wi(loc)$` · Inter · 9 · `#FFFFFF` à 40 % (optionnel) |

### E. Podomètre — 3 × 1

**Limite technique** : Android n'expose pas le compteur de pas via KWGT. Il faut une source :

1. une app de podomètre qui écrit dans **Health Connect** (ou un capteur pas-à-pas) ;
2. une tâche **Tasker/MacroDroid** qui lit la valeur et la pousse dans KWGT (action plugin
   « KWGT → Send variable ») dans une variable globale, par exemple `steps` ;
3. le widget lit `$gv(steps)$`.

Rendu :

| Élément | Valeur |
| :-- | :-- |
| Valeur | `$gv(steps)$` · Doto · 40 · `#FFFFFF` |
| Libellé | `PAS` · Inter · 10 · `#FFFFFF` à 55 % |
| Barre de progression | *Progress* horizontale, hauteur 3 dp, `#FFFFFF`, max = objectif (ex. 8000) |
| Piste | `#1E2022` |

Sans Tasker : affiche à la place le **temps d'écran** ou le **nombre de notifications**, deux données
que KWGT lit nativement. Mieux vaut un widget qui affiche une vraie valeur qu'un podomètre figé à 0.

### F. Lecteur média — 2 × 2

| Élément | Valeur |
| :-- | :-- |
| Fond | rectangle `#1E2022`, coins 24 dp |
| Pochette | `$mi(cover)$` · 96 × 96 dp · coins 16 dp · **traitement monochrome** (voir ci-dessous) |
| Titre | `$mi(title)$` · Inter SemiBold · 13 · `#FFFFFF`, tronqué sur 1 ligne |
| Artiste | `$mi(artist)$` · Inter · 10 · `#FFFFFF` à 55 % |
| Bouton | glyphe 18 dp, `$if(mi(state)=PLAYING, "⏸", "▶")$` · `#FFFFFF` |
| Barre de progression | 2 dp, `#FFFFFF` sur piste `#141517` |

**Pochette en niveaux de gris.** KWGT ne propose pas toujours une désaturation directe des bitmaps.
Deux méthodes fiables :

- **Duotone (recommandé, plus « Nothing »)** : option de coloration de l'image → teinte `#FFFFFF`,
  opacité 100 %. Tu obtiens un visuel monochrome net, cohérent avec le reste.
- **Désaturation réelle** : si ta version de KWGT expose un filtre de saturation sur les bitmaps,
  règle-la à 0 et ajoute une légère couche `#1E2022` à 15 % pour homogénéiser avec la carte.

---

## 4.3 Formules KWGT utilisées (récapitulatif)

| Besoin | Formule |
| :-- | :-- |
| Heure | `$df(HH:mm)$` |
| Date courte | `$df(EEE d MMM)$` |
| Niveau de batterie | `$bi(level)$` |
| En charge | `$if(bi(charging), "oui", "non")$` |
| Température | `$wi(temp)$` |
| Condition | `$wi(cond)$` |
| Lever / coucher | `$ws(rise)$` / `$ws(set)$` |
| Titre / artiste média | `$mi(title)$` / `$mi(artist)$` |
| Pochette | `$mi(cover)$` |
| État lecture | `$mi(state)$` |
| Variable externe (Tasker) | `$gv(nom)$` |
| SSID Wi-Fi | `$nc(ssid)$` |

Les noms de fonctions sont ceux de Kustom. Si une formule est rejetée par ta version, ouvre l'éditeur
de formule de KWGT : il liste les fonctions disponibles avec leur signature — c'est la référence
faisable, plus fiable que n'importe quel tutoriel en ligne.

---

## 4.4 Contrôle de l'étape 4

| # | À vérifier | Attendu |
| :-: | :-- | :-- |
| 1 | Les 6 widgets sont alignés sur la grille, sans chevauchement | oui |
| 2 | Un seul accent rouge visible, et il porte une information | oui |
| 3 | Aucune couleur hors palette (pas de bleu Material, pas de vert) | oui |
| 4 | La batterie se met à jour après 5 min | oui |
| 5 | La météo s'affiche (provider configuré) | oui |
| 6 | Le lecteur média affiche titre + artiste + pochette monochrome | oui |
| 7 | Presets exportés (`.kwgt`) hors du téléphone | oui |

Export : dans KWGT, appui long sur le preset → *Export* → copie le fichier sur ton PC. C'est ce qui
te permet de tout retrouver après un changement de build.
