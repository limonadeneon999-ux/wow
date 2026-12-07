package dev.cellguard.app.core

import dev.cellguard.app.core.util.CriticalApps
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CriticalAppsTest {

    private val own = "dev.cellguard.app"

    @Test
    fun `telephony and system ui are protected`() {
        assertTrue(CriticalApps.isProtected("android", own))
        assertTrue(CriticalApps.isProtected("com.android.phone", own))
        assertTrue(CriticalApps.isProtected("com.android.systemui", own))
        assertTrue(CriticalApps.isProtected("com.android.providers.telephony", own))
        assertTrue(CriticalApps.isProtected("com.android.networkstack.tethering", own))
        assertTrue(CriticalApps.isProtected("com.android.ims.rcsservice", own))
    }

    @Test
    fun `the app itself cannot be blocked`() {
        assertTrue(CriticalApps.isProtected(own, own))
    }

    @Test
    fun `regular applications stay configurable`() {
        assertFalse(CriticalApps.isProtected("com.google.android.youtube", own))
        assertFalse(CriticalApps.isProtected("com.whatsapp", own))
        assertFalse(CriticalApps.isProtected("com.spotify.music", own))
    }

    @Test
    fun `google services are sensitive but not protected`() {
        assertTrue(CriticalApps.isSensitive("com.google.android.gms"))
        assertFalse(CriticalApps.isProtected("com.google.android.gms", own))
    }
}
