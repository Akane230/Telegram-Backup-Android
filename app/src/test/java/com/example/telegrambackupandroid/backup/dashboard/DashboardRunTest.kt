package com.example.telegrambackupandroid.backup.dashboard

import com.example.telegrambackupandroid.backup.history.HistoryEntryCounts
import com.example.telegrambackupandroid.backup.history.HistoryRun
import com.example.telegrambackupandroid.backup.history.HistoryRunSummary
import org.junit.Assert.assertEquals
import org.junit.Test

class DashboardRunTest {
    @Test
    fun completionAndRecordedIssuesDetermineTheOutcome() {
        val run = HistoryRun(id = 1, startedAt = 100, complete = true, automatic = false)
        val empty = HistoryEntryCounts(0, 0, 0, 0, 0)
        val cases = listOf(
            empty to RunOutcome.COMPLETED,
            empty.copy(recordedSkips = 1) to RunOutcome.COMPLETED,
            empty.copy(sent = 1, definiteFailures = 1) to RunOutcome.COMPLETED_WITH_FAILURES,
            empty.copy(definiteFailures = 1, unconfirmed = 1) to RunOutcome.COMPLETED_WITH_UNCONFIRMED,
            empty.copy(sending = 1) to RunOutcome.COMPLETED_WITH_UNCONFIRMED
        )
        for ((counts, outcome) in cases) {
            val summary = HistoryRunSummary("folder", run, counts)
            assertEquals(outcome, DashboardRun("Folder", summary).outcome)
            assertEquals(RunOutcome.INCOMPLETE, DashboardRun("Folder", summary.copy(run = run.copy(complete = false))).outcome)
        }
    }
}
