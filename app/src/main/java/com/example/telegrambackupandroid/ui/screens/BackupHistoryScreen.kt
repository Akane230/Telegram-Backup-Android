package com.example.telegrambackupandroid.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.telegrambackupandroid.backup.BackupResult
import com.example.telegrambackupandroid.backup.history.HistoryEntry
import com.example.telegrambackupandroid.backup.history.HistoryRun
import com.example.telegrambackupandroid.backup.ManualBackup
import com.example.telegrambackupandroid.R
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

    Scaffold(modifier = Modifier.fillMaxSize()) { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(insets).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TextButton(onClick = onBack) {
                    Text(stringResource(if (initialRunId == null) R.string.back_to_preview else R.string.back_to_home))
                }
                Text(stringResource(R.string.backup_history_title), style = MaterialTheme.typography.headlineMedium)
                Text(folderName, style = MaterialTheme.typography.titleMedium)
            }
            if (current != null) {
                item { Text(stringResource(R.string.backup_progress_files, current.completed, current.total)) }
            }
            if (initialRunId == null && failedFolder == folderUri) {
                item { Text(stringResource(R.string.backup_stopped), color = MaterialTheme.colorScheme.error) }
            }
            when {
                historyError -> item {
                    Text(stringResource(R.string.backup_history_error), color = MaterialTheme.colorScheme.error)
                }
                loading -> item { Text(stringResource(R.string.backup_history_loading)) }
                displayed == null -> item {
                    Text(stringResource(if (selected == null) R.string.backup_history_empty else R.string.backup_history_run_unavailable))
                }
                else -> {
                    item {
                        Text(dateFormat.format(Date(displayed.startedAt)), style = MaterialTheme.typography.titleMedium)
                        if (displayed.automatic) Text(stringResource(R.string.automatic_backup_title))
                        if (!displayed.complete && current == null) {
                            Text(stringResource(
                                if (folderProgress == null) R.string.backup_history_interrupted
                                else R.string.home_run_incomplete
                            ))
                        }
                        if (displayed.automatic && displayed.complete && entries.isEmpty()) {
                            Text(stringResource(R.string.automatic_backup_no_uploads))
                        }
                    }
                    items(entries) { entry -> HistoryResultRow(entry) }
                    val otherRuns = runs.filterNot { it.id == displayed.id }
                    if (otherRuns.isNotEmpty()) {
                        item { Text(stringResource(R.string.backup_history_other_runs), style = MaterialTheme.typography.titleMedium) }
                        items(otherRuns, key = { it.id }) { run ->
                            TextButton(onClick = { selected = run.id }) {
                                Text(dateFormat.format(Date(run.startedAt)))
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun List<HistoryRun>.selectHistoryRun(runId: Long?): HistoryRun? =
    if (runId == null) firstOrNull() else firstOrNull { it.id == runId }

@Composable
private fun HistoryResultRow(entry: HistoryEntry) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(entry.path, style = MaterialTheme.typography.titleMedium)
            entry.destination?.let { Text(it) }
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
            Text(stringResource(label))
        }
    }
}
