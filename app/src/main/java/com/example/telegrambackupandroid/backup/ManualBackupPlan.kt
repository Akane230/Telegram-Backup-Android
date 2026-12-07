package com.example.telegrambackupandroid.backup

import com.example.telegrambackupandroid.telegram.findDestination
import com.example.telegrambackupandroid.telegram.TelegramDestination

internal const val MAX_TELEGRAM_DOCUMENT_BYTES = 50_000_000L

internal data class BackupItem(val row: PreviewRow, val target: TelegramDestination?)

internal fun planManualBackup(
    rows: List<PreviewRow>,
    destinations: List<TelegramDestination>
): List<BackupItem> = rows.map { row ->
    val rule = (row.outcome as? PreviewOutcome.MatchedRule)?.rule
    val destination = if (row.uploadDocument != null) rule?.findDestination(destinations) else null
    BackupItem(row, destination)
}

internal fun BackupItem.canUpload(): Boolean {
    val document = row.uploadDocument ?: return false
    return target != null && (document.size ?: 0L) <= MAX_TELEGRAM_DOCUMENT_BYTES
}

internal fun telegramChatKey(chatId: Long, botId: String): String =
    if (chatId > 0) "chat:$chatId/bot:$botId" else "chat:$chatId"

internal enum class BackupResult {
    SENDING,
    SENT,
    RULE_SKIP,
    NO_RULE,
    EXCLUDED,
    UNREADABLE,
    DESTINATION_MISSING,
    TOO_LARGE,
    ALREADY_SENT,
    UNCONFIRMED,
    PREVIOUS_UNCONFIRMED,
    NETWORK_FAILED,
    TELEGRAM_REJECTED,
    RATE_LIMITED,
    EXISTING_AT_SETUP
}

internal data class TelegramUploadResult(val status: BackupResult, val messageId: Long? = null)

internal fun classifyTelegramReply(code: Int, ok: Boolean?, messageId: Long?): TelegramUploadResult =
    when {
        code == 413 -> TelegramUploadResult(BackupResult.TOO_LARGE)
        code == 429 -> TelegramUploadResult(BackupResult.RATE_LIMITED)
        code in 200..299 && ok == true && messageId != null && messageId > 0 ->
            TelegramUploadResult(BackupResult.SENT, messageId)
        ok == false || code in 400..499 -> TelegramUploadResult(BackupResult.TELEGRAM_REJECTED)
        else -> TelegramUploadResult(BackupResult.UNCONFIRMED)
    }
