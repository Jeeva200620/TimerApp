package com.example.japatracker.service

import com.example.japatracker.data.SessionRecord
import com.example.japatracker.data.SessionRepository
import com.example.japatracker.data.TimerState
import com.example.japatracker.data.TimerStateStore
import com.example.japatracker.data.TimerStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimerCoordinatorTest {

    private class InMemorySessionRepository : SessionRepository {
        private val records = linkedMapOf<String, SessionRecord>()

        override fun insertSessionIgnoreDuplicate(record: SessionRecord): Boolean {
            if (records.containsKey(record.sessionId)) return false
            records[record.sessionId] = record
            return true
        }

        override fun getTotalRepetitions(): Long = records.values.sumOf { it.repetitions.toLong() }

        override fun getDailyRepetitions(localDate: String): Long =
            records.values.filter { it.localDate == localDate }.sumOf { it.repetitions.toLong() }

        override fun getDailySessionCount(localDate: String): Int =
            records.values.count { it.localDate == localDate }

        override fun getRecentSessions(limit: Int): List<SessionRecord> =
            records.values.sortedByDescending { it.completedAtEpochMs }.take(limit)

        override fun getAllSessions(): List<SessionRecord> =
            records.values.sortedBy { it.completedAtEpochMs }
    }

    private class InMemoryStateStore : TimerStateStore {
        private var state = TimerState()
        override fun load(): TimerState = state
        override fun save(state: TimerState) {
            this.state = state
        }
    }

    private class RecordingHooks : TimerPlatformHooks {
        var startedCount = 0
        var stoppedCount = 0
        var completedNotifications = 0
        var lastCompletedReps = 0

        override fun onTimerStartedOrResumed(targetEndWallMs: Long) {
            startedCount++
        }

        override fun onTimerStoppedOrPaused() {
            stoppedCount++
        }

        override fun onSessionCompleted(repetitionsAdded: Int, soundEnabled: Boolean) {
            completedNotifications++
            lastCompletedReps = repetitionsAdded
        }

        override fun onStateUpdated() = Unit
    }

    @Test
    fun `start pause resume reset and dynamic completion work accurately`() {
        var nowMs = 1_700_000_000_000L
        val repo = InMemorySessionRepository()
        val store = InMemoryStateStore()
        val hooks = RecordingHooks()
        val coordinator = TimerCoordinator(
            repository = repo,
            stateStore = store,
            hooks = hooks,
            clockMs = { nowMs },
            todayProvider = { "2026-11-26" }
        )

        // Default is 150s -> 100 reps; change to 300s -> 200 reps
        coordinator.setDuration(300)
        assertEquals(200, coordinator.currentState().estimatedRepetitions)

        coordinator.start()
        assertEquals(TimerStatus.RUNNING, coordinator.currentState().status)
        assertEquals(1, hooks.startedCount)

        // Advance 100s, pause
        nowMs += 100_000L
        coordinator.pause()
        assertEquals(TimerStatus.PAUSED, coordinator.currentState().status)
        assertEquals(200_000L, coordinator.getRemainingMs())

        // Resume and complete
        coordinator.resume()
        assertEquals(TimerStatus.RUNNING, coordinator.currentState().status)
        nowMs += 200_000L

        val firstComplete = coordinator.completeIfDue()
        assertEquals(200, firstComplete)
        assertEquals(200L, repo.getTotalRepetitions())
        assertEquals(1, hooks.completedNotifications)
        assertEquals(TimerStatus.IDLE, coordinator.currentState().status)

        // Duplicate completion call must be ignored
        val duplicateComplete = coordinator.completeIfDue()
        assertNull(duplicateComplete)
        assertEquals(200L, repo.getTotalRepetitions())
        assertEquals(1, hooks.completedNotifications)
    }

    @Test
    fun `reset clears running session without crediting repetitions`() {
        var nowMs = 1_700_000_000_000L
        val repo = InMemorySessionRepository()
        val store = InMemoryStateStore()
        val hooks = RecordingHooks()
        val coordinator = TimerCoordinator(
            repository = repo,
            stateStore = store,
            hooks = hooks,
            clockMs = { nowMs },
            todayProvider = { "2026-11-26" }
        )

        coordinator.start()
        nowMs += 50_000L
        coordinator.reset()

        assertEquals(TimerStatus.IDLE, coordinator.currentState().status)
        assertEquals(150_000L, coordinator.getRemainingMs())
        assertEquals(0L, repo.getTotalRepetitions())
    }
}
