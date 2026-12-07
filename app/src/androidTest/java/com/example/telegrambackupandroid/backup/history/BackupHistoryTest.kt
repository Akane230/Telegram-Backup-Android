package com.example.telegrambackupandroid.backup.history

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.telegrambackupandroid.backup.BackupResult
import com.example.telegrambackupandroid.backup.TelegramUploadResult
import java.io.File
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import org.junit.Test

@RunWith(AndroidJUnit4::class)
class BackupHistoryTest {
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
}
