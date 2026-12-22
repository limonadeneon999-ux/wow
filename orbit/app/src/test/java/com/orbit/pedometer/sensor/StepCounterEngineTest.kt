package com.orbit.pedometer.sensor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Le moteur est testé sans Android : chaque scénario correspond à un
 * comportement réel du capteur TYPE_STEP_COUNTER.
 */
class StepCounterEngineTest {
    private val engine = StepCounterEngine()
    private val day = LocalDate.of(2026, 12, 22)
    private val bootMarker = 1_700_000_000_000L

    private fun reading(
        value: Float,
        atMillis: Long,
        boot: Long = bootMarker,
    ) = SensorReading(value = value, eventEpochMillis = atMillis, bootMarker = boot)

    private fun freshState() = TrackerState(day = day)

    @Test
    fun `premiere lecture sert uniquement de reference`() {
        val update = engine.onReading(freshState(), reading(12_345f, 1_000L), day)

        assertEquals(0L, update.delta)
        assertEquals(0L, update.state.todaySteps)
        assertEquals(12_345f, update.state.lastSensorValue!!, 0.0001f)
        assertFalse(update.sensorReset)
    }

    @Test
    fun `valeurs identiques repetees ne comptent aucun pas`() {
        val first = engine.onReading(freshState(), reading(500f, 1_000L), day)
        val second = engine.onReading(first.state, reading(500f, 2_000L), day)
        val third = engine.onReading(second.state, reading(500f, 3_000L), day)

        assertEquals(0L, second.delta)
        assertEquals(0L, third.delta)
        assertEquals(0L, third.state.todaySteps)
        assertEquals(IgnoreReason.NO_CHANGE, third.ignored)
    }

    @Test
    fun `valeurs croissantes ajoutent la difference`() {
        val first = engine.onReading(freshState(), reading(1_000f, 1_000L), day)
        val second = engine.onReading(first.state, reading(1_120f, 61_000L), day)

        assertEquals(120L, second.delta)
        assertEquals(120L, second.state.todaySteps)
    }

    @Test
    fun `plusieurs lectures s accumulent sans double comptage`() {
        var state = engine.onReading(freshState(), reading(100f, 1_000L), day).state
        state = engine.onReading(state, reading(150f, 31_000L), day).state
        state = engine.onReading(state, reading(200f, 61_000L), day).state
        val last = engine.onReading(state, reading(200f, 91_000L), day)

        assertEquals(100L, last.state.todaySteps)
        assertEquals(0L, last.delta)
    }

    @Test
    fun `valeur qui diminue est traitee comme un redemarrage du capteur`() {
        val first = engine.onReading(freshState(), reading(8_000f, 1_000L), day)
        val reset = engine.onReading(first.state, reading(40f, 120_000L), day)

        assertTrue(reset.sensorReset)
        assertEquals(40L, reset.delta)
        assertEquals(40L, reset.state.todaySteps)
    }

    @Test
    fun `redemarrage du telephone detecte par la signature de demarrage`() {
        val first = engine.onReading(freshState(), reading(9_000f, 1_000L), day)
        val afterReboot =
            engine.onReading(
                first.state,
                reading(15f, 3_600_000L, boot = bootMarker + 3_000_000L),
                day,
            )

        assertTrue(afterReboot.sensorReset)
        assertEquals(15L, afterReboot.delta)
        assertEquals(15L, afterReboot.state.todaySteps)
    }

    @Test
    fun `changement de journee cloture et conserve la journee precedente`() {
        val first = engine.onReading(freshState(), reading(1_000f, 1_000L), day)
        val second = engine.onReading(first.state, reading(2_500f, 61_000L), day)
        val nextDay = day.plusDays(1)
        val third = engine.onReading(second.state, reading(2_600f, 90_000_000L), nextDay)

        assertEquals(1, third.closedDays.size)
        val closed = third.closedDays.first()
        assertEquals(day, closed.date)
        assertEquals(1_500L, closed.steps)
        assertEquals(nextDay, third.state.day)
        assertEquals(100L, third.state.todaySteps)
        assertEquals(0L, third.state.activeMillis)
    }

    @Test
    fun `une seule journee est cloturee meme si plusieurs jours sont passes`() {
        val first = engine.onReading(freshState(), reading(1_000f, 1_000L), day)
        val second = engine.onReading(first.state, reading(1_400f, 61_000L), day)
        val later = engine.onReading(second.state, reading(1_500f, 61_000L + 3 * 86_400_000L), day.plusDays(3))

        assertEquals(1, later.closedDays.size)
        assertEquals(day, later.closedDays.first().date)
        assertEquals(day.plusDays(3), later.state.day)
    }

    @Test
    fun `les pas accumules pendant une interruption sont recuperes`() {
        val first = engine.onReading(freshState(), reading(5_000f, 1_000L), day)
        val second = engine.onReading(first.state, reading(5_300f, 61_000L), day)
        // Le processus meurt, l'utilisateur marche 4 heures, puis une lecture arrive.
        val third = engine.onReading(second.state, reading(7_800f, 61_000L + 8 * 3_600_000L), day)

        assertEquals(2_500L, third.delta)
        assertEquals(2_800L, third.state.todaySteps)
        assertTrue(third.state.approximateToday)
    }

    @Test
    fun `les statistiques precedentes ne sont jamais ecrasees par le changement de jour`() {
        var state = engine.onReading(freshState(), reading(0f, 1_000L), day).state
        state = engine.onReading(state, reading(900f, 61_000L), day).state
        val dayTwo = day.plusDays(1)
        val rollOne = engine.onReading(state, reading(1_200f, 90_000_000L), dayTwo)
        state = rollOne.state
        val dayThree = dayTwo.plusDays(1)
        val rollTwo = engine.onReading(state, reading(1_600f, 180_000_000L), dayThree)

        assertEquals(1, rollTwo.closedDays.size)
        assertEquals(dayTwo, rollTwo.closedDays.first().date)
        assertEquals(300L, rollTwo.closedDays.first().steps)
        assertEquals(900L, rollOne.closedDays.first().steps)
    }

    @Test
    fun `valeur invalide ignoree`() {
        val first = engine.onReading(freshState(), reading(100f, 1_000L), day)
        val nan = engine.onReading(first.state, reading(Float.NaN, 2_000L), day)
        val negative = engine.onReading(first.state, reading(-5f, 3_000L), day)

        assertEquals(IgnoreReason.INVALID_VALUE, nan.ignored)
        assertEquals(IgnoreReason.INVALID_VALUE, negative.ignored)
        assertEquals(0L, nan.state.todaySteps)
        assertEquals(100f, nan.state.lastSensorValue!!, 0.0001f)
    }

    @Test
    fun `saut aberrant est plafonne et marque comme estime`() {
        val first = engine.onReading(freshState(), reading(1_000f, 1_000L), day)
        val jump = engine.onReading(first.state, reading(9_000_000f, 61_000L), day)

        assertEquals(45_000L, jump.delta)
        assertTrue(jump.approximate)
        assertTrue(jump.state.approximateToday)
    }

    @Test
    fun `une valeur au-dela du double du maximum quotidien est traitee comme un reset`() {
        val first = engine.onReading(freshState(), reading(1_000f, 1_000L), day)
        // 900 000 dépasse 2 × 200 000 : lecture impossible, traitée en remise à zéro.
        val jump = engine.onReading(first.state, reading(900_000f, 61_000L), day)

        assertTrue(jump.approximate)
        assertTrue("le compteur du jour ne peut pas absorber la valeur brute", jump.delta <= 200_000L)
        assertEquals(900_000f, jump.state.lastSensorValue!!, 0.001f)
    }

    @Test
    fun `temps actif calcule sur une cadence de marche normale`() {
        val first = engine.onReading(freshState(), reading(0f, 1_000L), day)
        // 60 pas en 60 secondes = 60 pas/minute.
        val second = engine.onReading(first.state, reading(60f, 61_000L), day)

        assertEquals(60_000L, second.state.activeMillis)
    }

    @Test
    fun `temps actif ignore quand la cadence est trop faible`() {
        val first = engine.onReading(freshState(), reading(0f, 1_000L), day)
        // 3 pas en 100 secondes : ce n'est pas de la marche.
        val second = engine.onReading(first.state, reading(3f, 101_000L), day)

        assertEquals(0L, second.state.activeMillis)
    }

    @Test
    fun `retour en arriere de l horloge ne detruit pas la journee en cours`() {
        val first = engine.onReading(freshState(), reading(0f, 1_000L), day)
        val second = engine.onReading(first.state, reading(50f, 61_000L), day)
        val backwards = engine.onReading(second.state, reading(80f, 120_000L), day.minusDays(1))

        assertTrue(backwards.closedDays.isEmpty())
        assertEquals(day, backwards.state.day)
        assertEquals(80L, backwards.state.todaySteps)
    }

    @Test
    fun `cloture sans lecture conserve la journee`() {
        val first = engine.onReading(freshState(), reading(0f, 1_000L), day)
        val second = engine.onReading(first.state, reading(420f, 61_000L), day)
        val (closed, state) = engine.onDayChange(second.state, day.plusDays(1))

        assertEquals(1, closed.size)
        assertEquals(420L, closed.first().steps)
        assertEquals(0L, state.todaySteps)
        assertNotNull(state.lastSensorValue)
        assertFalse(state.approximateToday)
    }

    @Test
    fun `un redemarrage du capteur marque la journee comme estimee`() {
        val first = engine.onReading(freshState(), reading(8_000f, 1_000L), day)
        val reset = engine.onReading(first.state, reading(40f, 120_000L), day)

        assertTrue(reset.sensorReset)
        assertTrue("La reprise après remise à zéro doit être signalée", reset.approximate)
        assertTrue(reset.state.approximateToday)
    }

    @Test
    fun `un redemarrage du telephone marque la journee comme estimee`() {
        val first = engine.onReading(freshState(), reading(9_000f, 1_000L), day)
        val afterReboot =
            engine.onReading(
                first.state,
                reading(15f, 3_600_000L, boot = bootMarker + 3_000_000L),
                day,
            )

        assertTrue(afterReboot.sensorReset)
        assertTrue(afterReboot.state.approximateToday)
    }

    @Test
    fun `une journee sans incident reste exacte`() {
        val first = engine.onReading(freshState(), reading(1_000f, 1_000L), day)
        val second = engine.onReading(first.state, reading(1_200f, 61_000L), day)

        assertFalse(second.approximate)
        assertFalse(second.state.approximateToday)
    }

    @Test
    fun `un rattrapage massif apres une journee ecoulee est signale comme estime`() {
        val evening = engine.onReading(freshState(), reading(1_000f, 1_000L), day)
        val nextDay = day.plusDays(1)
        val resume =
            engine.onReading(
                evening.state,
                reading(2_500f, 1_000L + 20L * 60L * 60L * 1_000L),
                nextDay,
            )

        assertEquals(1, resume.closedDays.size)
        assertEquals(1_500L, resume.delta)
        assertTrue(resume.approximate)
        assertTrue(resume.state.approximateToday)
    }

    @Test
    fun `une reprise matinale avec quelques pas reste exacte`() {
        val evening = engine.onReading(freshState(), reading(1_000f, 1_000L), day)
        val nextDay = day.plusDays(1)
        val morning =
            engine.onReading(
                evening.state,
                reading(1_040f, 1_000L + 9L * 60L * 60L * 1_000L),
                nextDay,
            )

        assertEquals(40L, morning.delta)
        assertFalse(morning.approximate)
        assertFalse(morning.state.approximateToday)
    }
}
