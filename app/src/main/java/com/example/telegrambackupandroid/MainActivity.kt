package com.example.telegrambackupandroid

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import com.example.telegrambackupandroid.backup.ManualBackup
import com.example.telegrambackupandroid.backup.dashboard.BackupDashboard
import com.example.telegrambackupandroid.backup.dashboard.BackupDashboardState
import com.example.telegrambackupandroid.source.BackupFolders
import com.example.telegrambackupandroid.source.BackupPreviewScanner
import com.example.telegrambackupandroid.telegram.TelegramDestinationStore
import com.example.telegrambackupandroid.telegram.TelegramDestinations
import com.example.telegrambackupandroid.telegram.TelegramDestinationsState
import com.example.telegrambackupandroid.ui.BackupNavigation
import com.example.telegrambackupandroid.ui.BackupTab
import com.example.telegrambackupandroid.ui.screens.AppearanceSettingsScreen
import com.example.telegrambackupandroid.ui.screens.BackupFoldersScreen
import com.example.telegrambackupandroid.ui.screens.BackupHistoryScreen
import com.example.telegrambackupandroid.ui.screens.BackupHomeScreen
import com.example.telegrambackupandroid.ui.screens.BackupPreviewScreen
import com.example.telegrambackupandroid.ui.screens.DownloadsSettingsDialog
import com.example.telegrambackupandroid.ui.screens.FileTypeRulesScreen
import com.example.telegrambackupandroid.ui.screens.TelegramDestinationsScreen
import com.example.telegrambackupandroid.ui.theme.AppearancePreferences
import com.example.telegrambackupandroid.ui.theme.AppearanceMode
import com.example.telegrambackupandroid.ui.theme.TelegramBackupAndroidTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class MainActivity : ComponentActivity() {
    private val backupFolders by viewModels<BackupFolders>()
    private val telegramDestinations by viewModels<TelegramDestinations>()
    private val manualBackup by viewModels<ManualBackup>()
    private val resumeRevision = MutableStateFlow(0L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val systemBars = WindowCompat.getInsetsController(window, window.decorView)
        val appearance = AppearancePreferences(applicationContext)
        val initialMode = appearance.readMode()
        setContent {
            val mode by appearance.mode.collectAsState(initial = initialMode)
            val darkTheme = mode.useDarkTheme(isSystemInDarkTheme())
            SideEffect {
                systemBars.isAppearanceLightStatusBars = !darkTheme
                systemBars.isAppearanceLightNavigationBars = !darkTheme
            }
            TelegramBackupAndroidTheme(darkTheme = darkTheme) {
                BackupApp(backupFolders, telegramDestinations, manualBackup, resumeRevision, mode, appearance::setMode)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        backupFolders.refresh()
        resumeRevision.value += 1
    }
}

@Composable
private fun BackupApp(
    backupFolders: BackupFolders,
    telegramDestinations: TelegramDestinations,
    manualBackup: ManualBackup,
    resumeRevision: StateFlow<Long>,
    appearance: AppearanceMode,
    onAppearanceChange: (AppearanceMode) -> Unit
) {
    val folders by backupFolders.folders.collectAsState()
    val error by backupFolders.error.collectAsState()
    val destinationState by telegramDestinations.state.collectAsState()
    val destinations = (destinationState as? TelegramDestinationsState.Ready)?.items.orEmpty()
    val context = LocalContext.current
    val dashboard = remember(context) { BackupDashboard(context.applicationContext) }
    var dashboardState by remember { mutableStateOf<BackupDashboardState>(BackupDashboardState.Loading) }
    var tab by rememberSaveable { mutableStateOf(BackupTab.HOME) }
    val selectedFolder = rememberSaveable { mutableStateOf<String?>(null) }
    var editingFolder by rememberSaveable { mutableStateOf<String?>(null) }
    var showAutomaticFirst by rememberSaveable { mutableStateOf(false) }
    var previewFolder by rememberSaveable { mutableStateOf<String?>(null) }
    var historyFolder by rememberSaveable { mutableStateOf<String?>(null) }
    var historyFolderName by rememberSaveable { mutableStateOf<String?>(null) }
    var historyRunId by rememberSaveable { mutableStateOf<Long?>(null) }
    var configuringDownloads by rememberSaveable { mutableStateOf(false) }
    val previewStateHolder = rememberSaveableStateHolder()
    val tabStateHolder = rememberSaveableStateHolder()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(backupFolders::add)
    }
    val folder = folders?.firstOrNull { it.uri.toString() == editingFolder }
    val preview = folders?.firstOrNull { it.uri.toString() == previewFolder }
    val historyUri = historyFolder
    val openHistory: (String, String, Long?) -> Unit = { uri, name, id ->
        historyFolder = uri
        historyFolderName = name
        historyRunId = id
    }

    if (historyUri != null) {
        val closeHistory = {
            historyFolder = null
            historyFolderName = null
            historyRunId = null
        }
        BackHandler(onBack = closeHistory)
        key(historyUri, historyRunId) {
            BackupHistoryScreen(
                folderUri = Uri.parse(historyUri),
                folderName = historyFolderName ?: stringResource(R.string.selected_folder),
                backup = manualBackup,
                initialRunId = historyRunId,
                onBack = closeHistory
            )
        }
    } else if (preview != null) {
        val progress by manualBackup.progress.collectAsState()
        val scanner = remember(context) { BackupPreviewScanner(context.contentResolver) }
        val destinationStore = remember(context) { TelegramDestinationStore(context) }
        val closePreview = {
            previewStateHolder.removeState(preview.uri.toString())
            previewFolder = null
        }
        BackHandler(onBack = closePreview)
        previewStateHolder.SaveableStateProvider(preview.uri.toString()) {
            BackupPreviewScreen(
                folder = preview,
                showAutomaticFirst = showAutomaticFirst,
                destinations = destinations,
                backupRunning = progress != null,
                onBack = closePreview,
                onScan = { scanner.scanForReview(preview, it, destinationStore) },
                onHistory = { openHistory(preview.uri.toString(), preview.name, null) },
                onBackup = { items ->
                    if (manualBackup.start(preview, items)) {
                        openHistory(preview.uri.toString(), preview.name, null)
                    }
                }
            )
        }
    } else if (folder != null) {
        val closeRules = { editingFolder = null }
        BackHandler(onBack = closeRules)
        FileTypeRulesScreen(
            folder = folder,
            destinations = destinations,
            onBack = closeRules,
            onSave = { rule, result -> backupFolders.saveRule(folder.uri, rule, result) },
            onRemove = { rule, result -> backupFolders.removeRule(folder.uri, rule.id, result) }
        )
    } else {
        BackHandler(enabled = tab != BackupTab.HOME) { tab = BackupTab.HOME }
        val inDetails = tab == BackupTab.FOLDERS && folders?.any { it.uri.toString() == selectedFolder.value } == true
        BackupNavigation(tab, onSelect = { tab = it }, showTabs = !inDetails) {
            tabStateHolder.SaveableStateProvider(tab.name) {
                var retry by remember { mutableStateOf(0L) }
                if (tab == BackupTab.HOME || tab == BackupTab.FOLDERS) {
                    val resumed by resumeRevision.collectAsState()
                    val resultsVersion by manualBackup.historyRevision.collectAsState()
                    LaunchedEffect(dashboard, folders, destinationState, resumed, resultsVersion, retry) {
                        dashboard.load().collect { next ->
                            if (next != BackupDashboardState.Loading || dashboardState !is BackupDashboardState.Ready) {
                                dashboardState = next
                            }
                        }
                    }
                }
                when (tab) {
                    BackupTab.HOME -> {
                        BackupHomeScreen(
                            state = dashboardState,
                            folderError = error?.let { stringResource(it) },
                            onAddFolder = { picker.launch(null) },
                            onManageFolders = { tab = BackupTab.FOLDERS },
                            onManageDestinations = { tab = BackupTab.TELEGRAM },
                            onOpenRun = openHistory,
                            onRetry = { retry += 1 }
                        )
                    }
                    BackupTab.FOLDERS -> BackupFoldersScreen(
                        folders = folders,
                        selection = selectedFolder,
                        summaries = (dashboardState as? BackupDashboardState.Ready)?.folders.orEmpty(),
                        error = error?.let { stringResource(it) },
                        onAddFolder = { picker.launch(null) },
                        onRemoveFolder = { backupFolders.remove(it.uri) },
                        onEditRules = { editingFolder = it.uri.toString() },
                        onHistory = { openHistory(it.uri.toString(), it.name, null) },
                        onPreview = {
                            showAutomaticFirst = false
                            previewFolder = it.uri.toString()
                        },
                        onAutomatic = {
                            showAutomaticFirst = true
                            previewFolder = it.uri.toString()
                        },
                        onConfigureDownloads = { configuringDownloads = true }
                    )
                    BackupTab.TELEGRAM -> TelegramDestinationsScreen(
                        state = destinationState,
                        onRetry = telegramDestinations::reload,
                        onSave = telegramDestinations::save
                    )
                    BackupTab.SETTINGS -> AppearanceSettingsScreen(appearance, onAppearanceChange)
                }
            }
        }
    }
    if (configuringDownloads) {
        DownloadsSettingsDialog(
            initial = folders?.firstNotNullOfOrNull { it.downloads?.mode },
            onPickFolder = {
                configuringDownloads = false
                picker.launch(null)
            },
            onDismiss = { configuringDownloads = false },
            onSave = backupFolders::configureDownloads
        )
    }
}
