# Contribuer à ORBIT

## Branches

- `main` est protégée : **aucun commit direct, aucun force push**.
- Une fonctionnalité = une branche (`feature/...`), une correction = `fix/...`.
- Les commits sont petits, en français, avec un préfixe clair :
  `ORBIT 1.9.2 — export CSV testé, journée incomplète vérifiée (126/300)`.

## Avant chaque commit

```bash
./gradlew :app:testDebugUnitTest --rerun   # doit être vert
./gradlew :app:lintDebug                   # 0 erreur
tools/build-apk.sh                         # APK + SHA-256 + manifeste
```

## Conventions de code

- Kotlin, Compose, Material 3, MVVM ; pas de dépendance sans justification écrite.
- Aucune logique métier dans l'interface : tout ce qui se calcule vit dans
  `domain/` et doit être testable sans Android.
- Aucun `Log.` brut : utiliser `OrbitLog` (muet en release).
- Aucune valeur inventée : si une donnée manque, l'écran le dit.
- Aucun réveil programmé, aucun verrou d'écran, aucune localisation en
  arrière-plan : `StaticAuditTest` échoue si l'un revient.
- Toute nouvelle préférence passe par `UserSettings` + `SettingsRepository` avec
  des bornes testées (`sanitize...`).
- Les tests portent des noms en français décrivant le comportement, pas
  l'implémentation : `` `valeur identique ne double pas le comptage` ``.

## Documentation

- Toute amélioration livrée est inscrite dans `docs/AMELIORATIONS-REGISTRE.md`
  avec sa preuve (test, commande, mesure). Une ligne sans preuve est retirée.
- Les limites connues (capteur absent, redémarrage, batterie) sont documentées
  dans `docs/TECHNIQUE.md` et `docs/DEPANNAGE.md`, jamais masquées.

## Signaler un bogue

Indiquer : modèle exact, version Android, version ORBIT, étapes, résultat
attendu, résultat observé, et si possible la sortie de
`adb logcat -d | grep Orbit`.
