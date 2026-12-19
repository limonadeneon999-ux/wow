package dev.cellguard.app.ui.components

import dev.cellguard.app.core.model.ProtectionIssue

/** One-line label for the dashboard hero. */
fun ProtectionIssue?.shortLabel(): String = when (this) {
    null -> "Protection incomplète"
    ProtectionIssue.ENGINE_UNREACHABLE -> "Moteur injoignable"
    ProtectionIssue.APPS_UNREADABLE -> "Liste des applications illisible"
    ProtectionIssue.MODULE_MISSING -> "Module absent"
    ProtectionIssue.IPV4_BACKEND_MISSING -> "Backend IPv4 indisponible"
    ProtectionIssue.IPV6_BACKEND_MISSING -> "Backend IPv6 indisponible"
    ProtectionIssue.APPLY_FAILED -> "Application refusée · règles précédentes conservées"
    ProtectionIssue.MODE_MISMATCH -> "Mode de blocage divergent"
    ProtectionIssue.UID_MISMATCH -> "UID du moteur divergents"
    ProtectionIssue.JUMP_MISSING -> "Renvoi pare-feu absent"
    ProtectionIssue.RESIDUAL_RULES -> "Règles résiduelles détectées"
    ProtectionIssue.NOT_APPLIED -> "Configuration pas encore appliquée"
    ProtectionIssue.NO_CELLULAR_INTERFACE -> "En attente du réseau cellulaire"
    ProtectionIssue.DISABLE_NOT_VERIFIED -> "Désactivation non vérifiée"
    ProtectionIssue.RULES_UNREADABLE -> "Règles illisibles dans le noyau"
    ProtectionIssue.RULES_MISMATCH -> "Règles du noyau non conformes"
    ProtectionIssue.RULE_ORDER_MISMATCH -> "Règles dans un ordre inattendu"
    ProtectionIssue.JUMP_DUPLICATED -> "Renvois pare-feu en double"
    ProtectionIssue.JUMP_MISMATCH -> "Renvoi pare-feu incorrect"
    ProtectionIssue.JUMP_NOT_FIRST -> "Renvoi pare-feu contournable"
    ProtectionIssue.JUMP_CONDITIONAL -> "Renvoi pare-feu conditionnel"
    ProtectionIssue.FOREIGN_JUMP -> "Renvoi CELLGUARD inattendu"
    ProtectionIssue.FOREIGN_CHAIN -> "Chaîne CELLGUARD inconnue"
    ProtectionIssue.MODULE_OUTDATED -> "Module trop ancien"
    ProtectionIssue.PROTOCOL_INCOMPLETE -> "Réponse du moteur incomplète"
    ProtectionIssue.INTERFACE_READ_FAILED -> "Interfaces cellulaires illisibles"
    ProtectionIssue.INTERFACE_SYNC_FAILED -> "Interfaces non confirmées"
    ProtectionIssue.STORE_FAILED -> "Configuration non enregistrée"
    ProtectionIssue.ADOPTION_INCOMPLETE -> "Reprise du moteur incomplète"
    ProtectionIssue.PROTOCOL_UNSUPPORTED -> "Module plus récent que l'application"
    ProtectionIssue.CONFIG_INVALID -> "Configuration moteur illisible"
    ProtectionIssue.SNAPSHOT_UNSTABLE -> "Relevé du noyau instable"
    ProtectionIssue.PROTOCOL_VALUE_INVALID -> "Valeur du moteur invalide"
    ProtectionIssue.INTERFACE_SOURCE_INVALID -> "Liste d'interfaces du moteur invalide"
    ProtectionIssue.NETWORK_MONITOR_FAILED -> "Surveillance du réseau interrompue"
    ProtectionIssue.NETWORK_INVALIDATION_FAILED -> "Changement de réseau non traité"
    ProtectionIssue.COUNTER_MISMATCH -> "Relevé du noyau incohérent"
    ProtectionIssue.DAEMON_STOPPED -> "Surveillance du moteur arrêtée"
}

/** Full explanation, shown in the banners. */
fun ProtectionIssue?.explain(): String? = when (this) {
    null -> null
    ProtectionIssue.ENGINE_UNREACHABLE ->
        "Le moteur ne répond pas (root refusé ou délai dépassé) : l'état réel des règles ne peut pas être vérifié."
    ProtectionIssue.APPS_UNREADABLE ->
        "La liste des applications installées n'a pas pu être lue : aucune application ne peut être associée à son UID, " +
            "et une configuration qui bloque des applications ne peut pas être prouvée. Actualisez la liste."
    ProtectionIssue.MODULE_MISSING ->
        "Le module CELLGUARD n'est pas installé : aucune règle ne peut être appliquée."
    ProtectionIssue.IPV4_BACKEND_MISSING ->
        "iptables est indisponible : le trafic IPv4 des applications bloquées ne serait pas filtré."
    ProtectionIssue.IPV6_BACKEND_MISSING ->
        "ip6tables est indisponible : le trafic IPv6 des applications bloquées ne serait pas filtré."
    ProtectionIssue.APPLY_FAILED ->
        "La dernière application a échoué. Les règles précédentes sont conservées."
    ProtectionIssue.MODE_MISMATCH ->
        "Le moteur applique un autre mode de blocage (REJECT/DROP) que celui enregistré."
    ProtectionIssue.UID_MISMATCH ->
        "Le moteur ne contient pas le même nombre d'UID que les applications bloquées."
    ProtectionIssue.JUMP_MISSING ->
        "Une famille n'a pas de renvoi depuis OUTPUT : ses règles ne filtrent aucun trafic."
    ProtectionIssue.RESIDUAL_RULES ->
        "Aucune application n'est bloquée, mais des règles CELLGUARD subsistent."
    ProtectionIssue.NOT_APPLIED ->
        "Configuration enregistrée : le moteur ne l'a pas encore appliquée."
    ProtectionIssue.NO_CELLULAR_INTERFACE ->
        "Aucune interface cellulaire détectée : le blocage s'appliquera dès la connexion."
    ProtectionIssue.DISABLE_NOT_VERIFIED ->
        "La protection est désactivée mais des règles CELLGUARD subsistent dans le noyau."
    ProtectionIssue.RULES_UNREADABLE ->
        "Le noyau ne fournit pas une liste de règles exploitable : la protection ne peut pas être prouvée. Vérifiez que le module est à jour."
    ProtectionIssue.RULES_MISMATCH ->
        "Les règles installées ne correspondent pas à la configuration : une règle manque, une règle en trop ou un champ diffère (UID, interface, cible)."
    ProtectionIssue.RULE_ORDER_MISMATCH ->
        "Les règles sont présentes mais dans un ordre que CELLGUARD n'écrit jamais : la chaîne a été modifiée par un autre composant."
    ProtectionIssue.JUMP_DUPLICATED ->
        "Plusieurs renvois CELLGUARD partent de OUTPUT pour la même famille : le filtrage n'est plus déterministe."
    ProtectionIssue.JUMP_MISMATCH ->
        "Le renvoi CELLGUARD ne part pas de OUTPUT ou ne pointe pas vers une chaîne CELLGUARD : les règles ne filtrent rien."
    ProtectionIssue.JUMP_NOT_FIRST ->
        "Le renvoi vers la chaîne CELLGUARD n'est pas la première règle de OUTPUT : une règle placée avant lui peut accepter le trafic sans passer par le filtre."
    ProtectionIssue.JUMP_CONDITIONAL ->
        "Le renvoi CELLGUARD porte une condition supplémentaire : seul le trafic qui la remplit est filtré."
    ProtectionIssue.FOREIGN_JUMP ->
        "Une chaîne que CELLGUARD ne gère pas renvoie vers une chaîne CELLGUARD : le trafic peut être filtré deux fois ou contourné."
    ProtectionIssue.FOREIGN_CHAIN ->
        "Une chaîne CELLGUARD inconnue existe dans le noyau : elle n'a pas été créée par cette version du moteur."
    ProtectionIssue.MODULE_OUTDATED ->
        "Le module installé ne fournit pas la liste structurelle des règles : réinstallez le module depuis cette version de l'application."
    ProtectionIssue.PROTOCOL_INCOMPLETE ->
        "La réponse du moteur est tronquée : l'état réel des règles ne peut pas être prouvé."
    ProtectionIssue.INTERFACE_READ_FAILED ->
        "Android n'a pas fourni la liste des interfaces cellulaires : aucune règle n'est poussée pour éviter de bloquer une interface inconnue."
    ProtectionIssue.INTERFACE_SYNC_FAILED ->
        "Le moteur n'a pas confirmé la liste d'interfaces reçue : les règles en place ne sont pas prouvées à jour."
    ProtectionIssue.STORE_FAILED ->
        "Le noyau a accepté les règles mais l'application n'a pas pu les enregistrer : la configuration précédente a été rétablie."
    ProtectionIssue.ADOPTION_INCOMPLETE ->
        "Le moteur applique des UID qui ne correspondent à aucune application installée : la reprise est refusée pour ne pas débloquer silencieusement ces applications."
    ProtectionIssue.PROTOCOL_UNSUPPORTED ->
        "Le module parle un protocole plus récent que cette application : ses réponses ne peuvent pas être interprétées sans risque. Mettez l'application à jour."
    ProtectionIssue.CONFIG_INVALID ->
        "Le fichier de configuration du moteur est invalide. Les règles en vigueur sont les précédentes, pas ce que le fichier décrit : l'état ne peut pas être prouvé."
    ProtectionIssue.SNAPSHOT_UNSTABLE ->
        "Le relevé du noyau a été pris pendant une modification des règles : il ne prouve rien. Il sera refait automatiquement."
    ProtectionIssue.PROTOCOL_VALUE_INVALID ->
        "Le moteur a renvoyé une valeur qui n'appartient pas au protocole (par exemple rules_v4=?). Elle n'est pas lue comme 0 : l'état ne peut pas être prouvé. Réinstallez le module."
    ProtectionIssue.INTERFACE_SOURCE_INVALID ->
        "La liste d'interfaces enregistrée par le moteur est invalide : le moteur refuse d'appliquer une configuration sur une liste qu'il ne peut pas lire. Corrigez-la depuis l'application."
    ProtectionIssue.COUNTER_MISMATCH ->
        "Le moteur annonce plus d'objets (règles, chaînes, renvois) que son relevé n'en contient : " +
            "le relevé est partiel et ne prouve rien."
    ProtectionIssue.DAEMON_STOPPED ->
        "Les règles sont installées, mais le démon CELLGUARD ne tourne pas : si le réseau change " +
            "alors que l'application est fermée, elles ne seront pas réappliquées. " +
            "Redémarrez le moteur depuis Diagnostic."
    ProtectionIssue.NETWORK_MONITOR_FAILED ->
        "Android ne transmet plus les changements de réseau : l'application ne peut plus savoir si le réseau a changé. Aucun état n'est affiché comme actuel jusqu'au rétablissement de la surveillance."
    ProtectionIssue.NETWORK_INVALIDATION_FAILED ->
        "Le changement de réseau n'a pas pu invalider la vérification précédente : l'état affiché décrivait " +
            "un autre réseau et n'est plus considéré comme actuel. La vérification reprendra au prochain changement."
}
