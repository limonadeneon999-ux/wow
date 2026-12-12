package dev.cellguard.app.engine

import dev.cellguard.app.core.model.NetInfo
import dev.cellguard.app.core.model.Transport
import dev.cellguard.app.data.net.NetworkEventPipeline
import java.util.Collections
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A burst of network events must invalidate every one of them, while the slow
 * verification only ever looks at the newest network.
 *
 * The pipeline is exercised on real dispatchers: the property under test is about
 * what happens while a coroutine is suspended in a root command, which virtual
 * time cannot reproduce faithfully.
 */
class NetworkEventPipelineTest {

    private fun net(transport: Transport, iface: String) =
        NetInfo(transport = transport, interfaceName = iface)

    private val wifi = net(Transport.WIFI, "wlan0")
    private val cell = net(Transport.CELLULAR, "rmnet_data0")
    private val wifi2 = net(Transport.WIFI, "wlan1")

    private suspend fun awaitUntil(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) delay(10)
        }
    }

    @Test
    fun `every event invalidates, even while a verification is in flight`() = runBlocking {
        val channel = Channel<NetInfo>(Channel.UNLIMITED)
        val invalidated = Collections.synchronizedList(mutableListOf<NetInfo>())
        val verified = Collections.synchronizedList(mutableListOf<NetInfo>())
        val gate = CompletableDeferred<Unit>()

        val pipeline = NetworkEventPipeline(
            invalidate = { invalidated += it },
            verify = {
                verified += it
                gate.await()
            },
        )
        val job = launch(Dispatchers.Default) { pipeline.collect(channel.receiveAsFlow()) }

        channel.send(wifi)
        awaitUntil { verified.size == 1 }
        // The first verification is blocked, as if a root command were running.
        channel.send(cell)
        channel.send(wifi2)
        awaitUntil { invalidated.size == 3 }

        assertEquals(listOf(wifi, cell, wifi2), invalidated)
        // The two events that arrived during the slow verification are not
        // dropped: the newest one is verified next, the intermediate one is not
        // replayed as a separate root command.
        assertEquals(listOf(wifi), verified)

        gate.complete(Unit)
        awaitUntil { verified.size == 2 }
        assertEquals(wifi2, verified[1])
        job.cancel()
    }

    @Test
    fun `a single event is invalidated before it is verified`() = runBlocking {
        val channel = Channel<NetInfo>(Channel.UNLIMITED)
        val order = Collections.synchronizedList(mutableListOf<String>())

        val pipeline = NetworkEventPipeline(
            invalidate = { order += "invalidate" },
            verify = { order += "verify" },
        )
        val job = launch(Dispatchers.Default) { pipeline.collect(channel.receiveAsFlow()) }

        channel.send(cell)
        awaitUntil { order.size == 2 }

        assertEquals(listOf("invalidate", "verify"), order)
        job.cancel()
    }

    @Test
    fun `an invalidation that throws does not stop the pipeline`() = runBlocking {
        val channel = Channel<NetInfo>(Channel.UNLIMITED)
        val verified = Collections.synchronizedList(mutableListOf<NetInfo>())

        val pipeline = NetworkEventPipeline(
            invalidate = { if (it === cell) error("boom") },
            verify = { verified += it },
        )
        val job = launch(Dispatchers.Default) {
            runCatching { pipeline.collect(channel.receiveAsFlow()) }
        }

        channel.send(wifi)
        awaitUntil { verified.size == 1 }
        assertTrue(verified.contains(wifi))
        job.cancel()
    }
}
