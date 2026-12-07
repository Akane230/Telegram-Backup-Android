package com.example.telegrambackupandroid.source

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.telegrambackupandroid.backup.FileType
import com.example.telegrambackupandroid.backup.FileTypeRule
import com.example.telegrambackupandroid.backup.parseExtensions
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupScheduler
import com.example.telegrambackupandroid.R
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal data class BackupFolder(
    val uri: Uri,
    val name: String,
    val accessible: Boolean,
    val rules: List<FileTypeRule>,
    val downloads: DownloadsConfiguration? = null
)

internal class BackupFolders(application: Application) : AndroidViewModel(application) {
    private val resolver = application.contentResolver
    private val selections = application.getSharedPreferences("backup_folders", Context.MODE_PRIVATE)
    private val downloadsSource = DownloadsSource()
    private val downloadsSettings = DownloadsSettingsStore(application)
    private val reader = BackupFolderReader(application)
    private val operations = Mutex()
    private val mutableFolders = MutableStateFlow<List<BackupFolder>?>(null)
    private val mutableError = MutableStateFlow<Int?>(null)

    val folders = mutableFolders.asStateFlow()
    val error = mutableError.asStateFlow()

    fun refresh() = updateFolders()

    fun add(uri: Uri) = updateFolders {
        val alreadyGranted = uri in reader.readGrants()
        try {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val key = uri.toString()
            val name = reader.readFolderName(uri) ?: selections.getString(key, null) ?: reader.fallbackName(uri)
            if (selections.edit().putString(key, name).commit()) {
                null
            } else {
                if (!alreadyGranted) releaseReadGrant(uri)
                R.string.folder_save_error
            }
        } catch (_: SecurityException) {
            R.string.folder_access_error
        }
    }

    fun remove(uri: Uri) = updateFolders {
        val error = if (selections.edit().remove(uri.toString()).remove(backupRulesKey(uri)).commit()) {
            if (uri == downloadsSource.folderUri) {
                if (downloadsSettings.remove()) null else R.string.folder_remove_error
            } else {
                releaseReadGrant(uri)
                null
            }
        } else {
            R.string.folder_remove_error
        }
        if (error == null) {
            try {
                AutomaticBackupScheduler(getApplication<Application>()).pause(uri)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                // The worker checks that the folder is still selected before reading it.
            }
        }
        error
    }

    fun configureDownloads(mode: DownloadsMode, onSaved: (Int?) -> Unit) = updateFolders(onSaved) {
        if (!downloadsSource.isAccessible()) return@updateFolders R.string.downloads_unavailable

        val previous = downloadsSettings.read()
        if (previous?.mode == mode) return@updateFolders null
        val baseline = if (mode == DownloadsMode.NEW_ONLY) {
            downloadsSource.readBaseline() ?: return@updateFolders R.string.downloads_baseline_error
        } else {
            emptySet()
        }
        if (downloadsSettings.save(DownloadsConfiguration(mode, baseline, UUID.randomUUID().toString()))) {
            null
        } else {
            R.string.downloads_save_error
        }
    }

    fun saveRule(uri: Uri, rule: FileTypeRule, onSaved: (Boolean) -> Unit) {
        changeRules(uri, onSaved) { rules ->
            if (rules.any { it.id == rule.id }) {
                rules.map { if (it.id == rule.id) rule else it }
            } else {
                rules + rule
            }
        }
    }

    fun removeRule(uri: Uri, ruleId: String, onSaved: (Boolean) -> Unit) {
        changeRules(uri, onSaved) { rules -> rules.filterNot { it.id == ruleId } }
    }

    private fun changeRules(
        uri: Uri,
        onSaved: (Boolean) -> Unit,
        change: (List<FileTypeRule>) -> List<FileTypeRule>
    ) {
        viewModelScope.launch {
            val saved = operations.withLock {
                val updatedRules = withContext(Dispatchers.IO) {
                    val selected = if (uri == downloadsSource.folderUri) downloadsSettings.read() != null
                    else selections.contains(uri.toString())
                    if (!selected) return@withContext null

                    val rules = change(reader.readRules(uri))
                    val data = JSONArray()
                    for (rule in rules) {
                        data.put(JSONObject().apply {
                            put("id", rule.id)
                            put("type", rule.type.name)
                            put("extensions", rule.extensions.joinToString(","))
                            put("destination", rule.destination)
                            put("destinationId", rule.destinationId)
                        })
                    }
                    val saved = selections.edit().putString(backupRulesKey(uri), data.toString()).commit()
                    if (saved) rules else null
                }
                if (updatedRules != null) {
                    mutableFolders.value = mutableFolders.value?.map { folder ->
                        if (folder.uri == uri) folder.copy(rules = updatedRules) else folder
                    }
                }
                updatedRules != null
            }
            onSaved(saved)
        }
    }

    private fun updateFolders(onSaved: ((Int?) -> Unit)? = null, change: (suspend () -> Int?)? = null) {
        viewModelScope.launch {
            operations.withLock {
                val (updatedFolders, error) = withContext(Dispatchers.IO) {
                    importExistingGrants()
                    val error = change?.invoke()
                    reader.readFolders() to error
                }
                mutableFolders.value = updatedFolders
                if (onSaved != null) onSaved(error)
                else if (change != null) mutableError.value = error
            }
        }
    }

    private fun importExistingGrants() {
        if (selections.getBoolean(BACKUP_FOLDERS_INITIALIZED, false)) return

        // Earlier versions used the system's persisted grants as the folder list.
        val editor = selections.edit()
        reader.readGrants().forEach { uri ->
            editor.putString(uri.toString(), reader.readFolderName(uri) ?: reader.fallbackName(uri))
        }
        editor.putBoolean(BACKUP_FOLDERS_INITIALIZED, true).commit()
    }

    private fun releaseReadGrant(uri: Uri) {
        if (uri !in reader.readGrants()) return

        try {
            resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
            // The grant can disappear between checking and releasing it.
        }
    }
}

private const val BACKUP_FOLDERS_INITIALIZED = "initialized"
private fun backupRulesKey(uri: Uri) = "rules/$uri"

internal class BackupFolderReader(private val context: Context) {
    private val resolver = context.contentResolver
    private val selections = context.getSharedPreferences("backup_folders", Context.MODE_PRIVATE)
    private val downloadsSource = DownloadsSource()
    private val downloadsSettings = DownloadsSettingsStore(context)

    fun readFolders(): List<BackupFolder> {
        val saved = selections.all
        val grants = readGrants()
        val selectedFolders = saved.mapNotNull { (key, savedName) ->
            if (savedName is String && key.startsWith("content://")) Uri.parse(key) to savedName else null
        }.toMap()
        val folders = selectedFolders.map { (uri, name) -> readSelectedFolder(uri, name, grants) }
        // Older installs used the grants as their folder list before the first preferences import.
        val legacyFolders = if (saved[BACKUP_FOLDERS_INITIALIZED] != true) {
            (grants - selectedFolders.keys).map { uri -> readSelectedFolder(uri, fallbackName(uri), grants) }
        } else {
            emptyList()
        }
        return (folders + legacyFolders + listOfNotNull(readDownloads())).sortedBy { it.name.lowercase() }
    }

    fun readFolder(uri: Uri): BackupFolder? {
        if (uri == downloadsSource.folderUri) return readDownloads()
        val name = selections.getString(uri.toString(), null) ?: return null
        return readSelectedFolder(uri, name, readGrants())
    }

    private fun readSelectedFolder(uri: Uri, savedName: String, grants: Set<Uri>): BackupFolder {
        val currentName = if (uri in grants) readFolderName(uri) else null
        return BackupFolder(uri, currentName ?: savedName, currentName != null, readRules(uri))
    }

    private fun readDownloads(): BackupFolder? =
        downloadsSettings.read()?.let { config ->
            val uri = downloadsSource.folderUri
            BackupFolder(
                uri,
                context.getString(R.string.downloads_folder),
                downloadsSource.isAccessible(),
                readRules(uri),
                config
            )
        }

    fun readRules(uri: Uri): List<FileTypeRule> {
        val stored = selections.getString(backupRulesKey(uri), null) ?: return emptyList()
        val data = JSONArray(stored)
        return List(data.length()) { index ->
            val rule = data.getJSONObject(index)
            FileTypeRule(
                id = rule.getString("id"),
                type = FileType.valueOf(rule.getString("type")),
                extensions = parseExtensions(rule.getString("extensions")).orEmpty(),
                destination = rule.optString("destination").ifBlank { null },
                destinationId = rule.optString("destinationId").ifBlank { null }
            )
        }
    }

    fun readGrants(): Set<Uri> = resolver.persistedUriPermissions
        .filter { it.isReadPermission }
        .map { it.uri }
        .toSet()

    fun readFolderName(uri: Uri): String? = runCatching {
        val document = DocumentsContract.buildDocumentUriUsingTree(
            uri, DocumentsContract.getTreeDocumentId(uri)
        )
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        resolver.query(document, columns, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            if (cursor.getString(1) != DocumentsContract.Document.MIME_TYPE_DIR) return@use null
            cursor.getString(0)?.takeIf { it.isNotBlank() } ?: fallbackName(uri)
        }
    }.getOrNull()

    fun fallbackName(uri: Uri): String {
        val name = DocumentsContract.getTreeDocumentId(uri).substringAfter(':').trimEnd('/')
            .substringAfterLast('/')
        return name.ifBlank { context.getString(R.string.selected_folder) }
    }
}
