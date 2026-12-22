package com.orbit.pedometer.domain

/** Ce que l'écran d'entretien peut déclencher, et à quelles conditions. */
object MaintenancePolicy {
    enum class Action(val text: String) {
        VACUUM("Compacter la base"),
        REINDEX("Reconstruire les index"),
        PURGE("Appliquer la purge de rétention"),
    }

    data class Plan(val actions: List<Action>, val reason: String)

    /**
     * On ne propose le compactage que si la base a réellement de quoi se
     * compacter : sous 500 journées, le gain serait invisible.
     */
    fun plan(
        daysStored: Int,
        integrityOk: Boolean,
        retentionYears: Int,
    ): Plan =
        when {
            !integrityOk ->
                Plan(
                    listOf(Action.REINDEX),
                    "Le contrôle d'intégrité a signalé une anomalie : reconstruire les index est proposé en premier.",
                )
            daysStored >= 500 || retentionYears > 0 ->
                Plan(
                    listOf(Action.PURGE, Action.VACUUM),
                    "Assez de journées pour que le nettoyage et le compactage se voient.",
                )
            else -> Plan(emptyList(), "Rien à entretenir pour le moment.")
        }
}
