package com.example.telegrambackupandroid.telegram

import com.example.telegrambackupandroid.backup.FileType
import com.example.telegrambackupandroid.backup.FileTypeRule
import com.example.telegrambackupandroid.backup.resolveFileTypeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramDestinationTest {
    @Test
    fun twoRulesCanUseTheSameDestinationAfterItIsRenamed() {
        val photos = TelegramDestination("shared", "Camera archive", -1001234567890L)
        val images = FileTypeRule("images", FileType.IMAGES, destination = "Photos", destinationId = photos.id)
        val jpg = FileTypeRule("jpg", FileType.EXTENSIONS, listOf("jpg"), "Photos", photos.id)

        assertEquals(photos, images.findDestination(listOf(photos)))
        assertEquals(photos, jpg.findDestination(listOf(photos)))
    }

    @Test
    fun missingDestinationDoesNotResolveByNameOrFallThroughToAnotherRule() {
        val photos = TelegramDestination("new-id", "Photos", 123L)
        val existing = FileTypeRule("legacy", FileType.IMAGES, destination = "Photos")
        val linked = existing.copy(id = "linked", destinationId = photos.id)
        val rule = resolveFileTypeRule(listOf(existing, linked), "test.jpg", "image/jpeg")

        assertEquals(existing, rule)
        assertNull(rule?.findDestination(listOf(photos)))
        assertNull(linked.findDestination(emptyList()))
        assertNull(linked.copy(destinationId = "missing").findDestination(listOf(photos)))
    }

    @Test
    fun validatesSignedChatIdsAndTheBotTokenShape() {
        assertEquals(-1001234567890L, parseTelegramChatId(" -1001234567890 "))
        assertEquals(123L, parseTelegramChatId("123"))
        assertNull(parseTelegramChatId("0"))
        assertNull(parseTelegramChatId("@channel"))
        assertNull(parseTelegramChatId("999999999999999999999"))
        assertTrue(isTelegramBotToken(" 17:synthetic_value "))
        assertFalse(isTelegramBotToken("invalid token"))
        assertFalse(isTelegramBotToken("17:"))
    }
}
