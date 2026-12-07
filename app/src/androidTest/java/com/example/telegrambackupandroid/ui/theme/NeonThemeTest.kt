package com.example.telegrambackupandroid.ui.theme

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.telegrambackupandroid.ui.components.NeonAlertDialog
import com.example.telegrambackupandroid.ui.components.NeonButton
import com.example.telegrambackupandroid.ui.components.NeonGlassSurface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test

class NeonThemeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun solidFallbackKeepsSurfaceDimensionsAndDialogActions() {
        val dark = mutableStateOf(true)
        val glass = mutableStateOf(false)
        val dialog = mutableStateOf(false)
        var confirmed = 0
        compose.setContent {
            TelegramBackupAndroidTheme(darkTheme = dark.value) {
                CompositionLocalProvider(LocalGlassEnabled provides glass.value) {
                    Column {
                        NeonGlassSurface(Modifier.size(120.dp, 64.dp).testTag("surface")) {}
                        NeonButton(onClick = { dialog.value = true }) { Text("Open dialog") }
                    }
                    if (dialog.value) {
                        NeonAlertDialog(
                            onDismissRequest = { dialog.value = false },
                            title = { Text("Dialog title") },
                            text = { Text("Dialog body") },
                            confirmButton = {
                                TextButton(onClick = {
                                    confirmed++
                                    dialog.value = false
                                }) { Text("Confirm") }
                            },
                            dismissButton = {
                                TextButton(onClick = { dialog.value = false }) { Text("Cancel") }
                            }
                        )
                    }
                }
            }
        }

        val surface = compose.onNodeWithTag("surface")
        val fallbackSize = surface.getUnclippedBoundsInRoot()
        fun sampleSurface(): Int {
            val pixels = surface.captureToImage().toPixelMap()
            return pixels[pixels.width / 4, pixels.height / 4].toArgb()
        }

        assertEquals(DarkNeonColors.solidOverlay.toArgb(), sampleSurface())
        compose.onNodeWithText("Open dialog").performClick()
        val fallbackConfirm = compose.onNodeWithText("Confirm").getUnclippedBoundsInRoot()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Dialog title").assertDoesNotExist()

        compose.runOnIdle { glass.value = true }
        assertEquals(fallbackSize, surface.getUnclippedBoundsInRoot())
        assertNotEquals(DarkNeonColors.solidOverlay.toArgb(), sampleSurface())
        compose.onNodeWithText("Open dialog").performClick()
        assertEquals(fallbackConfirm, compose.onNodeWithText("Confirm").getUnclippedBoundsInRoot())
        compose.onNodeWithText("Confirm").performClick()
        compose.runOnIdle {
            assertEquals(1, confirmed)
            dark.value = false
            glass.value = false
        }
        assertEquals(LightNeonColors.solidOverlay.toArgb(), sampleSurface())
    }
}
