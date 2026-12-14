package dev.cellguard.app.engine

import dev.cellguard.app.core.model.NetInfo
import dev.cellguard.app.core.model.Transport
import dev.cellguard.app.data.net.NetworkEventPipeline
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A burst of network events must invalidate every one of them, while the slow
 * verification only ever looks at the newest network.
 *
 * The pipeline is exercised on real dispatchers: the property under test is about
 * what happens while a coroutine is suspended in a root command, which virtual
 * time cannot reproduce faithfully.
 *
 * An invalidation that fails is a proof that survives when it should not: the
 * event must not reach the verifier, the failure must be reported, and the
 * pipeline must keep running so the next event can try again.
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
    fun `an invalidation failure is reported and the event is never verified`() = runBlocking {
        val channel = Channel<NetInfo>(Channel.UNLIMITED)
        val verified = Collections.synchronizedList(mutableListOf<NetInfo>())
        val failures = Collections.synchronizedList(mutableListOf<NetInfo>())

        val pipeline = NetworkEventPipeline(
            invalidate = { if (it === cell) error("boom") },
            verify = { verified += it },
            onInvalidationFailed = { info, _ -> failures += info },
        )
        val job = launch(Dispatchers.Default) { pipeline.collect(channel.receiveAsFlow()) }

        channel.send(wifi)
        awaitUntil { verified.size == 1 }
        channel.send(cell)
        awaitUntil { failures.size == 1 }

        // The event whose invalidation failed must not be handed to the verifier:
        // a verification would publish a state the surviving proof never allowed.
        assertEquals(listOf(cell), failures)
        assertFalse("a failed invalidation must not be verified", verified.contains(cell))
        job.cancel()
    }

    @Test
    fun `the pipeline keeps working after an invalidation failure`() = runBlocking {
        val channel = Channel<NetInfo>(Channel.UNLIMITED)
        val verified = Collections.synchronizedList(mutableListOf<NetInfo>())
        val failures = AtomicInteger()

        val pipeline = NetworkEventPipeline(
            invalidate = { if (it === cell) error("boom") },
            verify = { verified += it },
            onInvalidationFailed = { _, _ -> failures.incrementAndGet() },
        )
        val job = launch(Dispatchers.Default) { pipeline.collect(channel.receiveAsFlow()) }

        channel.send(cell)
        awaitUntil { failures.get() == 1 }
        channel.send(wifi2)
        awaitUntil { verified.size == 1 }

        assertEquals(listOf(wifi2), verified)
        assertTrue("the pipeline must survive a failed invalidation", job.isActive)
        job.cancel()
    }

    @Test
    fun `a cancelled pipeline stops without reporting a failure`() = runBlocking {
        val channel = Channel<NetInfo>(Channel.UNLIMITED)
        val failures = AtomicInteger()

        val pipeline = NetworkEventPipeline(
            invalidate = { delay(30_000) },
            verify = {},
            onInvalidationFailed = { _, _ -> failures.incrementAndGet() },
        )
        val job = launch(Dispatchers.Default) { pipeline.collect(channel.receiveAsFlow()) }
        channel.send(cell)
        delay(100) // the invalidation is now suspended
        job.cancel()

        withTimeout(5_000) { job.join() }

        assertTrue("a cancelled pipeline must end", job.isCancelled)
        assertEquals("a teardown is not an invalidation failure", 0, failures.get())
    }

    @Test
    fun `a cancellation raised by the invalidation itself is a failure`() = runBlocking {
        val channel = Channel<NetInfo>(Channel.UNLIMITED)
        val verified = Collections.synchronizedList(mutableListOf<NetInfo>())
        val failures = AtomicInteger()

        // A nested timeout inside the invalidation cancels it without cancelling
        // the pipeline: the proof was not withdrawn, so the event must not be
        // verified and the failure must be reported.
        val pipeline = NetworkEventPipeline(
            invalidate = { throw CancellationException("nested timeout") },
            verify = { verified += it },
            onInvalidationFailed = { _, _ -> failures.incrementAndGet() },
        )
        val job = launch(Dispatchers.Default) { pipeline.collect(channel.receiveAsFlow()) }

        channel.send(cell)
        awaitUntil { failures.get() == 1 }

        assertTrue("the pipeline must survive", job.isActive)
        assertFalse("the event must not be verified", verified.contains(cell))
        job.cancel()
    }

    @Test
    fun `a failing verification does not end the subscription`() = runBlocking {
        val channel = Channel<NetInfo>(Channel.UNLIMITED)
        val verified = Collections.synchronizedList(mutableListOf<NetInfo>())
        val failures = AtomicInteger()

        val pipeline = NetworkEventPipeline(
            invalidate = {},
            verify = {
                if (it === wifi) error("root failed")
                verified += it
            },
            onVerificationFailed = { _, _ -> failures.incrementAndGet() },
        )
        val job = launch(Dispatchers.Default) { pipeline.collect(channel.receiveAsFlow()) }

        channel.send(wifi)
        awaitUntil { failures.get() == 1 }
        channel.send(cell)
        awaitUntil { verified.size == 1 }

        assertEquals(listOf(cell), verified)
        assertTrue("a failed verification must not end the subscription", job.isActive)
        job.cancel()
    }
}
