package com.example.telegrambackupandroid.source

import com.example.telegrambackupandroid.backup.buildBackupPreview
import com.example.telegrambackupandroid.backup.FileType
import com.example.telegrambackupandroid.backup.FileTypeRule
import com.example.telegrambackupandroid.backup.PreviewDocument
import com.example.telegrambackupandroid.backup.PreviewOptions
import com.example.telegrambackupandroid.backup.PreviewOutcome
import com.example.telegrambackupandroid.backup.PreviewRow
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.Test

class DownloadsConfigurationTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun baselineIncludesSubfoldersAndFailsIfAnyDirectoryCannotBeRead() {
        val children = mapOf(
            "" to listOf(
                PreviewDocument("old.jpg", "old.jpg", "image/jpeg", fileKey = "existing-image"),
                PreviewDocument("Album", "Album", null, isFolder = true)
            ),
            "Album" to listOf(PreviewDocument("Album/old.mp3", "old.mp3", "audio/mpeg"))
        )

        assertEquals(
            setOf("path:old.jpg", "file:existing-image", "path:Album/old.mp3"),
            snapshotExistingDownloads(children::get)
        )
        assertNull(snapshotExistingDownloads { children[it].takeIf { _ -> it == "" } })
    }

    @Test
    fun newOnlySkipsExistingPathsAndRenamesButUsesEditableRulesForNewFiles() {
        val images = FileTypeRule("image", FileType.IMAGES, destination = "Photos")
        val audio = FileTypeRule("audio", FileType.AUDIO)
        val options = PreviewOptions(false, emptySet())
        val baseline = setOf("path:old.jpg", "file:stable-file")
        val config = DownloadsConfiguration(DownloadsMode.NEW_ONLY, baseline, "test-revision")
        val oldPath = PreviewDocument("old.jpg", "old.jpg", "image/jpeg")
        val renamed = PreviewDocument("renamed.jpg", "renamed.jpg", "image/jpeg", fileKey = "stable-file")
        val newImage = PreviewDocument("new.jpg", "new.jpg", "image/jpeg")
        val newAudio = PreviewDocument("song.mp3", "song.mp3", "audio/mpeg")

        val rows = buildBackupPreview("", listOf(images, audio), options, config) {
            listOf(oldPath, renamed, newImage, newAudio)
        }

        assertEquals(
            listOf(
                PreviewRow("new.jpg", PreviewOutcome.MatchedRule(images), newImage),
                PreviewRow("old.jpg", PreviewOutcome.ExistingAtSetup),
                PreviewRow("renamed.jpg", PreviewOutcome.ExistingAtSetup),
                PreviewRow("song.mp3", PreviewOutcome.MatchedRule(audio))
            ),
            rows
        )
    }

    @Test
    fun includeExistingLetsOrdinaryRulesDecide() {
        val rule = FileTypeRule("photo", FileType.IMAGES, destination = "Photos")
        val document = PreviewDocument("old.jpg", "old.jpg", "image/jpeg")
        val config = DownloadsConfiguration(DownloadsMode.INCLUDE_EXISTING, emptySet(), "test-revision")
        val rows = buildBackupPreview("", listOf(rule), PreviewOptions(false, emptySet()), config) {
            listOf(document)
        }

        assertEquals(listOf(PreviewRow("old.jpg", PreviewOutcome.MatchedRule(rule), document)), rows)
    }

    @Test
    fun directDownloadsPathsStayUnderTheSelectedRoot() {
        val root = temporaryFolder.newFolder("Download").canonicalFile
        val child = File(File(root, "Album"), "photo.jpg")

        assertEquals(child, scopedDownloadPath(root, "Album/photo.jpg"))
        assertNull(scopedDownloadPath(root, "../Documents/report.pdf"))
        assertNull(scopedDownloadPath(root, "/Documents/report.pdf"))
        assertNull(scopedDownloadPath(root, "Album/../photo.jpg"))
    }
}
