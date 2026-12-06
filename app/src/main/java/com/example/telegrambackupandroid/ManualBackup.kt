package com.example.telegrambackupandroid

import android.app.Application
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class BackupProgress(val folder: Uri, val completed: Int, val total: Int)

internal class ManualBackup(application: Application) : AndroidViewModel(application) {
    private val resolver = application.contentResolver
    private val downloads = DownloadsSource()
    private val downloadsSettings = DownloadsSettingsStore(application)
    private val stagingDirectory = File(application.cacheDir, "manual-backup")
    private val credentials = TelegramDestinationStore(application)
    private val history = BackupHistory(application)
    private val client = TelegramDocumentClient()
    private val mutableProgress = MutableStateFlow<BackupProgress?>(null)
    private val mutableFailedFolder = MutableStateFlow<Uri?>(null)

    val progress = mutableProgress.asStateFlow()
    val failedFolder = mutableFailedFolder.asStateFlow()

    fun start(folder: BackupFolder, items: List<BackupItem>): Boolean {
        if (!folder.accessible || mutableProgress.value != null || items.none(BackupItem::canUpload)) return false

        mutableFailedFolder.value = null
        mutableProgress.value = BackupProgress(folder.uri, 0, items.size)
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    RUN_LOCK.withLock {
                        runBackup(folder, items)
                    }
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                mutableFailedFolder.value = folder.uri
            } finally {
                mutableProgress.value = null
            }
        }
        return true
    }

    suspend fun runsFor(folder: Uri): List<HistoryRun> =
        withContext(Dispatchers.IO) { history.runsFor(folder.toString()) }

    suspend fun entriesFor(run: Long): List<HistoryEntry> =
        withContext(Dispatchers.IO) { history.entriesFor(run) }

    private suspend fun runBackup(folder: BackupFolder, items: List<BackupItem>) {
        val run = history.startRun(folder.uri.toString())
        stagingDirectory.mkdirs()
        stagingDirectory.listFiles()?.filter { it.isFile && it.name.endsWith(".part") }?.forEach { it.delete() }
        val saved = try {
            credentials.read().associateBy { it.destination.id }
        } catch (_: Exception) {
            emptyMap()
        }
        for ((index, item) in items.withIndex()) {
            currentCoroutineContext().ensureActive()
            val record = item.target?.let { target ->
                saved[target.id]?.takeIf { it.destination.chatId == target.chatId }
            }
            processItem(run, folder, item, record)
            mutableProgress.value = BackupProgress(folder.uri, index + 1, items.size)
        }
        history.finishRun(run)
    }

    private suspend fun processItem(
        run: Long,
        folder: BackupFolder,
        item: BackupItem,
        record: StoredTelegramDestination?
    ) {
        val row = item.row
        val document = row.uploadDocument
        val destinationName = item.target?.name ?: (row.outcome as? PreviewOutcome.MatchedRule)?.rule?.destination
        if (document == null || record == null) {
            val reason = when (val outcome = row.outcome) {
                is PreviewOutcome.MatchedRule ->
                    if (outcome.rule.destination == null) BackupResult.RULE_SKIP else BackupResult.DESTINATION_MISSING
                PreviewOutcome.NoMatchingRule -> BackupResult.NO_RULE
                PreviewOutcome.ExcludedFile, PreviewOutcome.ExcludedFolder -> BackupResult.EXCLUDED
                PreviewOutcome.ExistingAtSetup -> BackupResult.EXISTING_AT_SETUP
                PreviewOutcome.UnreadableFolder -> BackupResult.UNREADABLE
            }
            history.record(run, row.path, reason, destinationName)
            return
        }

        if (document.size != null && document.size > MAX_TELEGRAM_DOCUMENT_BYTES) {
            history.record(run, row.path, BackupResult.TOO_LARGE, record.destination.name)
            return
        }

        val (source, documentKey) = if (folder.downloads != null) {
            val resolved = if (downloadsSettings.isCurrent(folder.downloads)) downloads.resolveFile(document.id) else null
            if (resolved == null) {
                history.record(run, row.path, BackupResult.UNREADABLE, record.destination.name)
                return
            }
            val (uri, currentDocument) = resolved
            if (folder.downloads.wasPresent(currentDocument)) {
                history.record(run, row.path, BackupResult.EXISTING_AT_SETUP, record.destination.name)
                return
            }
            if (document.fileKey != null && document.fileKey != currentDocument.fileKey) {
                history.record(run, row.path, BackupResult.UNREADABLE, record.destination.name)
                return
            }
            uri to uri.toString()
        } else {
            val tree = folder.uri
            DocumentsContract.buildDocumentUriUsingTree(tree, document.id) to
                DocumentsContract.buildDocumentUri(checkNotNull(tree.authority), document.id).toString()
        }

        val file = try {
            File.createTempFile("document-", ".part", stagingDirectory)
        } catch (_: IOException) {
            history.record(run, row.path, BackupResult.UNREADABLE, record.destination.name)
            return
        }
        try {
            val digest = try {
                stageDocument(source, file)
            } catch (_: IOException) {
                history.record(run, row.path, BackupResult.UNREADABLE, record.destination.name)
                return
            } catch (_: SecurityException) {
                history.record(run, row.path, BackupResult.UNREADABLE, record.destination.name)
                return
            }
            if (digest == null) {
                history.record(run, row.path, BackupResult.TOO_LARGE, record.destination.name)
                return
            }

            currentCoroutineContext().ensureActive()
            if (folder.downloads != null &&
                (!downloadsSettings.isCurrent(folder.downloads) || !downloads.hasPermission())
            ) {
                history.record(run, row.path, BackupResult.UNREADABLE, record.destination.name)
                return
            }
            val identity = UploadIdentity(
                document = documentKey,
                digest = digest,
                chat = telegramChatKey(record.destination.chatId, record.token.substringBefore(':'))
            )
            when (val claim = history.claimUpload(run, row.path, record.destination.name, identity)) {
                is UploadClaim.New -> {
                    val upload = client.send(file, document.name, record)
                    history.finishUpload(claim.id, upload)
                }
                UploadClaim.AlreadySent ->
                    history.record(run, row.path, BackupResult.ALREADY_SENT, record.destination.name)
                UploadClaim.Unconfirmed ->
                    history.record(run, row.path, BackupResult.PREVIOUS_UNCONFIRMED, record.destination.name)
            }
        } finally {
            file.delete()
        }
    }

    private suspend fun stageDocument(source: Uri, file: File): String? {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = resolver.openInputStream(source) ?: throw IOException("Document is unavailable")
        input.use {
            file.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var length = 0L
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val size = input.read(buffer)
                    if (size < 0) break
                    length += size
                    if (length > MAX_TELEGRAM_DOCUMENT_BYTES) return null
                    digest.update(buffer, 0, size)
                    output.write(buffer, 0, size)
                }
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        val RUN_LOCK = Mutex()
    }
}
