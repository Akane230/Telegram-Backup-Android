package com.example.telegrambackupandroid.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.telegrambackupandroid.R
import com.example.telegrambackupandroid.backup.history.HistoryRunSummary
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date

@Composable
internal fun runMetadata(summary: HistoryRunSummary, dateFormat: DateFormat, numbers: NumberFormat): String {
    val counts = summary.entries
    val trigger = if (summary.run.automatic) R.string.home_run_automatic else R.string.home_run_manual
    val unconfirmed = counts.unconfirmed + counts.sending
    val results = buildList {
        if (counts.sent > 0) add(stringResource(R.string.home_count_sent, numbers.format(counts.sent)))
        if (counts.recordedSkips > 0) add(stringResource(R.string.home_count_skipped, numbers.format(counts.recordedSkips)))
        if (counts.definiteFailures > 0) add(stringResource(R.string.home_count_failed, numbers.format(counts.definiteFailures)))
        if (unconfirmed > 0) add(stringResource(R.string.home_count_unconfirmed, numbers.format(unconfirmed)))
    }
    val time = dateFormat.format(Date(summary.run.startedAt))
    val separator = stringResource(R.string.home_run_separator)
    val countsLabel = results.joinToString(stringResource(R.string.home_name_separator))
    return listOf(time, stringResource(trigger), countsLabel).filter(String::isNotEmpty).joinToString(separator)
}
