# Sécurité et vie privée

## Principe

Car Studio fonctionne **hors ligne par défaut**. La seule requête sortante est la météo
(Open-Meteo), déclenchée par l'utilisateur ou par intervalle configuré.

## Données stockées

Tout reste sur l'appareil, dans les `SharedPreferences` privées de l'app :

- configuration et thème (`car_studio_settings`) ;
- profils (`car_studio_profiles`) ;
- cache météo et coordonnées de la ville (`car_studio_weather`).

Aucune donnée n'est envoyée à un serveur. Pas de compte, pas de télémétrie, pas de publicité,
pas de SDK d'analyse.

## Réseau

| Destination | Donnée envoyée | Donnée reçue |
|---|---|---|
| `geocoding-api.open-meteo.com` | nom de la ville | latitude/longitude |
| `api.open-meteo.com` | latitude/longitude | météo actuelle, horaire, min/max |

Open-Meteo est gratuit et sans clé API. L'option « Wi-Fi uniquement » empêche toute requête sur
le réseau mobile.

## Permissions sensibles

- `QUERY_ALL_PACKAGES` : nécessaire pour lister les apps installées. Aucune donnée n'est
  transmise.
- `BIND_NOTIFICATION_LISTENER_SERVICE` : permet de lire les métadonnées du lecteur média
  (titre, artiste, pochette) et d'envoyer les commandes lecture/pause. Le service ignore les
  autres notifications.
- Aucun accès aux contacts, SMS, fichiers, caméra, micro ou localisation.

## Root

Car Studio **n'utilise pas** root. Elle ne demande pas `su`, ne monte pas de système de fichiers,
ne modifie pas les autres apps. Le root n'est utile qu'à l'app de miroir d'écran, en dehors de
Car Studio.

## Sécurité routière

- Le mode conduite verrouille les interactions non essentielles.
- Les cibles tactiles sont larges (≥ 48 dp), le dock 56 dp.
- Aucune saisie de texte n'est nécessaire en roulant (ville configurée à l'arrêt).
- L'app n'affiche pas de vidéo et n'incite pas à interagir en mouvement.

## Signaler un problème

Ouvrir une issue sur le dépôt avec : version de l'app, modèle d'appareil, version d'Android,
étapes de reproduction. Ne pas joindre de données personnelles.
