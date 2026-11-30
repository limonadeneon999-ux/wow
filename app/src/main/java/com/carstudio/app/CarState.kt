package com.carstudio.app

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.carstudio.app.data.AppEntry
import com.carstudio.app.data.AppLoader
import com.carstudio.app.data.CarSettings
import com.carstudio.app.data.Profile
import com.carstudio.app.data.ProfileStore
import com.carstudio.app.data.SettingsRepository
import com.carstudio.app.data.ThemeSpec

class CarState(private val context: Context) {

    private val repo = SettingsRepository(context)
    private val profileStore = ProfileStore(context)

    var settings by mutableStateOf(repo.load())
        private set

    var apps by mutableStateOf<List<AppEntry>>(emptyList())
        private set

    var allApps by mutableStateOf<List<AppEntry>>(emptyList())
        private set

    var loading by mutableStateOf(true)
        private set

    var profiles by mutableStateOf(profileStore.load())
        private set

    fun update(block: (CarSettings) -> CarSettings) {
        settings = block(settings)
        repo.save(settings)
        refreshVisibleApps()
    }

    fun updateTheme(block: (ThemeSpec) -> ThemeSpec) =
        update { it.copy(theme = block(it.theme)) }

    suspend fun loadApps() {
        allApps = AppLoader.load(context)
        refreshVisibleApps()
        loading = false
    }

    private fun refreshVisibleApps() {
        apps = allApps.filter { it.pkg !in settings.hiddenApps }
    }

    fun toggleHidden(pkg: String) = update { s ->
        val hidden = if (pkg in s.hiddenApps) s.hiddenApps - pkg else s.hiddenApps + pkg
        s.copy(hiddenApps = hidden)
    }

    fun launch(pkg: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
        if (intent == null) {
            Toast.makeText(context, "App introuvable", Toast.LENGTH_SHORT).show()
            return
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure {
                Toast.makeText(context, "Impossible de lancer l'app", Toast.LENGTH_SHORT).show()
            }
    }

    fun launchFirst(candidates: List<String>): Boolean {
        val pkg = candidates.firstOrNull { candidate ->
            context.packageManager.getLaunchIntentForPackage(candidate) != null
        } ?: return false
        launch(pkg)
        return true
    }

    fun dial(): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun toggleFavorite(pkg: String) = update { s ->
        val favorites = if (pkg in s.favorites) s.favorites - pkg else s.favorites + pkg
        s.copy(favorites = favorites)
    }

    fun saveProfile(name: String): Boolean {
        val clean = name.trim()
        if (clean.isBlank()) return false
        val profile = Profile(clean, settings)
        profiles = profiles.filterNot { it.name.equals(clean, ignoreCase = true) } + profile
        profileStore.save(profiles)
        return true
    }

    fun applyProfile(name: String): Boolean {
        val profile = profiles.firstOrNull { it.name == name } ?: return false
        settings = profile.settings
        repo.save(settings)
        refreshVisibleApps()
        return true
    }

    fun deleteProfile(name: String) {
        profiles = profiles.filterNot { it.name == name }
        profileStore.save(profiles)
    }

    fun exportJson(): String = repo.encode(settings)

    fun importJson(text: String): Boolean {
        val parsed = repo.decode(text) ?: return false
        settings = parsed
        repo.save(parsed)
        return true
    }

    fun reset() {
        settings = CarSettings()
        repo.save(settings)
    }
}
