package com.example.telegrambackupandroid.ui.components

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.DialogProperties
import com.example.telegrambackupandroid.ui.theme.Cyan
import com.example.telegrambackupandroid.ui.theme.LocalGlassEnabled
import com.example.telegrambackupandroid.ui.theme.LocalNeonColors
import com.example.telegrambackupandroid.ui.theme.Magenta
import com.example.telegrambackupandroid.ui.theme.Violet

@Composable
internal fun NeonGlassSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val glassEnabled = LocalGlassEnabled.current
    val neon = LocalNeonColors.current
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    Surface(
        modifier = modifier,
        shape = shape,
        color = if (glassEnabled) colors.background else neon.solidOverlay,
        contentColor = colors.onSurface,
        shadowElevation = 8.dp
    ) {
        Box(
            Modifier
                .border(1.dp, neon.glassBorder, shape)
                .drawBehind {
                    if (glassEnabled) {
                        // Soft ambient light is baked into the card so scrolling text stays sharp.
                        val radius = size.width * .56f
                        val lights = listOf(
                            Cyan to Offset(0f, 0f),
                            Violet to Offset(size.width, size.height * .18f),
                            Magenta to Offset(size.width * .38f, size.height * 1.4f)
                        )
                        for ((color, center) in lights) {
                            drawRect(
                                Brush.radialGradient(
                                    listOf(color.copy(alpha = .20f), Color.Transparent),
                                    center = center,
                                    radius = radius.coerceAtLeast(1f)
                                )
                            )
                        }
                        drawRect(neon.glass)
                    }
                }
        ) {
            content()
        }
    }
}

@Composable
internal fun NeonAlertDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit
) {
    val glassEnabled = LocalGlassEnabled.current
    val neon = LocalNeonColors.current
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    val actionColors = if (colors.primary == Cyan) colors else colors.copy(primary = colors.secondary)
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            val window = (LocalView.current.parent as? DialogWindowProvider)?.window
            val radius = with(LocalDensity.current) { 20.dp.roundToPx() }
            SideEffect {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && window != null) {
                    if (glassEnabled) {
                        window.attributes = window.attributes.apply { blurBehindRadius = radius }
                        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    }
                }
                // Keep the foreground readable even over a bright item behind the dialog.
                window?.setDimAmount(if (colors.primary == Cyan) .66f else .32f)
            }
            title()
        },
        text = text,
        confirmButton = { MaterialTheme(colorScheme = actionColors, content = confirmButton) },
        dismissButton = { MaterialTheme(colorScheme = actionColors, content = dismissButton) },
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .border(1.dp, neon.glassBorder, shape),
        shape = shape,
        containerColor = if (glassEnabled) neon.glass else neon.solidOverlay,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurface,
        tonalElevation = 0.dp,
        properties = DialogProperties(decorFitsSystemWindows = false)
    )
}
