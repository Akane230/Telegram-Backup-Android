package com.example.telegrambackupandroid.backup

import com.example.telegrambackupandroid.telegram.TelegramDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualBackupTest {
    @Test
    fun planOnlyUploadsFilesWithAConfiguredDestinationWithinTheSizeLimit() {
        val chat = TelegramDestination("id", "Photos", -100123L)
        val rule = FileTypeRule("send", FileType.IMAGES, destination = chat.name, destinationId = chat.id)
        val photo = PreviewDocument("1", "photo.jpg", "image/jpeg", size = MAX_TELEGRAM_DOCUMENT_BYTES)
        val send = PreviewRow("photo.jpg", PreviewOutcome.MatchedRule(rule), photo)
        val large = send.copy(uploadDocument = photo.copy(size = MAX_TELEGRAM_DOCUMENT_BYTES + 1))
        val missing = send.copy(outcome = PreviewOutcome.MatchedRule(rule.copy(destinationId = "unknown")))
        val excluded = send.copy(outcome = PreviewOutcome.ExcludedFile, uploadDocument = null)
        val plan = planManualBackup(listOf(send, large, missing, excluded), listOf(chat))

        assertTrue(plan[0].canUpload())
        assertFalse(plan[1].canUpload())
        assertNull(plan[2].target)
        assertNull(plan[3].target)
    }

    @Test
    fun confirmationRequiresAnAcceptedMessageId() {
        assertEquals(TelegramUploadResult(BackupResult.SENT, 5), classifyTelegramReply(200, true, 5))
        assertEquals(BackupResult.UNCONFIRMED, classifyTelegramReply(200, true, 0).status)
        assertEquals(BackupResult.UNCONFIRMED, classifyTelegramReply(502, null, null).status)
        assertEquals(BackupResult.TELEGRAM_REJECTED, classifyTelegramReply(403, false, null).status)
        assertEquals(BackupResult.TOO_LARGE, classifyTelegramReply(413, null, null).status)
        assertEquals(BackupResult.RATE_LIMITED, classifyTelegramReply(429, false, null).status)
    }

    @Test
    fun privateChatsAreScopedToTheirBotAndGroupChatsAreShared() {
        assertFalse(telegramChatKey(123, "5") == telegramChatKey(123, "6"))
        assertEquals(telegramChatKey(-100123, "5"), telegramChatKey(-100123, "6"))
    }
}
