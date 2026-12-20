package com.example.telegrambackupandroid.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.telegrambackupandroid.R
import com.example.telegrambackupandroid.ui.components.NeonPanel
import com.example.telegrambackupandroid.ui.components.Segments
import com.example.telegrambackupandroid.ui.theme.AppearanceMode
import com.example.telegrambackupandroid.ui.theme.Cyan
import com.example.telegrambackupandroid.ui.theme.Ice
import com.example.telegrambackupandroid.ui.theme.Magenta
import com.example.telegrambackupandroid.ui.theme.Navy
import com.example.telegrambackupandroid.ui.theme.NeonMono
import com.example.telegrambackupandroid.ui.theme.Violet

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceSettingsScreen(mode: AppearanceMode, onModeChange: (AppearanceMode) -> Unit) {
    val colors = MaterialTheme.colorScheme
    LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeading(R.string.settings_appearance)
                SupportingText(R.string.settings_appearance_description)
                Segments(
                    listOf(R.string.appearance_system to Icons.Filled.BrightnessAuto,
                        R.string.appearance_light to Icons.Filled.LightMode, R.string.appearance_dark to Icons.Filled.DarkMode),
                    mode.ordinal
                ) { onModeChange(AppearanceMode.entries[it]) }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeading(R.string.settings_color_palette)
                NeonPanel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.settings_neon_circuit), style = MaterialTheme.typography.titleMedium)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            maxItemsInEachRow = if (LocalDensity.current.fontScale > 1.15f) 3 else 5,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for ((color, hex) in NeonSwatches) {
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    val shape = MaterialTheme.shapes.medium
                                    Box(Modifier.height(44.dp).fillMaxWidth()
                                        .background(color, shape).border(1.dp, colors.outlineVariant, shape))
                                    Text(hex, style = NeonMono.copy(fontSize = 10.sp, lineHeight = 16.sp))
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            SupportingText(R.string.settings_local_storage_description)
        }
    }
}

@Composable
private fun SectionHeading(label: Int) {
    Text(stringResource(label), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun SupportingText(label: Int) {
    Text(stringResource(label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private val NeonSwatches = listOf(
    Navy to "#0B1020",
    Cyan to "#00F5FF",
    Magenta to "#FF2BD6",
    Violet to "#7C3CFF",
    Ice to "#E9F1FF"
)
