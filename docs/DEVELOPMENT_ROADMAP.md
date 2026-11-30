# Feuille de route

## Fait — v0.2 (base)

- Moteur de thème initial, 3 dispositions, météo réelle, média réel, toutes les apps, mode démo.
- Réglages expliqués avec recherche et aperçu.
- Export / import JSON, réinitialisation.

## Fait — v0.3 (première passe design)

- Effets premium reconstruits depuis l'analyse du README Mistral : verre, grain, ombres,
  reflet métallique, lumière ambiante, bordure lumineuse.
- Preset Néon, fonds à halos, maquette HTML de comparaison.

## Fait — v0.4 (cette version)

- **Nouveau design** : palette Cuivre par défaut, palette Ivoire claire, Aurore, Forêt, Graphite,
  Braise, Océan, Jour. Neuf palettes au total.
- **Police Sora** embarquée en 5 poids, échelle typographique éditoriale, chiffres tabulaires.
- **Accueil reconstruit** : horloge héros, widget média (pochette, progression, seek, contrôles),
  widget météo (min/max + 4 prévisions horaires + icônes dessinées), grille adaptative, dock
  d'actions réel.
- **Grille d'apps** : glyphes par catégorie au lieu de lettres, appui long pour épingler,
  compteur, aide contextuelle.
- **Réglages enrichis** : profils nommés (enregistrer / appliquer / supprimer), couleur tertiaire,
  mode clair-sombre-auto, style de carte, taille des icônes, chiffres tabulaires.
- **Captures UI** dans 4 formats (1280×720, portrait, 960×540, 1600×720).
- **Tests** : logique (10), profils (3), captures (17), smoke tests instrumentés (2).
- **CI** : build + tests + lint, captures Roborazzi, matrice émulateurs API 30 / 34.

## En cours

- Découpage de `SettingsScreen.kt` (> 1000 lignes) en fichiers par domaine.
- Migration de `CarState` vers un `ViewModel` + `StateFlow`.
- Vérification réelle sur émulateur et sur appareil (les workflows existent, la validation
  manuelle reste à faire).

## Ensuite

1. **Média** : choix du lecteur quand plusieurs sessions sont actives, file d'attente, favoris.
2. **Météo** : alerte hors-ligne visible dans le widget, plusieurs villes, radar simple.
3. **Apps** : dossiers / catégories, réorganisation par glisser-déposer, recherche dans le picker.
4. **Widgets** : ordre configurable, masquage individuel, tailles (petit / moyen / large).
5. **Fond d'écran** : photo personnelle avec voile de lisibilité.
6. **Mode conduite** : détection de vitesse via `LocationManager` (optionnelle), verrouillage auto.
7. **AAOS** : étudier un `CarAppService` pour apparaître comme app de navigation/catégorie dans
   Android Automotive, sans promettre l'impossible côté Android Auto.
8. **Accessibilité** : test TalkBack, tailles de texte système, contraste automatique.

## Plus tard / recherche

- Service de premier plan pour garder le lecteur média actif.
- Synchronisation des profils entre appareils (export fichier, pas de cloud).
- Thèmes communautaires partageables (JSON signé ?).
- Support multi-écrans (instrument cluster, écran passager).

## Ce qui ne sera pas fait

- Remplacer l'app Android Auto de Google sur un autoradio d'origine : impossible sans signature
  Google. Voir [DEVICE_COMPATIBILITY.md](DEVICE_COMPATIBILITY.md).
- Contourner les restrictions de sécurité d'Android Auto.
- Envoyer des données personnelles à un serveur.
