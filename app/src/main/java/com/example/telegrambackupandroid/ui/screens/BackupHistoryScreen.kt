package com.example.telegrambackupandroid.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.telegrambackupandroid.R
import com.example.telegrambackupandroid.backup.BackupResult
import com.example.telegrambackupandroid.backup.ManualBackup
import com.example.telegrambackupandroid.backup.history.HistoryEntry
import com.example.telegrambackupandroid.backup.history.HistoryRun
import com.example.telegrambackupandroid.ui.components.Caption
import com.example.telegrambackupandroid.ui.components.GroupRow
import com.example.telegrambackupandroid.ui.components.NeonStatusChip
import com.example.telegrambackupandroid.ui.components.Panel
import com.example.telegrambackupandroid.ui.components.RaisedAction
import com.example.telegrambackupandroid.ui.components.ResultRow
import com.example.telegrambackupandroid.ui.components.ScreenTitle
import com.example.telegrambackupandroid.ui.components.StatusTone
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException

@Composable
internal fun BackupHistoryScreen(
    folderUri: Uri,
    folderName: String,
    backup: ManualBackup,
    initialRunId: Long?,
    onBack: () -> Unit
) {
    val progress by backup.progress.collectAsState()
    val failedFolder by backup.failedFolder.collectAsState()
    val historyRevision by backup.historyRevision.collectAsState()
    val folderProgress = progress?.takeIf { it.folder == folderUri }
    val current = folderProgress?.takeIf { initialRunId == null }
    var runs by remember { mutableStateOf<List<HistoryRun>>(emptyList()) }
    var entries by remember { mutableStateOf<List<HistoryEntry>>(emptyList()) }
    var selected by rememberSaveable { mutableStateOf(initialRunId) }
    var loading by remember(selected) { mutableStateOf(true) }
    var historyError by remember(selected) { mutableStateOf(false) }
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    val requestedRun = selected
    val displayed = runs.selectHistoryRun(requestedRun)

    LaunchedEffect(folderUri, current != null, requestedRun, historyRevision) {
        loading = true
        historyError = false
        try {
            val updatedRuns = backup.runsFor(folderUri)
            val active = updatedRuns.selectHistoryRun(requestedRun)
            entries = active?.let { backup.entriesFor(it.id) }.orEmpty()
            runs = updatedRuns
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            historyError = true
        } finally {
            loading = false
        }
    }

    HistoryContent(
        folderName, runs, displayed, entries, loading, historyError, dateFormat, onBack,
        onSelect = { selected = it },
        progress = current?.let { stringResource(R.string.backup_progress_files, it.completed, it.total) },
        stopped = initialRunId == null && failedFolder == folderUri,
        idle = folderProgress == null,
        missingRun = selected != null
    )
}

@Composable
internal fun HistoryContent(
    folderName: String,
    runs: List<HistoryRun>,
    displayed: HistoryRun?,
    entries: List<HistoryEntry>,
    loading: Boolean,
    historyError: Boolean,
    dateFormat: DateFormat,
    onBack: () -> Unit,
    onSelect: (Long) -> Unit,
    progress: String? = null,
    stopped: Boolean = false,
    idle: Boolean = true,
    missingRun: Boolean = false
) {
    var earlier by remember { mutableStateOf(false) }
    val otherRuns = runs.filterNot { it.id == displayed?.id }
    Scaffold { insets ->
        LazyColumn(
            Modifier.fillMaxSize().padding(insets),
            contentPadding = PaddingValues(20.dp)
        ) {
            item {
                ScreenTitle(stringResource(R.string.backup_history_title),
                    displayed?.let { stringResource(R.string.run_number, folderName, it.id) } ?: folderName, onBack) {
                    if (otherRuns.isNotEmpty()) {
                        Box {
                            RaisedAction(Icons.Filled.History, R.string.earlier, { earlier = true })
                            DropdownMenu(expanded = earlier, onDismissRequest = { earlier = false }) {
                                otherRuns.forEach { run ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.run_number, dateFormat.format(Date(run.startedAt)), run.id)) },
                                        onClick = { onSelect(run.id); earlier = false }
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
            if (progress != null) item { Text(progress) }
            if (stopped) {
                item { Text(stringResource(R.string.backup_stopped), color = MaterialTheme.colorScheme.error) }
            }
            when {
                historyError -> item {
                    Text(stringResource(R.string.backup_history_error), color = MaterialTheme.colorScheme.error)
                }
                loading -> item { Text(stringResource(R.string.backup_history_loading)) }
                displayed == null -> item {
                    Text(stringResource(if (!missingRun) R.string.backup_history_empty else R.string.backup_history_run_unavailable))
                }
                else -> {
                    item {
                        RunSummary(displayed, entries, dateFormat, idle)
                        if (displayed.automatic && displayed.complete && entries.isEmpty()) {
                            Text(stringResource(R.string.automatic_backup_no_uploads))
                        }
                        if (entries.isNotEmpty()) {
                            Text(stringResource(R.string.file_results), Modifier.padding(top = 24.dp, bottom = 8.dp),
                                style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    itemsIndexed(entries) { index, entry ->
                        GroupRow(index == 0, index == entries.lastIndex) { HistoryResultRow(entry) }
                    }
                }
            }
        }
    }
}

internal fun List<HistoryRun>.selectHistoryRun(runId: Long?): HistoryRun? =
    if (runId == null) firstOrNull() else firstOrNull { it.id == runId }

private fun BackupResult.tone() = when (this) {
    BackupResult.SENT -> StatusTone.SUCCESS
    BackupResult.NETWORK_FAILED, BackupResult.TELEGRAM_REJECTED,
    BackupResult.UNREADABLE, BackupResult.RATE_LIMITED -> StatusTone.ERROR
    BackupResult.UNCONFIRMED, BackupResult.SENDING, BackupResult.PREVIOUS_UNCONFIRMED,
    BackupResult.DESTINATION_MISSING, BackupResult.TOO_LARGE -> StatusTone.WARNING
    else -> StatusTone.NEUTRAL
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RunSummary(run: HistoryRun, entries: List<HistoryEntry>, dates: DateFormat, idle: Boolean) {
    val counts = remember(entries) { entries.groupingBy { it.result }.eachCount() }
    val failures = counts.filterKeys { it.tone() == StatusTone.ERROR }.values.sum()
    val uncertain = counts.getOrDefault(BackupResult.SENDING, 0) + counts.getOrDefault(BackupResult.UNCONFIRMED, 0)
    Panel {
        val trigger = stringResource(if (run.automatic) R.string.home_run_automatic else R.string.home_run_manual)
        Text(dates.format(Date(run.startedAt)) + stringResource(R.string.home_run_separator) + trigger,
            style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (failures > 0) NeonStatusChip(stringResource(R.string.home_run_failed), StatusTone.ERROR)
            if (!run.complete && idle) NeonStatusChip(stringResource(R.string.home_run_incomplete), StatusTone.WARNING)
            if (run.complete && failures == 0) {
                if (uncertain > 0) NeonStatusChip(stringResource(R.string.home_run_unconfirmed), StatusTone.WARNING)
                else NeonStatusChip(stringResource(R.string.home_run_completed), StatusTone.SUCCESS)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((label, count) in listOf(
                R.string.backup_sent to counts.getOrDefault(BackupResult.SENT, 0),
                R.string.home_run_unconfirmed to uncertain,
                R.string.home_run_failed to failures
            )) {
                Column(Modifier.weight(1f)) {
                    Text(count.toString(), style = MaterialTheme.typography.displaySmall)
                    Caption(stringResource(label))
                }
            }
        }
    }
    if (idle && !run.complete) {
        Spacer(Modifier.height(16.dp))
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer) {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Filled.Warning, null)
                Column {
                    Text(stringResource(R.string.run_interrupted), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.backup_history_interrupted), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun HistoryResultRow(entry: HistoryEntry) {
    val label = when (entry.result) {
        BackupResult.SENT -> R.string.backup_sent
        BackupResult.RULE_SKIP -> R.string.backup_skipped_rule
        BackupResult.NO_RULE -> R.string.preview_no_matching_rule
        BackupResult.EXCLUDED -> R.string.backup_skipped_excluded
        BackupResult.UNREADABLE -> R.string.backup_failed_unreadable
        BackupResult.DESTINATION_MISSING -> R.string.backup_skipped_destination
        BackupResult.TOO_LARGE -> R.string.backup_skipped_oversized
        BackupResult.ALREADY_SENT -> R.string.backup_skipped_sent
        BackupResult.SENDING, BackupResult.UNCONFIRMED -> R.string.backup_unconfirmed
        BackupResult.PREVIOUS_UNCONFIRMED -> R.string.backup_skipped_unconfirmed
        BackupResult.NETWORK_FAILED -> R.string.backup_failed_network
        BackupResult.TELEGRAM_REJECTED -> R.string.backup_failed_telegram
        BackupResult.RATE_LIMITED -> R.string.backup_failed_rate_limit
        BackupResult.EXISTING_AT_SETUP -> R.string.downloads_skipped_existing
    }
    val (status, icon) = when (entry.result) {
        BackupResult.SENT -> R.string.backup_sent to Icons.Filled.CheckCircle
        BackupResult.UNCONFIRMED, BackupResult.SENDING -> R.string.home_run_unconfirmed to Icons.AutoMirrored.Filled.Help
        else -> if (entry.result.tone() == StatusTone.ERROR) R.string.home_run_failed to Icons.Filled.Error
            else R.string.skipped to Icons.Filled.SkipNext
    }
    val detail = listOfNotNull(entry.destination, stringResource(label).takeUnless { entry.result == BackupResult.SENT })
    ResultRow(entry.path, detail.joinToString(stringResource(R.string.home_run_separator)), status, entry.result.tone(), icon)
}
