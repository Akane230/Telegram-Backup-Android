package com.example.telegrambackupandroid.source

import android.content.ContentResolver
import android.net.Uri
import android.os.CancellationSignal
import android.os.OperationCanceledException
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.webkit.MimeTypeMap
import com.example.telegrambackupandroid.backup.buildBackupPreview
import com.example.telegrambackupandroid.backup.PreviewDocument
import com.example.telegrambackupandroid.backup.PreviewOptions
import com.example.telegrambackupandroid.backup.PreviewRow
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupPreview
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupReview
import com.example.telegrambackupandroid.backup.schedule.automaticBackupScope
import com.example.telegrambackupandroid.telegram.TelegramDestinationStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

internal class BackupPreviewScanner(private val resolver: ContentResolver) {
    private val downloads = DownloadsSource()

    suspend fun scanForReview(
        folder: BackupFolder,
        options: PreviewOptions,
        destinations: TelegramDestinationStore
    ): AutomaticBackupPreview? = withContext(Dispatchers.IO) {
        if (!folder.accessible) return@withContext null
        AutomaticBackupReview.scan(folder.automaticBackupScope(options), destinations::read) { scan(folder, it) }
    }

    suspend fun scan(folder: BackupFolder, options: PreviewOptions): List<PreviewRow>? =
        withContext(Dispatchers.IO) {
            if (folder.downloads != null) return@withContext downloads.scan(folder, options)
            suspendCancellableCoroutine { continuation ->
                val signal = CancellationSignal()
                continuation.invokeOnCancellation { signal.cancel() }
                val result = runCatching {
                    val root = DocumentsContract.getTreeDocumentId(folder.uri)
                    buildBackupPreview(root, folder.rules, options) { parent ->
                        readChildren(folder.uri, parent, signal)
                    }
                }
                continuation.resumeWith(result)
            }
        }

    private fun readChildren(
        tree: Uri,
        parent: String,
        signal: CancellationSignal
    ): List<PreviewDocument>? {
        signal.throwIfCanceled()
        return try {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
            resolver.query(children, COLUMNS, null, null, null, signal)?.use { cursor ->
                val extras = cursor.extras
                if (extras.getBoolean(DocumentsContract.EXTRA_LOADING) ||
                    extras.getString(DocumentsContract.EXTRA_ERROR) != null
                ) return null

                val idColumn = cursor.getColumnIndexOrThrow(Document.COLUMN_DOCUMENT_ID)
                val nameColumn = cursor.getColumnIndexOrThrow(Document.COLUMN_DISPLAY_NAME)
                val mimeColumn = cursor.getColumnIndexOrThrow(Document.COLUMN_MIME_TYPE)
                val sizeColumn = cursor.getColumnIndex(Document.COLUMN_SIZE)
                buildList {
                    while (cursor.moveToNext()) {
                        signal.throwIfCanceled()
                        val id = cursor.getString(idColumn) ?: return null
                        val name = cursor.getString(nameColumn) ?: return null
                        val mimeType = cursor.getString(mimeColumn)
                        val size = if (sizeColumn < 0 || cursor.isNull(sizeColumn)) null else cursor.getLong(sizeColumn)
                        add(
                            PreviewDocument(
                                id, name, effectiveMimeType(name, mimeType),
                                isFolder = mimeType == Document.MIME_TYPE_DIR,
                                size = size
                            )
                        )
                    }
                }
            }
        } catch (_: OperationCanceledException) {
            signal.throwIfCanceled()
            null
        } catch (_: RuntimeException) {
            // A provider can refuse access, go offline, or return incomplete metadata.
            null
        }
    }

    private fun effectiveMimeType(name: String, mimeType: String?): String? {
        if (!mimeType.isNullOrBlank() && !mimeType.equals("application/octet-stream", ignoreCase = true)) {
            return mimeType
        }
        val extension = name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
    }

    private companion object {
        val COLUMNS = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE
        )
    }
}
