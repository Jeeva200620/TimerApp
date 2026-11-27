package com.example.japatracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvBackupManagerTest {

    @Test
    fun `exportCsv and parseCsv round-trip preserves all fields`() {
        val sessions = listOf(
            SessionRecord(
                sessionId = "uuid-1",
                completedAtEpochMs = 1_700_000_000_000L,
                localDate = "2026-11-26",
                durationSeconds = 150,
                repetitions = 100
            ),
            SessionRecord(
                sessionId = "uuid-2",
                completedAtEpochMs = 1_700_000_300_000L,
                localDate = "2026-11-27",
                durationSeconds = 300,
                repetitions = 200
            )
        )

        val csv = CsvBackupManager.exportCsv(sessions)
        assertTrue(csv.startsWith("session_id,completed_at_epoch_ms,completed_at_iso,local_date,duration_seconds,repetitions"))

        val parsed = CsvBackupManager.parseCsv(csv)
        assertEquals(2, parsed.size)
        assertEquals(sessions[0], parsed[0])
        assertEquals(sessions[1], parsed[1])
    }

    @Test
    fun `parseCsv skips invalid or malformed rows safely`() {
        val raw = """
            session_id,completed_at_epoch_ms,completed_at_iso,local_date,duration_seconds,repetitions
            bad-row
            uuid-ok,1700000000000,2026-11-26T10:00:00Z,2026-11-26,60,40
            ,1700000000000,2026-11-26T10:00:00Z,2026-11-26,60,40
            uuid-zero,1700000000000,2026-11-26T10:00:00Z,2026-11-26,0,40
        """.trimIndent()

        val parsed = CsvBackupManager.parseCsv(raw)
        assertEquals(1, parsed.size)
        assertEquals("uuid-ok", parsed[0].sessionId)
        assertEquals(40, parsed[0].repetitions)
    }
}
