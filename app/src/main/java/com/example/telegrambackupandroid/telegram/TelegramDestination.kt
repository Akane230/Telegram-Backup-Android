package com.example.telegrambackupandroid.telegram

import com.example.telegrambackupandroid.backup.FileTypeRule

internal data class TelegramDestination(val id: String, val name: String, val chatId: Long)

internal class TelegramDestinationDraft(
    val id: String,
    val name: String,
    val chatId: String,
    val token: String
)

private val botTokenPattern = Regex("[0-9]+:[A-Za-z0-9_-]+")

internal fun parseTelegramChatId(input: String): Long? =
    input.trim().toLongOrNull()?.takeUnless { it == 0L }

internal fun isTelegramBotToken(input: String): Boolean = botTokenPattern.matches(input.trim())

internal fun FileTypeRule.findDestination(destinations: List<TelegramDestination>): TelegramDestination? {
    if (destination == null) return null
    return destinations.firstOrNull { it.id == destinationId }
}
