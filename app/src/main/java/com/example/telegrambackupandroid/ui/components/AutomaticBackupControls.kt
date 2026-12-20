package com.example.telegrambackupandroid.ui.components

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.telegrambackupandroid.R
import com.example.telegrambackupandroid.backup.PreviewOptions
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupReview
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupScheduler
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupStatus
import com.example.telegrambackupandroid.source.BackupFolder
import com.example.telegrambackupandroid.ui.screens.matcherLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AutomaticBackupControls(
    folder: BackupFolder,
    review: AutomaticBackupReview?,
    onReviewRejected: () -> Unit,
    onDismiss: () -> Unit,
    canScan: Boolean,
    onUseOptions: (PreviewOptions?) -> Unit
) {
    val context = LocalContext.current
    val scheduler = remember(context) { AutomaticBackupScheduler(context) }
    val scheduleFlow = remember(scheduler, folder.uri) { scheduler.observe(folder.uri) }
    val schedule by scheduleFlow.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    fun update(onFailure: () -> Unit = {}, action: suspend () -> Boolean) {
        busy = true
        failed = false
        scope.launch {
            try {
                val saved = try {
                    action()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    false
                }
                if (saved) onDismiss()
                if (!saved) {
                    failed = true
                    onFailure()
                }
            } finally {
                busy = false
            }
        }
    }

    val status = schedule?.status
    val options = review?.scope?.options ?: schedule?.options
    var unmetered by remember(schedule) { mutableStateOf(schedule?.unmetered ?: true) }
    var charging by remember(schedule) { mutableStateOf(schedule?.charging ?: false) }
    ModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { !busy }),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.automatic_backup_title), style = MaterialTheme.typography.titleLarge)
                        NeonStatusChip(
                            stringResource(
                                when (status) {
                                    AutomaticBackupStatus.ENABLED -> R.string.automatic_backup_enabled
                                    AutomaticBackupStatus.PAUSED -> R.string.automatic_backup_paused
                                    AutomaticBackupStatus.NEEDS_REVIEW -> R.string.automatic_backup_review_status
                                    null -> R.string.automatic_backup_off_status
                                }
                            ),
                            when (status) {
                                AutomaticBackupStatus.ENABLED -> StatusTone.SUCCESS
                                AutomaticBackupStatus.NEEDS_REVIEW -> StatusTone.WARNING
                                AutomaticBackupStatus.PAUSED, null -> StatusTone.NEUTRAL
                            }
                        )
                    }
                    Caption(folder.name)
                }
                RaisedAction(Icons.Filled.Close, android.R.string.cancel, onDismiss, true, enabled = !busy)
            }
            if (options != null) {
                NeonListSurface {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        review?.routes?.forEach { (rule, target) ->
                            PolicyRow(R.string.destination_label, stringResource(R.string.automatic_backup_route,
                                rule.matcherLabel(), target.name, target.chatId.toString()))
                        }
                        PolicyRow(R.string.subfolders, stringResource(if (options.includeSubfolders)
                            R.string.automatic_backup_enabled else R.string.automatic_backup_off_status))
                        PolicyRow(R.string.exclusions, options.excludedPaths.sorted().joinToString(", ")
                            .ifEmpty { stringResource(R.string.none) })
                    }
                }
            }
            if (review == null) {
                Caption(stringResource(if (status == AutomaticBackupStatus.NEEDS_REVIEW)
                    R.string.automatic_backup_review else R.string.automatic_backup_off))
                if (schedule != null) {
                    RaisedAction(Icons.Filled.History, R.string.automatic_backup_use_options,
                        { onUseOptions(schedule?.options) }, modifier = Modifier.fillMaxWidth(),
                        enabled = !busy && folder.accessible)
                }
            }
            if (options != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.network_policy), style = MaterialTheme.typography.titleSmall)
                    Segments(listOf(R.string.automatic_unmetered to Icons.Filled.Wifi,
                        R.string.automatic_any_network to Icons.Filled.CellTower), if (unmetered) 0 else 1,
                        !busy && review != null) { unmetered = it == 0 }
                }
                NeonPanel(Modifier.fillMaxWidth(), 16.dp) {
                    Row(
                        Modifier.fillMaxWidth().toggleable(charging, !busy && review != null, Role.Switch) { charging = it }
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.automatic_charging), Modifier.weight(1f))
                        Switch(charging, null, enabled = !busy && review != null)
                    }
                }
            }
            Caption(stringResource(R.string.automatic_backup_timing))
            if (failed) Text(stringResource(R.string.automatic_backup_save_error), color = MaterialTheme.colorScheme.error)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (status == AutomaticBackupStatus.ENABLED) {
                    RaisedAction(Icons.Filled.Pause, R.string.automatic_backup_pause,
                        { update { scheduler.pause(folder.uri) } }, enabled = !busy)
                }
                NeonButton(
                    modifier = Modifier.weight(1f),
                    enabled = !busy && folder.accessible && (review != null || canScan),
                    onClick = {
                        if (review == null) onUseOptions(null)
                        else update(onReviewRejected) { scheduler.enable(review, unmetered, charging) }
                    }
                ) {
                    Text(stringResource(when {
                        review == null -> R.string.preview_scan
                        status == AutomaticBackupStatus.ENABLED -> R.string.keep_enabled
                        else -> R.string.automatic_backup_save
                    }))
                }
            }
        }
    }
}

@Composable
private fun PolicyRow(label: Int, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Caption(stringResource(label))
        Text(value, Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.titleSmall)
    }
}
