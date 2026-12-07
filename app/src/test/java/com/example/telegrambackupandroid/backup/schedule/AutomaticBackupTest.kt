package com.example.telegrambackupandroid.backup.schedule

import com.example.telegrambackupandroid.backup.FileType
import com.example.telegrambackupandroid.backup.FileTypeRule
import com.example.telegrambackupandroid.shouldRetryAutomaticBackup
import com.example.telegrambackupandroid.telegram.StoredTelegramDestination
import com.example.telegrambackupandroid.telegram.TelegramDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutomaticBackupTest {
    private val target = TelegramDestination("photos", "Photos", 123L)
    private val send = FileTypeRule("images", FileType.IMAGES, destination = target.name, destinationId = target.id)
    private val skip = FileTypeRule("audio", FileType.AUDIO)
    private val credentials = StoredTelegramDestination(target, "7:synthetic_input")

    @Test
    fun approvalChangesWhenRulesRoutingOrDownloadsScopeChanges() {
        val baseline = automaticBackupApproval(listOf(send, skip), "downloads-1", listOf(credentials))
        assertNotEquals(baseline, automaticBackupApproval(listOf(skip, send), "downloads-1", listOf(credentials)))
        assertNotEquals(baseline, automaticBackupApproval(listOf(send, skip), "downloads-2", listOf(credentials)))
        assertNotEquals(baseline, automaticBackupApproval(listOf(send, skip), "downloads-1", emptyList()))

        val changedChat = StoredTelegramDestination(target.copy(chatId = 456L), credentials.token)
        val changedBot = StoredTelegramDestination(target, "8:synthetic_input")
        assertNotEquals(baseline, automaticBackupApproval(listOf(send, skip), "downloads-1", listOf(changedChat)))
        assertNotEquals(baseline, automaticBackupApproval(listOf(send, skip), "downloads-1", listOf(changedBot)))

        val rotatedToken = StoredTelegramDestination(target, "7:replacement_input")
        assertEquals(baseline, automaticBackupApproval(listOf(send, skip), "downloads-1", listOf(rotatedToken)))
    }

    @Test
    fun allowsTwoRetriesPerScheduledCycle() {
        assertTrue(shouldRetryAutomaticBackup(0))
        assertTrue(shouldRetryAutomaticBackup(1))
        assertFalse(shouldRetryAutomaticBackup(2))
        assertFalse(shouldRetryAutomaticBackup(5))
    }
}
