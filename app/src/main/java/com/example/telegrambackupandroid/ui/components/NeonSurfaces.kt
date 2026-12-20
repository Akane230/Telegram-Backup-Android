package com.example.telegrambackupandroid.ui.components

import android.graphics.Paint
import android.graphics.Path
import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.example.telegrambackupandroid.ui.theme.Cyan
import com.example.telegrambackupandroid.ui.theme.LocalGlassEnabled
import com.example.telegrambackupandroid.ui.theme.LocalNeonColors
import com.example.telegrambackupandroid.ui.theme.Magenta
import com.example.telegrambackupandroid.ui.theme.Violet

private val LocalAmbientBackdrop = staticCompositionLocalOf { false }

@Composable
internal fun NeonAmbientBackdrop(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    // The soft in-window artwork is independent of Android's cross-window blur setting.
    val ambient = enabled && LocalView.current.isHardwareAccelerated
    val background = MaterialTheme.colorScheme.background
    val dark = MaterialTheme.colorScheme.primary == Cyan
    Box(modifier.drawWithCache {
        val width = size.width.coerceIn(320.dp.toPx(), 440.dp.toPx())
        val left = (size.width - width) / 2
        fun light(color: Color, opacity: Float, x: Float, y: Float, radius: Float) = Brush.radialGradient(
            0f to color.copy(alpha = opacity),
            .45f to color.copy(alpha = opacity * .72f),
            1f to color.copy(alpha = 0f),
            center = Offset(left + width * x, width * y),
            radius = width * radius
        )
        val cyan = light(Cyan, if (dark) .08f else .07f, .04f, .47f, .72f)
        val violet = light(Violet, if (dark) .09f else .06f, .94f, .80f, .74f)
        val magenta = light(Magenta, if (dark) .06f else .04f, .38f, 1.08f, .59f)
        onDrawBehind {
            drawRect(background)
            if (ambient) {
                drawRect(cyan)
                drawRect(violet)
                drawRect(magenta)
            }
        }
    }) {
        CompositionLocalProvider(LocalAmbientBackdrop provides ambient, content = content)
    }
}

@Composable
internal fun NeonGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    chrome: Boolean = false,
    content: @Composable () -> Unit
) {
    val ambient = LocalAmbientBackdrop.current
    val glassEnabled = ambient || LocalGlassEnabled.current
    val neon = LocalNeonColors.current
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = shape,
        color = when {
            ambient -> neon.glass
            glassEnabled -> colors.background
            else -> neon.solidOverlay
        },
        contentColor = colors.onSurface,
        // Android's elevation shadow can show its inset mask through a translucent face.
        shadowElevation = when {
            ambient -> 0.dp
            chrome -> 2.dp
            else -> 8.dp
        }
    ) {
        Box(
            Modifier
                .border(1.dp, neon.glassBorder, shape)
                .drawBehind {
                    if (glassEnabled && !ambient) {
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
                                    listOf(color.copy(alpha = if (chrome) .09f else .20f), Color.Transparent),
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
internal fun Modifier.raisedFace(radius: Dp, face: Color, depth: Float = 1f): Modifier {
    val neon = LocalNeonColors.current
    return drawWithCache {
        val offset = 6.dp.toPx() * depth
        val blur = 14.dp.toPx() * depth
        val corner = minOf(radius.toPx(), size.height / 2f, size.width / 2f)
        fun shadow(color: Color, shift: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = face.toArgb()
            setShadowLayer(blur, shift, shift, color.toArgb())
        }
        val highlight = shadow(neon.controlHighlight, -offset)
        val shade = shadow(neon.controlShade, offset)
        onDrawBehind {
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, corner, corner, highlight)
                canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, corner, corner, shade)
            }
        }
    }
}

// Only the shadows of the surrounding frame should be visible inside the field.
@Composable
internal fun Modifier.insetFace(radius: Dp): Modifier {
    val neon = LocalNeonColors.current
    return drawWithCache {
        val offset = 3.dp.toPx()
        val blur = 8.dp.toPx()
        val corner = minOf(radius.toPx(), size.height / 2f, size.width / 2f)
        val opening = Path().apply {
            addRoundRect(0f, 0f, size.width, size.height, corner, corner, Path.Direction.CW)
        }
        val frame = Path(opening).apply {
            fillType = Path.FillType.EVEN_ODD
            addRect(-blur, -blur, size.width + blur, size.height + blur, Path.Direction.CW)
        }
        fun shadow(color: Color, shift: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            setShadowLayer(blur, shift, shift, color.toArgb())
        }
        val highlight = shadow(neon.controlHighlight, -offset)
        val shade = shadow(neon.controlShade, offset)
        onDrawWithContent {
            drawContent()
            drawIntoCanvas { canvas ->
                with(canvas.nativeCanvas) {
                    save()
                    clipPath(opening)
                    drawPath(frame, highlight)
                    drawPath(frame, shade)
                    restore()
                }
            }
        }
    }
}

@Composable
internal fun NeonPanel(
    modifier: Modifier = Modifier,
    radius: Dp = 24.dp,
    content: @Composable () -> Unit
) {
    val face = MaterialTheme.colorScheme.surface
    Surface(
        modifier = modifier.raisedFace(radius, face),
        shape = RoundedCornerShape(radius),
        color = face,
        content = content
    )
}

@Composable
internal fun NeonRaisedIcon(size: Dp, content: @Composable () -> Unit) {
    NeonPanel(Modifier.size(size), 16.dp) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
internal fun NeonListSurface(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        content = content
    )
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
