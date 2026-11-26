package com.example.japatracker.data

import com.example.japatracker.domain.JapaCalculator

enum class TimerStatus {
    IDLE,
    RUNNING,
    PAUSED
}

data class SessionRecord(
    val sessionId: String,
    val completedAtEpochMs: Long,
    val localDate: String,
    val durationSeconds: Int,
    val repetitions: Int
)

data class TimerState(
    val status: TimerStatus = TimerStatus.IDLE,
    val selectedDurationSec: Int = JapaCalculator.DEFAULT_DURATION_SECONDS,
    val remainingMs: Long = JapaCalculator.DEFAULT_DURATION_SECONDS * 1000L,
    val targetEndWallMs: Long = 0L,
    val activeSessionId: String = "",
    val soundEnabled: Boolean = true
) {
    val estimatedRepetitions: Int
        get() = JapaCalculator.calculateRepetitions(selectedDurationSec)
}

data class JapaSnapshot(
    val timerState: TimerState = TimerState(),
    val totalRepetitions: Long = 0L,
    val todayRepetitions: Long = 0L,
    val todaySessionCount: Int = 0,
    val recentSessions: List<SessionRecord> = emptyList(),
    val lastCompletedReps: Int? = null
)
