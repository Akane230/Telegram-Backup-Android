package com.example.telegrambackupandroid.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.telegrambackupandroid.R
import com.example.telegrambackupandroid.ui.components.NeonGlassSurface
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
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeading(R.string.settings_appearance)
                SupportingText(R.string.settings_appearance_description)
                Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainerHigh) {
                    FlowRow(
                        Modifier.fillMaxWidth().selectableGroup().padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (option in AppearanceMode.entries) {
                            val selected = option == mode
                            val label = when (option) {
                                AppearanceMode.SYSTEM -> R.string.appearance_system
                                AppearanceMode.LIGHT -> R.string.appearance_light
                                AppearanceMode.DARK -> R.string.appearance_dark
                            }
                            val indicator = if (selected) {
                                Modifier.background(colors.surface, CircleShape).border(2.dp, colors.primary, CircleShape)
                            } else Modifier
                            Row(
                                Modifier.weight(1f).clip(CircleShape)
                                    .then(indicator)
                                    .selectable(selected, role = Role.RadioButton) { onModeChange(option) }
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (selected) Icon(Icons.Filled.Check, null, Modifier.size(16.dp), tint = colors.primary)
                                Text(stringResource(label), textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelLarge, color = colors.onSurface)
                            }
                        }
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeading(R.string.settings_color_palette)
                NeonGlassSurface(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.settings_neon_circuit), style = MaterialTheme.typography.titleMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for ((color, hex) in NeonSwatches) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    val shape = MaterialTheme.shapes.small
                                    Box(Modifier.height(34.dp).width(48.dp)
                                        .background(color, shape).border(1.dp, colors.outlineVariant, shape))
                                    Text(hex, style = NeonMono.copy(fontSize = 11.sp, lineHeight = 16.sp))
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Surface(shape = MaterialTheme.shapes.medium, color = colors.surfaceContainerLow) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionHeading(R.string.settings_local_storage)
                    SupportingText(R.string.settings_local_storage_description)
                }
            }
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
