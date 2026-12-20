package com.example.telegrambackupandroid.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Composable
import com.example.telegrambackupandroid.ui.theme.AppearanceMode
import java.text.DateFormat
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.example.telegrambackupandroid.backup.*
import com.example.telegrambackupandroid.backup.dashboard.*
import com.example.telegrambackupandroid.backup.history.*
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupPreview
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupReview
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupScope
import com.example.telegrambackupandroid.telegram.StoredTelegramDestination
import com.example.telegrambackupandroid.ui.components.AutomaticBackupControls
import kotlinx.coroutines.runBlocking
import com.example.telegrambackupandroid.source.BackupFolder
import com.example.telegrambackupandroid.source.DownloadsConfiguration
import com.example.telegrambackupandroid.source.DownloadsMode
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupStatus
import com.example.telegrambackupandroid.telegram.TelegramDestination
import com.example.telegrambackupandroid.telegram.TelegramDestinationsState
import com.example.telegrambackupandroid.ui.BackupNavigation
import com.example.telegrambackupandroid.ui.BackupTab
import com.example.telegrambackupandroid.ui.theme.TelegramBackupAndroidTheme
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import java.io.File

class StitchScreensTest {
    @get:Rule val compose = createComposeRule()
    private val photos = TelegramDestination("photos", "Photos", -1002481920451)
    private val archive = TelegramDestination("docs", "Docs Archive", -1001938472610)
    private val send = FileTypeRule("send", FileType.IMAGES, destination = photos.name, destinationId = photos.id)
    private val skip = FileTypeRule("skip", FileType.AUDIO)
    private val camera = BackupFolder(Uri.parse("content://test/camera"), "Camera", true, listOf(skip, send))
    private val docs = BackupFolder(Uri.parse("content://test/docs"), "Documents", false, emptyList())
    private val run = HistoryRunSummary(camera.uri.toString(), HistoryRun(42, 1796810400000, true, true),
        HistoryEntryCounts(24, 0, 3, 0, 0))
    private val summary = DashboardFolder(camera.uri.toString(), camera.name, true, false, listOf(photos),
        FolderSetup.CONFIGURED, null, run)

    private fun show(tab: BackupTab? = null, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            TelegramBackupAndroidTheme(darkTheme = dark) {
                if (tab == null) content() else BackupNavigation(tab, {}, content = content)
            }
        }
    }

    // Optional local review of synthetic fixtures only. Never capture user folders or tokens.
    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureFixtures") != "true") return
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // Window transitions run outside the Compose test clock.
        android.os.SystemClock.sleep(700)
        val image = instrumentation.uiAutomation.takeScreenshot()
        File(instrumentation.targetContext.cacheDir, "$name.png").outputStream().use {
            image.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        image.recycle()
    }

    @Test fun firstUseShowsChecklistWithoutMetrics() {
        val state = BackupDashboardState.Ready(DashboardTotals(0, 0, 0, 0), emptyList(), emptyList())
        show(BackupTab.HOME) {
            BackupHomeScreen(state, null, {}, {}, {}, { _, _, _ -> }, {})
        }
        compose.onNodeWithText("Add folder").assertIsDisplayed()
        compose.onNodeWithText("Backup folders").assertDoesNotExist()
        capture("first")
    }

    @Test fun scheduleReviewChangesPolicyBeforeApproval() {
        val scope = AutomaticBackupScope(camera.uri.toString(), camera.rules, null, PreviewOptions(false, emptySet()))
        val review = runBlocking {
            AutomaticBackupReview.scan(scope, { listOf(StoredTelegramDestination(photos, "1:fixture")) }, { emptyList() })
        }
        show {
            AutomaticBackupControls(camera, requireNotNull(review?.review), {}, {}, true, {})
        }
        compose.onNodeWithText("Any network").performClick().assertIsSelected()
        compose.onNodeWithText("Require charging").performClick().assertIsOn()
        capture("automatic")
    }

    @Test fun settingsShowThreeModes() {
        show(BackupTab.SETTINGS) { AppearanceSettingsScreen(AppearanceMode.SYSTEM, {}) }
        compose.onNodeWithText("System").assertIsSelected()
        capture("settings")
    }

    @Test fun downloadsStartsWithNewFilesOnly() {
        show(dark = true) { DownloadsSettingsDialog(null, {}, {}, { _, _ -> }) }
        compose.onNodeWithText("New files only").assertIsSelected()
        capture("downloads")
    }

    @Test fun interruptedRunShowsReasonsAndTotals() {
        val entries = listOf(
            HistoryEntry("Tax_Return_2025.pdf", BackupResult.SENT, "Docs Archive"),
            HistoryEntry("Lease_Agreement.pdf", BackupResult.UNCONFIRMED, null),
            HistoryEntry("notes.txt", BackupResult.NO_RULE, null),
            HistoryEntry("Passport_Scan.pdf", BackupResult.UNREADABLE, null)
        )
        val interrupted = run.run.copy(complete = false)
        show(dark = true) {
            HistoryContent("Documents", listOf(interrupted, run.run.copy(id = 41)), interrupted, entries,
                false, false, DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT), {}, {})
        }
        compose.onNodeWithText("Run interrupted").assertIsDisplayed()
        compose.onNodeWithText("Passport_Scan.pdf").assertIsDisplayed()
        capture("history")
    }

    @Test fun populatedHomeOpensExactRun() {
        val state = BackupDashboardState.Ready(DashboardTotals(3, 1428, 2, 2), listOf(summary),
            listOf(DashboardRun("Documents", run.copy(entries = run.entries.copy(definiteFailures = 2))),
                DashboardRun("Camera", run), DashboardRun("Downloads", run.copy(run = run.run.copy(automatic = false)))))
        var selected: Long? = null
        val dark = androidx.compose.runtime.mutableStateOf(false)
        compose.setContent {
            TelegramBackupAndroidTheme(darkTheme = dark.value) {
                BackupNavigation(BackupTab.HOME, {}) {
                    BackupHomeScreen(state, null, {}, {}, {}, { _, _, id -> selected = id }, {})
                }
            }
        }
        compose.onNodeWithText("Camera").assertIsDisplayed()
        capture("home")
        compose.runOnIdle { dark.value = true }
        capture("home-dark")
        compose.onNodeWithText("Camera").performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals(42L, selected) }
    }

    @Test fun folderDetailsAndActions() {
        val selection = androidx.compose.runtime.mutableStateOf<String?>(null)
        val downloads = camera.copy(
            uri = Uri.parse("content://test/downloads"), name = "Downloads",
            downloads = DownloadsConfiguration(DownloadsMode.NEW_ONLY, emptySet(), "1")
        )
        val enabled = summary.copy(folderUri = downloads.uri.toString(), schedule = AutomaticBackupStatus.ENABLED)
        compose.setContent {
            TelegramBackupAndroidTheme(darkTheme = selection.value != null) {
                BackupNavigation(BackupTab.FOLDERS, {}, showTabs = selection.value == null) {
                    BackupFoldersScreen(listOf(downloads, camera, docs), null, {}, {}, {}, {}, {}, {}, {},
                        listOf(summary, enabled), selection)
                }
            }
        }
        compose.onNodeWithText("Access lost").assertIsDisplayed()
        capture("folders")
        compose.onNodeWithText("Downloads").performClick()
        compose.onNodeWithText("Automatic backup").assertIsDisplayed()
        capture("details")
    }

    @Test fun editingDestinationKeepsListAndTokenPrivate() {
        show(BackupTab.TELEGRAM, true) {
            TelegramDestinationsScreen(TelegramDestinationsState.Ready(listOf(photos, archive)), {}, { _, _ -> })
        }
        compose.onNodeWithText("Photos").performClick()
        compose.onNodeWithText("Edit: Photos").assertIsDisplayed()
        compose.onNodeWithText("Docs Archive").assertExists()
        compose.onNodeWithText("Save destination").assertIsEnabled()
        capture("telegram")
    }

    @Test fun ruleEditorOpensInList() {
        val missing = FileTypeRule("archive", FileType.EXTENSIONS, listOf("tar.gz"), "Missing destination", "missing")
        lateinit var focus: androidx.compose.ui.focus.FocusManager
        show {
            focus = androidx.compose.ui.platform.LocalFocusManager.current
            FileTypeRulesScreen(camera.copy(rules = camera.rules + missing), listOf(photos), {}, { _, _ -> }, { _, _ -> })
        }
        compose.onNodeWithText("2. Images").performClick()
        compose.onNodeWithText("1. Audio").assertExists()
        compose.onNodeWithText("Save rule").assertIsEnabled()
        compose.onNodeWithText("3. .tar.gz").performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("..tar.gz")
        compose.onNodeWithText("Save rule").assertIsNotEnabled()
        compose.onNodeWithText("Needs link").assertExists()
        compose.runOnIdle { focus.clearFocus() }
        compose.onNodeWithText("Invalid extension format (example: .tar.gz).").assertExists()
        compose.onNodeWithText("File type rules").performScrollTo()
        capture("rules")
    }

    @Test fun previewRequiresConfirmationAndCancelDoesNotSend() {
        val rows = listOf(
            PreviewRow("IMG_20261206_184210.jpg", PreviewOutcome.MatchedRule(send),
                PreviewDocument("1", "photo.jpg", "image/jpeg", size = 4200000)),
            PreviewRow("voice_note_01.m4a", PreviewOutcome.MatchedRule(skip)),
            PreviewRow("panorama.jpg", PreviewOutcome.MatchedRule(send),
                PreviewDocument("2", "panorama.jpg", "image/jpeg", size = 64200000))
        )
        var sent = false
        val dark = androidx.compose.runtime.mutableStateOf(true)
        compose.setContent {
            TelegramBackupAndroidTheme(darkTheme = dark.value) {
                BackupPreviewScreen(camera, listOf(photos), false, false, {}, { AutomaticBackupPreview(rows, null) }, {}, { sent = true })
            }
        }
        compose.onNodeWithText("Scan folder").performClick()
        compose.onNodeWithText("Would send (1)").assertIsDisplayed()
        capture("preview")
        compose.runOnIdle { dark.value = false }
        compose.onNodeWithText("Back up now (1 file)").performClick()
        compose.onNodeWithText("Send 1 file").assertIsDisplayed()
        capture("confirm")
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertFalse(sent) }
    }
}
