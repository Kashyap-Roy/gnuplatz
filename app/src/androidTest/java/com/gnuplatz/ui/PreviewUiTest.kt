package com.gnuplatz.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gnuplatz.engine.PlotMetadata
import com.gnuplatz.engine.PlotResult
import com.gnuplatz.engine.PlotViewport
import com.gnuplatz.ui.playground.GraphPreviewPane
import com.gnuplatz.ui.theme.GnuplatzTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Compose-level contract tests for the live graph preview. Gestures and
 * buttons only request a new gnuplot render; the preview shows real axis
 * ranges, the transient gesture transform snaps back when a request is
 * refused, and resetKey clears it after a re-render.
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

    private data class TransformCall(
        val scale: Double,
        val offsetX: Double,
        val offsetY: Double,
        val width: Int,
        val height: Int,
    )

    private fun metadata(
        xMin: Double = -5.0,
        xMax: Double = 5.0,
        yMin: Double = -2.0,
        yMax: Double = 2.0,
        is3D: Boolean = false,
        viewMap: Boolean = false,
    ): PlotMetadata = PlotMetadata(
        is3D = is3D,
        viewMap = viewMap,
        viewport = PlotViewport(
            xMin = xMin,
            xMax = xMax,
            yMin = yMin,
            yMax = yMax,
            zMin = if (is3D) -4.0 else null,
            zMax = if (is3D) 4.0 else null,
        ),
        plotLeft = 80f,
        plotRight = 720f,
        plotTop = 80f,
        plotBottom = 520f,
        documentWidth = 800f,
        documentHeight = 600f,
    )

    private fun success(metadata: PlotMetadata?): PlotResult.Success = PlotResult.Success(
        svg = sampleSvg,
        elapsedMs = 42L,
        warnings = emptyList(),
        metadata = metadata,
    )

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

    private fun swipeLeft() {
        compose.onNodeWithContentDescription(previewDescription).performTouchInput {
            swipeLeft(startX = right - 40f, endX = left + 40f, durationMillis = 300L)
        }
        compose.waitForIdle()
    }

    @Test
    fun navigableGraphShowsRangesButtonsAndReportsGestures() {
        val zoomIns = AtomicInteger(0)
        val zoomOuts = AtomicInteger(0)
        val resets = AtomicInteger(0)
        val lastTransform = AtomicReference<TransformCall?>(null)
        val accepted = mutableStateOf(true)
        val revision = mutableIntStateOf(0)

        compose.setContent {
            GnuplatzTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                    GraphPreviewPane(
                        result = success(metadata()),
                        running = false,
                        onExportPng = {},
                        modifier = Modifier.fillMaxSize(),
                        navigable = true,
                        atInitialView = false,
                        resetKey = revision.intValue,
                        onZoomIn = { zoomIns.incrementAndGet() },
                        onZoomOut = { zoomOuts.incrementAndGet() },
                        onResetView = { resets.incrementAndGet() },
                        onTransform = { scale, offsetX, offsetY, width, height ->
                            lastTransform.set(TransformCall(scale, offsetX, offsetY, width, height))
                            accepted.value
                        },
                    )
                }
            }
        }

        // Real axis ranges replace the old static zoom percentage.
        compose.onNodeWithTag("graph-range").assertTextContains("x -5..5", substring = true)
        compose.onNodeWithTag("graph-range").assertTextContains("y -2..2", substring = true)
        compose.onNodeWithText("Pinch or +/- to zoom, drag to pan", substring = true).assertExists()

        compose.onNodeWithContentDescription("Reset view").assertIsEnabled()
        compose.onNodeWithContentDescription("Zoom out").assertIsEnabled()
        compose.onNodeWithContentDescription("Zoom in").assertIsEnabled()
        compose.onNodeWithContentDescription("Zoom out").performClick()
        compose.onNodeWithContentDescription("Zoom in").performClick()
        compose.onNodeWithContentDescription("Reset view").performClick()
        compose.waitForIdle()
        assertEquals(1, zoomOuts.get())
        assertEquals(1, zoomIns.get())
        assertEquals(1, resets.get())

        val initial = compose.onNodeWithContentDescription(previewDescription)
            .captureToImage()
            .asAndroidBitmap()

        // A swipe reports a pan (scale 1) through the viewport size.
        swipeLeft()
        val pan = lastTransform.get()
        assertNotNull("drag did not report a transform", pan)
        assertEquals(1.0, pan!!.scale, 0.05)
        assertTrue("dragging left should have a negative x offset: ${pan.offsetX}", pan.offsetX < -20.0)
        assertTrue("dragging horizontally should barely move y: ${pan.offsetY}", Math.abs(pan.offsetY) < 30.0)
        assertTrue(pan.width > 100 && pan.height > 100)
        val acceptedPan = compose.onNodeWithContentDescription(previewDescription)
            .captureToImage()
            .asAndroidBitmap()
        assertFalse("accepted gesture must keep its transient transform until re-render", initial.sameAs(acceptedPan))

        // The parent bumps resetKey when the re-rendered graph arrives.
        compose.runOnIdle { revision.intValue += 1 }
        compose.waitForIdle()
        val resetAfterRender = compose.onNodeWithContentDescription(previewDescription)
            .captureToImage()
            .asAndroidBitmap()
        assertTrue("a new graph revision must snap the transform back", initial.sameAs(resetAfterRender))

        // A pinch reports scale > 1. When refused it snaps back immediately.
        accepted.value = false
        pinchOpen()
        val pinch = lastTransform.get()
        assertNotNull("pinch did not report a transform", pinch)
        assertTrue("pinch open should scale up: ${pinch!!.scale}", pinch.scale > 1.5)
        val snappedBack = compose.onNodeWithContentDescription(previewDescription)
            .captureToImage()
            .asAndroidBitmap()
        assertTrue("refused gesture must snap back to the fitted view", initial.sameAs(snappedBack))
    }

    @Test
    fun nonNavigableGraphDisablesControlsAndIgnoresGestures() {
        val transforms = AtomicInteger(0)
        compose.setContent {
            GnuplatzTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                    GraphPreviewPane(
                        result = success(metadata()),
                        running = false,
                        onExportPng = {},
                        modifier = Modifier.fillMaxSize(),
                        navigable = false,
                        atInitialView = false,
                        onZoomIn = {},
                        onZoomOut = {},
                        onResetView = {},
                        onTransform = { _, _, _, _, _ ->
                            transforms.incrementAndGet()
                            true
                        },
                    )
                }
            }
        }

        compose.onNodeWithTag("graph-range").assertTextContains("x -5..5", substring = true)
        compose.onNodeWithText("Zoom and pan need a single plot script.", substring = true).assertExists()
        compose.onNodeWithContentDescription("Zoom out").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Zoom in").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Reset view").assertIsNotEnabled()
        swipeLeft()
        assertEquals(0, transforms.get())
    }

    @Test
    fun runningGraphShowsUpdatingProgressAndDisablesActions() {
        val transforms = AtomicInteger(0)
        compose.setContent {
            GnuplatzTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                    GraphPreviewPane(
                        result = success(metadata()),
                        running = true,
                        onExportPng = {},
                        modifier = Modifier.fillMaxSize(),
                        stale = true,
                        navigable = true,
                        atInitialView = false,
                        onTransform = { _, _, _, _, _ ->
                            transforms.incrementAndGet()
                            true
                        },
                    )
                }
            }
        }

        // The previous graph stays visible while gnuplot re-renders it.
        compose.onNodeWithContentDescription(previewDescription).assertExists()
        compose.onNodeWithTag("graph-updating").assertExists()
        assertTrue(
            compose.onAllNodesWithText("Updating graph", substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            compose.onAllNodesWithText("Earlier run", substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        compose.onNodeWithContentDescription("Zoom out").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Zoom in").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Reset view").assertIsNotEnabled()
        compose.onNodeWithTag("export-png-button").assertIsNotEnabled()
        swipeLeft()
        assertEquals(0, transforms.get())
    }

    @Test
    fun gridInspectLegendAndDoubleTapResetAreInteractive() {
        val gridToggles = AtomicInteger(0)
        val resets = AtomicInteger(0)
        val series = listOf(
            com.gnuplatz.ui.playground.PlotSeries("damped sine", "#2dd4bf", inLegend = true),
            com.gnuplatz.ui.playground.PlotSeries("hidden series", null, inLegend = false),
        )
        compose.setContent {
            GnuplatzTheme(darkTheme = true) {
                Box(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                    GraphPreviewPane(
                        result = success(metadata()),
                        running = false,
                        onExportPng = {},
                        modifier = Modifier.fillMaxSize(),
                        navigable = true,
                        atInitialView = false,
                        gridOn = false,
                        gridCanToggle = true,
                        onToggleGrid = { gridToggles.incrementAndGet() },
                        series = series,
                        initialMetadata = metadata(),
                        onResetView = { resets.incrementAndGet() },
                    )
                }
            }
        }

        compose.onNodeWithTag("grid-toggle-button").performClick()
        compose.waitForIdle()
        assertEquals(1, gridToggles.get())
        compose.onNodeWithTag("graph-zoom-factor").assertTextEquals("1.0x")
        compose.onNodeWithTag("graph-meta").assertTextContains("2D CARTESIAN", substring = true)
        compose.onNodeWithText("damped sine").assertExists()
        assertTrue(
            compose.onAllNodesWithText("hidden series").fetchSemanticsNodes().isEmpty(),
        )

        compose.onNodeWithTag("inspect-toggle-button").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Tap any point", substring = true).assertExists()
        compose.onNodeWithContentDescription(previewDescription).performTouchInput { click(center) }
        compose.waitForIdle()
        compose.onNodeWithText("x = 0", substring = true).assertExists()
        compose.onNodeWithText("y = 0", substring = true).assertExists()

        compose.onNodeWithContentDescription(previewDescription).performTouchInput { doubleClick(center) }
        compose.waitForIdle()
        assertTrue("double tap should request a reset", resets.get() >= 1)
    }

    @Test
    fun threeDAndMapGraphsShowAppropriateHintsAndRanges() {
        val metadataState = mutableStateOf(metadata(is3D = true, viewMap = false))
        compose.setContent {
            GnuplatzTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                    GraphPreviewPane(
                        result = success(metadataState.value),
                        running = false,
                        onExportPng = {},
                        modifier = Modifier.fillMaxSize(),
                        navigable = true,
                        atInitialView = true,
                    )
                }
            }
        }

        compose.onNodeWithTag("graph-range").assertTextEquals("x -5..5 · y -2..2 · z -4..4")
        compose.onNodeWithText("Drag to rotate, pinch or +/- to zoom", substring = true).assertExists()
        compose.onNodeWithContentDescription("Reset view").assertIsNotEnabled()

        // A contour map viewed from above pans in 2D and hides the z range.
        compose.runOnIdle {
            metadataState.value = metadata(is3D = true, viewMap = true)
        }
        compose.waitForIdle()
        compose.onNodeWithTag("graph-range").assertTextEquals("x -5..5 · y -2..2")
        compose.onNodeWithText("Pinch or +/- to zoom, drag to pan", substring = true).assertExists()
        assertTrue(
            compose.onAllNodesWithText("Drag to rotate", substring = true)
                .fetchSemanticsNodes()
                .isEmpty(),
        )
    }
}
