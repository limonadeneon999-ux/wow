package dev.cellguard.app.ui.components

import dev.cellguard.app.core.model.ProtectionIssue

/** One-line label for the dashboard hero. */
fun ProtectionIssue?.shortLabel(): String = when (this) {
    null -> "Protection incomplète"
    ProtectionIssue.ENGINE_UNREACHABLE -> "Moteur injoignable"
    ProtectionIssue.MODULE_MISSING -> "Module absent"
    ProtectionIssue.NO_FIREWALL_BACKEND -> "Aucun backend pare-feu"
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
}

/** Full explanation, shown in the banners. */
fun ProtectionIssue?.explain(): String? = when (this) {
    null -> null
    ProtectionIssue.ENGINE_UNREACHABLE ->
        "Le moteur ne répond pas (root refusé ou délai dépassé) : l'état réel des règles ne peut pas être vérifié."
    ProtectionIssue.MODULE_MISSING ->
        "Le module CELLGUARD n'est pas installé : aucune règle ne peut être appliquée."
    ProtectionIssue.NO_FIREWALL_BACKEND ->
        "Ni iptables ni ip6tables ne sont disponibles : le filtrage est impossible sur cet appareil."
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
}
