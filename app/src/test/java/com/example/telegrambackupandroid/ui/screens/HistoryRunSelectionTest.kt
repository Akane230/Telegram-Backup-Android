package com.example.telegrambackupandroid.ui.screens

import com.example.telegrambackupandroid.backup.history.HistoryRun
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HistoryRunSelectionTest {
    private val newest = HistoryRun(33, 300, complete = true, automatic = false)
    private val requested = HistoryRun(27, 200, complete = false, automatic = true)
    private val runs = listOf(newest, requested)

    @Test
    fun explicitRunIdSelectsThatRunOrReturnsUnavailable() {
        assertEquals(requested, runs.selectHistoryRun(27))
        assertNull(runs.selectHistoryRun(26))
    }

    @Test
    fun previewHistoryDefaultsToTheNewestRun() {
        assertEquals(newest, runs.selectHistoryRun(null))
    }
}
