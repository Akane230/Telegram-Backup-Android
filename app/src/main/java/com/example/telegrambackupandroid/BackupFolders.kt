package com.example.telegrambackupandroid

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class BackupFolder(val uri: Uri, val name: String, val accessible: Boolean)

internal class BackupFolders(application: Application) : AndroidViewModel(application) {
    private val resolver = application.contentResolver
    private val selections = application.getSharedPreferences("backup_folders", Context.MODE_PRIVATE)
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
        if (selections.edit().remove(uri.toString()).commit()) {
            releaseReadGrant(uri)
            null
        } else {
            R.string.folder_remove_error
        }
    }

    private fun updateFolders(change: (() -> Int?)? = null) {
        viewModelScope.launch {
            operations.withLock {
                val (updatedFolders, error) = withContext(Dispatchers.IO) {
                    importExistingGrants()
                    val error = change?.invoke()
                    readFolders() to error
                }
                mutableFolders.value = updatedFolders
                if (change != null) mutableError.value = error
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
        return selections.all.mapNotNull { (key, savedName) ->
            if (savedName !is String) return@mapNotNull null

            val uri = Uri.parse(key)
            val currentName = if (uri in grants) readFolderName(uri) else null
            BackupFolder(uri, currentName ?: savedName, accessible = currentName != null)
        }.sortedBy { it.name.lowercase() }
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
