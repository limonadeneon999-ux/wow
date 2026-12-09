package dev.cellguard.app.data.engine

import dev.cellguard.app.core.model.CommandResult
import dev.cellguard.app.core.model.EngineCommand
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.RuleSet

/**
 * What the coordinator needs from the root engine. An interface rather than the
 * Android-backed class so the transactional logic can be exercised without a
 * device: a mistake there silently leaves rules unverified.
 */
interface EngineApi {
    suspend fun status(): EngineStatus
    suspend fun isRootAvailable(): Boolean
    suspend fun sync(rules: RuleSet, uids: Collection<Int>): EngineCommand
    suspend fun setInterfaces(interfaces: List<String>): EngineCommand
    suspend fun panic(): EngineCommand
    suspend fun selfTest(): EngineCommand
    suspend fun dump(): String
    suspend fun blockedUids(): List<Int>?
    suspend fun restartDaemon(): EngineCommand
    suspend fun installModule(): CommandResult
}
