package dev.cellguard.app.data.repo

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import dev.cellguard.app.core.model.ThemeMode
import dev.cellguard.app.core.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(
    name = "cellguard_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val theme = stringPreferencesKey("theme_mode")
        val dynamicColor = booleanPreferencesKey("dynamic_color")
        val protectSystem = booleanPreferencesKey("protect_system")
        val showSystemComponents = booleanPreferencesKey("show_system_components")
        val confirmBulk = booleanPreferencesKey("confirm_bulk")
    }

    val settings: Flow<UserSettings> = context.settingsStore.data.map { prefs ->
        UserSettings(
            themeMode = runCatching { ThemeMode.valueOf(prefs[Keys.theme] ?: "SYSTEM") }
                .getOrDefault(ThemeMode.SYSTEM),
            dynamicColor = prefs[Keys.dynamicColor] ?: false,
            protectSystemApps = prefs[Keys.protectSystem] ?: true,
            showSystemComponents = prefs[Keys.showSystemComponents] ?: false,
            confirmBulkActions = prefs[Keys.confirmBulk] ?: true,
        )
    }

    suspend fun setTheme(mode: ThemeMode) =
        context.settingsStore.edit { it[Keys.theme] = mode.name }

    suspend fun setDynamicColor(enabled: Boolean) =
        context.settingsStore.edit { it[Keys.dynamicColor] = enabled }

    suspend fun setProtectSystem(enabled: Boolean) =
        context.settingsStore.edit { it[Keys.protectSystem] = enabled }

    suspend fun setShowSystemComponents(enabled: Boolean) =
        context.settingsStore.edit { it[Keys.showSystemComponents] = enabled }

    suspend fun setConfirmBulk(enabled: Boolean) =
        context.settingsStore.edit { it[Keys.confirmBulk] = enabled }
}
