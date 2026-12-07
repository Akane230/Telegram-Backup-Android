package com.example.telegrambackupandroid.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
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
import com.example.telegrambackupandroid.backup.PreviewOptions
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupReview
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupScheduler
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupStatus
import com.example.telegrambackupandroid.R
import com.example.telegrambackupandroid.source.BackupFolder
import com.example.telegrambackupandroid.ui.screens.matcherLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun AutomaticBackupControls(
    folder: BackupFolder,
    review: AutomaticBackupReview?,
    onReviewRejected: () -> Unit,
    onUseOptions: (PreviewOptions) -> Unit
) {
    val context = LocalContext.current
    val scheduler = remember(context) { AutomaticBackupScheduler(context) }
    val scheduleFlow = remember(scheduler, folder.uri) { scheduler.observe(folder.uri) }
    val schedule by scheduleFlow.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    var confirming by remember(folder.uri, review) { mutableStateOf(false) }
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
                confirming = false
                if (!saved) {
                    failed = true
                    onFailure()
                }
            } finally {
                busy = false
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.automatic_backup_title), style = MaterialTheme.typography.titleMedium)
        val status = schedule?.status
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
        when (status) {
            AutomaticBackupStatus.NEEDS_REVIEW -> Text(stringResource(R.string.automatic_backup_review))
            null -> Text(stringResource(R.string.automatic_backup_off))
            else -> Unit
        }
        if (status == AutomaticBackupStatus.ENABLED) {
            val current = checkNotNull(schedule)
            Text(stringResource(if (current.unmetered) R.string.automatic_unmetered else R.string.automatic_any_network))
            if (current.charging) Text(stringResource(R.string.automatic_charging))
            TextButton(onClick = { update { scheduler.pause(folder.uri) } }, enabled = !busy) {
                Text(stringResource(R.string.automatic_backup_pause))
            }
        }
        schedule?.let { current ->
            TextButton(onClick = { onUseOptions(current.options) }, enabled = !busy) {
                Text(stringResource(R.string.automatic_backup_use_options))
            }
        }
        if (review != null && folder.accessible) {
            TextButton(onClick = { confirming = true }, enabled = !busy) {
                Text(
                    stringResource(
                        if (status == AutomaticBackupStatus.ENABLED) R.string.automatic_backup_update
                        else R.string.automatic_backup_set_up
                    )
                )
            }
        }
        if (failed && !confirming) {
            Text(stringResource(R.string.automatic_backup_save_error), color = MaterialTheme.colorScheme.error)
        }
    }

    if (confirming && review != null) {
        val options = review.scope.options
        var unmetered by remember { mutableStateOf(schedule?.unmetered ?: true) }
        var charging by remember { mutableStateOf(schedule?.charging ?: false) }
        NeonAlertDialog(
            onDismissRequest = { if (!busy) confirming = false },
            title = { Text(stringResource(R.string.automatic_backup_title)) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(folder.name, style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.automatic_backup_timing))
                    Text(stringResource(if (options.includeSubfolders) R.string.preview_include_subfolders else R.string.automatic_backup_root_only))
                    if (options.excludedPaths.isNotEmpty()) {
                        Text(stringResource(R.string.preview_exclusions))
                        Text(options.excludedPaths.sorted().joinToString("\n"))
                    }
                    for ((rule, target) in review.routes) {
                        Text(
                            stringResource(
                                R.string.automatic_backup_route,
                                rule.matcherLabel(), target.name, target.chatId.toString()
                            )
                        )
                    }
                    ScheduleCheckbox(R.string.automatic_unmetered, unmetered, !busy) { unmetered = it }
                    ScheduleCheckbox(R.string.automatic_charging, charging, !busy) { charging = it }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy && folder.accessible,
                    onClick = { update(onReviewRejected) { scheduler.enable(review, unmetered, charging) } }
                ) { Text(stringResource(R.string.automatic_backup_save)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }, enabled = !busy) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun ScheduleCheckbox(label: Int, checked: Boolean, enabled: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, enabled, Role.Checkbox, onCheckedChange),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Text(stringResource(label))
    }
}
