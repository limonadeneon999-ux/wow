package com.orbit.pedometer.sensor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Scénarios que la vie réelle finit toujours par produire : une horloge que le
 * réseau corrige, un téléphone allumé depuis des semaines, un capteur qui
 * s'emballe. Aucun ne doit inventer de pas.
 */
class StepCounterEngineSafetyTest {
    private val engine = StepCounterEngine()
    private val day = LocalDate.of(2026, 12, 23)
    private val bootMarker = 1_700_000_000_000L

    private fun state() = TrackerState(day = day)

    private fun reading(
        value: Float,
        atMillis: Long,
        boot: Long = bootMarker,
    ) = SensorReading(value = value, eventEpochMillis = atMillis, bootMarker = boot)

    @Test
    fun `un ajustement de l heure systeme ne cree pas de faux pas`() {
        val first = engine.onReading(state(), reading(5_000f, 1_000L), day)

        // Le réseau recale l'horloge de cinq minutes : la signature de démarrage
        // bouge, mais le capteur n'a compté qu'un seul pas.
        val adjusted =
            engine.onReading(
                first.state,
                reading(5_001f, 61_000L, boot = bootMarker - 300_000L),
                day,
            )

        assertEquals(1L, adjusted.delta)
        assertEquals(1L, adjusted.state.todaySteps)
        assertFalse("Une dérive d'horloge n'est pas un redémarrage", adjusted.sensorReset)
    }

    @Test
    fun `un telephone allume depuis des semaines continue de compter juste`() {
        var state = state()

        // 40 jours à 10 000 pas : le compteur cumulé dépasse 400 000.
        var value = 420_000f
        state = engine.onReading(state, reading(value, 1_000L), day).state
        for (minute in 1..10) {
            value += 80f
            state = engine.onReading(state, reading(value, 1_000L + minute * 60_000L), day).state
        }

        assertEquals("800 pas réels, ni plus ni moins", 800L, state.todaySteps)
        assertFalse(state.approximateToday)
    }

    @Test
    fun `une valeur cumulee enorme mais croissante n est pas traitee comme une remise a zero`() {
        val first = engine.onReading(state(), reading(900_000f, 1_000L), day)
        val second = engine.onReading(first.state, reading(900_120f, 61_000L), day)

        assertFalse(second.sensorReset)
        assertEquals(120L, second.delta)
    }

    @Test
    fun `le total du jour ne depasse jamais le plafond humain`() {
        var state = state()
        var value = 0f

        repeat(12) { index ->
            value += 45_000f
            state =
                engine
                    .onReading(state, reading(value, 1_000L + index * 120_000L), day)
                    .state
        }

        assertTrue(
            "total = ${state.todaySteps}",
            state.todaySteps <= StepCounterEngine.MAX_STEPS_PER_DAY,
        )
        assertTrue("Un total plafonné doit être signalé comme estimé", state.approximateToday)
    }

    @Test
    fun `une lecture non finie est ignoree sans toucher au compteur`() {
        val first = engine.onReading(state(), reading(1_000f, 1_000L), day)
        val bad = engine.onReading(first.state, reading(Float.NaN, 61_000L), day)

        assertEquals(0L, bad.delta)
        assertEquals(IgnoreReason.INVALID_VALUE, bad.ignored)
        assertEquals(0L, bad.state.todaySteps)
        assertEquals(1_000f, bad.state.lastSensorValue!!)
    }

    @Test
    fun `une valeur negative est ignoree`() {
        val first = engine.onReading(state(), reading(1_000f, 1_000L), day)
        val bad = engine.onReading(first.state, reading(-5f, 61_000L), day)

        assertEquals(IgnoreReason.INVALID_VALUE, bad.ignored)
        assertEquals(0L, bad.state.todaySteps)
    }
}
