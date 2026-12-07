package com.example.telegrambackupandroid.backup

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.telegrambackupandroid.backup.history.BackupHistory
import com.example.telegrambackupandroid.backup.history.HistoryEntry
import com.example.telegrambackupandroid.backup.history.HistoryRun
import com.example.telegrambackupandroid.backup.history.UploadClaim
import com.example.telegrambackupandroid.backup.history.UploadIdentity
import com.example.telegrambackupandroid.source.BackupFolder
import com.example.telegrambackupandroid.source.DownloadsSettingsStore
import com.example.telegrambackupandroid.source.DownloadsSource
import com.example.telegrambackupandroid.telegram.StoredTelegramDestination
import com.example.telegrambackupandroid.telegram.TelegramDestinationStore
import com.example.telegrambackupandroid.telegram.TelegramDocumentClient
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class BackupProgress(val folder: Uri, val completed: Int, val total: Int)

internal class ManualBackup(application: Application) : AndroidViewModel(application) {
    private val credentials = TelegramDestinationStore(application)
    private val history = BackupHistory(application)
    private var requested = false
    private val mutableFailedFolder = MutableStateFlow<Uri?>(null)

    val progress = BackupRunner.progress
    val historyRevision = BackupRunner.historyRevision
    val failedFolder = mutableFailedFolder.asStateFlow()

    fun start(folder: BackupFolder, items: List<BackupItem>): Boolean {
        if (!folder.accessible || requested || progress.value != null || items.none(BackupItem::canUpload)) return false

        mutableFailedFolder.value = null
        requested = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val saved = try {
                        credentials.read()
                    } catch (_: Exception) {
                        emptyList()
                    }
                    BackupRunner(getApplication<Application>()).use { runner ->
                        runner.run(folder, items, saved)
                    }
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                mutableFailedFolder.value = folder.uri
            } finally {
                requested = false
            }
        }
        return true
    }

    suspend fun runsFor(folder: Uri): List<HistoryRun> =
        withContext(Dispatchers.IO) { history.runsFor(folder.toString()) }

    suspend fun entriesFor(run: Long): List<HistoryEntry> =
        withContext(Dispatchers.IO) { history.entriesFor(run) }
}

internal class BackupRunner(context: Context) : Closeable {
    private val resolver = context.contentResolver
    private val downloads = DownloadsSource()
    private val downloadsSettings = DownloadsSettingsStore(context)
    private val stagingDirectory = File(context.cacheDir, "manual-backup")
    private val history = BackupHistory(context)
    private val client = TelegramDocumentClient()

    // True means a definite network failure occurred and a later attempt is safe.
    suspend fun run(
        folder: BackupFolder,
        items: List<BackupItem>,
        credentials: List<StoredTelegramDestination>,
        automatic: Boolean = false,
        mayContinue: () -> Boolean = { true }
    ): Boolean = RUN_LOCK.withLock {
        if (!mayContinue()) return@withLock false
        mutableProgress.value = BackupProgress(folder.uri, 0, items.size)
        try {
            val run = history.startRun(folder.uri.toString(), automatic)
            stagingDirectory.mkdirs()
            stagingDirectory.listFiles()?.filter { it.isFile && it.name.endsWith(".part") }?.forEach { it.delete() }
            val saved = credentials.associateBy { it.destination.id }
            var networkFailure = false
            var attempted = 0
            for ((index, item) in items.withIndex()) {
                currentCoroutineContext().ensureActive()
                if (!mayContinue()) return@withLock false
                val record = item.target?.let { target ->
                    saved[target.id]?.takeIf { it.destination.chatId == target.chatId }
                }
                val upload = processItem(run, folder, item, record, automatic, mayContinue)
                mutableProgress.value = BackupProgress(folder.uri, index + 1, items.size)
                if (automatic && upload != null) {
                    attempted++
                    networkFailure = upload == BackupResult.NETWORK_FAILED
                    if (networkFailure || upload == BackupResult.RATE_LIMITED || attempted >= MAX_SCHEDULED_UPLOADS) break
                }
            }
            if (mayContinue()) history.finishRun(run)
            networkFailure && mayContinue()
        } finally {
            mutableProgress.value = null
            mutableHistoryRevision.value += 1
        }
    }

    override fun close() = history.close()

    private suspend fun processItem(
        run: Long,
        folder: BackupFolder,
        item: BackupItem,
        record: StoredTelegramDestination?,
        automatic: Boolean,
        mayContinue: () -> Boolean
    ): BackupResult? {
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
            if (!automatic || reason == BackupResult.UNREADABLE || reason == BackupResult.DESTINATION_MISSING) {
                history.record(run, row.path, reason, destinationName)
            }
            return null
        }

        if (document.size != null && document.size > MAX_TELEGRAM_DOCUMENT_BYTES) {
            if (!automatic) history.record(run, row.path, BackupResult.TOO_LARGE, record.destination.name)
            return null
        }

        val (source, documentKey) = if (folder.downloads != null) {
            val resolved = if (downloadsSettings.isCurrent(folder.downloads)) downloads.resolveFile(document.id) else null
            if (resolved == null) {
                history.record(run, row.path, BackupResult.UNREADABLE, record.destination.name)
                return null
            }
            val (uri, currentDocument) = resolved
            if (folder.downloads.wasPresent(currentDocument)) {
                if (!automatic) history.record(run, row.path, BackupResult.EXISTING_AT_SETUP, record.destination.name)
                return null
            }
            if (document.fileKey != null && document.fileKey != currentDocument.fileKey) {
                history.record(run, row.path, BackupResult.UNREADABLE, record.destination.name)
                return null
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
            return null
        }
        try {
            val digest = try {
                stageDocument(source, file)
            } catch (_: IOException) {
                history.record(run, row.path, BackupResult.UNREADABLE, record.destination.name)
                return null
            } catch (_: SecurityException) {
                history.record(run, row.path, BackupResult.UNREADABLE, record.destination.name)
                return null
            }
            if (digest == null) {
                history.record(run, row.path, BackupResult.TOO_LARGE, record.destination.name)
                return null
            }

            currentCoroutineContext().ensureActive()
            if (!mayContinue()) return null
            if (folder.downloads != null &&
                (!downloadsSettings.isCurrent(folder.downloads) || !downloads.hasPermission())
            ) {
                history.record(run, row.path, BackupResult.UNREADABLE, record.destination.name)
                return null
            }
            val identity = UploadIdentity(
                document = documentKey,
                digest = digest,
                chat = telegramChatKey(record.destination.chatId, record.token.substringBefore(':'))
            )
            return when (val claim = history.claimUpload(run, row.path, record.destination.name, identity)) {
                is UploadClaim.New -> {
                    val upload = client.send(file, document.name, record)
                    history.finishUpload(claim.id, upload)
                    upload.status
                }
                UploadClaim.AlreadySent -> {
                    if (!automatic) history.record(run, row.path, BackupResult.ALREADY_SENT, record.destination.name)
                    null
                }
                UploadClaim.Unconfirmed -> {
                    if (!automatic) history.record(run, row.path, BackupResult.PREVIOUS_UNCONFIRMED, record.destination.name)
                    null
                }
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

    companion object {
        private const val MAX_SCHEDULED_UPLOADS = 20
        private val RUN_LOCK = Mutex()
        private val mutableProgress = MutableStateFlow<BackupProgress?>(null)
        val progress = mutableProgress.asStateFlow()
        private val mutableHistoryRevision = MutableStateFlow(0L)
        val historyRevision = mutableHistoryRevision.asStateFlow()
    }
}
