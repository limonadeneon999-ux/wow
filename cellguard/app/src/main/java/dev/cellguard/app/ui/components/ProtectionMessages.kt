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
    ProtectionIssue.RULES_INCOMPLETE -> "Règles incomplètes dans le noyau"
    ProtectionIssue.JUMP_MISSING -> "Renvoi pare-feu absent"
    ProtectionIssue.RESIDUAL_RULES -> "Règles résiduelles détectées"
    ProtectionIssue.NOT_APPLIED -> "Configuration pas encore appliquée"
    ProtectionIssue.NO_CELLULAR_INTERFACE -> "En attente du réseau cellulaire"
    ProtectionIssue.DISABLE_NOT_VERIFIED -> "Désactivation non vérifiée"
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
    ProtectionIssue.RULES_INCOMPLETE ->
        "Le nombre de règles installées ne correspond pas au nombre attendu."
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
}
