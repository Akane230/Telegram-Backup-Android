package com.example.telegrambackupandroid.backup.schedule

import com.example.telegrambackupandroid.backup.FileType
import com.example.telegrambackupandroid.backup.FileTypeRule
import com.example.telegrambackupandroid.backup.PreviewOptions
import com.example.telegrambackupandroid.backup.PreviewOutcome
import com.example.telegrambackupandroid.backup.PreviewRow
import com.example.telegrambackupandroid.shouldRetryAutomaticBackup
import com.example.telegrambackupandroid.telegram.StoredTelegramDestination
import com.example.telegrambackupandroid.telegram.TelegramDestination
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutomaticBackupTest {
    private val target = TelegramDestination("photos", "Photos", 123L)
    private val send = FileTypeRule("images", FileType.IMAGES, destination = target.name, destinationId = target.id)
    private val skip = FileTypeRule("audio", FileType.AUDIO)
    private val credentials = StoredTelegramDestination(target, "7:synthetic_input")
    private val scope = AutomaticBackupScope(
        "content://folders/tree/downloads", listOf(send, skip), "downloads-1",
        PreviewOptions(includeSubfolders = true, excludedPaths = setOf("Cache", "Music/live.mp3"))
    )

    @Test
    fun onlyACompleteValidScanCanProduceAReview() = runBlocking {
        assertNull(AutomaticBackupReview.scan(scope, { listOf(credentials) }) { null })
        val invalid = scope.copy(options = PreviewOptions(false, setOf("../hidden")))
        assertNull(AutomaticBackupReview.scan(invalid, { listOf(credentials) }) { error("Invalid scan options") })

        val partialRows = listOf(PreviewRow("unreadable", PreviewOutcome.UnreadableFolder))
        val partial = checkNotNull(AutomaticBackupReview.scan(scope, { listOf(credentials) }) { partialRows })
        assertEquals(partialRows, partial.rows)
        assertNull(partial.review)

        val complete = checkNotNull(AutomaticBackupReview.scan(scope, { listOf(credentials) }) { scannedOptions ->
            assertEquals(scope.options, scannedOptions)
            emptyList()
        })
        assertTrue(complete.rows.isEmpty())
        assertEquals(listOf(send to target), checkNotNull(complete.review).routes)
    }

    @Test
    fun aReviewRequiresSendRulesWithValidExplicitRoutes() = runBlocking {
        val missingLink = send.copy(id = "video", type = FileType.VIDEO, destinationId = null)
        assertNull(AutomaticBackupReview.scan(scope.copy(rules = listOf(send, missingLink)), { listOf(credentials) }) {
            emptyList()
        }?.review)
        assertNull(AutomaticBackupReview.scan(scope.copy(rules = listOf(skip)), { listOf(credentials) }) { emptyList() }?.review)
        assertNull(AutomaticBackupReview.scan(scope, { emptyList() }) { emptyList() }?.review)
        val invalid = StoredTelegramDestination(target.copy(chatId = 0), credentials.token)
        assertNull(AutomaticBackupReview.scan(scope, { listOf(invalid) }) { emptyList() }?.review)
    }

    @Test
    fun changesToTheReviewedScopeRequireANewScanEvenIfSettingsAreRestored() = runBlocking {
        val changes = listOf(
            null,
            scope.copy(folderUri = "content://folders/tree/other"),
            scope.copy(rules = listOf(skip, send)),
            scope.copy(rules = listOf(send.copy(destinationId = "other"), skip)),
            scope.copy(downloadsRevision = "downloads-2"),
            scope.copy(options = scope.options.copy(includeSubfolders = false)),
            scope.copy(options = scope.options.copy(excludedPaths = setOf("Cache")))
        )
        for (changed in changes) {
            val reviewed = review()
            assertFalse(reviewed.revalidate(changed, listOf(credentials)))
            assertFalse(reviewed.revalidate(scope, listOf(credentials)))
        }
        assertTrue(review().revalidate(scope, listOf(credentials)))
    }

    @Test
    fun approvalTracksChatAndBotIdentityAndIgnoresExclusionOrder() = runBlocking {
        val changedChat = StoredTelegramDestination(target.copy(chatId = 456L), credentials.token)
        val changedBot = StoredTelegramDestination(target, "8:synthetic_input")
        assertFalse(review().revalidate(scope, listOf(changedChat)))
        assertFalse(review().revalidate(scope, listOf(changedBot)))
        assertFalse(review().revalidate(scope, emptyList()))

        val rotatedToken = StoredTelegramDestination(target, "7:replacement_input")
        val reordered = scope.copy(options = scope.options.copy(excludedPaths = setOf("Music/live.mp3", "Cache")))
        assertTrue(review().revalidate(reordered, listOf(rotatedToken)))
    }

    private suspend fun review(): AutomaticBackupReview =
        checkNotNull(AutomaticBackupReview.scan(scope, { listOf(credentials) }) { emptyList() }?.review)

    @Test
    fun allowsTwoRetriesPerScheduledCycle() {
        assertTrue(shouldRetryAutomaticBackup(0))
        assertTrue(shouldRetryAutomaticBackup(1))
        assertFalse(shouldRetryAutomaticBackup(2))
        assertFalse(shouldRetryAutomaticBackup(5))
    }
}
