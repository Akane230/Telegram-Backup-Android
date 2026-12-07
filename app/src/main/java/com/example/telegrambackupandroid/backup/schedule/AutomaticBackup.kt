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
import com.example.telegrambackupandroid.backup.FileTypeRule
import com.example.telegrambackupandroid.backup.PreviewOptions
import com.example.telegrambackupandroid.source.BackupFolder
import com.example.telegrambackupandroid.source.BackupFolderReader
import com.example.telegrambackupandroid.telegram.findDestination
import com.example.telegrambackupandroid.telegram.StoredTelegramDestination
import com.example.telegrambackupandroid.telegram.TelegramDestination
import com.example.telegrambackupandroid.telegram.TelegramDestinationStore
import java.security.MessageDigest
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

internal fun automaticBackupApproval(
    rules: List<FileTypeRule>,
    downloadsRevision: String?,
    credentials: List<StoredTelegramDestination>
): String {
    val fields = buildList {
        add(downloadsRevision.orEmpty())
        add(rules.size.toString())
        val saved = credentials.associateBy { it.destination.id }
        for (rule in rules) {
            add(rule.id)
            add(rule.type.name)
            add(rule.extensions.joinToString(","))
            add(rule.destination.orEmpty())
            add(rule.destinationId.orEmpty())
            val target = saved[rule.destinationId]
            add(target?.destination?.name.orEmpty())
            add(target?.destination?.chatId?.toString().orEmpty())
            add(target?.token?.substringBefore(':').orEmpty())
        }
    }
    val encoded = fields.joinToString("") { "${it.length}:$it" }
    return MessageDigest.getInstance("SHA-256").digest(encoded.encodeToByteArray())
        .joinToString("") { "%02x".format(it) }
}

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
        folder: BackupFolder,
        destinations: List<TelegramDestination>,
        options: PreviewOptions,
        unmetered: Boolean,
        charging: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        CHANGES.withLock {
            val current = BackupFolderReader(context).readFolder(folder.uri)
            if (current?.accessible != true || current.rules != folder.rules ||
                current.downloads?.revision != folder.downloads?.revision
            ) return@withLock false

            val credentials = TelegramDestinationStore(context).read()
            val savedDestinations = credentials.map { it.destination }
            val reviewed = folder.rules.mapNotNull { it.findDestination(destinations) }.toSet()
            val configured = folder.rules.mapNotNull { it.findDestination(savedDestinations) }.toSet()
            if (reviewed.isEmpty() || reviewed != configured) return@withLock false

            val schedule = AutomaticBackupSchedule(
                UUID.randomUUID().toString(), AutomaticBackupStatus.ENABLED, options,
                unmetered, charging, automaticBackupApproval(folder.rules, folder.downloads?.revision, credentials)
            )
            val previous = store.read(folder.uri)
            if (!store.save(folder.uri, schedule)) return@withLock false
            val network = if (unmetered) NetworkType.UNMETERED else NetworkType.CONNECTED
            val request = PeriodicWorkRequestBuilder<AutomaticBackupWorker>(15, TimeUnit.MINUTES)
                .setInitialDelay(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(network).setRequiresCharging(charging).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .setInputData(workDataOf(FOLDER to folder.uri.toString(), REVISION to schedule.revision))
                .build()
            try {
                WorkManager.getInstance(context)
                    .enqueueUniquePeriodicWork(name(folder.uri), ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
                    .result.get()
                true
            } catch (exception: Exception) {
                store.save(folder.uri, previous)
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
