package dev.cellguard.app.core

import dev.cellguard.app.core.model.AppEntry
import dev.cellguard.app.core.util.AppFilter
import dev.cellguard.app.core.util.AppQuery
import dev.cellguard.app.core.util.AppScope
import dev.cellguard.app.core.util.AppSort
import org.junit.Assert.assertEquals
import org.junit.Test

class AppQueryTest {

    private fun app(
        pkg: String,
        label: String,
        system: Boolean = false,
        launcher: Boolean = true,
        uid: Int = 10000,
    ) = AppEntry(
        packageName = pkg,
        label = label,
        uid = uid,
        isSystem = system,
        isEnabled = true,
        hasLauncher = launcher,
        versionName = "1.0",
        targetSdk = 34,
        lastUpdateTime = 0,
        sharedUid = false,
    )

    private val apps = listOf(
        app("com.youtube", "YouTube"),
        app("com.whatsapp", "WhatsApp"),
        app("com.android.settings", "Settings", system = true),
        app("com.android.providers.media", "Media Storage", system = true, launcher = false),
        app("com.spotify", "Spotify"),
    )
    private val blocked = setOf("com.youtube", "com.android.providers.media")

    private fun query(
        needle: String = "",
        filter: AppFilter = AppFilter.ALL,
        scope: AppScope = AppScope.ALL,
        sort: AppSort = AppSort.NAME,
        hide: Boolean = false,
    ) = AppQuery.apply(apps, blocked, needle, filter, scope, sort, hide)

    @Test
    fun `sorts alphabetically by label`() {
        assertEquals(
            listOf("Media Storage", "Settings", "Spotify", "WhatsApp", "YouTube"),
            query().map { it.label },
        )
    }

    @Test
    fun `filters by label and package name`() {
        assertEquals(listOf("YouTube"), query(needle = "you").map { it.label })
        assertEquals(listOf("WhatsApp"), query(needle = "com.whats").map { it.label })
        assertEquals(5, query(needle = "   ").size)
    }

    @Test
    fun `filters blocked and allowed`() {
        assertEquals(
            listOf("com.android.providers.media", "com.youtube"),
            query(filter = AppFilter.BLOCKED).map { it.packageName }.sorted(),
        )
        assertEquals(3, query(filter = AppFilter.ALLOWED).size)
    }

    @Test
    fun `scope limits system and user apps`() {
        assertEquals(2, query(scope = AppScope.SYSTEM).size)
        assertEquals(3, query(scope = AppScope.USER).size)
    }

    @Test
    fun `hidden system components are excluded`() {
        assertEquals(4, query(hide = true).size)
        assertEquals(1, query(scope = AppScope.SYSTEM, hide = true).size)
    }

    @Test
    fun `blocked first and allowed first sorting`() {
        val blockedFirst = query(sort = AppSort.BLOCKED_FIRST).map { it.packageName }
        assertEquals("com.android.providers.media", blockedFirst[0])
        assertEquals("com.youtube", blockedFirst[1])
        val allowedFirst = query(sort = AppSort.ALLOWED_FIRST).map { it.packageName }
        assertEquals("com.android.settings", allowedFirst[0])
        assertEquals("com.spotify", allowedFirst[1])
        assertEquals("com.youtube", allowedFirst.last())
    }

    @Test
    fun `combined filters`() {
        val result = query(needle = "o", filter = AppFilter.BLOCKED, scope = AppScope.USER, sort = AppSort.NAME)
        assertEquals(listOf("YouTube"), result.map { it.label })
    }
}
