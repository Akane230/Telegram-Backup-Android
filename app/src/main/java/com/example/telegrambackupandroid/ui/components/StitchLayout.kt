package com.example.telegrambackupandroid.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.telegrambackupandroid.R

@Composable
internal fun RaisedAction(
    icon: ImageVector?,
    label: Int,
    onClick: () -> Unit,
    iconOnly: Boolean = false,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    NeonPanel(modifier, 28.dp) {
        Row(
            Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .defaultMinSize(48.dp, 48.dp).padding(horizontal = if (iconOnly) 0.dp else 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) Icon(icon, if (iconOnly) stringResource(label) else null, Modifier.size(if (iconOnly) 24.dp else 19.dp))
            if (!iconOnly) Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
internal fun ScreenTitle(
    title: String,
    subtitle: String? = null,
    back: (() -> Unit)? = null,
    action: @Composable () -> Unit = {}
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (back != null) RaisedAction(Icons.AutoMirrored.Filled.ArrowBack, R.string.navigate_back, back, true)
        Column(Modifier.weight(1f)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            subtitle?.let { Caption(it) }
        }
        action()
    }
}

@Composable
internal fun Caption(value: String) {
    Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun Panel(content: @Composable ColumnScope.() -> Unit) {
    NeonPanel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

// Draw adjacent lazy items as one list, keeping large scan results virtualized.
@Composable
internal fun GroupRow(
    first: Boolean,
    last: Boolean,
    header: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    val top = if (first) 16.dp else 0.dp
    val bottom = if (last) 16.dp else 0.dp
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(top, top, bottom, bottom)
    Surface(
        Modifier.fillMaxWidth(),
        shape = shape,
        color = if (header) colors.surfaceContainerHigh else colors.surfaceContainerLow,
        border = BorderStroke(0.5.dp, colors.outlineVariant)
    ) {
        Row(
            Modifier.then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick))
                .padding(horizontal = 16.dp, vertical = if (header) 8.dp else 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

@Composable
internal fun ResultRow(title: String, description: String, status: Int, tone: StatusTone, icon: ImageVector) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (description.isNotEmpty()) Caption(description)
        }
        NeonStatusChip(stringResource(status), tone, iconOverride = icon)
    }
}

@Composable
internal fun Segments(
    options: List<Pair<Int, ImageVector>>,
    selected: Int,
    enabled: Boolean = true,
    onSelect: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val large = LocalDensity.current.fontScale > 1.25f
    Surface(Modifier.insetFace(28.dp), shape = RoundedCornerShape(28.dp), color = colors.surface) {
        Row(Modifier.fillMaxWidth().selectableGroup().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEachIndexed { index, (label, icon) ->
                val active = selected == index
                val outline = if (active) Modifier.background(colors.surface, CircleShape)
                    .border(2.dp, colors.primary, CircleShape) else Modifier
                Row(
                    Modifier.weight(1f).clip(CircleShape).then(outline)
                        .selectable(active, enabled, Role.RadioButton) { onSelect(index) }
                        .heightIn(min = 48.dp).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!large) Icon(icon, null, Modifier.size(18.dp), tint = if (active) colors.primary else colors.onSurfaceVariant)
                    Text(stringResource(label), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
