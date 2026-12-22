package com.orbit.pedometer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChartMathTest {

    @Test
    fun `la moyenne mobile garde la longueur de la serie`() {
        val values = listOf(0L, 10L, 20L, 30L, 40L)
        val average = ChartMath.movingAverage(values, window = 3)

        assertEquals(values.size, average.size)
        assertEquals(5.0, average[0], 0.001)
        assertEquals(10.0, average[1], 0.001)
        assertEquals(20.0, average[2], 0.001)
        assertEquals(30.0, average[3], 0.001)
        assertEquals(35.0, average[4], 0.001)
    }

    @Test
    fun `une serie vide ou une fenetre absurde ne plante pas`() {
        assertEquals(emptyList<Double>(), ChartMath.movingAverage(emptyList(), window = 3))
        assertEquals(listOf(7.0), ChartMath.movingAverage(listOf(7L), window = 0))
        assertEquals(2, ChartMath.movingAverage(listOf(1L, 3L), window = 99).size)
    }

    @Test
    fun `le record pointe le premier maximum`() {
        assertEquals(1, ChartMath.recordIndex(listOf(100L, 500L, 500L, 10L)))
        assertNull(ChartMath.recordIndex(listOf(0L, 0L, 0L)))
        assertNull(ChartMath.recordIndex(emptyList()))
    }

    @Test
    fun `la ligne d objectif reste dans le cadre`() {
        assertEquals(0.5f, ChartMath.goalFraction(goal = 5_000, maxValue = 10_000L)!!, 0.001f)
        assertEquals(1f, ChartMath.goalFraction(goal = 20_000, maxValue = 10_000L)!!, 0.001f)
        assertNull(ChartMath.goalFraction(goal = 0, maxValue = 10_000L))
        assertNull(ChartMath.goalFraction(goal = 5_000, maxValue = 0L))
    }

    @Test
    fun `l echelle inclut toujours l objectif et jamais zero`() {
        assertEquals(10_000L, ChartMath.axisMax(listOf(1_000L, 2_000L), goal = 10_000))
        assertEquals(12_000L, ChartMath.axisMax(listOf(1_000L, 12_000L), goal = 10_000))
        assertEquals(1L, ChartMath.axisMax(emptyList(), goal = 0))
    }
}
