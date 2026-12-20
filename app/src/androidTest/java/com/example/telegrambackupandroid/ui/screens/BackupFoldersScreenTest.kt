package com.example.telegrambackupandroid.ui.screens

import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.telegrambackupandroid.source.BackupFolder
import com.example.telegrambackupandroid.ui.theme.TelegramBackupAndroidTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class BackupFoldersScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun searchAndDetailsKeepTheSelectedFolderAndQuery() {
        val camera = BackupFolder(Uri.parse("content://test/camera"), "Camera", true, emptyList())
        val docs = BackupFolder(Uri.parse("content://test/docs"), "Documents", false, emptyList())
        var history: BackupFolder? = null
        compose.setContent {
            TelegramBackupAndroidTheme(darkTheme = true) {
                BackupFoldersScreen(
                    folders = listOf(camera, docs),
                    error = null,
                    onAddFolder = {},
                    onRemoveFolder = {},
                    onEditRules = {},
                    onHistory = { history = it },
                    onPreview = {},
                    onAutomatic = {},
                    onConfigureDownloads = {}
                )
            }
        }
        compose.onNodeWithText("Search folders").performTextInput("cam")
        compose.onNodeWithText("Documents").assertDoesNotExist()
        compose.onNodeWithText("Camera").performClick()
        compose.onNodeWithText("Backup history").performClick()
        compose.runOnIdle { assertEquals(camera, history) }
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Documents").assertDoesNotExist()
        compose.onNodeWithContentDescription("Clear search").performClick()
        compose.onNodeWithText("Access lost").assertIsDisplayed()
    }
}
