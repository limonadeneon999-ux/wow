# Licences des dépendances

ORBIT est distribué sous licence MIT (voir `LICENSE`). L'APK embarque des
bibliothèques tierces ; leurs licences sont compatibles avec une distribution
binaire, et le contrôle est automatisé pour qu'aucune dépendance inconnue
n'entre dans le classpath release.

## Ce qui est embarqué (classpath `releaseRuntimeClasspath`)

| Famille | Exemples | Licence |
|---|---|---|
| AndroidX (Compose, Room, DataStore, Lifecycle, Navigation…) | `androidx.compose.*`, `androidx.room.*` | Apache-2.0 |
| Kotlin et coroutines | `org.jetbrains.kotlin:kotlin-stdlib`, `kotlinx-coroutines-android` | Apache-2.0 |
| OkHttp / Okio | `com.squareup.okhttp3:okhttp`, `com.squareup.okio:okio` | Apache-2.0 |
| Gson, Guava, Timber | `com.google.code.gson`, `com.google.guava`, `com.jakewharton.timber` | Apache-2.0 |
| MapLibre Android | `org.maplibre.gl:android-sdk` | BSD-2-Clause |

Aucune dépendance GPL, AGPL ou à clause non commerciale n'est utilisée.
MapLibre est la seule dépendance à licence non-Apache ; elle impose de conserver
la mention de copyright BSD-2-Clause, présente dans l'écran « À propos » (section Licences) et dans
`docs/PRIVACY.md` pour le fournisseur de tuiles.

## Contrôle automatique

`tools/check-licenses.py` lit le classpath release réel fourni par Gradle, puis
vérifie que chaque module correspond à une règle de `docs/licenses/tiers.json`.
Un module non déclaré fait échouer la CI (job `securite`), ce qui oblige à
vérifier la licence avant de fusionner.

```bash
cd orbit
./gradlew :app:dependencies --configuration releaseRuntimeClasspath --console=plain > /tmp/classpath.txt
python3 tools/check-licenses.py /tmp/classpath.txt
```

Sur l'état livré : 127 modules, 123 sous Apache-2.0 et 4 sous BSD-2-Clause.

## Vulnérabilités

`tools/osv-scan.py` interroge la base OSV pour les mêmes coordonnées (versions
effectivement résolues) et échoue si une vulnérabilité connue touche une version
embarquée. Dernier passage : 127 modules interrogés, aucune vulnérabilité connue.
Les mises à jour de dépendances sont décrites dans `docs/DEPENDANCES-SECURITE.md`.
