package com.example.telegrambackupandroid.backup.history

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.telegrambackupandroid.backup.BackupResult
import com.example.telegrambackupandroid.backup.TelegramUploadResult
import java.io.File

internal data class UploadIdentity(val document: String, val digest: String, val chat: String)

internal data class HistoryRun(val id: Long, val startedAt: Long, val complete: Boolean, val automatic: Boolean)

internal data class HistoryEntryCounts(
    val sent: Long,
    val definiteFailures: Long,
    val recordedSkips: Long,
    val unconfirmed: Long,
    val sending: Long
)

internal data class HistoryTotals(
    val entries: HistoryEntryCounts,
    val completedRuns: Long,
    val incompleteRuns: Long
)

internal data class HistoryRunSummary(
    val folderUri: String,
    val run: HistoryRun,
    val entries: HistoryEntryCounts
)

internal data class HistoryEntry(
    val path: String,
    val result: BackupResult,
    val destination: String?
)

internal sealed interface UploadClaim {
    data class New(val id: Long) : UploadClaim
    data object AlreadySent : UploadClaim
    data object Unconfirmed : UploadClaim
}

internal class BackupHistory(
    context: Context,
    file: File = File(context.noBackupFilesDir, "manual-backup.db")
) : SQLiteOpenHelper(context, file.absolutePath, null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE runs (
                id INTEGER PRIMARY KEY,
                folder TEXT NOT NULL,
                started INTEGER NOT NULL,
                complete INTEGER NOT NULL DEFAULT 0,
                automatic INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE entries (
                id INTEGER PRIMARY KEY,
                run_id INTEGER NOT NULL,
                path TEXT NOT NULL,
                status TEXT NOT NULL,
                destination TEXT,
                document TEXT,
                digest TEXT,
                chat TEXT,
                message_id INTEGER
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX runs_by_folder ON runs(folder, id)")
        db.execSQL("CREATE INDEX entries_by_run ON entries(run_id, id)")
        db.execSQL("CREATE INDEX entries_by_upload ON entries(document, digest, chat, status)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        check(oldVersion == 1 && newVersion == 2) { "Backup history is missing a database migration" }
        db.execSQL("ALTER TABLE runs ADD COLUMN automatic INTEGER NOT NULL DEFAULT 0")
    }

    fun startRun(folder: String, automatic: Boolean = false): Long =
        writableDatabase.insertOrThrow("runs", null, ContentValues().apply {
            put("folder", folder)
            put("started", System.currentTimeMillis())
            put("automatic", if (automatic) 1 else 0)
        })

    fun finishRun(run: Long) {
        check(writableDatabase.update("runs", ContentValues().apply { put("complete", 1) }, "id = ?", arrayOf("$run")) == 1)
    }

    fun record(run: Long, path: String, result: BackupResult, destination: String?) {
        insertEntry(writableDatabase, run, path, result, destination)
    }

    fun claimUpload(run: Long, path: String, destination: String, identity: UploadIdentity): UploadClaim {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val prior = db.rawQuery(
                """
                SELECT status FROM entries
                WHERE document = ? AND digest = ? AND chat = ? AND status IN (?, ?, ?)
                ORDER BY (status = ?) DESC LIMIT 1
                """.trimIndent(),
                arrayOf(
                    identity.document, identity.digest, identity.chat,
                    BackupResult.SENT.name, BackupResult.SENDING.name, BackupResult.UNCONFIRMED.name,
                    BackupResult.SENT.name
                )
            ).use { cursor -> if (cursor.moveToFirst()) BackupResult.valueOf(cursor.getString(0)) else null }
            val claim = when (prior) {
                BackupResult.SENT -> UploadClaim.AlreadySent
                BackupResult.SENDING, BackupResult.UNCONFIRMED -> UploadClaim.Unconfirmed
                else -> UploadClaim.New(insertEntry(db, run, path, BackupResult.SENDING, destination, identity))
            }
            db.setTransactionSuccessful()
            return claim
        } finally {
            db.endTransaction()
        }
    }

    fun finishUpload(id: Long, upload: TelegramUploadResult) {
        check(
            writableDatabase.update(
                "entries",
                ContentValues().apply {
                    put("status", upload.status.name)
                    put("message_id", upload.messageId)
                },
                "id = ? AND status = ?",
                arrayOf("$id", BackupResult.SENDING.name)
            ) == 1
        )
    }

    fun runsFor(folder: String): List<HistoryRun> = readableDatabase.rawQuery(
        "SELECT id, started, complete, automatic FROM runs WHERE folder = ? ORDER BY id DESC", arrayOf(folder)
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(HistoryRun(cursor.getLong(0), cursor.getLong(1), cursor.getInt(2) != 0, cursor.getInt(3) != 0))
            }
        }
    }

    fun entriesFor(run: Long): List<HistoryEntry> = readableDatabase.rawQuery(
        "SELECT path, status, destination FROM entries WHERE run_id = ? ORDER BY id", arrayOf("$run")
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(HistoryEntry(cursor.getString(0), BackupResult.valueOf(cursor.getString(1)), cursor.getString(2)))
            }
        }
    }

    fun deviceTotals(): HistoryTotals = readableDatabase.rawQuery(
        """
        SELECT $ENTRY_COUNTS,
            (SELECT COUNT(*) FROM runs WHERE complete != 0),
            (SELECT COUNT(*) FROM runs WHERE complete = 0)
        FROM entries JOIN runs ON runs.id = entries.run_id
        """.trimIndent(), null
    ).use { cursor ->
        check(cursor.moveToFirst())
        HistoryTotals(cursor.entryCounts(0), cursor.getLong(5), cursor.getLong(6))
    }

    fun runSummariesFor(folderUri: String): List<HistoryRunSummary> =
        summarizeRuns("WHERE folder = ?", arrayOf(folderUri))

    fun latestRunSummary(folderUri: String): HistoryRunSummary? =
        summarizeRuns("WHERE folder = ? ORDER BY id DESC LIMIT 1", arrayOf(folderUri)).singleOrNull()

    fun runSummary(folderUri: String, runId: Long?): HistoryRunSummary? {
        if (runId == null) return null
        return summarizeRuns("WHERE folder = ? AND id = ?", arrayOf(folderUri, runId.toString())).singleOrNull()
    }

    fun recentRunSummaries(savedFolderUris: Set<String>, limit: Int): List<HistoryRunSummary> {
        require(limit >= 0)
        if (limit == 0 || savedFolderUris.isEmpty()) return emptyList()

        // Leave one binding for LIMIT within SQLite's minimum supported variable limit.
        return savedFolderUris.chunked(998).flatMap { folders ->
            val placeholders = folders.joinToString(",") { "?" }
            summarizeRuns("WHERE folder IN ($placeholders) ORDER BY id DESC LIMIT ?", (folders + limit.toString()).toTypedArray())
        }.sortedByDescending { it.run.id }.take(limit)
    }

    private fun summarizeRuns(selection: String, args: Array<String>): List<HistoryRunSummary> =
        readableDatabase.rawQuery(
            """
            SELECT runs.id, runs.started, runs.complete, runs.automatic, runs.folder, $ENTRY_COUNTS
            FROM (SELECT id, started, complete, automatic, folder FROM runs $selection) AS runs
            LEFT JOIN entries ON entries.run_id = runs.id
            GROUP BY runs.id
            ORDER BY runs.id DESC
            """.trimIndent(), args
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val run = HistoryRun(cursor.getLong(0), cursor.getLong(1), cursor.getInt(2) != 0, cursor.getInt(3) != 0)
                    add(HistoryRunSummary(cursor.getString(4), run, cursor.entryCounts(5)))
                }
            }
        }

    private fun Cursor.entryCounts(offset: Int) = HistoryEntryCounts(
        sent = getLong(offset),
        definiteFailures = getLong(offset + 1),
        recordedSkips = getLong(offset + 2),
        unconfirmed = getLong(offset + 3),
        sending = getLong(offset + 4)
    )

    private fun insertEntry(
        db: SQLiteDatabase,
        run: Long,
        path: String,
        result: BackupResult,
        destination: String?,
        identity: UploadIdentity? = null
    ): Long = db.insertOrThrow("entries", null, ContentValues().apply {
        put("run_id", run)
        put("path", path)
        put("status", result.name)
        put("destination", destination)
        put("document", identity?.document)
        put("digest", identity?.digest)
        put("chat", identity?.chat)
    })

    private companion object {
        // Scheduled runs omit some skips. These counts describe persisted entries only.
        const val ENTRY_COUNTS = """
            COUNT(CASE WHEN status = 'SENT' THEN 1 END),
            COUNT(CASE WHEN status IN ('UNREADABLE', 'NETWORK_FAILED', 'TELEGRAM_REJECTED', 'RATE_LIMITED') THEN 1 END),
            COUNT(CASE WHEN status IN ('RULE_SKIP', 'NO_RULE', 'EXCLUDED', 'DESTINATION_MISSING',
                'TOO_LARGE', 'ALREADY_SENT', 'PREVIOUS_UNCONFIRMED', 'EXISTING_AT_SETUP') THEN 1 END),
            COUNT(CASE WHEN status = 'UNCONFIRMED' THEN 1 END),
            COUNT(CASE WHEN status = 'SENDING' THEN 1 END)
        """
    }
}
