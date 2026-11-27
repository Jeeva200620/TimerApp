package com.example.japatracker.data

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object CsvBackupManager {
    private const val HEADER =
        "session_id,completed_at_epoch_ms,completed_at_iso,local_date,duration_seconds,repetitions"

    fun exportCsv(sessions: List<SessionRecord>): String {
        val sb = StringBuilder()
        sb.appendLine(HEADER)
        val isoFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(ZoneId.systemDefault())
        for (record in sessions) {
            val iso = isoFormatter.format(Instant.ofEpochMilli(record.completedAtEpochMs))
            sb.append(escapeCsv(record.sessionId)).append(',')
                .append(record.completedAtEpochMs).append(',')
                .append(escapeCsv(iso)).append(',')
                .append(escapeCsv(record.localDate)).append(',')
                .append(record.durationSeconds).append(',')
                .append(record.repetitions)
                .appendLine()
        }
        return sb.toString()
    }

    fun parseCsv(csvText: String): List<SessionRecord> {
        val records = mutableListOf<SessionRecord>()
        val lines = csvText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()

        for (line in lines) {
            if (line.startsWith("session_id,", ignoreCase = true)) continue
            val cols = splitCsvLine(line)
            if (cols.size < 6) continue

            val sessionId = cols[0].trim()
            val completedAtMs = cols[1].trim().toLongOrNull() ?: continue
            val localDate = cols[3].trim()
            val durationSeconds = cols[4].trim().toIntOrNull() ?: continue
            val repetitions = cols[5].trim().toIntOrNull() ?: continue

            if (sessionId.isEmpty() || localDate.isEmpty() || durationSeconds <= 0 || repetitions < 0) {
                continue
            }

            records.add(
                SessionRecord(
                    sessionId = sessionId,
                    completedAtEpochMs = completedAtMs,
                    localDate = localDate,
                    durationSeconds = durationSeconds,
                    repetitions = repetitions
                )
            )
        }
        return records
    }

    private fun escapeCsv(value: String): String {
        return if (value.contains(',') || value.contains('"') || value.contains('\n')) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(c)
            }
            i++
        }
        result.add(current.toString())
        return result
    }
}
