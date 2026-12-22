package com.orbit.pedometer.walk

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.domain.walk.GeoPoint
import com.orbit.pedometer.domain.walk.WalkSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Le brouillon est le seul filet de sécurité si le processus meurt en pleine
 * marche : il doit être relisible, jamais partiel, et ne jamais inventer de
 * données.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WalkDraftStoreTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var store: WalkDraftStore

    @Before
    fun setUp() {
        store = WalkDraftStore(context)
        store.clear()
    }

    private fun snapshot(
        steps: Long = 900,
        distance: Double = 700.0,
        elapsed: Long = 600_000,
        moving: Long = 540_000,
    ) = WalkSnapshot(
        active = true,
        startedAtMillis = 1_700_000_000_000,
        elapsedMillis = elapsed,
        movingMillis = moving,
        steps = steps,
        distanceMeters = distance,
        maxSpeedMps = 2.1,
        averageSpeedMps = 1.4,
        route = emptyList(),
        usingGps = true,
    )

    @Test
    fun `un brouillon complet est relu a l identique`() {
        store.begin()
        store.append(GeoPoint(45.5, -73.6, 8f, 1_000))
        store.append(GeoPoint(45.501, -73.6, 6f, 6_000))
        store.updateStats(snapshot(), 1_700_000_600_000)
        store.close()

        val draft = store.load()
        assertNotNull(draft)
        assertEquals(1_700_000_000_000, draft!!.startedAtMillis)
        assertEquals(900L, draft.steps)
        assertEquals(700.0, draft.distanceMeters, 0.001)
        assertEquals(540_000L, draft.movingMillis)
        assertEquals(2, draft.route.size)
        assertEquals(6f, draft.route.last().accuracyMeters, 0.01f)
        assertTrue(draft.usable)
    }

    @Test
    fun `les totaux sont ecrits atomiquement sans fichier temporaire residuel`() {
        store.begin()
        store.updateStats(snapshot(), 1_700_000_600_000)

        val temp = File(context.filesDir, "walk_draft_stats.txt.tmp")
        assertFalse("Le fichier temporaire doit avoir été renommé", temp.exists())
        assertNotNull(store.load())
    }

    @Test
    fun `les totaux ne sont pas reecrits plus d une fois par intervalle`() {
        store.begin()
        store.updateStats(snapshot(steps = 100), 1_700_000_600_000)
        store.updateStats(snapshot(steps = 200), 1_700_000_601_000)

        assertEquals(100L, store.load()?.steps)
    }

    @Test
    fun `une marche trop courte n est pas recuperee`() {
        store.begin()
        store.updateStats(
            snapshot(steps = 4, distance = 0.2, elapsed = 3_000, moving = 3_000),
            1_000,
        )

        assertNull(store.load())
    }

    @Test
    fun `un fichier de totaux corrompu ne fait pas planter`() {
        store.begin()
        store.updateStats(snapshot(), 1_700_000_600_000)
        store.close()
        File(context.filesDir, "walk_draft_stats.txt").writeText("pas|un|nombre|valide")

        assertNull(store.load())
    }

    @Test
    fun `effacer le brouillon supprime tous les fichiers`() {
        store.begin()
        store.append(GeoPoint(45.5, -73.6, 8f, 1_000))
        store.updateStats(snapshot(), 1_700_000_600_000)
        store.clear()

        assertNull(store.load())
        assertFalse(File(context.filesDir, "walk_draft_route.csv").exists())
        assertFalse(File(context.filesDir, "walk_draft_stats.txt").exists())
    }

    @Test
    fun `une nouvelle session efface les totaux precedents`() {
        store.begin()
        store.updateStats(snapshot(steps = 900), 1_700_000_600_000)
        store.begin()

        assertNull(store.load())
    }

    @Test
    fun `un brouillon valide n est jamais supprime`() {
        store.begin()
        store.append(GeoPoint(45.5, -73.6, 8f, 1_000))
        store.updateStats(snapshot(), 1_700_000_600_000)
        store.close()

        assertFalse("nettoyage ne doit rien supprimer d'utile", store.cleanupOrphans())
        assertNotNull(store.load())
    }

    @Test
    fun `un brouillon illisible est nettoye`() {
        File(context.filesDir, WalkDraftStore.STATS_FILE).writeText("corrompu|sans|champs")
        File(context.filesDir, WalkDraftStore.ROUTE_FILE).writeText("45.5,-73.6,1700000000000\n")

        assertTrue(store.cleanupOrphans())
        assertFalse(File(context.filesDir, WalkDraftStore.STATS_FILE).exists())
        assertFalse(File(context.filesDir, WalkDraftStore.ROUTE_FILE).exists())
        assertNull(store.load())
    }

    @Test
    fun `un fichier temporaire orphelin est supprime`() {
        val tmp = File(context.filesDir, WalkDraftStore.STATS_FILE + ".tmp")
        tmp.writeText("reste d'une écriture interrompue")

        assertTrue(store.cleanupOrphans())
        assertFalse(tmp.exists())
    }
}
