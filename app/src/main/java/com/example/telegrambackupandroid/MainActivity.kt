package com.example.telegrambackupandroid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.telegrambackupandroid.ui.theme.TelegramBackupAndroidTheme

class MainActivity : ComponentActivity() {
    private val backupFolders by viewModels<BackupFolders>()
    private val telegramDestinations by viewModels<TelegramDestinations>()
    private val manualBackup by viewModels<ManualBackup>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TelegramBackupAndroidTheme { BackupHome(backupFolders, telegramDestinations, manualBackup) } }
    }

    override fun onResume() {
        super.onResume()
        backupFolders.refresh()
    }
}

@Composable
private fun BackupHome(
    backupFolders: BackupFolders,
    telegramDestinations: TelegramDestinations,
    manualBackup: ManualBackup
) {
    val folders by backupFolders.folders.collectAsState()
    val error by backupFolders.error.collectAsState()
    val destinationState by telegramDestinations.state.collectAsState()
    val progress by manualBackup.progress.collectAsState()
    val destinations = (destinationState as? TelegramDestinationsState.Ready)?.items.orEmpty()
    var editingFolder by rememberSaveable { mutableStateOf<String?>(null) }
    var previewFolder by rememberSaveable { mutableStateOf<String?>(null) }
    var historyFolder by rememberSaveable { mutableStateOf<String?>(null) }
    var managingDestinations by rememberSaveable { mutableStateOf(false) }
    var configuringDownloads by rememberSaveable { mutableStateOf(false) }
    val previewStateHolder = rememberSaveableStateHolder()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(backupFolders::add)
    }
    val folder = folders?.firstOrNull { it.uri.toString() == editingFolder }
    val preview = folders?.firstOrNull { it.uri.toString() == previewFolder }
    val history = folders?.firstOrNull { it.uri.toString() == historyFolder }

    if (managingDestinations) {
        val closeDestinations = { managingDestinations = false }
        BackHandler(onBack = closeDestinations)
        TelegramDestinationsScreen(
            state = destinationState,
            onBack = closeDestinations,
            onRetry = telegramDestinations::reload,
            onSave = telegramDestinations::save
        )
    } else if (history != null) {
        val closeHistory = { historyFolder = null }
        BackHandler(onBack = closeHistory)
        BackupHistoryScreen(history, manualBackup, onBack = closeHistory)
    } else if (preview != null) {
        val context = LocalContext.current
        val scanner = remember(context) { BackupPreviewScanner(context.contentResolver) }
        val closePreview = {
            previewStateHolder.removeState(preview.uri.toString())
            previewFolder = null
        }
        BackHandler(onBack = closePreview)
        previewStateHolder.SaveableStateProvider(preview.uri.toString()) {
            BackupPreviewScreen(
                folder = preview,
                destinations = destinations,
                backupRunning = progress != null,
                onBack = closePreview,
                onScan = { scanner.scan(preview, it) },
                onHistory = { historyFolder = preview.uri.toString() },
                onBackup = { items ->
                    if (manualBackup.start(preview, items)) {
                        historyFolder = preview.uri.toString()
                    }
                }
            )
        }
    } else if (folder == null) {
        BackupHomeScreen(
            folders = folders,
            error = error?.let { stringResource(it) },
            onAddFolder = { picker.launch(null) },
            onRemoveFolder = { backupFolders.remove(it.uri) },
            onEditRules = { editingFolder = it.uri.toString() },
            onPreview = { previewFolder = it.uri.toString() },
            onManageDestinations = { managingDestinations = true },
            onConfigureDownloads = { configuringDownloads = true }
        )
    } else {
        val closeRules = { editingFolder = null }
        BackHandler(onBack = closeRules)
        FileTypeRulesScreen(
            folder = folder,
            destinations = destinations,
            onBack = closeRules,
            onSave = { rule, result -> backupFolders.saveRule(folder.uri, rule, result) },
            onRemove = { rule, result -> backupFolders.removeRule(folder.uri, rule.id, result) }
        )
    }
    if (configuringDownloads) {
        DownloadsSettingsDialog(
            initial = folders?.firstNotNullOfOrNull { it.downloads?.mode },
            onDismiss = { configuringDownloads = false },
            onSave = backupFolders::configureDownloads
        )
    }
}

@Composable
private fun BackupHomeScreen(
    folders: List<BackupFolder>?,
    error: String?,
    onAddFolder: () -> Unit,
    onRemoveFolder: (BackupFolder) -> Unit,
    onEditRules: (BackupFolder) -> Unit,
    onPreview: (BackupFolder) -> Unit,
    onManageDestinations: () -> Unit,
    onConfigureDownloads: () -> Unit
) {
    Scaffold(modifier = Modifier.fillMaxSize()) { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(insets).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Telegram Backup", style = MaterialTheme.typography.headlineLarge)
                    Text("Choose what to back up from this phone.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(stringResource(R.string.manual_backup_title), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.manual_backup_hint),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = onManageDestinations) {
                            Text(stringResource(R.string.telegram_destinations))
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Folders", style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f).padding(end = 8.dp))
                    Button(onClick = onAddFolder) { Text("Add folder") }
                }
            }
            if (error != null) {
                item { Text(error, color = MaterialTheme.colorScheme.error) }
            }
            if (folders == null) {
                item { Text(stringResource(R.string.loading_folders)) }
            } else if (folders.isEmpty()) {
                item {
                    Text("No folders added. Pick a folder to get started.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (folders != null && folders.none { it.downloads != null }) {
                item {
                    TextButton(onClick = onConfigureDownloads) {
                        Text(stringResource(R.string.downloads_add))
                    }
                }
            }
            items(folders.orEmpty(), key = { it.uri.toString() }) { folder ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(folder.name, style = MaterialTheme.typography.titleMedium)
                        folder.downloads?.let { Text(stringResource(it.mode.label)) }
                        if (!folder.accessible) {
                            Text(
                                stringResource(
                                    if (folder.downloads == null) R.string.folder_unavailable
                                    else R.string.downloads_unavailable
                                ),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        if (folder.downloads != null) {
                            TextButton(onClick = onConfigureDownloads) {
                                Text(stringResource(R.string.downloads_settings))
                            }
                        }
                        TextButton(onClick = { onEditRules(folder) }) {
                            Text(stringResource(R.string.file_type_rules))
                        }
                        TextButton(onClick = { onPreview(folder) }) {
                            Text(stringResource(R.string.backup_preview))
                        }
                        TextButton(onClick = { onRemoveFolder(folder) }) {
                            Text(stringResource(R.string.remove_folder))
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun BackupHomePreview() {
    TelegramBackupAndroidTheme { BackupHomeScreen(emptyList(), null, {}, {}, {}, {}, {}, {}) }
}

