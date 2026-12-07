package com.example.telegrambackupandroid.backup.dashboard

import android.content.Context
import com.example.telegrambackupandroid.backup.history.BackupHistory
import com.example.telegrambackupandroid.backup.history.HistoryEntry
import com.example.telegrambackupandroid.backup.history.HistoryRunSummary
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupStatus
import com.example.telegrambackupandroid.backup.schedule.AutomaticBackupStore
import com.example.telegrambackupandroid.source.BackupFolder
import com.example.telegrambackupandroid.source.BackupFolderReader
import com.example.telegrambackupandroid.telegram.TelegramDestination
import com.example.telegrambackupandroid.telegram.TelegramDestinationStore
import com.example.telegrambackupandroid.telegram.findDestination
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext

internal sealed interface BackupDashboardState {
    data object Loading : BackupDashboardState
    data object Unavailable : BackupDashboardState
    data class Ready(
        val totals: DashboardTotals,
        val folders: List<DashboardFolder>,
        val recentRuns: List<DashboardRun>,
        val destinationNames: List<String> = emptyList()
    ) : BackupDashboardState
}

internal data class DashboardTotals(
    val savedFolders: Int,
    val confirmedSends: Long,
    val definiteFailures: Long,
    val savedDestinations: Int
)

internal enum class FolderSetup { NO_SEND_RULES, UNRESOLVED_DESTINATIONS, CONFIGURED }

internal data class DashboardFolder(
    val folderUri: String,
    val name: String,
    val accessible: Boolean,
    val isDownloads: Boolean,
    val destinations: List<TelegramDestination>,
    val setup: FolderSetup,
    val schedule: AutomaticBackupStatus?,
    val latestRun: HistoryRunSummary?
)

internal enum class RunOutcome { INCOMPLETE, COMPLETED_WITH_UNCONFIRMED, COMPLETED_WITH_FAILURES, COMPLETED }

internal data class DashboardRun(val folderName: String, val summary: HistoryRunSummary) {
    val outcome: RunOutcome
        get() = when {
            !summary.run.complete -> RunOutcome.INCOMPLETE
            summary.entries.unconfirmed > 0 || summary.entries.sending > 0 -> RunOutcome.COMPLETED_WITH_UNCONFIRMED
            summary.entries.definiteFailures > 0 -> RunOutcome.COMPLETED_WITH_FAILURES
            else -> RunOutcome.COMPLETED
        }
}

internal data class DashboardRunDetails(val summary: HistoryRunSummary, val entries: List<HistoryEntry>)

internal class BackupDashboard(
    private val context: Context,
    private val readDestinations: () -> List<TelegramDestination> = {
        TelegramDestinationStore(context).read().map { it.destination }
    }
) {
    private val folders = BackupFolderReader(context)
    private val schedules = AutomaticBackupStore(context)

    // Each collection reloads from local storage. The screen can collect again when refreshed.
    fun load(recentLimit: Int = 10): Flow<BackupDashboardState> {
        require(recentLimit >= 0)
        return flow<BackupDashboardState> { emit(readDashboard(recentLimit)) }
            .catch { error ->
                if (error !is Exception) throw error
                emit(BackupDashboardState.Unavailable)
            }
            .onStart { emit(BackupDashboardState.Loading) }
            .flowOn(Dispatchers.IO)
    }

    suspend fun runDetails(folderUri: String, runId: Long?): DashboardRunDetails? = withContext(Dispatchers.IO) {
        if (runId == null) return@withContext null
        BackupHistory(context).use { history ->
            history.runSummary(folderUri, runId)?.let { DashboardRunDetails(it, history.entriesFor(it.run.id)) }
        }
    }

    private fun readDashboard(recentLimit: Int): BackupDashboardState.Ready {
        val savedFolders = folders.readFolders().associateBy { it.uri.toString() }
        val destinations = readDestinations()
        return BackupHistory(context).use { history ->
            val counts = history.deviceTotals().entries
            BackupDashboardState.Ready(
                totals = DashboardTotals(savedFolders.size, counts.sent, counts.definiteFailures, destinations.size),
                folders = savedFolders.map { (uri, folder) ->
                    folderSummary(folder, destinations, history.latestRunSummary(uri))
                },
                recentRuns = history.recentRunSummaries(savedFolders.keys, recentLimit).map { summary ->
                    DashboardRun(savedFolders.getValue(summary.folderUri).name, summary)
                },
                destinationNames = destinations.map { it.name }
            )
        }
    }

    private fun folderSummary(
        folder: BackupFolder,
        destinations: List<TelegramDestination>,
        latestRun: HistoryRunSummary?
    ): DashboardFolder {
        val sendRules = folder.rules.filter { it.destination != null }
        val targets = sendRules.map { it.findDestination(destinations) }
        val setup = when {
            sendRules.isEmpty() -> FolderSetup.NO_SEND_RULES
            targets.any { it == null } -> FolderSetup.UNRESOLVED_DESTINATIONS
            else -> FolderSetup.CONFIGURED
        }
        return DashboardFolder(
            folderUri = folder.uri.toString(),
            name = folder.name,
            accessible = folder.accessible,
            isDownloads = folder.downloads != null,
            destinations = targets.filterNotNull().distinctBy { it.id },
            setup = setup,
            schedule = schedules.read(folder.uri)?.status,
            latestRun = latestRun
        )
    }
}
