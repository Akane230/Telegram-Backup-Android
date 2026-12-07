package com.example.telegrambackupandroid

import android.content.Context
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.WorkManager
import com.example.telegrambackupandroid.backup.BackupRunner
import com.example.telegrambackupandroid.backup.planManualBackup
import com.example.telegrambackupandroid.backup.schedule.automaticBackupApproval
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupScheduler
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupStatus
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupStore
import com.example.telegrambackupandroid.source.BackupFolderReader
import com.example.telegrambackupandroid.source.BackupPreviewScanner
import com.example.telegrambackupandroid.telegram.TelegramDestinationStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class AutomaticBackupWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            backUp()
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            retryIfAvailable()
        }
    }

    private suspend fun backUp(): Result {
        val uri = inputData.getString(AutomaticBackupScheduler.FOLDER)?.let(Uri::parse) ?: return Result.failure()
        val revision = inputData.getString(AutomaticBackupScheduler.REVISION) ?: return Result.failure()
        val store = AutomaticBackupStore(applicationContext)
        val schedule = store.read(uri)?.takeIf {
            it.revision == revision && it.status == AutomaticBackupStatus.ENABLED
        } ?: return Result.success()

        val folders = BackupFolderReader(applicationContext)
        val folder = folders.readFolder(uri)
        if (folder == null) return needsReview(store, uri, revision)
        if (!folder.accessible) return retryIfAvailable()

        val destinations = TelegramDestinationStore(applicationContext)
        val (credentials, version) = destinations.readVersioned()
        if (automaticBackupApproval(folder.rules, folder.downloads?.revision, credentials) != schedule.approval) {
            return needsReview(store, uri, revision)
        }
        val preview = BackupPreviewScanner(applicationContext.contentResolver).scan(folder, schedule.options)
            ?: return retryIfAvailable()
        val plan = planManualBackup(preview, credentials.map { it.destination })
        val failed = BackupRunner(applicationContext).use { runner ->
            runner.run(folder, plan, credentials, automatic = true) {
                val current = store.read(uri)
                current?.revision == revision && current.status == AutomaticBackupStatus.ENABLED &&
                    destinations.isCurrent(version) && folders.readRules(uri) == folder.rules
            }
        }
        return if (failed) retryIfAvailable() else Result.success()
    }

    private fun needsReview(store: AutomaticBackupStore, uri: Uri, revision: String): Result {
        if (store.changeStatus(uri, revision, AutomaticBackupStatus.NEEDS_REVIEW)) {
            WorkManager.getInstance(applicationContext).cancelWorkById(id)
        }
        return Result.success()
    }

    private fun retryIfAvailable() = if (shouldRetryAutomaticBackup(runAttemptCount)) Result.retry()
    else Result.success()
}

internal fun shouldRetryAutomaticBackup(runAttemptCount: Int): Boolean = runAttemptCount < 2
