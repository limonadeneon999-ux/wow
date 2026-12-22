package com.orbit.pedometer.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.orbit.pedometer.data.AchievementsRepository
import com.orbit.pedometer.data.StepsRepository
import com.orbit.pedometer.data.WalkRepository
import com.orbit.pedometer.data.db.OrbitDatabase
import com.orbit.pedometer.data.export.CsvExporter
import com.orbit.pedometer.data.prefs.SettingsRepository
import com.orbit.pedometer.walk.WalkDraftStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Injection de dépendances manuelle : pas de framework, pas de surcoût. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val clock: Clock = SystemClock()

    private val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
        scope = applicationScope,
        produceFile = { appContext.preferencesDataStoreFile("orbit_settings") },
    )

    val settingsRepository = SettingsRepository(dataStore)
    val database: OrbitDatabase = OrbitDatabase.build(appContext)
    val stepsRepository = StepsRepository(database, settingsRepository, clock)
    val achievementsRepository = AchievementsRepository(database.achievementUnlockDao(), clock)
    val walkRepository = WalkRepository(database)
    val walkDraftStore = WalkDraftStore(appContext)
    val csvExporter = CsvExporter(
        stepsRepository,
        walks = { walkRepository.snapshot() },
    )
}
