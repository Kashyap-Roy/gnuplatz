package com.gnuplatz.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gnuplatz.engine.PlotResult
import com.gnuplatz.ui.playground.GraphPreviewPane
import com.gnuplatz.ui.theme.GnuplatzTheme
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Compose-level tests for the vector preview: pinch zoom, drag pan, reset.
 * Uses a real AndroidSVG render of a small hand-written SVG so the test does
 * not depend on the native engine.
 */
@RunWith(AndroidJUnit4::class)
class PreviewUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val previewDescription = "Gnuplot graph preview. Pinch to zoom and drag to pan."

    private val sampleSvg = """
        <svg xmlns="http://www.w3.org/2000/svg" width="800" height="600" viewBox="0 0 800 600">
          <rect x="0" y="0" width="800" height="600" fill="#ffffff"/>
          <g stroke="#0b6e4f" stroke-width="14" fill="none">
            <line x1="80" y1="520" x2="720" y2="520"/>
            <line x1="80" y1="80" x2="80" y2="520"/>
            <polyline points="80,450 200,300 320,380 440,140 560,260 720,90"/>
          </g>
          <rect x="620" y="60" width="80" height="80" fill="#ba1a1a"/>
        </svg>
    """.trimIndent()

    @Before
    fun showPreview() {
        compose.setContent {
            GnuplatzTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                    GraphPreviewPane(
                        result = PlotResult.Success(
                            svg = sampleSvg,
                            elapsedMs = 42L,
                            warnings = emptyList(),
                        ),
                        running = false,
                        onExportPng = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    private fun pinchOpen() {
        compose.onNodeWithContentDescription(previewDescription).performTouchInput {
            val c = center
            pinch(
                start0 = c + Offset(-80f, 0f),
                end0 = c + Offset(-240f, 0f),
                start1 = c + Offset(80f, 0f),
                end1 = c + Offset(240f, 0f),
                durationMillis = 400L,
            )
        }
        compose.waitForIdle()
    }

    @Test
    fun pinchZoomPanAndResetWork() {
        // Starts fitted at 1.0x with reset disabled.
        compose.onNodeWithContentDescription(previewDescription).assertExists()
        compose.onNodeWithText("1.0×").assertExists()
        compose.onNodeWithContentDescription("Reset zoom").assertIsNotEnabled()

        // A two-finger spread triples the zoom scale (distance 160 -> 480 px).
        pinchOpen()
        compose.waitForIdle()
        compose.onNodeWithText("1.0×").assertDoesNotExist()
        compose.onNodeWithContentDescription("Reset zoom").assertIsEnabled()

        // Capture the zoomed vector preview, drag it left, and verify the
        // rendered pixels actually moved (pan is clamped to the zoomed image).
        val before = compose.onNodeWithContentDescription(previewDescription)
            .captureToImage()
            .asAndroidBitmap()
        compose.onNodeWithContentDescription(previewDescription).performTouchInput {
            swipeLeft(startX = right - 30f, endX = left + 30f, durationMillis = 400L)
        }
        compose.waitForIdle()
        val after = compose.onNodeWithContentDescription(previewDescription)
            .captureToImage()
            .asAndroidBitmap()
        assertFalse("dragging at 3x must visibly pan the rendered graph", before.sameAs(after))

        // Reset returns to the fitted view and disables the button again.
        compose.onNodeWithContentDescription("Reset zoom").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("1.0×").assertExists()
        compose.onNodeWithContentDescription("Reset zoom").assertIsNotEnabled()
    }
}
