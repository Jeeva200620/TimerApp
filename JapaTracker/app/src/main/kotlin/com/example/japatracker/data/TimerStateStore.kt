package com.example.japatracker.data

import android.content.Context
import com.example.japatracker.domain.JapaCalculator

interface TimerStateStore {
    fun load(): TimerState
    fun save(state: TimerState)
}

class SharedPreferencesTimerStateStore(context: Context) : TimerStateStore {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun load(): TimerState {
        val statusName = prefs.getString(KEY_STATUS, TimerStatus.IDLE.name) ?: TimerStatus.IDLE.name
        val status = runCatching { TimerStatus.valueOf(statusName) }.getOrDefault(TimerStatus.IDLE)
        val durationSec = prefs.getInt(KEY_DURATION_SEC, JapaCalculator.DEFAULT_DURATION_SECONDS)
            .coerceIn(JapaCalculator.MIN_DURATION_SECONDS, JapaCalculator.MAX_DURATION_SECONDS)
        val remainingMs = prefs.getLong(KEY_REMAINING_MS, durationSec * 1000L).coerceAtLeast(0L)
        val targetEndWallMs = prefs.getLong(KEY_TARGET_END_WALL_MS, 0L)
        val activeSessionId = prefs.getString(KEY_ACTIVE_SESSION_ID, "") ?: ""
        val soundEnabled = prefs.getBoolean(KEY_SOUND_ENABLED, true)

        return TimerState(
            status = status,
            selectedDurationSec = durationSec,
            remainingMs = remainingMs,
            targetEndWallMs = targetEndWallMs,
            activeSessionId = activeSessionId,
            soundEnabled = soundEnabled
        )
    }

    override fun save(state: TimerState) {
        // Synchronous commit ensures state survives immediate process kill or device reboot.
        prefs.edit()
            .putString(KEY_STATUS, state.status.name)
            .putInt(KEY_DURATION_SEC, state.selectedDurationSec)
            .putLong(KEY_REMAINING_MS, state.remainingMs)
            .putLong(KEY_TARGET_END_WALL_MS, state.targetEndWallMs)
            .putString(KEY_ACTIVE_SESSION_ID, state.activeSessionId)
            .putBoolean(KEY_SOUND_ENABLED, state.soundEnabled)
            .commit()
    }

    companion object {
        private const val PREFS_NAME = "japa_timer_state"
        private const val KEY_STATUS = "status"
        private const val KEY_DURATION_SEC = "selected_duration_sec"
        private const val KEY_REMAINING_MS = "remaining_ms"
        private const val KEY_TARGET_END_WALL_MS = "target_end_wall_ms"
        private const val KEY_ACTIVE_SESSION_ID = "active_session_id"
        private const val KEY_SOUND_ENABLED = "sound_enabled"
    }
}
