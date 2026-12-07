package com.example.telegrambackupandroid.backup.history

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.telegrambackupandroid.backup.BackupResult
import com.example.telegrambackupandroid.backup.TelegramUploadResult
import java.io.File
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import org.junit.Test

@RunWith(AndroidJUnit4::class)
class BackupHistoryTest {
    @Test
    fun summariesCountRecordedOutcomesAcrossManualAutomaticAndRemovedFolders() = withHistory { history ->
        val emptyCounts = HistoryEntryCounts(0, 0, 0, 0, 0)
        assertEquals(HistoryTotals(emptyCounts, 0, 0), history.deviceTotals())

        val removedRun = history.startRun("content://folders/removed")
        val identity = UploadIdentity("document", "hash", "chat:5")
        val original = history.claimUpload(removedRun, "image.jpg", "Photos", identity) as UploadClaim.New
        history.finishUpload(original.id, TelegramUploadResult(BackupResult.SENT, 10))
        history.finishRun(removedRun)

        val savedFolder = "content://folders/saved%27folder"
        val manualRun = history.startRun(savedFolder)
        val uncertain = history.claimUpload(manualRun, "other.jpg", "Other", identity.copy(document = "other")) as UploadClaim.New
        history.finishUpload(uncertain.id, TelegramUploadResult(BackupResult.UNCONFIRMED))
        val manualResults = listOf(
            BackupResult.UNREADABLE, BackupResult.NETWORK_FAILED, BackupResult.TELEGRAM_REJECTED,
            BackupResult.RATE_LIMITED, BackupResult.RULE_SKIP, BackupResult.NO_RULE, BackupResult.EXCLUDED,
            BackupResult.DESTINATION_MISSING, BackupResult.TOO_LARGE, BackupResult.ALREADY_SENT,
            BackupResult.PREVIOUS_UNCONFIRMED, BackupResult.EXISTING_AT_SETUP
        )
        manualResults.forEach { history.record(manualRun, "image.jpg", it, "Other") }
        history.finishRun(manualRun)

        val automaticRun = history.startRun(savedFolder, automatic = true)
        val second = history.claimUpload(automaticRun, "image.jpg", "Other", identity.copy(chat = "chat:6")) as UploadClaim.New
        history.finishUpload(second.id, TelegramUploadResult(BackupResult.SENT, 11))
        history.record(automaticRun, "image.jpg", BackupResult.DESTINATION_MISSING, "Other")
        history.claimUpload(automaticRun, "pending.jpg", "Photos", identity.copy(document = "pending"))
        val emptyRun = history.startRun(savedFolder, automatic = true)
        history.finishRun(emptyRun)

        val runs = history.runsFor(savedFolder)
        val expected = listOf(
            HistoryRunSummary(savedFolder, runs[0], emptyCounts),
            HistoryRunSummary(savedFolder, runs[1], HistoryEntryCounts(1, 0, 1, 0, 1)),
            HistoryRunSummary(savedFolder, runs[2], HistoryEntryCounts(0, 4, 8, 1, 0))
        )
        assertEquals(listOf(emptyRun, automaticRun, manualRun), runs.map { it.id })
        assertEquals(expected, history.runSummariesFor(savedFolder))
        assertEquals(HistoryTotals(HistoryEntryCounts(2, 4, 9, 1, 1), 3, 1), history.deviceTotals())
        assertEquals(expected[1], history.runSummary(savedFolder, automaticRun))
        assertNull(history.runSummary(savedFolder, null))
        assertNull(history.runSummary(savedFolder, removedRun))
        assertNull(history.runSummary(savedFolder, Long.MAX_VALUE))
        assertEquals(expected.take(2), history.recentRunSummaries(setOf(savedFolder), limit = 2))
        assertEquals(expected, history.recentRunSummaries(setOf(savedFolder), limit = 10))
        assertTrue(history.recentRunSummaries(emptySet(), limit = 10).isEmpty())
        assertTrue(history.recentRunSummaries(setOf(savedFolder), limit = 0).isEmpty())

        val manyFolders = buildSet {
            add("content://folders/removed")
            repeat(998) { add("content://folders/unused/$it") }
            add(savedFolder)
        }
        assertEquals(expected.take(2), history.recentRunSummaries(manyFolders, limit = 2))
    }

    @Test
    fun versionOneHistoryKeepsItsManualTriggerAndEntriesAfterUpgrade() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "backup-history-upgrade-${UUID.randomUUID()}.db")
        val folder = "content://folders/legacy"
        try {
            SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
                db.execSQL("CREATE TABLE runs (id INTEGER PRIMARY KEY, folder TEXT NOT NULL, started INTEGER NOT NULL, complete INTEGER NOT NULL DEFAULT 0)")
                db.execSQL("""
                    CREATE TABLE entries (id INTEGER PRIMARY KEY, run_id INTEGER NOT NULL, path TEXT NOT NULL,
                        status TEXT NOT NULL, destination TEXT, document TEXT, digest TEXT, chat TEXT, message_id INTEGER)
                """.trimIndent())
                db.execSQL("INSERT INTO runs VALUES (7, ?, 123456, 1)", arrayOf(folder))
                db.execSQL("INSERT INTO entries (run_id, path, status, destination, message_id) VALUES (7, 'old.jpg', 'SENT', 'Photos', 10)")
                db.version = 1
            }

            BackupHistory(context, file).use { history ->
                val counts = HistoryEntryCounts(1, 0, 0, 0, 0)
                val manual = HistoryRun(7, 123456, complete = true, automatic = false)
                assertEquals(HistoryRunSummary(folder, manual, counts), history.runSummary(folder, 7))
                assertEquals(HistoryTotals(counts, 1, 0), history.deviceTotals())
                assertEquals(listOf(HistoryEntry("old.jpg", BackupResult.SENT, "Photos")), history.entriesFor(7))

                val automatic = history.startRun(folder, automatic = true)
                assertEquals(listOf(true, false), history.runSummariesFor(folder).map { it.run.automatic })
                assertEquals(automatic, history.recentRunSummaries(setOf(folder), limit = 1).single().run.id)
            }
        } finally {
            SQLiteDatabase.deleteDatabase(file)
        }
    }

    @Test
    fun confirmedUploadBlocksTheSameFileVersionAfterReopening() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "backup-history-test-${UUID.randomUUID()}.db")
        val original = UploadIdentity("document", "content-hash", "chat:5")

        try {
            BackupHistory(context, file).use { history ->
                val run = history.startRun("folder")
                val upload = history.claimUpload(run, "image.jpg", "Photos", original) as UploadClaim.New
                history.finishUpload(upload.id, TelegramUploadResult(BackupResult.SENT, 10))
                history.finishRun(run)
            }

            BackupHistory(context, file).use { history ->
                val previous = history.runsFor("folder").single()
                assertTrue(previous.complete)
                assertEquals(BackupResult.SENT, history.entriesFor(previous.id).single().result)

                val run = history.startRun("folder")
                assertEquals(UploadClaim.AlreadySent, history.claimUpload(run, "image.jpg", "Photos", original))
                assertTrue(history.claimUpload(run, "image.jpg", "Other", original.copy(chat = "chat:6")) is UploadClaim.New)
                assertTrue(history.claimUpload(run, "image.jpg", "Photos", original.copy(digest = "new-hash")) is UploadClaim.New)
            }
        } finally {
            SQLiteDatabase.deleteDatabase(file)
        }
    }

    @Test
    fun onlyDefiniteFailureCanBeRetried() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "backup-history-test-${UUID.randomUUID()}.db")
        val identity = UploadIdentity("document", "content-hash", "chat:5")

        try {
            BackupHistory(context, file).use { history ->
                val run = history.startRun("folder")
                val upload = history.claimUpload(run, "image.jpg", "Photos", identity) as UploadClaim.New
                assertEquals(UploadClaim.Unconfirmed, history.claimUpload(run, "image.jpg", "Photos", identity))
                history.finishUpload(upload.id, TelegramUploadResult(BackupResult.TELEGRAM_REJECTED))
                val retry = history.claimUpload(run, "image.jpg", "Photos", identity) as UploadClaim.New
                history.finishUpload(retry.id, TelegramUploadResult(BackupResult.UNCONFIRMED))
                assertEquals(UploadClaim.Unconfirmed, history.claimUpload(run, "image.jpg", "Photos", identity))
            }
        } finally {
            SQLiteDatabase.deleteDatabase(file)
        }
    }

    private fun withHistory(test: (BackupHistory) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "backup-history-test-${UUID.randomUUID()}.db")
        try {
            BackupHistory(context, file).use(test)
        } finally {
            SQLiteDatabase.deleteDatabase(file)
        }
    }
}
