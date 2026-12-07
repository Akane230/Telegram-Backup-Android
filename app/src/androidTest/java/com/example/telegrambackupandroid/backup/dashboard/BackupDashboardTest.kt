package com.example.telegrambackupandroid.backup.dashboard

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.telegrambackupandroid.backup.BackupResult
import com.example.telegrambackupandroid.backup.PreviewOptions
import com.example.telegrambackupandroid.backup.TelegramUploadResult
import com.example.telegrambackupandroid.backup.history.BackupHistory
import com.example.telegrambackupandroid.backup.history.UploadClaim
import com.example.telegrambackupandroid.backup.history.UploadIdentity
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupSchedule
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupStatus
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupStore
import com.example.telegrambackupandroid.source.DownloadsConfiguration
import com.example.telegrambackupandroid.source.DownloadsMode
import com.example.telegrambackupandroid.source.DownloadsSettingsStore
import com.example.telegrambackupandroid.source.DownloadsSource
import com.example.telegrambackupandroid.telegram.TelegramDestination
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupDashboardTest {
    @Test
    fun loadingUnavailableAndEmptyReadyAreDistinct() = runBlocking {
        withFixture { context ->
            val flow = BackupDashboard(context).load()
            val empty = BackupDashboardState.Ready(DashboardTotals(0, 0, 0, 0), emptyList(), emptyList())
            assertEquals(listOf(BackupDashboardState.Loading, empty), flow.toList())

            val corruptDestinations = File(context.noBackupFilesDir, "telegram-destinations")
            corruptDestinations.writeBytes(byteArrayOf(1))
            try {
                assertEquals(listOf(BackupDashboardState.Loading, BackupDashboardState.Unavailable), flow.toList())
            } finally {
                corruptDestinations.delete()
            }
            assertEquals(listOf(BackupDashboardState.Loading, empty), flow.toList())
        }
    }

    @Test
    fun joinsSavedFoldersSchedulesAndHistoryWithoutRequiringAScan() = runBlocking {
        withFixture { context ->
            val inaccessibleUri = "content://dashboard.test/tree/inaccessible"
            val skipUri = "content://dashboard.test/tree/skip"
            val removedUri = "content://dashboard.test/tree/removed"
            val downloads = DownloadsSource().folderUri
            val photos = TelegramDestination("photos", "Renamed Photos", -10)
            val spare = TelegramDestination("spare", "Spare", -20)
            assertTrue(DownloadsSettingsStore(context).save(
                DownloadsConfiguration(DownloadsMode.INCLUDE_EXISTING, emptySet(), "downloads-fixture")
            ))
            assertTrue(context.getSharedPreferences("backup_folders", Context.MODE_PRIVATE).edit()
                .putString(inaccessibleUri, "Unavailable folder")
                .putString("rules/$inaccessibleUri", rules(
                    rule("images", "IMAGES", "Photos", photos.id), rule("videos", "VIDEO", "Photos", photos.id)
                ))
                .putString(skipUri, "Skip folder")
                .putString("rules/$skipUri", rules(rule("audio", "AUDIO")))
                .putString("rules/$downloads", rules(
                    rule("images", "IMAGES", "Photos", photos.id), rule("audio", "AUDIO", spare.name)
                ))
                .commit())
            assertTrue(AutomaticBackupStore(context).save(downloads, AutomaticBackupSchedule(
                "schedule-fixture", AutomaticBackupStatus.PAUSED, PreviewOptions(false, emptySet()),
                unmetered = true, charging = false, approval = "fixture"
            )))

            val (skipRun, downloadsRun, removedRun) = BackupHistory(context).use { history ->
                val skip = history.startRun(skipUri)
                history.record(skip, "item.mp3", BackupResult.RULE_SKIP, null)
                history.finishRun(skip)

                val automatic = history.startRun(downloads.toString(), automatic = true)
                val upload = history.claimUpload(
                    automatic, "image.jpg", photos.name, UploadIdentity("image", "hash", "chat:-10")
                ) as UploadClaim.New
                history.finishUpload(upload.id, TelegramUploadResult(BackupResult.UNCONFIRMED))
                history.finishRun(automatic)

                val removed = history.startRun(removedUri)
                val sent = history.claimUpload(
                    removed, "image.jpg", photos.name, UploadIdentity("older image", "hash", "chat:-10")
                ) as UploadClaim.New
                history.finishUpload(sent.id, TelegramUploadResult(BackupResult.SENT, 42))
                history.record(removed, "unreadable.jpg", BackupResult.UNREADABLE, photos.name)
                Triple(skip, automatic, removed)
            }

            val dashboard = BackupDashboard(context) { listOf(photos, spare) }
            val state = dashboard.load(recentLimit = 1).toList().last() as BackupDashboardState.Ready
            val folders = state.folders.associateBy { it.folderUri }
            assertEquals(DashboardTotals(3, 1, 1, 2), state.totals)

            val inaccessible = folders.getValue(inaccessibleUri)
            assertEquals("Unavailable folder", inaccessible.name)
            assertFalse(inaccessible.accessible)
            assertEquals(FolderSetup.CONFIGURED, inaccessible.setup)
            assertEquals(listOf(photos), inaccessible.destinations)
            assertNull(inaccessible.latestRun)
            assertNull(inaccessible.schedule)

            val skipped = folders.getValue(skipUri)
            assertEquals(FolderSetup.NO_SEND_RULES, skipped.setup)
            assertEquals(skipRun, skipped.latestRun?.run?.id)
            assertTrue(skipped.destinations.isEmpty())

            val downloadsFolder = folders.getValue(downloads.toString())
            assertTrue(downloadsFolder.isDownloads)
            assertEquals(FolderSetup.UNRESOLVED_DESTINATIONS, downloadsFolder.setup)
            assertEquals(listOf(photos), downloadsFolder.destinations)
            assertEquals(AutomaticBackupStatus.PAUSED, downloadsFolder.schedule)
            val recent = state.recentRuns.single()
            assertEquals(downloadsFolder.name, recent.folderName)
            assertEquals(downloadsFolder.latestRun, recent.summary)
            assertEquals(downloads.toString(), recent.summary.folderUri)
            assertEquals(downloadsRun, recent.summary.run.id)
            assertTrue(recent.summary.run.automatic)
            assertTrue(recent.summary.run.startedAt > 0)
            assertEquals(RunOutcome.COMPLETED_WITH_UNCONFIRMED, recent.outcome)

            val details = checkNotNull(dashboard.runDetails(downloads.toString(), downloadsRun))
            assertEquals(recent.summary, details.summary)
            assertEquals(BackupResult.UNCONFIRMED, details.entries.single().result)
            assertNull(dashboard.runDetails(downloads.toString(), removedRun))
            assertNull(dashboard.runDetails(downloads.toString(), Long.MAX_VALUE))
            assertNull(dashboard.runDetails(downloads.toString(), null))
            assertEquals(removedRun, dashboard.runDetails(removedUri, removedRun)?.summary?.run?.id)
        }
    }

    private fun rule(id: String, type: String, destination: String? = null, destinationId: String? = null) =
        JSONObject().put("id", id).put("type", type).put("extensions", "")
            .put("destination", destination).put("destinationId", destinationId)

    private fun rules(vararg rules: JSONObject): String = JSONArray(rules.toList()).toString()

    private suspend fun withFixture(test: suspend (Context) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefix = "dashboard-${UUID.randomUUID()}"
        val directory = File(context.cacheDir, prefix)
        check(directory.mkdir())
        val fixture = object : ContextWrapper(context) {
            override fun getNoBackupFilesDir(): File = directory

            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
                super.getSharedPreferences("$prefix-$name", mode)
        }
        try {
            check(fixture.getSharedPreferences("backup_folders", Context.MODE_PRIVATE).edit()
                .putBoolean("initialized", true).commit())
            test(fixture)
        } finally {
            for (name in listOf("backup_folders", "downloads_settings", "automatic_backup")) {
                context.deleteSharedPreferences("$prefix-$name")
            }
            SQLiteDatabase.deleteDatabase(File(directory, "manual-backup.db"))
            directory.delete()
        }
    }
}
