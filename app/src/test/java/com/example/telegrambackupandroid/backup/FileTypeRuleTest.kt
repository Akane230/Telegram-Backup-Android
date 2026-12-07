package com.example.telegrambackupandroid.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileTypeRuleTest {
    @Test
    fun skipOverridesAnEarlierSendRule() {
        val send = FileTypeRule("send", FileType.IMAGES, destination = "Photos")
        val skip = FileTypeRule("skip", FileType.EXTENSIONS, listOf("jpg"))

        assertEquals(skip, resolveFileTypeRule(listOf(send, skip), "photo.JPG", "image/jpeg"))
    }

    @Test
    fun firstMatchingSendWinsAndAudioCanSend() {
        val first = FileTypeRule("audio", FileType.AUDIO, destination = "Music")
        val second = FileTypeRule("mp3", FileType.EXTENSIONS, listOf("mp3"), "Other")

        assertEquals(first, resolveFileTypeRule(listOf(first, second), "song.mp3", "AUDIO/MPEG"))
    }

    @Test
    fun unmatchedFilesHaveNoDestination() {
        val images = FileTypeRule("images", FileType.IMAGES, destination = "Photos")

        assertNull(resolveFileTypeRule(listOf(images), "song.mp3", "audio/mpeg"))
        assertNull(resolveFileTypeRule(emptyList(), "photo.jpg", "image/jpeg"))
    }

    @Test
    fun extensionInputNormalizesCaseAndSupportsCompoundExtensions() {
        val extensions = parseExtensions(" .JPG, png  .jpg, tar.gz ")
        val rule = FileTypeRule("extensions", FileType.EXTENSIONS, extensions.orEmpty())

        assertEquals(listOf("jpg", "png", "tar.gz"), extensions)
        assertEquals(rule, resolveFileTypeRule(listOf(rule), "archive.TAR.GZ", null))
        assertNull(resolveFileTypeRule(listOf(rule), "photo.jpg.tmp", null))
    }

    @Test
    fun invalidOrBlankExtensionInputCannotBeSaved() {
        assertNull(parseExtensions(" , "))
        assertNull(parseExtensions(".jpg, *.mp3"))
        assertNull(parseExtensions(".jpg, ../mp3"))
    }
}
