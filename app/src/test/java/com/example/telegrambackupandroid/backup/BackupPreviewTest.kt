package com.example.telegrambackupandroid.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupPreviewTest {
    @Test
    fun reportsSendSkipAndUnmatchedReasonsForTopLevelFiles() {
        val images = FileTypeRule("images", FileType.IMAGES, destination = "Photos")
        val audio = FileTypeRule("audio", FileType.AUDIO)
        val rows = buildBackupPreview("root", listOf(images, audio), PreviewOptions(false, emptySet())) { parent ->
            assertEquals("root", parent)
            listOf(
                PreviewDocument("1", "song.mp3", "audio/mpeg"),
                PreviewDocument("2", "photo.jpg", "image/jpeg"),
                PreviewDocument("3", "notes.txt", "text/plain"),
                PreviewDocument("child", "Album", null, isFolder = true)
            )
        }

        assertEquals(
            listOf(
                PreviewRow("notes.txt", PreviewOutcome.NoMatchingRule),
                PreviewRow("photo.jpg", PreviewOutcome.MatchedRule(images), PreviewDocument("2", "photo.jpg", "image/jpeg")),
                PreviewRow("song.mp3", PreviewOutcome.MatchedRule(audio))
            ),
            rows
        )
    }

    @Test
    fun excludesExactFilePathsAndDoesNotScanExcludedFolders() {
        val options = PreviewOptions(true, setOf("Album/private.jpg", "Cache"))
        val images = FileTypeRule("images", FileType.IMAGES, destination = "Photos")
        val rows = buildBackupPreview("root", listOf(images), options) { parent ->
            when (parent) {
                "root" -> listOf(
                    PreviewDocument("album", "Album", null, isFolder = true),
                    PreviewDocument("cache", "Cache", null, isFolder = true),
                    PreviewDocument("1", "private.jpg", "image/jpeg")
                )
                "album" -> listOf(PreviewDocument("2", "private.jpg", "image/jpeg"))
                else -> error("Unexpected scan of $parent")
            }
        }

        assertEquals(
            listOf(
                PreviewRow("Album/private.jpg", PreviewOutcome.ExcludedFile),
                PreviewRow("Cache", PreviewOutcome.ExcludedFolder),
                PreviewRow(
                    "private.jpg", PreviewOutcome.MatchedRule(images), PreviewDocument("1", "private.jpg", "image/jpeg")
                )
            ),
            rows
        )
    }

    @Test
    fun reportsUnreadableFoldersWithoutDiscardingOtherResults() {
        val options = PreviewOptions(true, emptySet())
        val rows = buildBackupPreview("root", emptyList(), options) { parent ->
            if (parent == "root") listOf(
                PreviewDocument("child", "Unavailable", null, isFolder = true),
                PreviewDocument("root", "Cycle", null, isFolder = true),
                PreviewDocument("1", "notes.txt", "text/plain")
            ) else null
        }

        assertEquals(
            listOf(
                PreviewRow("Cycle", PreviewOutcome.UnreadableFolder),
                PreviewRow("notes.txt", PreviewOutcome.NoMatchingRule),
                PreviewRow("Unavailable", PreviewOutcome.UnreadableFolder)
            ),
            rows
        )
        assertNull(buildBackupPreview("root", emptyList(), options) { null })
    }

    @Test
    fun parsesNewlineSeparatedRelativeExclusionPaths() {
        assertEquals(setOf("Cache", "Album/private.jpg"), parsePreviewExclusions(" Cache/\r\n\nAlbum/private.jpg "))
        assertNull(parsePreviewExclusions("Album/../photo.jpg"))
        assertNull(parsePreviewExclusions("/photo.jpg"))
        assertNull(parsePreviewExclusions("Album//photo.jpg"))
    }
}
