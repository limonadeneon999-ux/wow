package com.orbit.pedometer.ui

import android.app.Application
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.Achievements
import com.orbit.pedometer.domain.HistoryStats
import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.domain.walk.GeoPoint
import com.orbit.pedometer.domain.walk.WalkRecord
import com.orbit.pedometer.domain.walk.WalkSnapshot
import com.orbit.pedometer.sensor.TrackingStatus
import com.orbit.pedometer.ui.components.OrbitBackground
import com.orbit.pedometer.ui.screens.AchievementsScreen
import com.orbit.pedometer.ui.screens.HistoryScreen
import com.orbit.pedometer.ui.screens.HomeScreen
import com.orbit.pedometer.ui.screens.SettingsScreen
import com.orbit.pedometer.ui.screens.StatsScreen
import com.orbit.pedometer.ui.screens.WalkScreen
import com.orbit.pedometer.ui.theme.OrbitTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import kotlin.math.abs

/**
 * Audit de rendu au format exact du Google Pixel 8 (411 × 914 dp, 420 dpi).
 *
 * Le sandbox n'a pas d'accélération GPU (pas de /dev/kvm) : la capture pixel
 * n'est pas fiable. Cet audit inspecte donc l'arbre de sémantique réel produit
 * par Compose et vérifie qu'aucun élément ne déborde de l'écran, que les zones
 * tactiles principales sont assez grandes et que chaque écran contient bien
 * ses données. Un rapport texte est écrit dans build/reports/ui-audit.txt.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = Application::class,
    qualifiers = "w411dp-h914dp-420dpi",
)
class UiAuditTest {
    @get:Rule
    val composeRule = createComposeRule()

    @org.junit.Before
    fun resetReportOnce() {
        if (!reportCleared) {
            File("build/reports/ui-audit.txt").delete()
            reportCleared = true
        }
    }

    private companion object {
        var reportCleared = false
    }

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.of(2026, 12, 22)
    private val report = StringBuilder()

    private fun sampleState(): OrbitUiState {
        val days =
            (0L..13L).map { offset ->
                DaySteps(
                    date = today.minusDays(offset),
                    steps = if (offset == 3L) 0L else 6_200 + (offset * 431) % 5_400,
                    goal = 10_000,
                    activeMillis = if (offset == 3L) 0L else 42 * 60_000L,
                )
            }
        val stats = HistoryStats(days, today)
        return OrbitUiState(
            loading = false,
            today = today,
            todaySteps = 8_420,
            goal = 10_000,
            settings = UserSettings(dailyGoal = 10_000),
            stats = stats,
            achievements = Achievements.evaluate(stats),
            trackingStatus = TrackingStatus.ACTIVE,
        )
    }

    private fun renderScreen(
        name: String,
        dark: Boolean = true,
        fontScale: Float = 1f,
        highContrast: Boolean = false,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                OrbitTheme(darkTheme = dark, highContrast = highContrast) {
                    OrbitBackground {
                        content()
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_200)

        val root = composeRule.onRoot().fetchSemanticsNode()
        val rootRect = root.boundsInRoot
        val nodes = mutableListOf<SemanticsNode>()

        fun walk(node: SemanticsNode) {
            nodes += node
            node.children.forEach(::walk)
        }
        walk(root)

        val overflowing =
            nodes.filter { node ->
                val rect = node.boundsInRoot
                rect.left < -0.5f || rect.right > rootRect.right + 0.5f
            }
        val density = composeRule.density
        val widthDp = with(density) { rootRect.width.toDp() }
        val heightDp = with(density) { rootRect.height.toDp() }

        report.appendLine("=== $name (${if (dark) "sombre" else "clair"}, police x$fontScale) ===")
        report.appendLine("  racine: ${widthDp.value.toInt()} x ${heightDp.value.toInt()} dp, ${nodes.size} nœuds")
        report.appendLine("  débordements horizontaux: ${overflowing.size}")

        assertTrue(
            "Écran $name trop étroit : $widthDp",
            abs(widthDp.value - 411f) < 12f,
        )
        assertTrue(
            "Écran $name trop court : $heightDp",
            abs(heightDp.value - 914f) < 24f,
        )
        assertTrue(
            "Éléments hors écran sur $name : " +
                overflowing.joinToString { it.config.toString().take(80) },
            overflowing.isEmpty(),
        )
        val textNodes =
            nodes.count { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.isNotEmpty() == true
            }
        report.appendLine("  textes visibles: $textNodes")
        assertTrue("Écran $name sans contenu textuel", textNodes >= 4)

        val clickable =
            nodes.filter { node ->
                node.config.getOrNull(SemanticsActions.OnClick) != null ||
                    node.config.getOrNull(SemanticsProperties.Role) != null
            }
        // Les nœuds entièrement hors de la zone visible ont des bornes vides :
        // ils ne sont pas mesurables (TalkBack fait défiler jusqu'à eux).
        val tooSmall =
            clickable.filter { node ->
                val rect = node.boundsInRoot
                rect.width > 0f && rect.height > 0f &&
                    with(density) { rect.width.toDp() < 48.dp && rect.height.toDp() < 48.dp }
            }
        report.appendLine("  zones tactiles: ${clickable.size}, trop petites: ${tooSmall.size}")
        assertTrue(
            "Zones tactiles trop petites sur $name : " +
                tooSmall.joinToString(" | ") { "${it.boundsInRoot} ${it.config.toString().take(70)}" },
            tooSmall.isEmpty(),
        )

        // TalkBack : tout élément actionnable doit annoncer quelque chose.
        val unlabeled =
            clickable.filter { node ->
                val description = node.config.getOrNull(SemanticsProperties.ContentDescription)
                val text = node.config.getOrNull(SemanticsProperties.Text)
                description.isNullOrEmpty() && text.isNullOrEmpty()
            }
        report.appendLine("  actions sans libellé: ${unlabeled.size}")
        assertTrue(
            "Actions sans libellé sur $name : " + unlabeled.joinToString { it.config.toString().take(90) },
            unlabeled.isEmpty(),
        )
    }

    private fun dumpReport() {
        val dir = File("build/reports").apply { mkdirs() }
        val file = File(dir, "ui-audit.txt")
        file.appendText(report.toString())
        report.clear()
    }

    private fun home(
        dark: Boolean,
        fontScale: Float = 1f,
        highContrast: Boolean = false,
    ) {
        renderScreen("Accueil", dark, fontScale, highContrast) {
            HomeScreen(
                state = sampleState(),
                onOpenSettings = {},
                onRequestPermission = {},
                onOpenSystemSettings = {},
                onResumeTracking = {},
                onOpenStats = {},
                celebrationTick = 0,
            )
        }
        dumpReport()
    }

    private fun stats(
        dark: Boolean,
        fontScale: Float,
    ) {
        renderScreen("Statistiques", dark, fontScale) { StatsScreen(state = sampleState()) }
        dumpReport()
    }

    private fun history(
        dark: Boolean,
        fontScale: Float,
    ) {
        renderScreen("Historique", dark, fontScale) { HistoryScreen(state = sampleState()) }
        dumpReport()
    }

    private fun achievements(
        dark: Boolean,
        fontScale: Float,
    ) {
        renderScreen("Réussites", dark, fontScale) { AchievementsScreen(state = sampleState()) }
        dumpReport()
    }

    private fun settings(
        dark: Boolean,
        fontScale: Float,
    ) {
        renderScreen("Paramètres", dark, fontScale) {
            SettingsScreen(
                state = sampleState(),
                onBack = {},
                onSetGoal = {},
                onSetTheme = {},
                onSetNotifications = {},
                onSetStride = {},
                onSetPaused = {},
                onExport = {},
                onDeleteAll = {},
                onResetPreferences = {},
            )
        }
        dumpReport()
    }

    @Test
    fun `audit accueil sombre`() = home(dark = true)

    @Test
    fun `audit accueil police triple`() {
        renderScreen("Accueil x3", fontScale = 3f) {
            HomeScreen(
                state = sampleState(),
                onOpenSettings = {},
                onRequestPermission = {},
                onOpenSystemSettings = {},
                onResumeTracking = {},
                onOpenStats = {},
                celebrationTick = 0,
            )
        }
        dumpReport()
    }

    @Test
    fun `audit statistiques police triple`() {
        renderScreen("Statistiques x3", fontScale = 3f) { StatsScreen(state = sampleState()) }
        dumpReport()
    }

    @Test
    fun `audit historique police triple`() {
        renderScreen("Historique x3", fontScale = 3f) { HistoryScreen(state = sampleState()) }
        dumpReport()
    }

    @Test
    fun `audit reussites police triple`() {
        renderScreen("Reussites x3", fontScale = 3f) { AchievementsScreen(state = sampleState()) }
        dumpReport()
    }

    @Test
    fun `audit parametres police triple`() {
        renderScreen("Parametres x3", fontScale = 3f) {
            SettingsScreen(
                state = sampleState(),
                onBack = {},
                onSetGoal = {},
                onSetTheme = {},
                onSetNotifications = {},
                onSetStride = {},
                onSetPaused = {},
                onExport = {},
                onDeleteAll = {},
                onResetPreferences = {},
            )
        }
        dumpReport()
    }

    @Test
    fun `audit accueil clair`() = home(dark = false)

    @Test
    fun `audit statistiques`() {
        renderScreen("Statistiques") { StatsScreen(state = sampleState()) }
        dumpReport()
    }

    @Test
    fun `audit historique`() {
        renderScreen("Historique") { HistoryScreen(state = sampleState()) }
        dumpReport()
    }

    @Test
    fun `audit reussites`() {
        renderScreen("Réussites") { AchievementsScreen(state = sampleState()) }
        dumpReport()
    }

    @Test
    fun `audit parametres`() {
        renderScreen("Paramètres") {
            SettingsScreen(
                state = sampleState(),
                onBack = {},
                onSetGoal = {},
                onSetTheme = {},
                onSetNotifications = {},
                onSetStride = {},
                onSetPaused = {},
                onExport = {},
                onDeleteAll = {},
                onResetPreferences = {},
            )
        }
        dumpReport()
    }

    @Test
    fun `audit marche au repos`() {
        renderScreen("Marche au repos") {
            WalkScreen(
                snapshot = WalkSnapshot(),
                recentWalks =
                    listOf(
                        WalkRecord(
                            id = 1,
                            startedAtMillis = 1_766_400_000_000L,
                            endedAtMillis = 1_766_401_200_000L,
                            steps = 1_500,
                            distanceMeters = 1_125.0,
                            durationMillis = 1_200_000L,
                            averageSpeedMps = 0.94,
                            route = listOf(GeoPoint(45.5, -73.6), GeoPoint(45.5002, -73.6)),
                        ),
                    ),
                trackingReady = true,
                locationGranted = false,
                mapMode = com.orbit.pedometer.data.prefs.MapMode.RADAR,
                onSetMapMode = {},
                onBack = {},
                onStart = {},
                onPause = {},
                onResume = {},
                onStop = {},
                onRequestLocation = {},
            )
        }
        dumpReport()
    }

    @Test
    fun `audit marche active`() {
        val route =
            (0..40).map { index ->
                val angle = index * 0.16
                GeoPoint(
                    latitude = 45.5010 + 0.0018 * kotlin.math.sin(angle),
                    longitude = -73.5680 + 0.0026 * kotlin.math.cos(angle),
                )
            }
        renderScreen("Marche active") {
            WalkScreen(
                snapshot =
                    WalkSnapshot(
                        active = true,
                        startedAtMillis = 1_766_400_000_000L,
                        elapsedMillis = 1_486_000L,
                        steps = 1_842,
                        distanceMeters = 1_381.5,
                        currentSpeedMps = 1.34,
                        averageSpeedMps = 1.12,
                        route = route,
                        usingGps = true,
                    ),
                recentWalks = emptyList(),
                trackingReady = true,
                locationGranted = true,
                mapMode = com.orbit.pedometer.data.prefs.MapMode.RADAR,
                onSetMapMode = {},
                onBack = {},
                onStart = {},
                onPause = {},
                onResume = {},
                onStop = {},
                onRequestLocation = {},
            )
        }
        dumpReport()
    }

    @Test
    fun `audit detail de marche`() {
        renderScreen("Détail de marche") {
            com.orbit.pedometer.ui.screens.WalkDetailScreen(
                record =
                    WalkRecord(
                        id = 7,
                        startedAtMillis = 1_766_400_000_000L,
                        endedAtMillis = 1_766_403_600_000L,
                        steps = 4_820,
                        distanceMeters = 3_615.0,
                        durationMillis = 3_600_000L,
                        averageSpeedMps = 1.0,
                        route =
                            (0..30).map { index ->
                                GeoPoint(45.501 + index * 0.0001, -73.568 - index * 0.00008)
                            },
                    ),
                online = true,
                onBack = {},
            )
        }
        dumpReport()
    }

    @Test
    fun `audit statistiques clair`() {
        renderScreen("Statistiques", dark = false) { StatsScreen(state = sampleState()) }
        dumpReport()
    }

    @Test
    fun `audit historique clair`() {
        renderScreen("Historique", dark = false) { HistoryScreen(state = sampleState()) }
        dumpReport()
    }

    @Test
    fun `audit reussites clair`() {
        renderScreen("Réussites", dark = false) { AchievementsScreen(state = sampleState()) }
        dumpReport()
    }

    @Test
    fun `audit parametres clair`() {
        renderScreen("Paramètres", dark = false) {
            SettingsScreen(
                state = sampleState(),
                onBack = {},
                onSetGoal = {},
                onSetTheme = {},
                onSetNotifications = {},
                onSetStride = {},
                onSetPaused = {},
                onExport = {},
                onDeleteAll = {},
                onResetPreferences = {},
            )
        }
        dumpReport()
    }

    @Test
    fun `audit marche clair`() {
        renderScreen("Marche au repos", dark = false) {
            WalkScreen(
                snapshot = WalkSnapshot(),
                recentWalks = emptyList(),
                trackingReady = true,
                locationGranted = true,
                mapMode = com.orbit.pedometer.data.prefs.MapMode.RADAR,
                onSetMapMode = {},
                onBack = {},
                onStart = {},
                onPause = {},
                onResume = {},
                onStop = {},
                onRequestLocation = {},
            )
        }
        dumpReport()
    }

    @Test
    fun `audit accueil police 1_3`() {
        home(dark = true, fontScale = 1.3f)
        dumpReport()
    }

    @Test
    fun `audit accueil police 2_0`() {
        home(dark = false, fontScale = 2f)
        dumpReport()
    }

    @Test
    fun `audit police 1 virgule 3 sombre statistiques`() {
        stats(dark = true, fontScale = 1.3f)
    }

    @Test
    fun `audit police 1 virgule 3 clair statistiques`() {
        stats(dark = false, fontScale = 1.3f)
    }

    @Test
    fun `audit police 2 sombre historique`() {
        history(dark = true, fontScale = 2.0f)
    }

    @Test
    fun `audit police 2 clair historique`() {
        history(dark = false, fontScale = 2.0f)
    }

    @Test
    fun `audit police 1 virgule 3 sombre réussites`() {
        achievements(dark = true, fontScale = 1.3f)
    }

    @Test
    fun `audit police 1 virgule 3 clair réussites`() {
        achievements(dark = false, fontScale = 1.3f)
    }

    @Test
    fun `audit police 2 sombre paramètres`() {
        settings(dark = true, fontScale = 2.0f)
    }

    @Test
    fun `audit police 2 clair paramètres`() {
        settings(dark = false, fontScale = 2.0f)
    }

    @Test
    fun `audit police 2 bis sombre stats`() {
        stats(dark = true, fontScale = 2.0f)
    }

    @Test
    fun `audit police 2 bis clair stats`() {
        stats(dark = false, fontScale = 2.0f)
    }

    @Test
    fun `audit police 1 virgule 3 bis sombre history`() {
        history(dark = true, fontScale = 1.3f)
    }

    @Test
    fun `audit police 1 virgule 3 bis clair history`() {
        history(dark = false, fontScale = 1.3f)
    }

    @Test
    fun `audit police 2 bis sombre achievements`() {
        achievements(dark = true, fontScale = 2.0f)
    }

    @Test
    fun `audit police 2 bis clair achievements`() {
        achievements(dark = false, fontScale = 2.0f)
    }

    @Test
    fun `audit police 1 virgule 3 bis sombre settings`() {
        settings(dark = true, fontScale = 1.3f)
    }

    @Test
    fun `audit police 1 virgule 3 bis clair settings`() {
        settings(dark = false, fontScale = 1.3f)
    }

    @Test
    fun `audit accueil contraste eleve sombre`() {
        home(dark = true, highContrast = true)
    }

    @Test
    fun `audit accueil contraste eleve clair`() {
        home(dark = false, highContrast = true)
    }
}
