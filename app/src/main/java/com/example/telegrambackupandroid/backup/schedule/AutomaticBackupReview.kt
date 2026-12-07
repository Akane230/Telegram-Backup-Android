package com.example.telegrambackupandroid.backup.schedule

import com.example.telegrambackupandroid.backup.FileTypeRule
import com.example.telegrambackupandroid.backup.PreviewOptions
import com.example.telegrambackupandroid.backup.PreviewOutcome
import com.example.telegrambackupandroid.backup.PreviewRow
import com.example.telegrambackupandroid.backup.parsePreviewExclusions
import com.example.telegrambackupandroid.source.BackupFolder
import com.example.telegrambackupandroid.telegram.StoredTelegramDestination
import com.example.telegrambackupandroid.telegram.TelegramDestination
import com.example.telegrambackupandroid.telegram.findDestination
import com.example.telegrambackupandroid.telegram.isTelegramBotToken
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException

internal data class AutomaticBackupScope(
    val folderUri: String,
    val rules: List<FileTypeRule>,
    val downloadsRevision: String?,
    val options: PreviewOptions
) {
    fun fingerprint(credentials: List<StoredTelegramDestination>): String {
        val saved = credentials.filter(StoredTelegramDestination::isValidForSchedule).associateBy { it.destination.id }
        val fields = buildList {
            add("preview-v2")
            add(folderUri)
            add(downloadsRevision.orEmpty())
            add(options.includeSubfolders.toString())
            add(options.excludedPaths.size.toString())
            addAll(options.excludedPaths.sorted())
            add(rules.size.toString())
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
}

internal fun BackupFolder.automaticBackupScope(options: PreviewOptions) =
    AutomaticBackupScope(uri.toString(), rules, downloads?.revision, options)

internal data class AutomaticBackupPreview(val rows: List<PreviewRow>, val review: AutomaticBackupReview?)

internal class AutomaticBackupReview private constructor(
    val scope: AutomaticBackupScope,
    val routes: List<Pair<FileTypeRule, TelegramDestination>>,
    val approval: String
) {
    private var invalidated = false

    // The scheduler serializes revalidation and saving for all reviews.
    fun revalidate(current: AutomaticBackupScope?, credentials: List<StoredTelegramDestination>): Boolean {
        if (!invalidated && (current == null || current != scope || approval != current.fingerprint(credentials))) {
            invalidated = true
        }
        return !invalidated
    }

    companion object {
        suspend fun scan(
            scope: AutomaticBackupScope,
            readDestinations: () -> List<StoredTelegramDestination>,
            scanFolder: suspend (PreviewOptions) -> List<PreviewRow>?
        ): AutomaticBackupPreview? {
            val options = scope.options
            if (parsePreviewExclusions(options.excludedPaths.joinToString("\n")) != options.excludedPaths) return null

            val credentials = try {
                readDestinations()
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                emptyList()
            }
            val rows = scanFolder(options) ?: return null
            if (rows.any { it.outcome == PreviewOutcome.UnreadableFolder }) return AutomaticBackupPreview(rows, null)

            val destinations = credentials.filter(StoredTelegramDestination::isValidForSchedule).map { it.destination }
            val sendRules = scope.rules.filter { it.destination != null }
            val routes = sendRules.mapNotNull { rule -> rule.findDestination(destinations)?.let { rule to it } }
            val review = if (routes.isNotEmpty() && routes.size == sendRules.size) {
                AutomaticBackupReview(scope, routes, scope.fingerprint(credentials))
            } else {
                null
            }
            return AutomaticBackupPreview(rows, review)
        }
    }
}

private fun StoredTelegramDestination.isValidForSchedule(): Boolean =
    destination.chatId != 0L && isTelegramBotToken(token)
