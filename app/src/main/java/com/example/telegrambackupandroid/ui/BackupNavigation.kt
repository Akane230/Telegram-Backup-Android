package com.example.telegrambackupandroid.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.telegrambackupandroid.R
import com.example.telegrambackupandroid.ui.components.NeonAmbientBackdrop
import com.example.telegrambackupandroid.ui.components.NeonGlassSurface
import com.example.telegrambackupandroid.ui.components.NeonRaisedIcon
import com.example.telegrambackupandroid.ui.theme.Cyan
import com.example.telegrambackupandroid.ui.theme.LocalNeonColors

internal enum class BackupTab(@StringRes val label: Int, @StringRes val title: Int = label) {
    HOME(R.string.navigation_home, R.string.backup_home_title),
    FOLDERS(R.string.folders_title),
    TELEGRAM(R.string.navigation_telegram, R.string.telegram_destinations),
    SETTINGS(R.string.navigation_settings)
}

@Composable
internal fun BackupNavigation(tab: BackupTab, onSelect: (BackupTab) -> Unit, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val neon = LocalNeonColors.current
    NeonAmbientBackdrop(tab == BackupTab.HOME || tab == BackupTab.SETTINGS, Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = Color.Transparent,
            contentColor = colors.onBackground,
            topBar = {
                NeonGlassSurface(Modifier.fillMaxWidth(), shape = RectangleShape, chrome = true) {
                    Row(
                        Modifier.fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (tab == BackupTab.HOME) {
                            NeonRaisedIcon(36.dp) {
                                Icon(painterResource(R.drawable.ic_backup_cloud), null, tint = colors.primary, modifier = Modifier.size(20.dp))
                            }
                        }
                        Text(
                            stringResource(tab.title),
                            Modifier.weight(1f).semantics { heading() },
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (tab == BackupTab.HOME) {
                            Surface(shape = CircleShape, color = colors.surfaceContainerHigh, contentColor = colors.onSurface) {
                                Text(
                                    stringResource(R.string.home_on_device), Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            },
            bottomBar = {
                NeonGlassSurface(Modifier.fillMaxWidth(), shape = RectangleShape, chrome = true) {
                    Row(
                        Modifier.fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                            .height(IntrinsicSize.Min)
                            .selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (destination in BackupTab.entries) {
                            val selected = destination == tab
                            val inset = if (selected) {
                                Modifier.background(
                                    Brush.linearGradient(listOf(neon.controlShade, colors.surface, neon.controlHighlight)),
                                    CircleShape
                                ).border(2.dp, colors.primary, CircleShape)
                            } else Modifier
                            val accentText = if (colors.primary == Cyan) colors.primary else colors.secondary
                            val tint = if (selected) accentText else colors.onSurfaceVariant
                            Surface(
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                shape = CircleShape,
                                color = Color.Transparent
                            ) {
                                Column(
                                    Modifier.clip(CircleShape).then(inset).selectable(selected, role = Role.Tab) { onSelect(destination) }
                                        .heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 5.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    val icon = when (destination) {
                                        BackupTab.HOME -> rememberVectorPainter(Icons.Filled.Home)
                                        BackupTab.FOLDERS -> painterResource(R.drawable.ic_backup_folder)
                                        BackupTab.TELEGRAM -> painterResource(R.drawable.ic_backup_send)
                                        BackupTab.SETTINGS -> rememberVectorPainter(Icons.Filled.Settings)
                                    }
                                    Icon(icon, null, Modifier.size(20.dp), tint = tint)
                                    Text(stringResource(destination.label), style = MaterialTheme.typography.labelSmall,
                                        textAlign = TextAlign.Center, color = tint)
                                }
                            }
                        }
                    }
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) { content() }
        }
    }
}
