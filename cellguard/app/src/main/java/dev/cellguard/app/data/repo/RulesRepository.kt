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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.rulesStore by preferencesDataStore(
    name = "cellguard_rules",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class RulesRepository(private val context: Context) : RulesStore {

    private object Keys {
        val enabled = booleanPreferencesKey("enabled")
        val mode = stringPreferencesKey("mode")
        val blocked = stringSetPreferencesKey("blocked_packages")
    }

    val rules: Flow<RuleSet> = context.rulesStore.data.map { prefs ->
        RuleSet(
            enabled = prefs[Keys.enabled] ?: false,
            // Storage is written by this app, so a missing key means "never set".
            // An invalid stored value is still rejected by the engine, which never
            // guesses a mode.
            mode = BlockMode.fromWire(prefs[Keys.mode]) ?: BlockMode.REJECT,
            blockedPackages = prefs[Keys.blocked] ?: emptySet(),
        )
    }

    /** Snapshot of the committed configuration. */
    override suspend fun current(): RuleSet = rules.first()

    /**
     * Commits a configuration. This is the only writer: the coordinator calls it
     * after the engine proved the rules are installed, and on rollback.
     */
    override suspend fun replace(rules: RuleSet) {
        context.rulesStore.edit { prefs ->
            prefs[Keys.enabled] = rules.enabled
            prefs[Keys.mode] = rules.mode.wire
            prefs[Keys.blocked] = rules.blockedPackages
        }
    }
}
