# Skills Android utilisées pour ORBIT

Ces skills sont des références de travail (non exécutées par l'application).
Elles ont guidé l'audit et la refonte d'ORBIT.

| Dossier | Source | Usage dans ORBIT |
|---|---|---|
| `adaptive/` | github.com/android/skills (Google) | tailles de fenêtre, insets, adaptation aux différentes densités |
| `jetpack-compose-performance/` | github.com/android/skills (Google) | stabilité, phase deferral, animations, mesure |
| `navigation-3/` | github.com/android/skills (Google) | navigation moderne, transitions, état |
| `testing-setup/` | github.com/android/skills (Google) | tests unitaires et tests d'interface Compose |

## Règles appliquées concrètement

### Compose performance
- Lecture des valeurs animées dans la phase de dessin (`Canvas`,
  `Modifier.graphicsLayer`) au lieu de la composition : `Shockwave`,
  `ConfettiBurst`, `RouteMap`, `Starfield`, `pressScale`.
- Une seule `rememberInfiniteTransition` par zone animée, jamais une par
  élément de liste.
- `remember` explicite sur les calculs lourds (projection du tracé,
  échantillons d'étoiles, mesure de texte).
- Aucun effet de bord dans le corps d'un composable ; `LaunchedEffect` réservé
  aux opérations suspendues.
- Collecte des flux une seule fois au niveau écran
  (`collectAsStateWithLifecycle`), jamais dans un élément de liste.
- `BoxWithConstraints` limité aux composants qui en ont besoin (barre de
  navigation, carte du tracé), jamais dans une liste défilante chaude.

### Edge-to-edge (adaptive)
- `enableEdgeToEdge()` dans `MainActivity`.
- `Scaffold(contentWindowInsets = WindowInsets.safeDrawing)` : le contenu
  respecte la barre d'état, les encoches et la barre de navigation, y compris
  sur les écrans sans barre d'onglets (Paramètres, Marche).
- Le fond est peint sur toute la surface, derrière les barres système.

### Navigation
- Transitions unifiées : fondu + glissement vertical à l'entrée, fondu +
  glissement inverse à la sortie.
- Barre inférieure flottante avec pilule animée, rôle `Tab` pour TalkBack.

### Tests
- Moteurs purs testés sur JVM (pas de mock).
- Écrans testés avec Robolectric + Compose UI.
- Audit de rendu au format Pixel 8 (410 × 913 dp) : débordements, zones
  tactiles, présence des données.

## Grille de critique esthétique (Mobile Taste) appliquée

1. **Espacement généreux** : 20 dp de marge d'écran, 14 à 18 dp dans les
   cartes, 10 à 20 dp entre sections.
2. **Hiérarchie nette** : chiffre principal en 44 à 72 sp, labels secondaires
   en 10 à 12 sp atténués et espacés.
3. **Contraste** : textes principaux ≥ 12:1, secondaires ≥ 7:1, labels ≥ 4,5:1
   en mode sombre comme en mode clair.
4. **Zéro composant générique** : aucun `Card`, `Button` ou `TopAppBar` par
   défaut de Material 3 ; tous les composants sont dessinés pour ORBIT.
5. **Cohérence** : mêmes rayons (16 à 30 dp), mêmes dégradés, mêmes durées
   d'animation (220 à 1800 ms).
