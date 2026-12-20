package com.example.telegrambackupandroid.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Rule
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.telegrambackupandroid.R
import com.example.telegrambackupandroid.backup.dashboard.DashboardFolder
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupStatus
import com.example.telegrambackupandroid.source.BackupFolder
import com.example.telegrambackupandroid.ui.components.Caption
import com.example.telegrambackupandroid.ui.components.GroupRow
import com.example.telegrambackupandroid.ui.components.NeonAlertDialog
import com.example.telegrambackupandroid.ui.components.NeonButton
import com.example.telegrambackupandroid.ui.components.NeonPanel
import com.example.telegrambackupandroid.ui.components.NeonStatusChip
import com.example.telegrambackupandroid.ui.components.NeonTextField
import com.example.telegrambackupandroid.ui.components.Panel
import com.example.telegrambackupandroid.ui.components.RaisedAction
import com.example.telegrambackupandroid.ui.components.ScreenTitle
import com.example.telegrambackupandroid.ui.components.StatusTone
import java.text.DateFormat
import java.text.NumberFormat

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BackupFoldersScreen(
    folders: List<BackupFolder>?,
    error: String?,
    onAddFolder: () -> Unit,
    onRemoveFolder: (BackupFolder) -> Unit,
    onEditRules: (BackupFolder) -> Unit,
    onHistory: (BackupFolder) -> Unit,
    onPreview: (BackupFolder) -> Unit,
    onConfigureDownloads: () -> Unit,
    onAutomatic: (BackupFolder) -> Unit,
    summaries: List<DashboardFolder> = emptyList(),
    selection: MutableState<String?> = rememberSaveable { mutableStateOf(null) }
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by selection
    val listState = rememberLazyListState()
    val byUri = remember(summaries) { summaries.associateBy { it.folderUri } }
    val folder = folders?.find { it.uri.toString() == selected }
    if (folder != null) {
        BackHandler { selected = null }
        val info = byUri[folder.uri.toString()]
        var removing by remember { mutableStateOf(false) }
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            item {
                ScreenTitle(folder.name, back = { selected = null }) {
                    RaisedAction(Icons.Filled.Delete, R.string.remove_folder, { removing = true }, true)
                }
            }
            item {
                Panel {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (folder.downloads != null && folder.accessible) {
                            NeonStatusChip(stringResource(R.string.all_files_access), StatusTone.SUCCESS)
                        }
                        FolderStatus(folder, info)
                    }
                    if (!folder.accessible) {
                        Text(stringResource(if (folder.downloads == null) R.string.folder_unavailable else R.string.downloads_unavailable),
                            color = MaterialTheme.colorScheme.error)
                    }
                    Text(folder.summary(info), style = MaterialTheme.typography.titleSmall)
                    info?.latestRun?.let {
                        Caption(stringResource(R.string.latest_run, runMetadata(it,
                            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT), NumberFormat.getIntegerInstance())))
                    }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    NeonButton(onClick = { onPreview(folder) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Visibility, null)
                        Text(stringResource(R.string.backup_preview), Modifier.padding(start = 8.dp))
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FolderAction(Icons.AutoMirrored.Filled.Rule, R.string.file_type_rules) { onEditRules(folder) }
                    FolderAction(Icons.Filled.History, R.string.backup_history_title) { onHistory(folder) }
                    FolderAction(Icons.Filled.Schedule, R.string.automatic_backup_title) { onAutomatic(folder) }
                }
            }
            item {
                folder.downloads?.let {
                    TextButton(onClick = onConfigureDownloads) { Text(stringResource(R.string.downloads_settings)) }
                    Caption(stringResource(R.string.downloads_scope, stringResource(it.mode.label)))
                }
                Caption(stringResource(R.string.folder_remove_hint))
            }
        }
        if (removing) NeonAlertDialog(
            onDismissRequest = { removing = false },
            title = { Text(stringResource(R.string.remove_folder)) },
            text = { Text(stringResource(R.string.folder_remove_hint)) },
            confirmButton = { TextButton(onClick = { selected = null; onRemoveFolder(folder) }) {
                Text(stringResource(R.string.remove_folder))
            } },
            dismissButton = { TextButton(onClick = { removing = false }) { Text(stringResource(android.R.string.cancel)) } }
        )
        return
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        val visible = folders.orEmpty().filter { it.name.contains(query.trim(), ignoreCase = true) }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 20.dp)
        ) {
            item {
                Column(Modifier.fillMaxWidth().padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    ScreenTitle(stringResource(R.string.folders_title)) {
                        if (folders != null && folders.none { it.downloads != null }) {
                            RaisedAction(Icons.Filled.Download, R.string.downloads_add, onConfigureDownloads)
                        }
                    }
                    if (!folders.isNullOrEmpty()) {
                        NeonTextField(
                            value = query,
                            onValueChange = { query = it },
                            label = { Text(stringResource(R.string.search_folders)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Filled.Search, null) },
                            trailingIcon = {
                                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Filled.Close, stringResource(R.string.clear_search))
                                }
                            }
                        )
                    }
                }
            }
            error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
            if (visible.isEmpty()) item {
                Text(stringResource(when {
                    folders == null -> R.string.loading_folders
                    folders.isEmpty() -> R.string.folders_empty
                    else -> R.string.no_matching_folders
                }), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            itemsIndexed(visible, key = { _, entry -> entry.uri.toString() }) { index, entry ->
                val info = byUri[entry.uri.toString()]
                GroupRow(index == 0, index == visible.lastIndex, onClick = { selected = entry.uri.toString() }) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(entry.name, style = MaterialTheme.typography.titleMedium)
                            FolderStatus(entry, info)
                        }
                        val targets = info?.destinations?.joinToString { it.name }.orEmpty()
                        val counts = info?.latestRun?.entries
                        val details = buildList {
                            add(targets.ifEmpty { entry.summary(info) })
                            if (!entry.accessible) add(stringResource(R.string.restore_access))
                            else if (counts != null) {
                                add(stringResource(R.string.home_count_sent, counts.sent.toString()))
                                add(stringResource(R.string.home_count_skipped, counts.recordedSkips.toString()))
                            }
                        }
                        Caption(details.joinToString(stringResource(R.string.home_run_separator)))
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                }
            }
        }
        NeonButton(onClick = { query = ""; onAddFolder() }, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
            Icon(Icons.Filled.CreateNewFolder, null)
            Text(stringResource(R.string.add_folder), Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun BackupFolder.summary(info: DashboardFolder?): String {
    val separator = stringResource(R.string.home_run_separator)
    return rules.map { rule ->
        val target = info?.destinations?.find { it.id == rule.destinationId }
        when {
            rule.destination == null -> stringResource(R.string.skipped_type, rule.matcherLabel())
            info == null -> stringResource(R.string.named_rule, rule.destination, rule.matcherLabel())
            target != null -> stringResource(R.string.named_rule, target.name, rule.matcherLabel())
            else -> stringResource(R.string.telegram_destination_missing, rule.destination)
        }
    }.joinToString(separator).ifEmpty { stringResource(R.string.file_rules_empty) }
}

@Composable
private fun FolderAction(icon: ImageVector, label: Int, onClick: () -> Unit) {
    NeonPanel(Modifier.fillMaxWidth()) {
        Row(Modifier.clickable(onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
        }
    }
}

@Composable
private fun FolderStatus(folder: BackupFolder, summary: DashboardFolder?) {
    val latest = summary?.latestRun
    when {
        !folder.accessible -> NeonStatusChip(stringResource(R.string.access_lost), StatusTone.ERROR)
        summary?.schedule == AutomaticBackupStatus.NEEDS_REVIEW ->
            NeonStatusChip(stringResource(R.string.automatic_backup_review_status), StatusTone.WARNING)
        summary?.schedule == AutomaticBackupStatus.PAUSED ->
            NeonStatusChip(stringResource(R.string.automatic_backup_paused), StatusTone.NEUTRAL)
        latest != null && !latest.run.complete -> NeonStatusChip(stringResource(R.string.home_run_incomplete), StatusTone.WARNING)
        latest != null && latest.entries.unconfirmed + latest.entries.sending > 0 ->
            NeonStatusChip(stringResource(R.string.home_run_unconfirmed), StatusTone.WARNING)
        latest != null && latest.entries.definiteFailures > 0 -> NeonStatusChip(stringResource(R.string.home_run_failed), StatusTone.ERROR)
        summary?.schedule == AutomaticBackupStatus.ENABLED -> NeonStatusChip(stringResource(R.string.automatic_backup_enabled), StatusTone.SUCCESS)
        latest != null && latest.entries.sent > 0 -> NeonStatusChip(stringResource(R.string.backup_sent), StatusTone.SUCCESS)
    }
}
