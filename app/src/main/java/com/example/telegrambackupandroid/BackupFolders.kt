package com.example.telegrambackupandroid

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    private val operations = Mutex()
    private val mutableFolders = MutableStateFlow<List<BackupFolder>?>(null)
    private val mutableError = MutableStateFlow<Int?>(null)

    val folders = mutableFolders.asStateFlow()
    val error = mutableError.asStateFlow()

    fun refresh() = updateFolders()

    fun add(uri: Uri) = updateFolders {
        val alreadyGranted = uri in readGrants()
        try {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val key = uri.toString()
            val name = readFolderName(uri) ?: selections.getString(key, null) ?: fallbackName(uri)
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
        if (selections.edit().remove(uri.toString()).remove(rulesKey(uri)).commit()) {
            if (uri == downloadsSource.folderUri) {
                if (downloadsSettings.remove()) null else R.string.folder_remove_error
            } else {
                releaseReadGrant(uri)
                null
            }
        } else {
            R.string.folder_remove_error
        }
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

                    val rules = change(readRules(uri))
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
                    val saved = selections.edit().putString(rulesKey(uri), data.toString()).commit()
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
                    readFolders() to error
                }
                mutableFolders.value = updatedFolders
                if (onSaved != null) onSaved(error)
                else if (change != null) mutableError.value = error
            }
        }
    }

    private fun importExistingGrants() {
        if (selections.getBoolean(INITIALIZED, false)) return

        // Earlier versions used the system's persisted grants as the folder list.
        val editor = selections.edit()
        readGrants().forEach { uri ->
            editor.putString(uri.toString(), readFolderName(uri) ?: fallbackName(uri))
        }
        editor.putBoolean(INITIALIZED, true).commit()
    }

    private fun readFolders(): List<BackupFolder> {
        val grants = readGrants()
        val selectedFolders = selections.all.mapNotNull { (key, savedName) ->
            if (savedName !is String || !key.startsWith("content://")) return@mapNotNull null

            val uri = Uri.parse(key)
            val currentName = if (uri in grants) readFolderName(uri) else null
            BackupFolder(uri, currentName ?: savedName, currentName != null, readRules(uri))
        }
        val config = downloadsSettings.read()
        val downloadsFolder = config?.let {
            val uri = downloadsSource.folderUri
            BackupFolder(
                uri,
                getApplication<Application>().getString(R.string.downloads_folder),
                downloadsSource.isAccessible(),
                readRules(uri),
                config
            )
        }
        return (selectedFolders + listOfNotNull(downloadsFolder)).sortedBy { it.name.lowercase() }
    }

    private fun rulesKey(uri: Uri) = "rules/$uri"

    private fun readRules(uri: Uri): List<FileTypeRule> {
        val stored = selections.getString(rulesKey(uri), null) ?: return emptyList()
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

    private fun readGrants(): Set<Uri> = resolver.persistedUriPermissions
        .filter { it.isReadPermission }
        .map { it.uri }
        .toSet()

    private fun releaseReadGrant(uri: Uri) {
        if (uri !in readGrants()) return

        try {
            resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
            // The grant can disappear between checking and releasing it.
        }
    }

    private fun readFolderName(uri: Uri): String? = runCatching {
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

    private fun fallbackName(uri: Uri): String {
        val name = DocumentsContract.getTreeDocumentId(uri).substringAfter(':').trimEnd('/')
            .substringAfterLast('/')
        return name.ifBlank { getApplication<Application>().getString(R.string.selected_folder) }
    }

    private companion object {
        const val INITIALIZED = "initialized"
    }
}
