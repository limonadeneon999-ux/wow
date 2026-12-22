package com.orbit.pedometer.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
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

    private val dataStore: DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            scope = applicationScope,
            produceFile = { appContext.preferencesDataStoreFile("orbit_settings") },
        )

    val settingsRepository = SettingsRepository(dataStore)

    /**
     * Curseur de foulée : l'interface émet une valeur par pixel parcouru.
     * On regroupe les écritures pour épargner le disque et la batterie.
     */
    val strideWriter =
        com.orbit.pedometer.data.prefs.DebouncedWriter<Double>(
            scope = applicationScope,
            windowMillis = 350L,
        ) { meters -> settingsRepository.setStrideMeters(meters) }
    val database: OrbitDatabase = OrbitDatabase.build(appContext)
    val stepsRepository = StepsRepository(database, settingsRepository, clock)
    val achievementsRepository = AchievementsRepository(database.achievementUnlockDao(), clock)
    val walkRepository = WalkRepository(database)
    val walkDraftStore = WalkDraftStore(appContext)

    /**
     * Dernière note de vérification croisée entre le compteur et le détecteur.
     * Écrite par le service, lue par l'interface : aucune donnée inventée.
     */
    val sensorNotes = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    val csvExporter =
        CsvExporter(
            stepsRepository,
            walks = { walkRepository.snapshot() },
        )
}
