package dev.cellguard.app.core.model

data class ApplyResult(
    val success: Boolean,
    val error: String?,
    val status: EngineStatus,
    val warning: String? = null,
    val state: ProtectionState = ProtectionState.OFF,
    /** False when the previous configuration could not be restored after a failure. */
    val restored: Boolean = true,
)
