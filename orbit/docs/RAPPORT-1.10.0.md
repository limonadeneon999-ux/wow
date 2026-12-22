# ORBIT 1.10.0 — rapport de livraison

Date : 22 décembre 2026 · versionCode 22 · branche `feature/orbit-v1.1-map-reliability`

## 1. Ce qui a changé

Lot « Marche et fiabilité » : la marche devient utilisable sans y penser, et les
promesses de fiabilité sont maintenant tenues par des tests qui échouent si on les
casse.

- **Marche automatique** (`AutoWalk`) : démarrage après 45 s de cadence réelle
  ≥ 90 pas/min, pause seule après 40 s d'arrêt, reprise sur cadence ≥ 70 pas/min.
  Désactivée par défaut ; jamais de démarrage sans mouvement ni permission d'activité.
- **Mode économie** pendant une marche longue et alerte discrète « marche très longue »,
  postée une seule fois.
- **Marches** : nom personnalisé, cadence moyenne, fractions kilométriques,
  mini-carte statique du tracé dans l'historique.
- **Sauvegarde chiffrée** : AES-GCM 256, clé PBKDF2 (120 000 itérations), export et
  réimport via SAF. Le mot de passe n'est jamais écrit sur disque.
- **Étiquettes de journée** : travail, vacances, maladie, repos, déplacement
  (`DayLabelCodec`, stockage local dans DataStore).
- **Historique** : zoom sur la semaine, comparaison de deux journées choisies.
- **Réussites** : palier des 10 000 pas animé, répartition mensuelle des réussites.
- **Capteur** : contrôle croisé compteur / détecteur (`SensorReconciliation`),
  journal de capteur exportable en debug uniquement.
- **Interface** : bannière de mise à jour fermable, escalade vers les réglages Android
  quand la permission est refusée en boucle, TalkBack sur l'anneau, la semaine, le
  calendrier et le donut.
- **Performance** : cible d'animation de l'anneau mémorisée (`remember(steps, goal)`),
  résumé de journée mémorisé ; aucune animation relancée par une recomposition sans
  changement de pas.

## 2. Vérifications réellement exécutées

| Commande | Résultat cité |
|---|---|
| `./gradlew :app:testDebugUnitTest --console=plain` | `BUILD SUCCESSFUL`, **580 tests, 82 classes, 0 échec, 0 ignoré** |
| `bash tools/build-apk.sh debug` | APK 38 880 016 octets, SHA-256 `5cbad55191a879fa56470a6f977a5c499d5e1a903592693b428e6f6506f8ce4c` |
| `bash tools/build-apk.sh release` | APK 28 425 245 octets, SHA-256 `c13904670238e94bc563a5c1a98ba83a72fef4ad648432bea397988446096eb4` |
| `./gradlew :app:bundleRelease` | AAB 13 607 437 octets, SHA-256 `ebf4dc385112fbb08ec74d57eb0c3e74a703ba056830a8ceacfe285daaf58c1b` |
| `aapt2 dump badging dist/ORBIT-Pedometer-debug.apk` | `versionCode='22' versionName='1.10.0-debug'`, `minSdkVersion:'26'`, `targetSdkVersion:'35'` |
| `apksigner verify --print-certs dist/ORBIT-Pedometer-release.apk` | `CN=ORBIT, OU=Pedometer, O=ORBIT, L=Montreal, ST=QC, C=CA`, schéma v2 |
| `grep -c "\-> a" app/build/outputs/mapping/release/mapping.txt` | `26108` renommages R8 (minification effective) |

Nouveaux tests de ce lot :

- `RuntimeResilienceTest` (3 tests) : permission révoquée en cours d'usage,
  mort du processus puis reprise sur base fichier, journées précédentes conservées.
- `ReleaseHygieneTest` (3 tests) : journal muet hors debug, aucun `Log.*` direct,
  aucun aléatoire dans `data/`, `domain/`, `sensor/`.
- `RingMemoTest` (2 tests) : garde-fous de mémorisation de l'anneau et de l'accueil.
- `FontScaleAuditTest` (5 tests) : accueil, statistiques, historique, réussites et
  paramètres composés à 200 % de taille de police.
- `DayLabelCodecTest` (4 tests) : encodage, décodage, entrées invalides, remplacement.
- `NewFeaturesUiTest` (7 tests, corrigé) : palier 10 000, réussites par mois,
  marche auto + alerte longue, zoom semaine / comparaison / étiquettes,
  bannière de mise à jour fermable.

## 3. Ce qui n'a pas été testé (et ne sera pas prétendu)

- **Aucun Pixel 8 physique** dans cet environnement : pas de validation matérielle du
  capteur, pas de mesure Batterystats, pas de test écran éteint sur appareil réel.
  Les comportements correspondants sont couverts par des tests JVM/Robolectric et par
  la documentation, pas par une mesure physique.
- **Mode économie GPS** : le code adapte les intervalles, mais la consommation réelle
  n'a pas été mesurée faute d'appareil (voir `docs/TEST-MATERIEL.md`).
- **Redémarrage du téléphone** : le capteur repart de zéro ; les pas de la période
  inconnue sont comptés et marqués estimés (`approximateToday`). C'est un choix
  documenté, vérifié par `RuntimeResilienceTest`, pas une mesure exacte.
- **Traductions en / es** : retirées du plan. L'application reste entièrement en
  français canadien, conformément au cahier des charges ; un sélecteur de langue sans
  ressources traduites aurait été un réglage sans effet.

## 4. Livrables

- `../dist/ORBIT-Pedometer-debug.apk` (+ `.sha256`)
- `../dist/ORBIT-Pedometer-release.apk`, `../dist/ORBIT-Pedometer-release.aab`
- `../dist/SHA256SUMS`, `../dist/MANIFESTE-debug.md`, `../dist/MANIFESTE-release.md`,
  `../dist/MANIFESTE-VERSION.json`
- Registre des 300 améliorations : `docs/AMELIORATIONS-REGISTRE.md`
  (269 livrées, 28 planifiées, 3 écartées avec justification).
