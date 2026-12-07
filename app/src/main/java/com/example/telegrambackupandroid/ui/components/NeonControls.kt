package com.example.telegrambackupandroid.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.telegrambackupandroid.ui.theme.Cyan
import com.example.telegrambackupandroid.ui.theme.LocalNeonColors
import com.example.telegrambackupandroid.ui.theme.Navy

@Composable
internal fun NeonButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val depth by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = tween(durationMillis = 150),
        label = "Button depth"
    )
    val neon = LocalNeonColors.current
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 56.dp)
            .drawWithContent {
                drawContent()
                if (enabled && !focused) {
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            listOf(
                                lerp(neon.controlHighlight, neon.controlShade, depth),
                                lerp(neon.controlShade, neon.controlHighlight, depth)
                            )
                        ),
                        cornerRadius = CornerRadius(size.height / 2f),
                        style = Stroke(width = 2.dp.toPx()),
                        alpha = .55f
                    )
                }
            },
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Navy),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp, pressedElevation = 0.dp),
        border = if (focused) BorderStroke(3.dp, Navy) else null,
        content = content
    )
}

@Composable
internal fun NeonTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    supportingText: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    isError: Boolean = false,
    singleLine: Boolean = false,
    minLines: Int = 1,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None
) {
    val colors = MaterialTheme.colorScheme
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        modifier = modifier,
        supportingText = supportingText,
        enabled = enabled,
        isError = isError,
        singleLine = singleLine,
        minLines = minLines,
        textStyle = textStyle,
        keyboardOptions = keyboardOptions,
        visualTransformation = visualTransformation,
        shape = MaterialTheme.shapes.medium,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceContainerLow,
            unfocusedContainerColor = colors.surfaceContainerHigh,
            disabledContainerColor = colors.surfaceContainerHigh,
            errorContainerColor = colors.surfaceContainerLow,
            focusedLabelColor = if (colors.primary == Cyan) colors.primary else colors.secondary
        )
    )
}

@Composable
internal fun NeonChoiceChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    enabled: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        enabled = enabled,
        shape = CircleShape,
        interactionSource = interaction,
        leadingIcon = if (selected) {
            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
        } else null,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = colors.surface,
            selectedContainerColor = colors.surfaceContainerHigh,
            selectedLabelColor = colors.onSurface,
            selectedLeadingIconColor = colors.primary
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = if (focused) colors.primary else colors.outline,
            selectedBorderColor = colors.primary,
            borderWidth = if (focused) 3.dp else 1.dp,
            selectedBorderWidth = if (focused) 3.dp else 2.dp
        )
    )
}

internal enum class StatusTone { SUCCESS, NEUTRAL, WARNING, ERROR }

@Composable
internal fun NeonStatusChip(text: String, tone: StatusTone, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val neon = LocalNeonColors.current
    val (background, foreground, icon) = when (tone) {
        StatusTone.SUCCESS -> Triple(neon.successContainer, neon.onSuccessContainer, Icons.Filled.CheckCircle)
        StatusTone.NEUTRAL -> Triple(colors.surfaceContainerHigh, colors.onSurface, Icons.Filled.Info)
        StatusTone.WARNING -> Triple(neon.warningContainer, neon.onWarningContainer, Icons.Filled.Warning)
        StatusTone.ERROR -> Triple(colors.errorContainer, colors.onErrorContainer, Icons.Filled.Close)
    }
    Surface(modifier = modifier, shape = CircleShape, color = background, contentColor = foreground) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(text, Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelMedium)
        }
    }
}
