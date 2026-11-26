package com.example.japatracker.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class JapaCalculatorTest {

    @Test
    fun `calculateRepetitions matches all specification examples`() {
        assertEquals(40, JapaCalculator.calculateRepetitions(60))
        assertEquals(80, JapaCalculator.calculateRepetitions(120))
        assertEquals(100, JapaCalculator.calculateRepetitions(150))
        assertEquals(120, JapaCalculator.calculateRepetitions(180))
        assertEquals(200, JapaCalculator.calculateRepetitions(300))
        assertEquals(280, JapaCalculator.calculateRepetitions(420))
        assertEquals(400, JapaCalculator.calculateRepetitions(600))
    }

    @Test
    fun `calculateRepetitions rounds to nearest whole repetition and guards non-positive`() {
        assertEquals(0, JapaCalculator.calculateRepetitions(0))
        assertEquals(0, JapaCalculator.calculateRepetitions(-10))
        // 10s -> (10 / 150) * 100 = 6.666 -> 7
        assertEquals(7, JapaCalculator.calculateRepetitions(10))
        // 20s -> (20 / 150) * 100 = 13.333 -> 13
        assertEquals(13, JapaCalculator.calculateRepetitions(20))
    }

    @Test
    fun `formatSeconds and formatMillis format correctly`() {
        assertEquals("02:30", JapaCalculator.formatSeconds(150))
        assertEquals("00:00", JapaCalculator.formatMillis(0L))
        assertEquals("02:30", JapaCalculator.formatMillis(150_000L))
        assertEquals("02:30", JapaCalculator.formatMillis(149_200L))
    }
}
