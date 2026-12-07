package dev.cellguard.app.data.repo

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import dev.cellguard.app.core.model.BlockMode
import dev.cellguard.app.core.model.RuleSet
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.rulesStore by preferencesDataStore(
    name = "cellguard_rules",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class RulesRepository(private val context: Context) {

    private object Keys {
        val enabled = booleanPreferencesKey("enabled")
        val mode = stringPreferencesKey("mode")
        val blocked = stringSetPreferencesKey("blocked_packages")
    }

    val rules: Flow<RuleSet> = context.rulesStore.data.map { prefs ->
        RuleSet(
            enabled = prefs[Keys.enabled] ?: false,
            mode = BlockMode.fromWire(prefs[Keys.mode]),
            blockedPackages = prefs[Keys.blocked] ?: emptySet(),
        )
    }

    suspend fun setBlocked(packages: Collection<String>, blocked: Boolean) {
        context.rulesStore.edit { prefs ->
            val current = prefs[Keys.blocked] ?: emptySet()
            prefs[Keys.blocked] = if (blocked) current + packages else current - packages.toSet()
        }
    }

    suspend fun replaceBlocked(packages: Set<String>) {
        context.rulesStore.edit { it[Keys.blocked] = packages }
    }

    suspend fun setEnabled(enabled: Boolean) {
        context.rulesStore.edit { it[Keys.enabled] = enabled }
    }

    suspend fun setMode(mode: BlockMode) {
        context.rulesStore.edit { it[Keys.mode] = mode.wire }
    }
}
