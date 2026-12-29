package com.gnuplatz.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineMetadataTest {
    private fun viewLine(
        plot: Double = 1.0,
        splot: Double = 0.0,
        viewMap: Double = 0.0,
        xMin: Double = -5.0,
        xMax: Double = 5.0,
        yMin: Double = -2.0,
        yMax: Double = 2.0,
        zMin: Double = -10.0,
        zMax: Double = 10.0,
        termXMin: Double = 100.0,
        termXMax: Double = 700.0,
        termYMin: Double = 100.0,
        termYMax: Double = 500.0,
        docWidth: Double = 800.0,
        docHeight: Double = 600.0,
        rotX: Double = 60.0,
        rotZ: Double = 30.0,
        viewScale: Double = 1.0,
        viewZScale: Double = 1.0,
        xLog: Double = 10.0,
        yLog: Double = 10.0,
        zLog: Double = 10.0,
    ): String = listOf(
        plot, splot, viewMap, xMin, xMax, yMin, yMax, zMin, zMax,
        termXMin, termXMax, termYMin, termYMax, docWidth, docHeight,
        rotX, rotZ, viewScale, viewZScale, xLog, yLog, zLog,
    ).joinToString("|") { String.format(java.util.Locale.US, "%.17g", it) }

    private fun log(
        line: String = viewLine(),
        logScale: String = "\tlogscaling on none",
    ): String = buildString {
        append("some earlier output\n")
        append(EngineMetadata.BLOCK_BEGIN).append('\n')
        append(EngineMetadata.VIEW_PREFIX).append(line).append('\n')
        append(logScale).append('\n')
        append(EngineMetadata.BLOCK_END).append('\n')
        append("trailing output\n")
    }

    @Test
    fun parsesLinear2dMetadataAndPlotBox() {
        val metadata = EngineMetadata.parse(log())
        assertNotNull(metadata)
        metadata!!
        assertFalse(metadata.is3D)
        assertFalse(metadata.viewMap)
        assertEquals(-5.0, metadata.viewport.xMin, 0.0)
        assertEquals(5.0, metadata.viewport.xMax, 0.0)
        assertEquals(-2.0, metadata.viewport.yMin, 0.0)
        assertEquals(2.0, metadata.viewport.yMax, 0.0)
        assertNull(metadata.viewport.zMin)
        assertNull(metadata.viewport.xLogBase)
        assertNull(metadata.viewport.yLogBase)
        assertEquals(100f, metadata.plotLeft, 0f)
        assertEquals(700f, metadata.plotRight, 0f)
        assertEquals(100f, metadata.plotTop, 0f)
        assertEquals(500f, metadata.plotBottom, 0f)
        assertEquals(800f, metadata.documentWidth, 0f)
        assertEquals(600f, metadata.documentHeight, 0f)
        assertEquals(60.0, metadata.viewport.rotX, 0.0)
        assertEquals(30.0, metadata.viewport.rotZ, 0.0)
    }

    @Test
    fun parses3dAndMapFlags() {
        val volume = EngineMetadata.parse(
            log(viewLine(plot = 0.0, splot = 1.0, rotX = 65.0, rotZ = 25.0, viewScale = 1.2, viewZScale = 1.4)),
        )!!
        assertTrue(volume.is3D)
        assertFalse(volume.viewMap)
        assertEquals(-10.0, volume.viewport.zMin!!, 0.0)
        assertEquals(10.0, volume.viewport.zMax!!, 0.0)
        assertEquals(1.2, volume.viewport.viewScale, 0.0)
        assertEquals(1.4, volume.viewport.viewZScale, 0.0)

        val map = EngineMetadata.parse(log(viewLine(plot = 0.0, splot = 1.0, viewMap = 1.0)))!!
        assertTrue(map.is3D)
        assertTrue(map.viewMap)
    }

    @Test
    fun parsesLogScalingOnlyForEnabledPrimaryAxes() {
        val logY = EngineMetadata.parse(
            log(
                viewLine(yMin = 1.0, yMax = 100.0, yLog = 2.0),
                "\tlogscaling on  y (base 2)",
            ),
        )!!
        assertNull(logY.viewport.xLogBase)
        assertEquals(2.0, logY.viewport.yLogBase!!, 0.0)
        assertNull(logY.viewport.zLogBase)

        val logXY = EngineMetadata.parse(
            log(
                viewLine(xMin = 1.0, xMax = 100.0, yMin = 1.0, yMax = 100.0),
                "\tlogscaling on  x y",
            ),
        )!!
        assertEquals(10.0, logXY.viewport.xLogBase!!, 0.0)
        assertEquals(10.0, logXY.viewport.yLogBase!!, 0.0)
    }

    @Test
    fun rejectsMalformedOrInvalidMetadata() {
        assertNull(EngineMetadata.parse("no metadata here"))
        assertNull(EngineMetadata.parse(log(line = "1|2|3")))
        assertNull(EngineMetadata.parse(log(line = viewLine(xMin = 5.0, xMax = 5.0))))
        assertNull(EngineMetadata.parse(log(line = viewLine(docHeight = 0.0))))
        assertNull(EngineMetadata.parse(log(line = viewLine().replace("-5", "NaN"))))
        // A log axis with non-positive bounds cannot be navigated safely.
        assertNull(
            EngineMetadata.parse(
                log(viewLine(xMin = 0.0, xMax = 5.0), "\tlogscaling on  x"),
            ),
        )
    }

    @Test
    fun stripRemovesManagedBlockAndNothingElse() {
        val raw = log()
        val cleaned = EngineMetadata.strip(raw)
        assertEquals("some earlier output\ntrailing output\n", cleaned)
        assertFalse(cleaned.contains(EngineMetadata.BLOCK_BEGIN))
        assertFalse(cleaned.contains(EngineMetadata.VIEW_PREFIX))
        assertFalse(cleaned.contains("logscaling"))

        val untouched = "line one\nline two\n"
        assertEquals(untouched, EngineMetadata.strip(untouched))
    }
}
