package dev.cellguard.app.data.repo

import dev.cellguard.app.core.model.RuleSet

/** Committed configuration, as the coordinator needs it. */
interface RulesStore {
    suspend fun current(): RuleSet
    suspend fun replace(rules: RuleSet)
}
