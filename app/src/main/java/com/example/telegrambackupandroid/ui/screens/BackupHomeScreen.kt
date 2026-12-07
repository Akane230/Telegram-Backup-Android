package com.example.telegrambackupandroid.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.telegrambackupandroid.R
import com.example.telegrambackupandroid.backup.dashboard.BackupDashboardState
import com.example.telegrambackupandroid.backup.dashboard.DashboardRun
import com.example.telegrambackupandroid.backup.dashboard.FolderSetup
import com.example.telegrambackupandroid.backup.dashboard.RunOutcome
import com.example.telegrambackupandroid.ui.components.NeonButton
import com.example.telegrambackupandroid.ui.components.NeonGlassSurface
import com.example.telegrambackupandroid.ui.components.NeonRaisedIcon
import com.example.telegrambackupandroid.ui.components.NeonStatusChip
import com.example.telegrambackupandroid.ui.components.StatusTone
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BackupHomeScreen(
    state: BackupDashboardState,
    folderError: String?,
    onAddFolder: () -> Unit,
    onManageFolders: () -> Unit,
    onManageDestinations: () -> Unit,
    onOpenRun: (folderUri: String, folderName: String, runId: Long) -> Unit,
    onRetry: () -> Unit
) {
    val configuration = LocalConfiguration.current
    val locale = configuration.locales[0] ?: Locale.getDefault()
    val numbers = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val dateFormat = remember(locale) { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale) }
    val ready = state as? BackupDashboardState.Ready
    val firstUse = ready != null && ready.totals.savedFolders == 0 && ready.totals.savedDestinations == 0
    val noHistory = ready != null && ready.totals.confirmedSends == 0L && ready.totals.definiteFailures == 0L &&
        ready.recentRuns.isEmpty()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxWidth < 320.dp || LocalDensity.current.fontScale >= 1.45f
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (firstUse) {
                item {
                    NeonGlassSurface(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.home_first_use_title), Modifier.semantics { heading() },
                                style = MaterialTheme.typography.headlineMedium)
                            HomeSupportingText(stringResource(R.string.home_first_use_description))
                            AddFolderButton(onAddFolder, Modifier.fillMaxWidth())
                        }
                    }
                }
            }
            if (folderError != null) {
                item { Text(folderError, color = MaterialTheme.colorScheme.error) }
            }
            when (state) {
                BackupDashboardState.Loading -> item { HomeSupportingText(stringResource(R.string.home_loading)) }
                BackupDashboardState.Unavailable -> item {
                    Column {
                        Text(stringResource(R.string.home_unavailable))
                        TextButton(onClick = onRetry) { Text(stringResource(R.string.home_retry)) }
                    }
                }
                is BackupDashboardState.Ready -> {
                    val noDestinations = state.totals.savedDestinations == 0
                    val readyFolders = state.folders.count { it.accessible && it.setup == FolderSetup.CONFIGURED }
                    if (noDestinations || readyFolders == 0) {
                        item {
                            SetupChecklist(
                                missingDestination = noDestinations,
                                noFolders = state.folders.isEmpty(),
                                needsFolderSetup = readyFolders == 0,
                                onManageFolders = onManageFolders,
                                onManageDestinations = onManageDestinations
                            )
                        }
                    }
                    item {
                        val unavailable = state.folders.count { !it.accessible }
                        val needsSetup = state.folders.size - unavailable - readyFolders
                        val folderBreakdown = buildList {
                            add(stringResource(R.string.home_folders_ready, numbers.format(readyFolders)))
                            if (needsSetup > 0) add(stringResource(R.string.home_folders_need_setup, numbers.format(needsSetup)))
                            if (unavailable > 0) add(stringResource(R.string.home_folders_access_lost, numbers.format(unavailable)))
                        }.joinToString(stringResource(R.string.home_name_separator))
                        val names = state.destinationNames.take(2).joinToString(separator = stringResource(R.string.home_name_separator))
                        val more = state.destinationNames.size - 2
                        val cards = buildList {
                            add(HomeTotal(
                                R.string.home_backup_folders,
                                numbers.format(state.totals.savedFolders),
                                folderBreakdown.takeIf { state.folders.isNotEmpty() }
                            ))
                            add(HomeTotal(R.string.home_files_backed_up, numbers.format(state.totals.confirmedSends),
                                stringResource(R.string.home_all_history)))
                            if (!firstUse || !noHistory) {
                                add(HomeTotal(R.string.home_failed_operations, numbers.format(state.totals.definiteFailures),
                                    stringResource(R.string.home_all_history)))
                                add(HomeTotal(R.string.telegram_destinations, numbers.format(state.totals.savedDestinations),
                                    when {
                                        more > 0 -> stringResource(R.string.home_more_destinations, names, numbers.format(more))
                                        names.isNotEmpty() -> names
                                        else -> null
                                    }))
                            }
                        }
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            for (group in cards.chunked(if (compact) 1 else 2)) {
                                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    for (card in group) {
                                        SummaryCard(card, Modifier.weight(1f).fillMaxHeight())
                                    }
                                }
                            }
                        }
                    }
                    if (!firstUse || !noHistory) {
                        item {
                            FlowRow(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.Start),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(stringResource(R.string.home_recent_runs), Modifier.semantics { heading() },
                                    style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.weight(1f))
                            }
                        }
                        if (state.recentRuns.isEmpty()) {
                            item { HomeSupportingText(stringResource(R.string.home_no_runs)) }
                        } else {
                            item {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column {
                                        state.recentRuns.forEachIndexed { index, run ->
                                            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            RecentRunRow(run, dateFormat, numbers, compact) {
                                                onOpenRun(run.summary.folderUri, run.folderName, run.summary.run.id)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (!firstUse) {
                item {
                    TextButton(onClick = onAddFolder) {
                        Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                        Text(stringResource(R.string.add_folder), Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}

private data class HomeTotal(val label: Int, val value: String, val description: String?)

@Composable
private fun SummaryCard(total: HomeTotal, modifier: Modifier) {
    NeonGlassSurface(modifier) {
        Column(Modifier.fillMaxHeight().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val colors = MaterialTheme.colorScheme
                NeonRaisedIcon(40.dp) {
                    val icon = when (total.label) {
                        R.string.home_backup_folders -> R.drawable.ic_backup_folder
                        R.string.home_files_backed_up -> R.drawable.ic_backup_sent
                        R.string.home_failed_operations -> R.drawable.ic_backup_attention
                        else -> R.drawable.ic_backup_send
                    }
                    val tint = if (total.label == R.string.home_failed_operations) colors.error else colors.primary
                    Icon(painterResource(icon), null, Modifier.size(20.dp), tint = tint)
                }
                Text(total.value, Modifier.weight(1f), style = MaterialTheme.typography.displaySmall,
                    textAlign = TextAlign.End)
            }
            Column(Modifier.padding(top = 12.dp)) {
                Text(stringResource(total.label), style = MaterialTheme.typography.titleSmall)
                total.description?.let { HomeSupportingText(it) }
            }
        }
    }
}

@Composable
private fun SetupChecklist(
    missingDestination: Boolean,
    noFolders: Boolean,
    needsFolderSetup: Boolean,
    onManageFolders: () -> Unit,
    onManageDestinations: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.home_setup_needed), Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium)
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column {
                if (missingDestination) {
                    SetupRow(R.string.home_add_destination, R.string.home_add_destination_hint, onManageDestinations)
                }
                if (needsFolderSetup) {
                    if (missingDestination) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val title = if (noFolders) R.string.home_choose_folder_rules else R.string.home_review_folder_rules
                    SetupRow(title, R.string.home_folder_rules_hint, onManageFolders)
                }
            }
        }
    }
}

@Composable
private fun SetupRow(title: Int, hint: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
            HomeSupportingText(stringResource(hint))
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RecentRunRow(
    run: DashboardRun,
    dateFormat: DateFormat,
    numbers: NumberFormat,
    compact: Boolean,
    onClick: () -> Unit
) {
    val counts = run.summary.entries
    val (label, tone) = when (run.outcome) {
        RunOutcome.INCOMPLETE -> R.string.home_run_incomplete to StatusTone.WARNING
        RunOutcome.COMPLETED_WITH_UNCONFIRMED -> R.string.home_run_unconfirmed to StatusTone.WARNING
        RunOutcome.COMPLETED_WITH_FAILURES -> R.string.home_run_failed to StatusTone.ERROR
        RunOutcome.COMPLETED -> if (counts.sent > 0) R.string.backup_sent to StatusTone.SUCCESS
            else R.string.home_run_completed to StatusTone.NEUTRAL
    }
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            if (compact) {
                Text(run.folderName, style = MaterialTheme.typography.titleSmall)
                NeonStatusChip(stringResource(label), tone)
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(run.folderName, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    NeonStatusChip(stringResource(label), tone)
                }
            }
            val trigger = if (run.summary.run.automatic) R.string.home_run_automatic else R.string.home_run_manual
            val unconfirmed = counts.unconfirmed + counts.sending
            val results = buildList {
                if (counts.sent > 0) add(stringResource(R.string.home_count_sent, numbers.format(counts.sent)))
                if (counts.recordedSkips > 0) add(stringResource(R.string.home_count_skipped, numbers.format(counts.recordedSkips)))
                if (counts.definiteFailures > 0) add(stringResource(R.string.home_count_failed, numbers.format(counts.definiteFailures)))
                if (unconfirmed > 0) add(stringResource(R.string.home_count_unconfirmed, numbers.format(unconfirmed)))
            }
            val time = dateFormat.format(Date(run.summary.run.startedAt))
            val separator = stringResource(R.string.home_run_separator)
            val countsLabel = results.joinToString(stringResource(R.string.home_name_separator))
            val metadata = listOf(time, stringResource(trigger), countsLabel).filter(String::isNotEmpty).joinToString(separator)
            HomeSupportingText(metadata)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AddFolderButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    NeonButton(onClick = onClick, modifier = modifier) {
        Icon(Icons.Filled.Add, null, Modifier.size(20.dp))
        Text(stringResource(R.string.add_folder), Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun HomeSupportingText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
