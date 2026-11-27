package com.example.japatracker.service

import android.content.Context
import com.example.japatracker.data.JapaDatabaseHelper
import com.example.japatracker.data.JapaSnapshot
import com.example.japatracker.data.SessionRecord
import com.example.japatracker.data.SessionRepository
import com.example.japatracker.data.SharedPreferencesTimerStateStore
import com.example.japatracker.data.TimerState
import com.example.japatracker.data.TimerStateStore
import com.example.japatracker.data.TimerStatus
import com.example.japatracker.domain.JapaCalculator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

interface TimerPlatformHooks {
    fun onTimerStartedOrResumed(targetEndWallMs: Long)
    fun onTimerStoppedOrPaused()
    fun onSessionCompleted(repetitionsAdded: Int, soundEnabled: Boolean)
    fun onStateUpdated()
}

class TimerCoordinator(
    private val repository: SessionRepository,
    private val stateStore: TimerStateStore,
    private val hooks: TimerPlatformHooks,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val todayProvider: () -> String = { LocalDate.now().toString() }
) {
    private val lock = Any()
    private val _snapshot = MutableStateFlow(buildSnapshot(stateStore.load(), null))
    val snapshot: StateFlow<JapaSnapshot> = _snapshot.asStateFlow()

    fun currentState(): TimerState = synchronized(lock) { stateStore.load() }

    fun refreshSnapshot() {
        synchronized(lock) {
            val state = stateStore.load()
            _snapshot.value = buildSnapshot(state, _snapshot.value.lastCompletedReps)
        }
    }

    fun getRemainingMs(nowWallMs: Long = clockMs()): Long {
        synchronized(lock) {
            val state = stateStore.load()
            return when (state.status) {
                TimerStatus.IDLE -> state.selectedDurationSec * 1000L
                TimerStatus.PAUSED -> state.remainingMs.coerceAtLeast(0L)
                TimerStatus.RUNNING -> (state.targetEndWallMs - nowWallMs).coerceAtLeast(0L)
            }
        }
    }

    fun setDuration(durationSeconds: Int) {
        val clamped = durationSeconds.coerceIn(
            JapaCalculator.MIN_DURATION_SECONDS,
            JapaCalculator.MAX_DURATION_SECONDS
        )
        synchronized(lock) {
            val current = stateStore.load()
            if (current.status != TimerStatus.IDLE) return
            val updated = current.copy(
                selectedDurationSec = clamped,
                remainingMs = clamped * 1000L,
                targetEndWallMs = 0L,
                activeSessionId = ""
            )
            stateStore.save(updated)
            _snapshot.value = buildSnapshot(updated, null)
            hooks.onStateUpdated()
        }
    }

    fun setSoundEnabled(enabled: Boolean) {
        synchronized(lock) {
            val current = stateStore.load()
            val updated = current.copy(soundEnabled = enabled)
            stateStore.save(updated)
            _snapshot.value = buildSnapshot(updated, _snapshot.value.lastCompletedReps)
            hooks.onStateUpdated()
        }
    }

    fun toggleStartPauseResume() {
        synchronized(lock) {
            when (stateStore.load().status) {
                TimerStatus.IDLE -> startLocked()
                TimerStatus.RUNNING -> pauseLocked()
                TimerStatus.PAUSED -> resumeLocked()
            }
        }
    }

    fun start() {
        synchronized(lock) { startLocked() }
    }

    fun pause() {
        synchronized(lock) { pauseLocked() }
    }

    fun resume() {
        synchronized(lock) { resumeLocked() }
    }

    fun reset() {
        synchronized(lock) {
            val current = stateStore.load()
            val updated = current.copy(
                status = TimerStatus.IDLE,
                remainingMs = current.selectedDurationSec * 1000L,
                targetEndWallMs = 0L,
                activeSessionId = ""
            )
            stateStore.save(updated)
            hooks.onTimerStoppedOrPaused()
            _snapshot.value = buildSnapshot(updated, null)
            hooks.onStateUpdated()
        }
    }

    /**
     * Atomically completes the running session if its target end time has been reached.
     * Uses a per-run UUID [TimerState.activeSessionId] + DB primary-key conflict ignore
     * so duplicate completions cannot credit repetitions twice.
     */
    fun completeIfDue(nowWallMs: Long = clockMs()): Int? {
        var addedReps: Int? = null
        var soundEnabled = true
        synchronized(lock) {
            val current = stateStore.load()
            if (current.status != TimerStatus.RUNNING || current.activeSessionId.isBlank()) {
                return null
            }
            if (nowWallMs < current.targetEndWallMs) {
                return null
            }

            val reps = JapaCalculator.calculateRepetitions(current.selectedDurationSec)
            val completedAt = current.targetEndWallMs.coerceAtLeast(0L).let {
                if (it > 0L) it else nowWallMs
            }
            val dateStr = Instant.ofEpochMilli(completedAt)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .toString()

            val record = SessionRecord(
                sessionId = current.activeSessionId,
                completedAtEpochMs = completedAt,
                localDate = dateStr,
                durationSeconds = current.selectedDurationSec,
                repetitions = reps
            )

            // Transition state to IDLE before releasing lock to prevent re-entry.
            val nextState = current.copy(
                status = TimerStatus.IDLE,
                remainingMs = current.selectedDurationSec * 1000L,
                targetEndWallMs = 0L,
                activeSessionId = ""
            )
            stateStore.save(nextState)

            val inserted = repository.insertSessionIgnoreDuplicate(record)
            if (inserted) {
                addedReps = reps
                soundEnabled = current.soundEnabled
            }
            hooks.onTimerStoppedOrPaused()
            _snapshot.value = buildSnapshot(nextState, addedReps)
            hooks.onStateUpdated()
        }
        addedReps?.let { hooks.onSessionCompleted(it, soundEnabled) }
        return addedReps
    }

    fun clearCompletionBanner() {
        synchronized(lock) {
            _snapshot.value = _snapshot.value.copy(lastCompletedReps = null)
        }
    }

    fun getAllSessions(): List<SessionRecord> = synchronized(lock) {
        repository.getAllSessions()
    }

    fun importSessions(records: List<SessionRecord>): Int {
        var importedCount = 0
        synchronized(lock) {
            for (record in records) {
                if (repository.insertSessionIgnoreDuplicate(record)) {
                    importedCount++
                }
            }
            if (importedCount > 0) {
                _snapshot.value = buildSnapshot(stateStore.load(), _snapshot.value.lastCompletedReps)
                hooks.onStateUpdated()
            }
        }
        return importedCount
    }

    private fun startLocked() {
        val current = stateStore.load()
        if (current.status == TimerStatus.RUNNING) return
        val now = clockMs()
        val durationMs = current.selectedDurationSec * 1000L
        val targetEnd = now + durationMs
        val updated = current.copy(
            status = TimerStatus.RUNNING,
            remainingMs = durationMs,
            targetEndWallMs = targetEnd,
            activeSessionId = UUID.randomUUID().toString()
        )
        stateStore.save(updated)
        hooks.onTimerStartedOrResumed(targetEnd)
        _snapshot.value = buildSnapshot(updated, null)
        hooks.onStateUpdated()
    }

    private fun pauseLocked() {
        val current = stateStore.load()
        if (current.status != TimerStatus.RUNNING) return
        val now = clockMs()
        val remaining = (current.targetEndWallMs - now).coerceAtLeast(0L)
        if (remaining == 0L) {
            // Timer already reached zero; complete instead of pausing at 00:00.
            return
        }
        val updated = current.copy(
            status = TimerStatus.PAUSED,
            remainingMs = remaining,
            targetEndWallMs = 0L
        )
        stateStore.save(updated)
        hooks.onTimerStoppedOrPaused()
        _snapshot.value = buildSnapshot(updated, null)
        hooks.onStateUpdated()
    }

    private fun resumeLocked() {
        val current = stateStore.load()
        if (current.status != TimerStatus.PAUSED) return
        val now = clockMs()
        val remaining = current.remainingMs.coerceAtLeast(1000L)
        val targetEnd = now + remaining
        val sessionId = current.activeSessionId.ifBlank { UUID.randomUUID().toString() }
        val updated = current.copy(
            status = TimerStatus.RUNNING,
            targetEndWallMs = targetEnd,
            activeSessionId = sessionId
        )
        stateStore.save(updated)
        hooks.onTimerStartedOrResumed(targetEnd)
        _snapshot.value = buildSnapshot(updated, null)
        hooks.onStateUpdated()
    }

    private fun buildSnapshot(state: TimerState, lastCompletedReps: Int?): JapaSnapshot {
        val today = todayProvider()
        return JapaSnapshot(
            timerState = state,
            totalRepetitions = repository.getTotalRepetitions(),
            todayRepetitions = repository.getDailyRepetitions(today),
            todaySessionCount = repository.getDailySessionCount(today),
            recentSessions = repository.getRecentSessions(50),
            lastCompletedReps = lastCompletedReps
        )
    }

    companion object {
        @Volatile
        private var instance: TimerCoordinator? = null

        fun getInstance(context: Context): TimerCoordinator {
            return instance ?: synchronized(this) {
                instance ?: run {
                    val appContext = context.applicationContext
                    TimerCoordinator(
                        repository = JapaDatabaseHelper(appContext),
                        stateStore = SharedPreferencesTimerStateStore(appContext),
                        hooks = AndroidTimerPlatformHooks(appContext)
                    ).also { instance = it }
                }
            }
        }
    }
}
