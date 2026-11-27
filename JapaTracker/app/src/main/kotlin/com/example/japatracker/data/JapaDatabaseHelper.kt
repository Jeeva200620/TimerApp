package com.example.japatracker.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

interface SessionRepository {
    fun insertSessionIgnoreDuplicate(record: SessionRecord): Boolean
    fun getTotalRepetitions(): Long
    fun getDailyRepetitions(localDate: String): Long
    fun getDailySessionCount(localDate: String): Int
    fun getRecentSessions(limit: Int = 50): List<SessionRecord>
    fun getAllSessions(): List<SessionRecord>
}

class JapaDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION), SessionRepository {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_SESSIONS (
                $COL_SESSION_ID TEXT PRIMARY KEY,
                $COL_COMPLETED_AT_MS INTEGER NOT NULL,
                $COL_LOCAL_DATE TEXT NOT NULL,
                $COL_DURATION_SECONDS INTEGER NOT NULL,
                $COL_REPETITIONS INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_sessions_date ON $TABLE_SESSIONS($COL_LOCAL_DATE)")
        db.execSQL("CREATE INDEX idx_sessions_completed_at ON $TABLE_SESSIONS($COL_COMPLETED_AT_MS DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    override fun insertSessionIgnoreDuplicate(record: SessionRecord): Boolean {
        val values = ContentValues().apply {
            put(COL_SESSION_ID, record.sessionId)
            put(COL_COMPLETED_AT_MS, record.completedAtEpochMs)
            put(COL_LOCAL_DATE, record.localDate)
            put(COL_DURATION_SECONDS, record.durationSeconds)
            put(COL_REPETITIONS, record.repetitions)
        }
        val rowId = writableDatabase.insertWithOnConflict(
            TABLE_SESSIONS,
            null,
            values,
            SQLiteDatabase.CONFLICT_IGNORE
        )
        return rowId != -1L
    }

    override fun getTotalRepetitions(): Long {
        readableDatabase.rawQuery("SELECT COALESCE(SUM($COL_REPETITIONS), 0) FROM $TABLE_SESSIONS", null)
            .use { cursor ->
                return if (cursor.moveToFirst()) cursor.getLong(0) else 0L
            }
    }

    override fun getDailyRepetitions(localDate: String): Long {
        readableDatabase.rawQuery(
            "SELECT COALESCE(SUM($COL_REPETITIONS), 0) FROM $TABLE_SESSIONS WHERE $COL_LOCAL_DATE = ?",
            arrayOf(localDate)
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        }
    }

    override fun getDailySessionCount(localDate: String): Int {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM $TABLE_SESSIONS WHERE $COL_LOCAL_DATE = ?",
            arrayOf(localDate)
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    override fun getRecentSessions(limit: Int): List<SessionRecord> {
        val result = mutableListOf<SessionRecord>()
        readableDatabase.rawQuery(
            """
            SELECT $COL_SESSION_ID, $COL_COMPLETED_AT_MS, $COL_LOCAL_DATE, $COL_DURATION_SECONDS, $COL_REPETITIONS
            FROM $TABLE_SESSIONS
            ORDER BY $COL_COMPLETED_AT_MS DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(limit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    SessionRecord(
                        sessionId = cursor.getString(0),
                        completedAtEpochMs = cursor.getLong(1),
                        localDate = cursor.getString(2),
                        durationSeconds = cursor.getInt(3),
                        repetitions = cursor.getInt(4)
                    )
                )
            }
        }
        return result
    }

    override fun getAllSessions(): List<SessionRecord> {
        val result = mutableListOf<SessionRecord>()
        readableDatabase.rawQuery(
            """
            SELECT $COL_SESSION_ID, $COL_COMPLETED_AT_MS, $COL_LOCAL_DATE, $COL_DURATION_SECONDS, $COL_REPETITIONS
            FROM $TABLE_SESSIONS
            ORDER BY $COL_COMPLETED_AT_MS ASC
            """.trimIndent(),
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    SessionRecord(
                        sessionId = cursor.getString(0),
                        completedAtEpochMs = cursor.getLong(1),
                        localDate = cursor.getString(2),
                        durationSeconds = cursor.getInt(3),
                        repetitions = cursor.getInt(4)
                    )
                )
            }
        }
        return result
    }

    companion object {
        private const val DATABASE_NAME = "japa_tracker.db"
        private const val DATABASE_VERSION = 1
        private const val TABLE_SESSIONS = "sessions"
        private const val COL_SESSION_ID = "session_id"
        private const val COL_COMPLETED_AT_MS = "completed_at_ms"
        private const val COL_LOCAL_DATE = "local_date"
        private const val COL_DURATION_SECONDS = "duration_seconds"
        private const val COL_REPETITIONS = "repetitions"
    }
}
