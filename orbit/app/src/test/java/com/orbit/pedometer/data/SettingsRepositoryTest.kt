package com.orbit.pedometer.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import com.orbit.pedometer.data.prefs.MapMode
import com.orbit.pedometer.data.prefs.SettingsRepository
import com.orbit.pedometer.data.prefs.ThemeMode
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.DayLabel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

class SettingsRepositoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var scope: CoroutineScope
    private lateinit var repository: SettingsRepository
    private lateinit var storeFile: File
    private lateinit var store: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>

    @Before
    fun setUp() {
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        storeFile = File(tempFolder.newFolder(), "orbit.preferences_pb")
        store =
            PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { storeFile },
            )
        repository = SettingsRepository(store)
    }

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `la bienvenue est consideree non vue par defaut`() =
        runBlocking {
            assertFalse(repository.current().onboardingSeen)
        }

    @Test
    fun `la bienvenue vue est conservee`() =
        runBlocking {
            repository.setOnboardingSeen(true)
            assertTrue(repository.current().onboardingSeen)
        }

    @Test
    fun `les preferences restent dans les bornes annoncees`() =
        runBlocking {
            repository.setDailyGoal(10)
            assertEquals(500, repository.current().dailyGoal)

            repository.setDailyGoal(999_999)
            assertEquals(60_000, repository.current().dailyGoal)

            repository.setStrideMeters(0.1)
            assertEquals(0.4, repository.current().strideMeters, 0.001)

            repository.setStrideMeters(2.5)
            assertEquals(1.2, repository.current().strideMeters, 0.001)

            repository.setRetentionYears(7)
            assertEquals(0, repository.current().retentionYears)
        }

    @Test
    fun `le theme choisi est relu tel quel`() =
        runBlocking {
            repository.setTheme(ThemeMode.SYSTEM)
            assertEquals(ThemeMode.SYSTEM, repository.current().theme)
            repository.setTheme(ThemeMode.LIGHT)
            assertEquals(ThemeMode.LIGHT, repository.current().theme)
        }

    @Test
    fun `une valeur de stockage illisible retombe sur les valeurs sures`() =
        runBlocking {
            val store =
                PreferenceDataStoreFactory.create(
                    scope = scope,
                    produceFile = { File(tempFolder.newFolder(), "corrupt.preferences_pb") },
                )
            store.edit { it[androidx.datastore.preferences.core.stringPreferencesKey("theme_mode")] = "NEON" }
            val fresh = SettingsRepository(store)

            assertEquals(ThemeMode.DARK, fresh.settings.first().theme)
        }

    @Test
    fun `la reinitialisation ramene les valeurs par defaut`() =
        runBlocking {
            repository.setDailyGoal(15_000)
            repository.setStrideMeters(1.05)
            repository.setTheme(ThemeMode.LIGHT)
            repository.setNotificationsEnabled(false)
            repository.setOnboardingSeen(true)

            repository.resetToDefaults()

            val settings = repository.current()
            assertEquals(com.orbit.pedometer.data.prefs.UserSettings.DEFAULT_DAILY_GOAL, settings.dailyGoal)
            assertEquals(com.orbit.pedometer.domain.Distance.DEFAULT_STRIDE_METERS, settings.strideMeters, 0.001)
            assertEquals(ThemeMode.DARK, settings.theme)
            assertTrue(settings.notificationsEnabled)
            assertFalse(settings.onboardingSeen)
        }

    @Test
    fun `l objectif saisi est relu par une nouvelle instance du depot`() =
        runBlocking {
            repository.setDailyGoal(11_250)

            val reopened = SettingsRepository(store)
            assertEquals(11_250, reopened.current().dailyGoal)
            assertTrue("les préférences doivent être écrites sur disque", storeFile.length() > 0L)
        }

    @Test
    fun `la pause memorise son instant et l efface a la reprise`() =
        runBlocking {
            repository.setTrackingPaused(true, atMillis = 1_700_000_000_000L)
            assertTrue(repository.current().trackingPaused)
            assertEquals(1_700_000_000_000L, repository.current().pausedAtMillis)

            repository.setTrackingPaused(false, atMillis = 1_700_000_100_000L)
            assertFalse(repository.current().trackingPaused)
            assertEquals(0L, repository.current().pausedAtMillis)
        }

    @Test
    fun `l heure du bilan est bornee entre 0 et 23`() =
        runBlocking {
            repository.setSummaryHour(18)
            assertEquals(18, repository.current().summaryHour)
            repository.setSummaryHour(-3)
            assertEquals(0, repository.current().summaryHour)
            repository.setSummaryHour(42)
            assertEquals(23, repository.current().summaryHour)
        }

    @Test
    fun `la fin de pause est effacee a la reprise`() =
        runBlocking {
            repository.setTrackingPaused(true, atMillis = 1L)
            repository.setPausedUntil(1_700_000_000_000L)
            assertEquals(1_700_000_000_000L, repository.current().pausedUntilMillis)

            repository.setTrackingPaused(false, atMillis = 2L)
            assertEquals(0L, repository.current().pausedUntilMillis)
        }

    @Test
    fun `les reglages d affichage sont conserves`() =
        runBlocking {
            repository.setHighContrast(true)
            repository.setDynamicColor(true)
            repository.setReduceMotion(true)
            repository.setMapMode(MapMode.RADAR)

            val reglages = repository.current()
            assertTrue(reglages.highContrast)
            assertTrue(reglages.dynamicColor)
            assertTrue(reglages.reduceMotion)
            assertEquals(MapMode.RADAR, reglages.mapMode)
        }

    @Test
    fun `les objectifs secondaires restent dans les bornes`() =
        runBlocking {
            repository.setWeeklyGoal(999_999)
            repository.setRetentionYears(-5)
            repository.setMaxStoredDays(1)

            val reglages = repository.current()
            assertEquals(UserSettings.sanitizeWeeklyGoal(999_999), reglages.weeklyGoal)
            assertEquals(UserSettings.sanitizeRetention(-5), reglages.retentionYears)
            assertEquals(UserSettings.sanitizeMaxDays(1), reglages.maxStoredDays)
        }

    @Test
    fun `les notifications et la marche automatique se memorisent`() =
        runBlocking {
            repository.setNotificationsEnabled(false)
            repository.setAutoWalkEnabled(true)
            repository.setLongWalkAlertEnabled(false)
            repository.setPermissionDenials(-3)

            val reglages = repository.current()
            assertFalse(reglages.notificationsEnabled)
            assertTrue(reglages.autoWalkEnabled)
            assertFalse(reglages.longWalkAlertEnabled)
            assertEquals(0, reglages.permissionDenials)
        }

    @Test
    fun `la foulee et la langue sont conservees`() =
        runBlocking {
            repository.setStrideMeters(0.82)
            repository.setLanguageTag("fr-CA")

            val reglages = repository.current()
            assertEquals(0.82, reglages.strideMeters, 1e-9)
            assertEquals("fr-CA", reglages.languageTag)
        }

    @Test
    fun `les reperes de notification sont dates puis effaces`() =
        runBlocking {
            repository.setLastGoalNotifiedDay("2026-12-22")
            repository.setLastSummaryNotifiedDay("2026-12-21")
            repository.setLastSeenVersion("1.11.0")

            var reglages = repository.current()
            assertEquals("2026-12-22", reglages.lastGoalNotifiedDay)
            assertEquals("2026-12-21", reglages.lastSummaryNotifiedDay)
            assertEquals("1.11.0", reglages.lastSeenVersion)

            repository.setLastSeenVersion(null)
            assertEquals(null, repository.current().lastSeenVersion)
            assertEquals("2026-12-21", repository.lastSummaryNotifiedDay())
        }

    @Test
    fun `une etiquette de journee s ajoute puis s efface`() =
        runBlocking {
            val jour = LocalDate.of(2026, 12, 22)
            repository.setDayLabel(jour, DayLabel.WORK)
            assertEquals(mapOf(jour to DayLabel.WORK), repository.dayLabels.first())

            repository.setDayLabel(jour, null)
            assertTrue(repository.dayLabels.first().isEmpty())
        }
}
