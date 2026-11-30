# Compatibilité appareils

## Le point dur : Android Auto est fermé

Android Auto repose sur deux moitiés :

1. **Côté téléphone** : l'app Android Auto, qui expose des apps au moyen de modèles
   (`CarAppService`, `MediaBrowserService`, `MessagingStyle`…).
2. **Côté voiture** : le head unit, qui n'accepte que des composants **signés par Google**.

Conséquence directe : on peut écrire une app Android Auto (avec les modèles autorisés), mais on
**ne peut pas** remplacer l'app Android Auto elle-même sur un autoradio d'origine. Modifier l'APK,
changer le manifeste ou rooter le téléphone ne change pas la vérification de signature côté voiture.

C'est pour cette raison que Car Studio n'est pas « un Android Auto modifié » : c'est un launcher
Android complet, affiché à la place de l'écran d'accueil quand c'est possible.

## Matrice honnête

| Contexte | Statut | Détails |
|---|---|---|
| Autoradio Android aftermarket (Android 8+) | **Fonctionne** | Installer l'APK, définir comme launcher. Toutes les apps s'affichent. |
| Android Automotive OS (AAOS) | **Fonctionne** | L'app se lance comme une app normale ; certains constructeurs limitent le remplacement du launcher. |
| Téléphone rooté + autoradio d'origine | **Fonctionne via miroir** | Screen2Auto, ScreenOnAuto, KM Auto, AA Mirror… affichent l'écran du téléphone dans la zone Android Auto. Car Studio est alors en plein écran. |
| Téléphone non rooté + autoradio d'origine | **Non** | Android Auto n'affiche que les apps compatibles via ses modèles. |
| Raspberry Pi + Crankshaft / OpenAuto | **Fonctionne** | Récepteurs ouverts : acceptent un certificat auto-signé. |
| Tablette / écran secondaire | **Fonctionne** | Portrait, paysage, 960×540, 1600×720 testés en captures. |
| Pixel 8 Pro (physique) | **Non vérifié** | Cible du projet, pas de test physique dans cette session. |

## Permissions utilisées

| Permission | Pourquoi | Obligatoire |
|---|---|---|
| `QUERY_ALL_PACKAGES` | Lister toutes les apps à afficher | Oui |
| `BIND_NOTIFICATION_LISTENER_SERVICE` + service | Lire le lecteur média (titre, pochette, contrôles) | Oui pour le média |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Météo Open-Meteo | Oui pour la météo |
| `FOREGROUND_SERVICE` | Réservé à une évolution (lecteur persistant) | Non utilisé aujourd'hui |

Aucune permission de localisation n'est demandée : la ville est saisie à la main.

## Ce qu'il faut sur le téléphone

- Android 8.0 (API 26) minimum.
- Un lecteur média compatible `MediaSession` (YouTube Music, Spotify, VLC, Deezer…).
- L'accès aux notifications accordé pour lire les métadonnées.
- Sur autoradio d'origine : un téléphone rooté + une app de miroir.

## Réglages conseillés par contexte

| Contexte | Disposition | Thème | Remarques |
|---|---|---|---|
| Autoradio 16:9 large | `dock` ou `focus` | Cuivre / Braise | Halos modérés, ombres marquées |
| Écran au soleil | `dock` | Ivoire | Mode Jour forcé |
| Petit écran 960×540 | `dock` | Cuivre | Utiliser `uiScale` 110 % |
| Portrait / tablette | `dock` | Aurore | La disposition portrait est automatique |
| Conduite de nuit | `focus` | Graphite | Halos faibles, contraste élevé |
