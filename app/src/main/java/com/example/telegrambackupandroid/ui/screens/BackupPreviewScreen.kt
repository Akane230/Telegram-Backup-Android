package com.example.telegrambackupandroid.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import com.example.telegrambackupandroid.ui.components.NeonAlertDialog
import com.example.telegrambackupandroid.ui.components.NeonButton
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import com.example.telegrambackupandroid.ui.components.NeonTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.telegrambackupandroid.backup.BackupItem
import com.example.telegrambackupandroid.backup.canUpload
import com.example.telegrambackupandroid.backup.MAX_TELEGRAM_DOCUMENT_BYTES
import com.example.telegrambackupandroid.backup.parsePreviewExclusions
import com.example.telegrambackupandroid.backup.planManualBackup
import com.example.telegrambackupandroid.backup.PreviewOptions
import com.example.telegrambackupandroid.backup.PreviewOutcome
import com.example.telegrambackupandroid.backup.PreviewRow
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupPreview
import com.example.telegrambackupandroid.R
import com.example.telegrambackupandroid.source.BackupFolder
import com.example.telegrambackupandroid.telegram.findDestination
import com.example.telegrambackupandroid.telegram.TelegramDestination
import com.example.telegrambackupandroid.ui.components.AutomaticBackupControls
import kotlinx.coroutines.CancellationException

private sealed interface PreviewState {
    data object Ready : PreviewState
    class Scanning(val options: PreviewOptions) : PreviewState
    data object Unavailable : PreviewState
    data class Results(val preview: AutomaticBackupPreview) : PreviewState
}

@Composable
internal fun BackupPreviewScreen(
    folder: BackupFolder,
    destinations: List<TelegramDestination>,
    backupRunning: Boolean,
    onBack: () -> Unit,
    onScan: suspend (PreviewOptions) -> AutomaticBackupPreview?,
    onHistory: () -> Unit,
    onBackup: (List<BackupItem>) -> Unit
) {
    var includeSubfolders by rememberSaveable { mutableStateOf(false) }
    var exclusionsText by rememberSaveable { mutableStateOf("") }
    var state by remember(folder.uri, folder.accessible, folder.rules, folder.downloads?.revision, destinations) {
        mutableStateOf<PreviewState>(PreviewState.Ready)
    }
    var pendingBackup by remember { mutableStateOf<List<BackupItem>?>(null) }
    val excludedPaths = remember(exclusionsText) { parsePreviewExclusions(exclusionsText) }
    val preview = (state as? PreviewState.Results)?.preview
    val plan = remember(preview?.rows, destinations) { planManualBackup(preview?.rows.orEmpty(), destinations) }
    val scanning = state as? PreviewState.Scanning

    LaunchedEffect(scanning) {
        if (scanning == null) return@LaunchedEffect
        val result = try {
            onScan(scanning.options)
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            null
        }
        if (state === scanning) {
            state = if (result == null) PreviewState.Unavailable else PreviewState.Results(result)
        }
    }

    Scaffold(modifier = Modifier.fillMaxSize()) { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(insets).imePadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TextButton(onClick = onBack) { Text(stringResource(R.string.back_to_folders)) }
                Text(stringResource(R.string.backup_preview), style = MaterialTheme.typography.headlineMedium)
                Text(folder.name, style = MaterialTheme.typography.titleMedium)
                folder.downloads?.let { Text(stringResource(it.mode.label)) }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().toggleable(
                        value = includeSubfolders,
                        role = Role.Checkbox,
                        onValueChange = {
                            includeSubfolders = it
                            state = PreviewState.Ready
                        }
                    ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = includeSubfolders, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                    Text(stringResource(R.string.preview_include_subfolders))
                }
            }
            item {
                NeonTextField(
                    value = exclusionsText,
                    onValueChange = {
                        exclusionsText = it
                        state = PreviewState.Ready
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.preview_exclusions)) },
                    supportingText = {
                        Text(
                            stringResource(
                                if (excludedPaths == null) R.string.preview_invalid_exclusion
                                else R.string.preview_exclusion_hint
                            )
                        )
                    },
                    isError = excludedPaths == null,
                    minLines = 2
                )
            }
            item {
                NeonButton(
                    enabled = folder.accessible && excludedPaths != null && scanning == null,
                    onClick = {
                        if (excludedPaths != null) state = PreviewState.Scanning(PreviewOptions(includeSubfolders, excludedPaths))
                    }
                ) { Text(stringResource(R.string.preview_scan)) }
                TextButton(onClick = onHistory) { Text(stringResource(R.string.backup_history_title)) }
            }
            if (preview != null) {
                item {
                    NeonButton(
                        enabled = folder.accessible && !backupRunning && plan.any(BackupItem::canUpload),
                        onClick = { pendingBackup = plan }
                    ) { Text(stringResource(R.string.back_up_now)) }
                    if (backupRunning) Text(stringResource(R.string.backup_in_progress))
                }
            }
            item {
                AutomaticBackupControls(
                    folder = folder,
                    review = preview?.review,
                    onReviewRejected = {
                        val current = (state as? PreviewState.Results)?.preview
                        if (current != null && current.review === preview?.review) {
                            state = PreviewState.Results(current.copy(review = null))
                        }
                    },
                    onUseOptions = { saved ->
                        includeSubfolders = saved.includeSubfolders
                        exclusionsText = saved.excludedPaths.joinToString("\n")
                        state = if (folder.accessible) PreviewState.Scanning(saved) else PreviewState.Unavailable
                    }
                )
            }
            when (val current = state) {
                PreviewState.Ready -> {
                    if (!folder.accessible) {
                        item {
                            val message = if (folder.downloads == null) R.string.folder_unavailable
                                else R.string.downloads_unavailable
                            Text(stringResource(message), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                is PreviewState.Scanning -> item { Text(stringResource(R.string.preview_scanning)) }
                PreviewState.Unavailable -> item {
                    Text(stringResource(R.string.preview_unavailable), color = MaterialTheme.colorScheme.error)
                }
                is PreviewState.Results -> {
                    if (current.preview.rows.isEmpty()) {
                        item { Text(stringResource(R.string.preview_no_files)) }
                    }
                    items(current.preview.rows) { row -> PreviewFileRow(row, destinations) }
                }
            }
        }
    }
    pendingBackup?.let { items ->
        BackupConfirmation(
            items = items,
            canStart = folder.accessible && !backupRunning,
            onDismiss = { pendingBackup = null },
            onConfirm = {
                pendingBackup = null
                onBackup(items)
            }
        )
    }
}

@Composable
private fun BackupConfirmation(
    items: List<BackupItem>,
    canStart: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val eligible = items.filter(BackupItem::canUpload)
    val targets = eligible.mapNotNull { it.target }.distinctBy { it.id }
    NeonAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.back_up_now)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(stringResource(R.string.backup_confirm_files, eligible.size))
                targets.forEach { target ->
                    Text(stringResource(R.string.backup_confirm_chat, target.name, target.chatId.toString()))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = canStart) {
                Text(stringResource(R.string.backup_send_files))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        }
    )
}

@Composable
private fun PreviewFileRow(row: PreviewRow, destinations: List<TelegramDestination>) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(row.path, style = MaterialTheme.typography.titleMedium)
            when (val outcome = row.outcome) {
                is PreviewOutcome.MatchedRule -> {
                    val rule = outcome.rule
                    val label = rule.destination
                    val destination = rule.findDestination(destinations)
                    if (label == null) {
                        Text(stringResource(R.string.preview_skipped_by_rule, rule.matcherLabel()))
                    } else {
                        if ((row.uploadDocument?.size ?: 0L) > MAX_TELEGRAM_DOCUMENT_BYTES) {
                            Text(stringResource(R.string.backup_skipped_oversized))
                        } else if (destination != null) {
                            Text(stringResource(R.string.preview_would_send, destination.name))
                        } else {
                            Text(
                                stringResource(R.string.telegram_destination_blocked, label),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Text(stringResource(R.string.preview_matched_rule, rule.matcherLabel()))
                    }
                }
                PreviewOutcome.NoMatchingRule -> Text(stringResource(R.string.preview_no_matching_rule))
                PreviewOutcome.ExcludedFile -> Text(stringResource(R.string.preview_excluded_file))
                PreviewOutcome.ExcludedFolder -> Text(stringResource(R.string.preview_excluded_folder))
                PreviewOutcome.ExistingAtSetup -> Text(stringResource(R.string.downloads_skipped_existing))
                PreviewOutcome.UnreadableFolder -> Text(
                    stringResource(R.string.preview_unreadable_folder),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
