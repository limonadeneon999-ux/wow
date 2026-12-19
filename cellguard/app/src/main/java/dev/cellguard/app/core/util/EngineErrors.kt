package dev.cellguard.app.core.util

object EngineErrors {
    fun message(code: String?): String = when (code) {
        null, "" -> "Opération réussie"
        "module_missing" -> "Le moteur CELLGUARD n'est pas installé"
        "apps_unreadable" -> "Liste des applications illisible : aucune règle modifiée"
        "snapshot_failed" -> "État précédent illisible : aucune règle modifiée"
        "bad_interface" -> "Nom d'interface cellulaire invalide"
        "daemon_unverifiable" ->
            "Démon impossible à vérifier (heartbeat absent) : aucun second démon lancé"
        "invalid_config" -> "Configuration refusée par le moteur"
        "bad_header", "config_bad_header" -> "Fichier de règles invalide"
        "file_not_found" -> "Fichier de règles introuvable"
        "bad_path" -> "Chemin refusé"
        "write_failed" -> "Impossible d'écrire la configuration"
        "no_iptables" -> "iptables indisponible sur cet appareil"
        "apply_failed" -> "Échec de l'application des règles"
        "busy" -> "Moteur occupé, réessayez"
        "lock_unverifiable" ->
            "Verrou du moteur impossible à reprendre (mutex absent) : récupération manuelle requise"
        "residual_rules" -> "Des règles CELLGUARD subsistent après le nettoyage"
        "start_failed" -> "Le démon n'a pas démarré"
        "checksum_mismatch" -> "Archive du module corrompue"
        "zip_not_found", "missing_zip" -> "Archive du module introuvable"
        "no_unzip" -> "Outil de décompression absent"
        "bad_module" -> "Archive du module invalide"
        "unzip_failed" -> "Extraction du module impossible"
        "swap_failed" -> "Installation du module impossible"
        "mkdir_failed" -> "Création du dossier impossible"
        "timeout" -> "Le moteur ne répond pas (délai dépassé)"
        "no_root" -> "Accès superutilisateur refusé"
        "spawn_failed" -> "Impossible de lancer su"
        "daemon_stopped" -> "Démon arrêté"
        "descendants_still_alive" -> "Commande arrêtée, mais des processus qu'elle a lancés survivent"
        "descendants_not_stopped" -> "Impossible de prouver l'arrêt complet de la commande"
        "descendants_unknown" -> "État des processus lancés par la commande inconnu"
        "bad_command", "bad_arg" -> "Commande refusée"
        else -> "Erreur : $code"
    }
}
