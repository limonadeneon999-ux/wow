# Rapport de livraison — ORBIT 1.11.4

Date : 23 décembre 2026
Branche : `feature/orbit-v1.1-map-reliability`
versionCode 27 · versionName 1.11.4

## 1. Le problème signalé

Le mode marche existait (écran, service GPS, carte, historique) mais **aucun
élément de l'interface ne menait à son écran**. Les paramètres `onOpenWalk` et
`walkActive` de `HomeScreen` étaient acceptés puis ignorés, et les chaînes
`walk_home_cta_title` / `walk_home_cta_body` n'étaient référencées nulle part.
En pratique, la fonctionnalité était inatteignable sauf par un raccourci
d'application.

C'est exactement le type de défaut que le registre interdit : une fonction
livrée mais non branchée. Il a été corrigé, et des tests empêchent la
régression.

## 2. Ce qui a changé

| Élément | Détail |
|---|---|
| Barre du bas | Cinq onglets : Accueil, Statistiques, **Marche**, Historique, Réussites. `OrbitDestination.WALK` porte la route `marche`, identique à `WALK_ROUTE` (une seule source de vérité). |
| Onglet Marche | Pastille verte à 8 dp avec liseré, affichée seulement pendant une marche active ; décrite à TalkBack comme « Marche en cours ». |
| Accueil | Bannière « Marche en cours » en carte surlignée, avec icône, texte et glyphe lecture ; un appui ouvre le suivi. Absente hors marche. |
| Icône | `Glyph.WALK` : silhouette au trait (tête, buste, bras, deux jambes) dessinée au Canvas, cohérente avec les 18 autres glyphes. |
| Barre sur l'écran marche | La barre reste visible sur l'onglet Marche (elle n'est plus masquée) : on peut quitter le suivi par le bas, comme partout ailleurs. Elle reste masquée sur les paramètres et le détail d'une marche. |

## 3. Tests

| Suite | Avant | Après |
|---|---|---|
| Total | 661 tests / 93 classes | **669 tests / 94 classes** |
| `OrbitBottomBarTest` | absent | 6 tests |
| `UiScreensTest` | 17 tests | 19 tests |

Nouveaux tests et ce qu'ils prouvent :

- `les cinq onglets sont présents dont la marche` : les cinq libellés sont
  affichés et l'énumération compte cinq entrées.
- `l'onglet marche remonte bien la destination marche` : un appui remonte
  `OrbitDestination.WALK`, route `marche`.
- `la destination courante est marquée sélectionnée` : l'état sélectionné suit
  la route courante (sémantique `selected` pour TalkBack).
- `une marche active affiche la pastille sur l'onglet marche` et
  `sans marche active aucune pastille n'est affichée` : la pastille dépend
  réellement de `walkActive`.
- `la route de marche de la navigation est celle de l'onglet` : `WALK_ROUTE`
  et l'onglet ne peuvent pas diverger ; l'ordre des routes est figé.
- `pendant une marche l accueil affiche la bannière et ouvre le suivi` : la
  bannière s'affiche et l'appui remonte exactement une fois.
- `sans marche active l accueil n affiche pas la bannière` : aucune bannière
  fantôme.

Un test a également détecté une dérive : `PrivacyTest` exige que la version de
la politique de confidentialité suive celle de l'application. Le passage à
1.11.4 a fait échouer le test ; `Privacy.VERSION` a été aligné.

## 4. Vérifications

| Contrôle | Résultat |
|---|---|
| `:app:testDebugUnitTest` | 669 tests, 0 échec, 0 ignoré, 94 classes |
| `:app:ktlintCheck` (main + test) | aucune violation |
| `:app:lintDebug` | 0 erreur, 147 avertissements (inchangé, `InlinedApi` gardé par `sdkInt`) |
| `:app:assembleDebug` | BUILD SUCCESSFUL |
| `:app:assembleRelease` (R8) | BUILD SUCCESSFUL |
| `:app:bundleRelease` | BUILD SUCCESSFUL |

## 5. Limites honnêtes

- Aucun appareil physique n'est connecté : le rendu de la pastille, de la
  bannière et de la nouvelle icône n'a pas été observé sur un Pixel 8 réel. Les
  tests vérifient l'arbre de sémantique, pas les pixels.
- La nouvelle clé de signature release a été régénérée (le conteneur a été
  recyclé et la clé précédente perdue). Une version antérieure installée doit
  être désinstallée avant d'installer celle-ci.
- Le mode marche reste dépendant de la permission de localisation ; sans elle,
  l'écran explique quoi faire et propose de l'accorder.
