package dev.cellguard.app.core.model

data class ApplyResult(
    val success: Boolean,
    val error: String?,
    val status: EngineStatus,
    val warning: String? = null,
)
