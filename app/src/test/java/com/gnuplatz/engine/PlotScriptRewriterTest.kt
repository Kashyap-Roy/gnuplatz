package com.gnuplatz.engine

import com.gnuplatz.content.BuiltInExamples
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlotScriptRewriterTest {
    private val viewport = PlotViewport(
        xMin = -6.5,
        xMax = 7.5,
        yMin = -2.0,
        yMax = 3.0,
        zMin = -4.0,
        zMax = 4.0,
        rotX = 55.0,
        rotZ = 42.0,
        viewScale = 1.0,
        viewZScale = 1.0,
    )

    @Test
    fun allBuiltInExamplesExceptMultiplotAreNavigable() {
        val examples = BuiltInExamples.all
        assertTrue(examples.isNotEmpty())
        for (example in examples) {
            val analysis = PlotScriptRewriter.analyze(example.script)
            if (example.id == "multiplot-dashboard") {
                assertFalse(example.id, analysis.navigable)
                assertTrue(example.id, analysis.hasMultiplot)
                assertEquals(4, analysis.plotCommandCount)
            } else {
                assertTrue(
                    "Example ${example.id} should be navigable, reason=${analysis.reason}",
                    analysis.navigable,
                )
                assertNotNull(PlotScriptRewriter.withNavigation(
                    example.script,
                    PlotNavigation(viewport, is3D = false, viewMap = false),
                ))
            }
        }
    }

    @Test
    fun rejectsMultiplotMultiplePlotAndReplotScripts() {
        val multiplot = PlotScriptRewriter.analyze(
            "set multiplot layout 1,2\nplot sin(x)\nunset multiplot\n",
        )
        assertFalse(multiplot.navigable)
        assertTrue(multiplot.hasMultiplot)
        assertTrue(multiplot.reason!!.contains("multiplot"))

        val twoPlots = PlotScriptRewriter.analyze("plot sin(x)\nplot cos(x)\n")
        assertFalse(twoPlots.navigable)
        assertEquals(2, twoPlots.plotCommandCount)

        val replot = PlotScriptRewriter.analyze("plot sin(x)\nreplot\n")
        assertFalse(replot.navigable)
        assertTrue(replot.hasReplot)

        assertNull(PlotScriptRewriter.withNavigation("set grid", PlotNavigation(viewport, false, false)))
        assertNull(
            PlotScriptRewriter.withNavigation(
                "set multiplot\nplot sin(x)\nunset multiplot",
                PlotNavigation(viewport, false, false),
            ),
        )
    }

    @Test
    fun insertsOverridesOnTheSameLineAsPlotAndPreservesLineCount() {
        val script = """
            set title "Sine"
            set xrange [-5:5]
            # draw it
            plot sin(x) with lines
        """.trimIndent()
        val rewritten = PlotScriptRewriter.withNavigation(
            script,
            PlotNavigation(viewport, is3D = false, viewMap = false),
        )!!
        assertEquals(script.lines().size, rewritten.lines().size)
        assertTrue(rewritten.contains("set xrange [-6.5:7.5]; set yrange [-2:3]; plot sin(x)"))
        assertFalse(rewritten.contains("set zrange"))
        assertFalse(rewritten.contains("set view"))
        // The visible script remains untouched.
        assertEquals("set title \"Sine\"\nset xrange [-5:5]\n# draw it\nplot sin(x) with lines", script)
    }

    @Test
    fun stripsInlinePlotRangesIncludingMultipleAxes() {
        val script = "plot [-3:3] [-2:2] absolute(x) with lines lw 2 title \"|x|\", \\\n" +
            "     floor(x) with steps title \"floor\"\n"
        val rewritten = PlotScriptRewriter.withNavigation(
            script,
            PlotNavigation(viewport, is3D = false, viewMap = false),
        )!!
        assertFalse(rewritten.contains("[-3:3]"))
        assertFalse(rewritten.contains("[-2:2]"))
        val plotAt = rewritten.indexOf("plot")
        val absoluteAt = rewritten.indexOf("absolute(x)")
        assertTrue(plotAt >= 0 && absoluteAt > plotAt)
        assertTrue(rewritten.substring(plotAt + 4, absoluteAt).isBlank())
        assertEquals(script.lines().size, rewritten.lines().size)
        assertTrue(rewritten.contains("set xrange [-6.5:7.5]; set yrange [-2:3]; plot"))
    }

    @Test
    fun handlesSemicolonSeparatedCommandsAndLeadingWhitespace() {
        val script = "set grid;   plot sin(x); # trailing comment\n"
        val rewritten = PlotScriptRewriter.withNavigation(
            script,
            PlotNavigation(viewport, is3D = false, viewMap = false),
        )!!
        assertTrue(rewritten.startsWith("set grid;   set xrange [-6.5:7.5]; set yrange [-2:3]; plot sin(x)"))
        assertEquals(script.lines().size, rewritten.lines().size)
    }

    @Test
    fun specialTextInCommentsQuotesAndContinuationsDoesNotConfuseAnalysis() {
        val script = """
            # plot cos(x) inside a comment must be ignored
            set title "plot sin(x); # not a command"
            set label 'semi;colon' at 0,0
            plot sin(x) with lines, \
                 cos(x) with lines
        """.trimIndent()
        val analysis = PlotScriptRewriter.analyze(script)
        assertTrue(analysis.reason, analysis.navigable)
        assertEquals(1, analysis.plotCommandCount)
        val rewritten = PlotScriptRewriter.withNavigation(
            script,
            PlotNavigation(viewport, is3D = false, viewMap = false),
        )!!
        assertEquals(script.lines().size, rewritten.lines().size)
        assertTrue(rewritten.contains("set yrange [-2:3]; plot sin(x) with lines, \\"))
    }

    @Test
    fun splot3dAddsZRangeAndViewButMapOnlyRanges() {
        val script = "set view 60, 30\nsplot x**2 - y**2\n"
        val surface = PlotScriptRewriter.withNavigation(
            script,
            PlotNavigation(viewport, is3D = true, viewMap = false),
        )!!
        assertTrue(surface.contains("set xrange [-6.5:7.5]; set yrange [-2:3]; set zrange [-4:4]; set view 55, 42, 1, 1; splot"))

        val map = PlotScriptRewriter.withNavigation(
            script,
            PlotNavigation(viewport, is3D = true, viewMap = true),
        )!!
        assertFalse(map.contains("set zrange"))
        assertFalse(map.contains("set view 55, 42"))
        assertEquals(1, Regex("set view").findAll(map).count())
        assertTrue(map.contains("set xrange [-6.5:7.5]; set yrange [-2:3]; splot"))
    }

    @Test
    fun scriptUsesGridTracksTheLastEffectiveGridCommand() {
        assertFalse(PlotScriptRewriter.scriptUsesGrid("plot sin(x)"))
        assertTrue(PlotScriptRewriter.scriptUsesGrid("set grid\nplot sin(x)"))
        assertFalse(PlotScriptRewriter.scriptUsesGrid("set grid\nunset grid\nplot sin(x)"))
        assertTrue(PlotScriptRewriter.scriptUsesGrid("set grid; unset grid; set grid\nplot sin(x)"))
        // Mentions inside comments or strings must not count.
        assertFalse(PlotScriptRewriter.scriptUsesGrid("# set grid\nset title \"unset grid\"\nplot sin(x)"))
    }

    @Test
    fun gridOverrideUnsetsOrAddsThemeStyledGrid() {
        val off = PlotScriptRewriter.withNavigation(
            "set grid\nplot sin(x)",
            PlotNavigation(viewport, is3D = false, viewMap = false, gridOverride = false),
        )!!
        assertTrue(off.contains("unset grid; plot sin(x)"))

        val onDark = PlotScriptRewriter.withNavigation(
            "plot sin(x)",
            PlotNavigation(viewport, is3D = false, viewMap = false, gridOverride = true),
            darkTheme = true,
        )!!
        assertTrue(onDark.contains("set grid lc rgb '#334155'"))

        val onLight = PlotScriptRewriter.withNavigation(
            "plot sin(x)",
            PlotNavigation(viewport, is3D = false, viewMap = false, gridOverride = true),
            darkTheme = false,
        )!!
        assertTrue(onLight.contains("set grid lc rgb '#cbd5e1'"))

        // A script that already enables grid does not need another set grid.
        val alreadyOn = PlotScriptRewriter.withNavigation(
            "set grid\nplot sin(x)",
            PlotNavigation(viewport, is3D = false, viewMap = false, gridOverride = true),
            darkTheme = true,
        )!!
        assertFalse(alreadyOn.contains("set grid lc rgb"))
    }

    @Test
    fun invalidViewportsAreRejected() {
        assertNull(
            PlotScriptRewriter.withNavigation(
                "plot sin(x)",
                PlotNavigation(viewport.copy(xMin = 2.0, xMax = 2.0), is3D = false, viewMap = false),
            ),
        )
        assertNull(
            PlotScriptRewriter.withNavigation(
                "plot sin(x)",
                PlotNavigation(viewport.copy(xMin = -1.0, xLogBase = 10.0), is3D = false, viewMap = false),
            ),
        )
        assertNull(
            PlotScriptRewriter.withNavigation(
                "splot x",
                PlotNavigation(viewport.copy(zMax = null), is3D = true, viewMap = false),
            ),
        )
        // A non-finite angle or scale is rejected.
        assertNull(
            PlotScriptRewriter.withNavigation(
                "splot x",
                PlotNavigation(viewport.copy(rotX = Double.NaN), is3D = true, viewMap = false),
            ),
        )
    }
}
