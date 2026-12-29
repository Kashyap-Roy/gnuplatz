package com.gnuplatz.playground

import com.gnuplatz.engine.PlotMetadata
import com.gnuplatz.engine.PlotViewport
import com.gnuplatz.ui.playground.GraphNavigator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GraphNavigatorTest {
    @Test
    fun zoomFactorAndPlotKindDescribeNavigationState() {
        val initial = metadata(PlotViewport(-10.0, 10.0, -5.0, 5.0))
        val zoomed = metadata(PlotViewport(-5.0, 5.0, -2.5, 2.5))
        assertEquals(2.0, GraphNavigator.zoomFactor(initial, zoomed), 1e-9)
        assertEquals(1.0, GraphNavigator.zoomFactor(initial, initial), 1e-9)
        assertEquals(1.0, GraphNavigator.zoomFactor(null, zoomed), 1e-9)
        assertEquals("2D CARTESIAN", GraphNavigator.plotKindLabel(initial))
        assertEquals(
            "3D SURFACE",
            GraphNavigator.plotKindLabel(metadata(is3D = true, viewMap = false)),
        )
        assertEquals(
            "3D CONTOUR MAP",
            GraphNavigator.plotKindLabel(metadata(is3D = true, viewMap = true)),
        )
    }

    @Test
    fun sampleMapsFittedTapBackToDataCoordinatesIncludingLogAxis() {
        val meta = metadata(
            PlotViewport(0.0, 100.0, 1.0, 1000.0, xLogBase = null, yLogBase = 10.0),
            plotLeft = 100f,
            plotRight = 700f,
            plotTop = 100f,
            plotBottom = 500f,
            docWidth = 800f,
            docHeight = 600f,
        )
        // Viewport 800x600 fits the 800x600 document at 1:1 with plot box center
        // at document (400, 300) -> screen (400, 300).
        val center = GraphNavigator.sample(meta, 400.0, 300.0, 800, 600)
        assertNotNull(center)
        assertEquals(50.0, center!!.x, 1e-6)
        // y=300 is halfway vertically in log space between 1 and 1000.
        assertEquals(Math.sqrt(1000.0), center.y, 1e-6)
        assertNull(GraphNavigator.sample(meta, 10.0, 10.0, 800, 600))
        assertNull(GraphNavigator.sample(meta, 400.0, 300.0, 0, 600))
    }

    private fun metadata(
        viewport: PlotViewport = PlotViewport(-10.0, 10.0, -10.0, 10.0),
        is3D: Boolean = false,
        viewMap: Boolean = false,
        plotLeft: Float = 100f,
        plotRight: Float = 700f,
        plotTop: Float = 100f,
        plotBottom: Float = 500f,
        docWidth: Float = 800f,
        docHeight: Float = 600f,
    ): PlotMetadata = PlotMetadata(
        is3D = is3D,
        viewMap = viewMap,
        viewport = viewport,
        plotLeft = plotLeft,
        plotRight = plotRight,
        plotTop = plotTop,
        plotBottom = plotBottom,
        documentWidth = docWidth,
        documentHeight = docHeight,
    )

    @Test
    fun zoomChangesLinearRangesAroundCenter() {
        val meta = metadata()
        val zoomIn = GraphNavigator.zoom(meta, 2.0)!!
        assertEquals(-5.0, zoomIn.xMin, 1e-9)
        assertEquals(5.0, zoomIn.xMax, 1e-9)
        assertEquals(-5.0, zoomIn.yMin, 1e-9)
        assertEquals(5.0, zoomIn.yMax, 1e-9)

        val zoomOut = GraphNavigator.zoom(meta, 0.5)!!
        assertEquals(-20.0, zoomOut.xMin, 1e-9)
        assertEquals(20.0, zoomOut.xMax, 1e-9)
        assertEquals(-20.0, zoomOut.yMin, 1e-9)
        assertEquals(20.0, zoomOut.yMax, 1e-9)
    }

    @Test
    fun zoomScalesLogAxesInLogSpace() {
        val meta = metadata(
            PlotViewport(-2.0, 2.0, 1.0, 100.0, xLogBase = null, yLogBase = 10.0),
        )
        // Doubling the zoom halves the number of decades on the log y axis.
        val zoomIn = GraphNavigator.zoom(meta, 2.0)!!
        assertEquals(-1.0, zoomIn.xMin, 1e-9)
        assertEquals(1.0, zoomIn.xMax, 1e-9)
        assertEquals(Math.sqrt(10.0), zoomIn.yMin, 1e-9)
        assertEquals(Math.sqrt(1000.0), zoomIn.yMax, 1e-9)
        assertEquals(100.0, zoomIn.yMin * zoomIn.yMax, 1e-9)

        // Zooming out doubles the decades and keeps the geometric center.
        val zoomOut = GraphNavigator.zoom(meta, 0.5)!!
        assertEquals(0.1, zoomOut.yMin, 1e-9)
        assertEquals(1000.0, zoomOut.yMax, 1e-9)
        assertEquals(100.0, zoomOut.yMin * zoomOut.yMax, 1e-9)
    }

    @Test
    fun zoomOf3dVolumeScalesZWhileMapKeepsZAlone() {
        val volumeMeta = metadata(
            PlotViewport(-2.0, 2.0, -2.0, 2.0, zMin = -4.0, zMax = 4.0, rotX = 60.0, rotZ = 30.0),
            is3D = true,
        )
        val zoomed = GraphNavigator.zoom(volumeMeta, 2.0)!!
        assertEquals(-1.0, zoomed.xMin, 1e-9)
        assertEquals(1.0, zoomed.xMax, 1e-9)
        assertEquals(-2.0, zoomed.zMin!!, 1e-9)
        assertEquals(2.0, zoomed.zMax!!, 1e-9)

        val mapMeta = metadata(
            PlotViewport(-2.0, 2.0, -2.0, 2.0, zMin = -4.0, zMax = 4.0),
            is3D = true,
            viewMap = true,
        )
        val mapZoomed = GraphNavigator.zoom(mapMeta, 2.0)!!
        assertEquals(-1.0, mapZoomed.xMin, 1e-9)
        assertEquals(1.0, mapZoomed.xMax, 1e-9)
        assertEquals(-4.0, mapZoomed.zMin!!, 1e-9)
        assertEquals(4.0, mapZoomed.zMax!!, 1e-9)
    }

    @Test
    fun transformMapsPanPixelsToDataRanges() {
        val meta = metadata()
        // Dragging content left by 60 px reveals data to the right; the plot
        // box is 600 px wide for a 20-unit x range, so the window shifts by 2.
        val panned = GraphNavigator.transform(
            metadata = meta,
            scale = 1.0,
            offsetX = -60.0,
            offsetY = 0.0,
            viewportWidth = 800,
            viewportHeight = 600,
        )!!
        assertEquals(-8.0, panned.xMin, 1e-9)
        assertEquals(12.0, panned.xMax, 1e-9)
        assertEquals(-10.0, panned.yMin, 1e-9)
        assertEquals(10.0, panned.yMax, 1e-9)

        // Dragging content up by 40 px reveals lower y values.
        val pannedUp = GraphNavigator.transform(
            metadata = meta,
            scale = 1.0,
            offsetX = 0.0,
            offsetY = -40.0,
            viewportWidth = 800,
            viewportHeight = 600,
        )!!
        assertEquals(-10.0, pannedUp.xMin, 1e-9)
        assertEquals(10.0, pannedUp.xMax, 1e-9)
        assertEquals(-12.0, pannedUp.yMin, 1e-9)
        assertEquals(8.0, pannedUp.yMax, 1e-9)
    }

    @Test
    fun transformMapsPinchScaleThroughPlotBoxAndLogSpace() {
        val meta = metadata()
        val zoomed = GraphNavigator.transform(
            metadata = meta,
            scale = 2.0,
            offsetX = 0.0,
            offsetY = 0.0,
            viewportWidth = 800,
            viewportHeight = 600,
        )!!
        assertEquals(-5.0, zoomed.xMin, 1e-9)
        assertEquals(5.0, zoomed.xMax, 1e-9)
        assertEquals(-5.0, zoomed.yMin, 1e-9)
        assertEquals(5.0, zoomed.yMax, 1e-9)

        val logMeta = metadata(
            PlotViewport(1.0, 100.0, 1.0, 100.0, xLogBase = 10.0, yLogBase = 10.0),
        )
        val logZoom = GraphNavigator.transform(
            metadata = logMeta,
            scale = 2.0,
            offsetX = 0.0,
            offsetY = 0.0,
            viewportWidth = 800,
            viewportHeight = 600,
        )!!
        assertEquals(Math.sqrt(10.0), logZoom.xMin, 1e-9)
        assertEquals(10.0 * Math.sqrt(10.0), logZoom.xMax, 1e-9)
        assertEquals(Math.sqrt(10.0), logZoom.yMin, 1e-9)
        assertEquals(10.0 * Math.sqrt(10.0), logZoom.yMax, 1e-9)
    }

    @Test
    fun transformHandlesRefitViewportLetterboxing() {
        // A 4:3 SVG in a wider 1000x600 viewport fits at 1.0 with side bars.
        val meta = metadata()
        val panned = GraphNavigator.transform(
            metadata = meta,
            scale = 1.0,
            offsetX = -60.0,
            offsetY = 0.0,
            viewportWidth = 1000,
            viewportHeight = 600,
        )!!
        assertEquals(-8.0, panned.xMin, 1e-9)
        assertEquals(12.0, panned.xMax, 1e-9)
    }

    @Test
    fun rotationAdjusts3dAnglesAndWrapsZ() {
        val meta = metadata(
            PlotViewport(-2.0, 2.0, -2.0, 2.0, zMin = -4.0, zMax = 4.0, rotX = 60.0, rotZ = 30.0),
            is3D = true,
        )
        val rotated = GraphNavigator.rotate(meta, dxPixels = 100.0, dyPixels = 50.0)!!
        assertEquals(75.0, rotated.rotX, 1e-9)
        assertEquals(0.0, rotated.rotZ, 1e-9)
        assertEquals(-2.0, rotated.xMin, 1e-9)
        assertEquals(-4.0, rotated.zMin!!, 1e-9)

        // rotX is clamped to gnuplot's usable range and rotZ wraps.
        val clamped = GraphNavigator.rotate(meta, dxPixels = 1200.0, dyPixels = 1000.0)!!
        assertEquals(179.0, clamped.rotX, 1e-9)
        assertEquals(30.0, clamped.rotZ, 1e-9)

        // A map contour plot is panned in 2D, not rotated.
        val mapMeta = metadata(
            PlotViewport(-2.0, 2.0, -2.0, 2.0, zMin = -4.0, zMax = 4.0, rotX = 90.0, rotZ = 0.0),
            is3D = true,
            viewMap = true,
        )
        assertNull(GraphNavigator.rotate(mapMeta, 50.0, 20.0))
        val mapPanned = GraphNavigator.transform(
            metadata = mapMeta,
            scale = 1.0,
            offsetX = -60.0,
            offsetY = 0.0,
            viewportWidth = 800,
            viewportHeight = 600,
        )!!
        assertTrue(mapPanned.xMin > -2.0)
        assertEquals(90.0, mapPanned.rotX, 1e-9)
    }

    @Test
    fun transformDispatches3dDragToRotationAndPinchToZoom() {
        val meta = metadata(
            PlotViewport(-2.0, 2.0, -2.0, 2.0, zMin = -4.0, zMax = 4.0, rotX = 60.0, rotZ = 30.0),
            is3D = true,
        )
        val rotated = GraphNavigator.transform(
            metadata = meta,
            scale = 1.0,
            offsetX = -30.0,
            offsetY = 20.0,
            viewportWidth = 800,
            viewportHeight = 600,
        )!!
        assertEquals(66.0, rotated.rotX, 1e-9)
        assertEquals(39.0, rotated.rotZ, 1e-9)
        assertEquals(-2.0, rotated.xMin, 1e-9)

        val zoomed = GraphNavigator.transform(
            metadata = meta,
            scale = 2.0,
            offsetX = -30.0,
            offsetY = 20.0,
            viewportWidth = 800,
            viewportHeight = 600,
        )!!
        assertEquals(60.0, zoomed.rotX, 1e-9)
        assertEquals(30.0, zoomed.rotZ, 1e-9)
        assertEquals(-1.0, zoomed.xMin, 1e-9)
        assertEquals(-2.0, zoomed.zMin!!, 1e-9)
    }

    @Test
    fun invalidTransformInputsReturnNull() {
        val meta = metadata()
        assertNull(GraphNavigator.transform(meta, 0.0, 0.0, 0.0, 800, 600))
        assertNull(GraphNavigator.transform(meta, Double.NaN, 0.0, 0.0, 800, 600))
        assertNull(GraphNavigator.transform(meta, 1.0, 0.0, 0.0, 0, 600))
        assertNull(GraphNavigator.zoom(meta, 0.0))
        assertNull(GraphNavigator.rotate(meta, 10.0, 10.0))
    }

    @Test
    fun sameViewAndRangeLabelReflectNavigationState() {
        val initial = metadata(
            PlotViewport(-5.0, 5.0, -2.0, 2.0, zMin = -4.0, zMax = 4.0, rotX = 60.0, rotZ = 30.0),
            is3D = true,
        )
        val same = initial.withViewport(initial.viewport.copy(xMax = 5.0 + 1e-9))
        assertTrue(GraphNavigator.sameView(initial.viewport, same.viewport))
        assertFalse(GraphNavigator.sameView(initial.viewport, GraphNavigator.zoom(initial, 1.25)!!))

        val label = GraphNavigator.rangeLabel(initial)
        assertTrue(label.contains("x -5..5"))
        assertTrue(label.contains("y -2..2"))
        assertTrue(label.contains("z -4..4"))
        val mapLabel = GraphNavigator.rangeLabel(metadata(is3D = true, viewMap = true))
        assertFalse(mapLabel.contains("z "))
        assertNotNull(GraphNavigator.rangeLabel(metadata()))
    }
}
