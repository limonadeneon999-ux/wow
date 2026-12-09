package dev.cellguard.app.net

import dev.cellguard.app.core.model.NetInfo
import dev.cellguard.app.core.model.Transport
import dev.cellguard.app.data.net.NetworkBackend
import dev.cellguard.app.data.net.NetworkEvents
import dev.cellguard.app.data.net.NetworkMonitor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The subscription is what tells the app that the network changed. If a refused
 * registration were swallowed, the interface would keep showing the last known
 * network forever: these tests pin the failure and the recovery.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NetworkMonitorTest {

    private class FakeBackend(
        var interfaces: List<String>? = listOf("rmnet_data0"),
        var info: NetInfo = NetInfo(transport = Transport.CELLULAR, interfaceName = "rmnet_data0"),
        val registrations: MutableList<Boolean> = mutableListOf(),
    ) : NetworkBackend {
        val registered = mutableListOf<NetworkEvents>()
        var registerCalls = 0
        var unregisterCalls = 0
        var throwOnSnapshot = false

        override fun register(events: NetworkEvents): Boolean {
            registerCalls++
            val accepted = registrations.removeFirstOrNull() ?: true
            if (accepted) registered += events
            return accepted
        }

        override fun unregister(events: NetworkEvents) {
            unregisterCalls++
            registered -= events
        }

        override fun snapshot(): NetInfo {
            if (throwOnSnapshot) throw IllegalStateException("system service died")
            return info
        }

        override fun cellularInterfaces(): List<String>? = interfaces
    }

    @Test
    fun `a refused registration is reported, not swallowed`() = runTest {
        val backend = FakeBackend(registrations = mutableListOf(false))
        val emitted = NetworkMonitor(backend).observe().take(1).toList()
        assertEquals(1, emitted.size)
        assertTrue("subscription failure must be visible", emitted.single().subscriptionFailed)
    }

    @Test
    fun `a refused registration is retried and recovery emits a fresh snapshot`() = runTest {
        val backend = FakeBackend(registrations = mutableListOf(false, true))
        val emitted = NetworkMonitor(backend).observe().take(2).toList()
        assertEquals(2, emitted.size)
        assertTrue(emitted[0].subscriptionFailed)
        assertFalse(emitted[1].subscriptionFailed)
        assertEquals(Transport.CELLULAR, emitted[1].transport)
        assertEquals("the registration must be attempted again", 2, backend.registerCalls)
    }

    @Test
    fun `cancelling the collector unregisters the callback`() = runTest {
        val backend = FakeBackend()
        val emitted = NetworkMonitor(backend).observe().take(1).toList()
        advanceUntilIdle()
        assertEquals(1, emitted.size)
        assertEquals(1, backend.unregisterCalls)
        assertTrue(backend.registered.isEmpty())
    }

    @Test
    fun `network events reach the collector`() = runTest {
        val backend = FakeBackend()
        val monitor = NetworkMonitor(backend)
        val received = mutableListOf<NetInfo>()
        val job = launch {
            monitor.observe().take(2).collect { received += it }
        }
        advanceUntilIdle()
        backend.info = NetInfo(transport = Transport.WIFI, interfaceName = "wlan0")
        backend.registered.single().onChanged()
        advanceUntilIdle()
        job.join()
        assertEquals(2, received.size)
        assertEquals(Transport.WIFI, received[1].transport)
    }

    @Test
    fun `an unreadable snapshot is unknown, never absent`() = runTest {
        val backend = FakeBackend().apply { throwOnSnapshot = true }
        val monitor = NetworkMonitor(backend)
        assertTrue(monitor.snapshot().readFailed)
    }

    @Test
    fun `an unreadable interface list stays null`() {
        val backend = FakeBackend(interfaces = null)
        assertNull(NetworkMonitor(backend).cellularInterfaces())
    }
}
