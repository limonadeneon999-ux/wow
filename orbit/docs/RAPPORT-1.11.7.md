# Rapport de livraison — ORBIT 1.11.7 (preuves renforcées)

Date : 23 décembre 2026
Branche : `feature/orbit-v1.1-map-reliability`
versionCode 30 · versionName 1.11.7

## 1. Ce que cette version change — et ne change pas

**Aucun changement de comportement.** Le code de l'application n'est pas
modifié : ORBIT 1.11.7 ajoute des tests, publie une couverture mesurée et
documente le protocole de validation matérielle. Une version est publiée parce
que les artefacts de `dist/` doivent correspondre exactement à la branche
livrée ; le numéro change, la logique de comptage est identique à 1.11.6.

## 2. Ce qui a été ajouté

### 2.1 Tests des deux seules briques Android sans test

Une recherche exhaustive des déclarations de `app/src/main/java` (93 fichiers)
croisées avec les 98 classes de test a montré que deux fichiers seulement
n'étaient référencés par aucun test :

- `sensor/SensorSupport.kt` — présence réelle des capteurs ;
- `location/LocationPermission.kt` — état réel de la permission de localisation.

Nouveau fichier `AndroidSensorsAndPermissionsTest` (6 tests) :

| Test | Ce qu'il prouve |
| --- | --- |
| `sans capteur l application l annonce au lieu de compter` | capteur absent → `NONE`, aucun objet capteur, donc aucun pas inventé |
| `un detecteur seul ne passe pas pour un compteur` | `TYPE_STEP_DETECTOR` seul → `DETECTOR_ONLY`, `stepCounterSensor` nul |
| `le compteur present est expose et prioritaire` | le compteur est bien celui qui est lu |
| `la localisation refusee reste refusee` | refus puis octroi, sans ambiguïté |
| `la reconnaissance d activite refusee est detectee` | idem pour `ACTIVITY_RECOGNITION` |
| `les notifications refusees sont detectees` | `POST_NOTIFICATIONS` refusée puis accordée |

Note d'honnêteté : un test supplémentaire (`@Config(sdk = [28])`) a été retiré
parce que l'archive Robolectric d'Android 9 n'est pas disponible hors ligne dans
le conteneur ; la logique correspondante est déjà couverte par
`ActivityRecognitionPermissionTest` avec des niveaux d'API passés en paramètre.

### 2.2 Couverture mesurée (Jacoco, `jacocoDebugCoverage`)

Vérification exécutée et **réussie** (seuils du projet respectés) :

| Compteur | Couvert | Total | Ratio |
| --- | --- | --- | --- |
| Instructions | 79 218 | 106 799 | **74,2 %** |
| Branches | 4 152 | 7 586 | **54,7 %** |
| Lignes | 9 240 | 11 327 | **81,6 %** |
| Méthodes | 1 385 | 1 877 | **73,8 %** |
| Classes | 398 | 516 | **77,1 %** |

Ces chiffres incluent tout le code Compose (UI), les DAO générés étant exclus
par configuration.

### 2.3 Protocole de validation matérielle

`docs/VALIDATION-PIXEL8.md` : commandes `adb` exactes, distinction
Pixel 8 (`shiba`) / Pixel 8 Pro (`husky`) / émulateur, 15 vérifications avec
valeurs attendues, et feuille de résultats à remplir sur l'appareil.

## 3. Vérifications exécutées dans ce conteneur

| Vérification | Résultat |
| --- | --- |
| `ktlintCheck` | conforme |
| `testDebugUnitTest` | **702 tests, 0 échec, 98 classes** |
| `jacocoDebugCoverage` | seuils respectés (voir 2.2) |
| Recherche de `onClick = {}` / `clickable {}` vides | aucun |
| Recherche de `TODO` / `FIXME` dans `src/main` | aucun |
| Icône adaptative, icône monochrome, écran de lancement | présents (`mipmap-anydpi-v26`, `windowSplashScreen*`) |
| `assembleDebug`, `assembleRelease`, `bundleRelease` | réussis |
| `apksigner verify` | APK debug et release : schéma v2 valide |

## 4. Ce qui n'a pas été fait, et ne peut pas l'être ici

- **Aucun test sur un Pixel 8 physique.** `adb devices` ne liste aucun
  appareil. Les comportements liés au matériel (écran éteint, redémarrage réel,
  minuit réel, consommation réelle) restent **non vérifiés sur appareil** ; le
  protocole de la section 2.3 permet de les vérifier en une trentaine de
  minutes.
- **Pas de mesure de batterie réelle** : `dumpsys batterystats` exige un
  appareil et une journée d'usage.
- **Pas de mesure d'images par seconde** sur écran 120 Hz.
- L'APK de release est signé avec la clé locale du conteneur (`/tmp`), donc
  **la signature change d'un conteneur à l'autre** ; l'APK de debug garde la
  clé de debug standard et s'installe par-dessus toute version de debug.

## 5. Artefacts

Voir `dist/SHA256SUMS` et `dist/MANIFESTE-VERSION.json` pour les empreintes
exactes de cette livraison.
