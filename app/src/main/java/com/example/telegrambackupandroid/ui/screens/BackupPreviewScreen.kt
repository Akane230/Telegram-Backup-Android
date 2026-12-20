package com.example.telegrambackupandroid.ui.screens

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.telegrambackupandroid.R
import com.example.telegrambackupandroid.backup.BackupItem
import com.example.telegrambackupandroid.backup.MAX_TELEGRAM_DOCUMENT_BYTES
import com.example.telegrambackupandroid.backup.PreviewOptions
import com.example.telegrambackupandroid.backup.PreviewOutcome
import com.example.telegrambackupandroid.backup.canUpload
import com.example.telegrambackupandroid.backup.parsePreviewExclusions
import com.example.telegrambackupandroid.backup.planManualBackup
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupPreview
import com.example.telegrambackupandroid.source.BackupFolder
import com.example.telegrambackupandroid.telegram.TelegramDestination
import com.example.telegrambackupandroid.ui.components.AutomaticBackupControls
import com.example.telegrambackupandroid.ui.components.Caption
import com.example.telegrambackupandroid.ui.components.GroupRow
import com.example.telegrambackupandroid.ui.components.NeonButton
import com.example.telegrambackupandroid.ui.components.NeonListSurface
import com.example.telegrambackupandroid.ui.components.NeonPanel
import com.example.telegrambackupandroid.ui.components.NeonStatusChip
import com.example.telegrambackupandroid.ui.components.NeonTextField
import com.example.telegrambackupandroid.ui.components.Panel
import com.example.telegrambackupandroid.ui.components.RaisedAction
import com.example.telegrambackupandroid.ui.components.ResultRow
import com.example.telegrambackupandroid.ui.components.ScreenTitle
import com.example.telegrambackupandroid.ui.components.StatusTone
import com.example.telegrambackupandroid.ui.theme.NeonMono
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
    showAutomaticFirst: Boolean,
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
    val groups = remember(plan) {
        plan.groupBy { item ->
            val outcome = item.row.outcome
            when {
                item.canUpload() -> R.string.preview_ready
                outcome == PreviewOutcome.UnreadableFolder ||
                    (outcome is PreviewOutcome.MatchedRule && outcome.rule.destination != null) -> R.string.preview_attention
                else -> R.string.preview_skipped
            }
        }
    }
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

    val count = groups[R.string.preview_ready]?.size ?: 0
    var automatic by rememberSaveable { mutableStateOf(showAutomaticFirst) }
    var reviewingSchedule by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(preview, reviewingSchedule) {
        if (preview != null && reviewingSchedule) {
            automatic = true
            reviewingSchedule = false
        }
    }
    if (automatic) {
        AutomaticBackupControls(
            folder = folder,
            review = preview?.review,
            onDismiss = { automatic = false },
            onReviewRejected = {
                if (preview != null) state = PreviewState.Results(preview.copy(review = null))
            },
            onUseOptions = { saved ->
                automatic = false
                reviewingSchedule = true
                val options = saved ?: PreviewOptions(includeSubfolders, excludedPaths.orEmpty())
                includeSubfolders = options.includeSubfolders
                exclusionsText = options.excludedPaths.joinToString("\n")
                state = if (folder.accessible) PreviewState.Scanning(options) else PreviewState.Unavailable
            },
            canScan = excludedPaths != null && scanning == null
        )
    }
    Scaffold(
        bottomBar = {
            if (preview != null) {
                Surface(shadowElevation = 8.dp) {
                    Column(Modifier.navigationBarsPadding().padding(20.dp)) {
                        if (backupRunning) Caption(stringResource(R.string.backup_in_progress))
                        NeonButton(
                            modifier = Modifier.fillMaxWidth(),
                            enabled = folder.accessible && !backupRunning && count > 0,
                            onClick = { pendingBackup = plan }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, null)
                            Text(pluralStringResource(R.plurals.back_up_count, count, count), Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
        }
    ) { insets ->
        LazyColumn(
            Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).imePadding(),
            contentPadding = PaddingValues(20.dp)
        ) {
            item {
                ScreenTitle(stringResource(R.string.backup_preview), folder.name, onBack) {
                    if (preview?.rows?.any { it.outcome == PreviewOutcome.UnreadableFolder } == true) {
                        NeonStatusChip(stringResource(R.string.home_run_incomplete), StatusTone.WARNING)
                    }
                    if (preview != null) {
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { menu = true }) {
                                Icon(Icons.Filled.MoreVert, stringResource(R.string.more_actions))
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.automatic_backup_title)) },
                                    onClick = { menu = false; automatic = true })
                                DropdownMenuItem(text = { Text(stringResource(R.string.backup_history_title)) },
                                    onClick = { menu = false; onHistory() })
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                Panel {
                    Row(
                        Modifier.fillMaxWidth().toggleable(includeSubfolders, role = Role.Switch) {
                            includeSubfolders = it
                            state = PreviewState.Ready
                        }, verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.preview_include_subfolders), Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall)
                        Switch(includeSubfolders, onCheckedChange = null)
                    }
                    NeonTextField(
                        value = exclusionsText,
                        onValueChange = { exclusionsText = it; state = PreviewState.Ready },
                        label = { Text(stringResource(R.string.preview_exclusions)) },
                        isError = excludedPaths == null,
                        minLines = 2
                    )
                    if (preview == null) {
                        Caption(stringResource(if (excludedPaths == null) R.string.preview_invalid_exclusion else R.string.preview_exclusion_hint))
                        folder.downloads?.let { Caption(stringResource(it.mode.label)) }
                        NeonButton(
                            modifier = Modifier.fillMaxWidth(),
                            enabled = folder.accessible && excludedPaths != null && scanning == null,
                            onClick = {
                                if (excludedPaths != null) state = PreviewState.Scanning(PreviewOptions(includeSubfolders, excludedPaths))
                            }
                        ) { Text(stringResource(R.string.preview_scan)) }
                    }
                }
                Spacer(Modifier.height(20.dp))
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
                    val order = listOf(R.string.preview_ready, R.string.preview_skipped, R.string.preview_attention)
                        .filter { it in groups }
                    for (heading in order) {
                        val group = groups.getValue(heading)
                        item {
                            GroupRow(heading == order.first(), false, header = true) {
                                Text(stringResource(heading, group.size), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                                if (heading == R.string.preview_ready) {
                                    val targets = remember(group) { group.mapNotNull { it.target?.name }.distinct() }
                                    if (targets.size == 1) Text(stringResource(R.string.to_target, targets.first()),
                                        Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                        itemsIndexed(group) { index, item ->
                            GroupRow(false, heading == order.last() && index == group.lastIndex) { PreviewFileRow(item) }
                        }
                    }
                }
            }
            if (preview == null) item {
                Column(Modifier.padding(top = 12.dp)) {
                    TextButton(onClick = { automatic = true }) { Text(stringResource(R.string.automatic_backup_title)) }
                    TextButton(onClick = onHistory) { Text(stringResource(R.string.backup_history_title)) }
                }
            }
        }
    }
    pendingBackup?.let { items ->
        BackupConfirmation(
            folderName = folder.name,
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
    folderName: String,
    items: List<BackupItem>,
    canStart: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val eligible = items.filter(BackupItem::canUpload)
    val targets = eligible.mapNotNull { it.target }.distinctBy { it.id }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(Modifier.safeDrawingPadding().widthIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(20.dp)) {
            NeonPanel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    ScreenTitle(stringResource(R.string.backup_send_files),
                        pluralStringResource(R.plurals.eligible_files, eligible.size, folderName, eligible.size)) {
                        RaisedAction(Icons.Filled.Close, android.R.string.cancel, onDismiss, true)
                    }
                    NeonListSurface {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            targets.forEach { target ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(target.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                                    Text(target.chatId.toString(), style = NeonMono)
                                }
                            }
                            HorizontalDivider()
                            val sizes = eligible.mapNotNull { it.row.uploadDocument?.size }
                            Row {
                                Caption(stringResource(R.string.total_size))
                                Spacer(Modifier.weight(1f))
                                Text(if (sizes.size == eligible.size) Formatter.formatFileSize(LocalContext.current, sizes.sum())
                                    else stringResource(R.string.size_unknown), style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                    Caption(stringResource(R.string.backup_confirm_files, eligible.size))
                    NeonButton(onClick = onConfirm, enabled = canStart, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.AutoMirrored.Filled.Send, null)
                        Text(pluralStringResource(R.plurals.send_count, eligible.size, eligible.size), Modifier.padding(start = 8.dp))
                    }
                    RaisedAction(null, android.R.string.cancel, onDismiss, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun PreviewFileRow(item: BackupItem) {
    val row = item.row
    val bytes = row.uploadDocument?.size
    val size = bytes?.let { Formatter.formatFileSize(LocalContext.current, it) }
    val outcome = row.outcome
    val detail = when (outcome) {
        is PreviewOutcome.MatchedRule -> when {
            outcome.rule.destination == null -> stringResource(R.string.preview_skipped_by_rule, outcome.rule.matcherLabel())
            bytes != null && bytes > MAX_TELEGRAM_DOCUMENT_BYTES -> stringResource(R.string.over_limit)
            item.target != null -> item.target.name
            row.uploadDocument == null -> stringResource(R.string.backup_failed_unreadable)
            else -> stringResource(R.string.telegram_destination_blocked, outcome.rule.destination)
        }
        PreviewOutcome.NoMatchingRule -> stringResource(R.string.preview_no_matching_rule)
        PreviewOutcome.ExcludedFile -> stringResource(R.string.preview_excluded_file)
        PreviewOutcome.ExcludedFolder -> stringResource(R.string.preview_excluded_folder)
        PreviewOutcome.ExistingAtSetup -> stringResource(R.string.downloads_skipped_existing)
        PreviewOutcome.UnreadableFolder -> stringResource(R.string.preview_unreadable_folder)
    }
    val (label, tone, icon) = when {
        item.canUpload() -> Triple(R.string.ready, StatusTone.SUCCESS, Icons.AutoMirrored.Filled.Send)
        outcome is PreviewOutcome.MatchedRule && outcome.rule.destination != null -> Triple(
            when {
                bytes != null && bytes > MAX_TELEGRAM_DOCUMENT_BYTES -> R.string.too_large
                row.uploadDocument == null -> R.string.home_run_incomplete
                else -> R.string.needs_link
            }, StatusTone.WARNING, Icons.Filled.Warning)
        outcome == PreviewOutcome.UnreadableFolder -> Triple(R.string.home_run_incomplete, StatusTone.WARNING, Icons.Filled.Warning)
        else -> Triple(R.string.skipped, StatusTone.NEUTRAL, Icons.Filled.SkipNext)
    }
    ResultRow(row.path, listOfNotNull(size, detail).joinToString(stringResource(R.string.home_run_separator)), label, tone, icon)
}
