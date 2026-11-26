package com.example.japatracker.domain

import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Single source of truth for dynamic Japa repetition calculations and formatting.
 * Baseline: 150 seconds (2 min 30 sec) = 100 repetitions (40 repetitions/minute).
 */
object JapaCalculator {
    const val LIFETIME_TARGET = 600_000L
    const val DEFAULT_DURATION_SECONDS = 150
    const val MIN_DURATION_SECONDS = 10
    const val MAX_DURATION_SECONDS = 3600
    private const val BASELINE_SECONDS = 150.0
    private const val BASELINE_REPS = 100.0

    fun calculateRepetitions(durationSeconds: Int): Int {
        if (durationSeconds <= 0) return 0
        return ((durationSeconds / BASELINE_SECONDS) * BASELINE_REPS).roundToInt()
    }

    fun formatSeconds(totalSeconds: Int): String {
        val clamped = totalSeconds.coerceAtLeast(0)
        val hours = clamped / 3600
        val minutes = (clamped % 3600) / 60
        val seconds = clamped % 60
        return if (hours > 0) {
            String.format("%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format("%02d:%02d", minutes, seconds)
        }
    }

    fun formatMillis(millis: Long): String {
        val seconds = ceil(millis.coerceAtLeast(0L) / 1000.0).toInt()
        return formatSeconds(seconds)
    }

    fun formatNumber(value: Long): String {
        return String.format("%,d", value)
    }
}
