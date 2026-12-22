package com.orbit.pedometer.data.prefs

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.Collections

/** Le curseur de foulée ne doit pas écrire sur disque à chaque pixel parcouru. */
class DebouncedWriterTest {
    private lateinit var scope: CoroutineScope
    private val written = Collections.synchronizedList(mutableListOf<Double>())

    @Before
    fun setUp() {
        scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `les valeurs rapprochees ne produisent qu une ecriture`() =
        runBlocking {
            val writer = DebouncedWriter<Double>(scope, windowMillis = 120L) { written += it }

            (1..20).forEach { writer.submit(it / 100.0) }
            delay(400)

            assertEquals(1, writer.writeCount)
            assertEquals(listOf(0.2), written.toList())
        }

    @Test
    fun `flush ecrit immediatement la valeur en attente`() =
        runBlocking {
            val writer = DebouncedWriter<Double>(scope, windowMillis = 5_000L) { written += it }

            writer.submit(0.72)
            writer.flush()

            assertEquals(listOf(0.72), written.toList())
            assertEquals(1, writer.writeCount)

            writer.flush()
            assertEquals(1, writer.writeCount)
        }

    @Test
    fun `deux salves espacees produisent deux ecritures`() =
        runBlocking {
            val writer = DebouncedWriter<Int>(scope, windowMillis = 80L) { written += it.toDouble() }

            writer.submit(1)
            delay(300)
            writer.submit(2)
            delay(300)

            assertEquals(listOf(1.0, 2.0), written.toList())
            assertEquals(2, writer.writeCount)
        }
}
