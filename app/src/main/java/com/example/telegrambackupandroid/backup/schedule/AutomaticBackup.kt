package com.example.telegrambackupandroid.backup.schedule

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.workDataOf
import androidx.work.WorkManager
import com.example.telegrambackupandroid.AutomaticBackupWorker
import com.example.telegrambackupandroid.backup.PreviewOptions
import com.example.telegrambackupandroid.source.BackupFolderReader
import com.example.telegrambackupandroid.telegram.TelegramDestinationStore
import java.util.concurrent.TimeUnit
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal enum class AutomaticBackupStatus { ENABLED, PAUSED, NEEDS_REVIEW }

internal data class AutomaticBackupSchedule(
    val revision: String,
    val status: AutomaticBackupStatus,
    val options: PreviewOptions,
    val unmetered: Boolean,
    val charging: Boolean,
    val approval: String
)

internal class AutomaticBackupStore(context: Context) {
    private val preferences = context.getSharedPreferences("automatic_backup", Context.MODE_PRIVATE)

    fun read(uri: Uri): AutomaticBackupSchedule? {
        val raw = preferences.getString(uri.toString(), null) ?: return null
        return runCatching {
            val value = JSONObject(raw)
            val exclusions = value.getJSONArray("excluded")
            AutomaticBackupSchedule(
                revision = value.getString("revision"),
                status = AutomaticBackupStatus.valueOf(value.getString("status")),
                options = PreviewOptions(
                    value.getBoolean("subfolders"),
                    List(exclusions.length(), exclusions::getString).toSet()
                ),
                unmetered = value.getBoolean("unmetered"),
                charging = value.getBoolean("charging"),
                approval = value.getString("approval")
            )
        }.getOrNull()
    }

    fun observe(uri: Uri): Flow<AutomaticBackupSchedule?> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == uri.toString()) trySend(read(uri))
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        trySend(read(uri))
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }.flowOn(Dispatchers.IO)

    fun save(uri: Uri, schedule: AutomaticBackupSchedule?): Boolean = synchronized(LOCK) {
        val editor = preferences.edit()
        if (schedule == null) editor.remove(uri.toString())
        else editor.putString(uri.toString(), JSONObject().apply {
            put("revision", schedule.revision)
            put("status", schedule.status.name)
            put("subfolders", schedule.options.includeSubfolders)
            put("excluded", JSONArray(schedule.options.excludedPaths.toList()))
            put("unmetered", schedule.unmetered)
            put("charging", schedule.charging)
            put("approval", schedule.approval)
        }.toString())
        editor.commit()
    }

    fun changeStatus(uri: Uri, revision: String, status: AutomaticBackupStatus): Boolean = synchronized(LOCK) {
        val current = read(uri)
        if (current?.revision != revision || current.status != AutomaticBackupStatus.ENABLED) return false
        save(uri, current.copy(status = status))
    }

    private companion object {
        val LOCK = Any()
    }
}

internal class AutomaticBackupScheduler(context: Context) {
    private val context = context.applicationContext
    private val store = AutomaticBackupStore(this.context)

    fun observe(uri: Uri): Flow<AutomaticBackupSchedule?> = store.observe(uri)

    suspend fun enable(
        review: AutomaticBackupReview,
        unmetered: Boolean,
        charging: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        CHANGES.withLock {
            val uri = Uri.parse(review.scope.folderUri)
            val options = review.scope.options
            val schedule = AutomaticBackupSchedule(
                UUID.randomUUID().toString(), AutomaticBackupStatus.ENABLED, options,
                unmetered, charging, review.approval
            )
            val previous = store.read(uri)
            val network = if (unmetered) NetworkType.UNMETERED else NetworkType.CONNECTED
            val request = PeriodicWorkRequestBuilder<AutomaticBackupWorker>(15, TimeUnit.MINUTES)
                .setInitialDelay(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(network).setRequiresCharging(charging).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .setInputData(workDataOf(FOLDER to uri.toString(), REVISION to schedule.revision))
                .build()

            val destinations = TelegramDestinationStore(context)
            val (credentials, version) = destinations.readVersioned()
            val current = BackupFolderReader(context).readFolder(uri)
            val scope = current?.takeIf { it.accessible && destinations.isCurrent(version) }?.automaticBackupScope(options)
            if (!review.revalidate(scope, credentials)) return@withLock false
            if (!store.save(uri, schedule)) return@withLock false
            try {
                WorkManager.getInstance(context)
                    .enqueueUniquePeriodicWork(name(uri), ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
                    .result.get()
                true
            } catch (exception: Exception) {
                store.save(uri, previous)
                throw exception
            }
        }
    }

    suspend fun pause(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        CHANGES.withLock {
            val current = store.read(uri) ?: return@withLock true
            if (current.status != AutomaticBackupStatus.ENABLED) return@withLock true
            if (!store.changeStatus(uri, current.revision, AutomaticBackupStatus.PAUSED)) return@withLock false
            WorkManager.getInstance(context).cancelUniqueWork(name(uri)).result.get()
            true
        }
    }

    companion object {
        const val FOLDER = "folder"
        const val REVISION = "revision"
        private val CHANGES = Mutex()
        private fun name(uri: Uri) = "automatic-backup:$uri"
    }
}
