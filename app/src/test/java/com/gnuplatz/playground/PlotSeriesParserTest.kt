package com.gnuplatz.playground

import com.gnuplatz.ui.playground.PlotSeriesParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlotSeriesParserTest {
    @Test
    fun parsesMultilinePlotWithContinuationTitles() {
        val script = """
            set title "Damped oscillation"
            set grid
            plot sin(x) * exp(-0.2 * x) with lines lw 2 title "damped sine", \
                 cos(x) * exp(-0.2 * x) with lines lw 2 dt 2 title "damped cosine"
        """.trimIndent()
        val series = PlotSeriesParser.parse(script)
        assertEquals(2, series.size)
        assertEquals("damped sine", series[0].title)
        assertEquals("damped cosine", series[1].title)
        assertTrue(series.all { it.inLegend })
    }

    @Test
    fun handlesQuotedCommasNotitleAndExplicitColours() {
        val script = """
            # plot cos(x) title "ignored comment"
            plot 'data.dat' using 1:2 with points lc rgb '#ff00aa' title 'A, B', \
                 'data.dat' using 1:3 with lines notitle, \
                 sin(x) title "Sine"
        """.trimIndent()
        val series = PlotSeriesParser.parse(script)
        assertEquals(3, series.size)
        assertEquals("A, B", series[0].title)
        assertEquals("#ff00aa", series[0].colorHex)
        assertTrue(series[0].inLegend)
        assertFalse(series[1].inLegend)
        assertEquals("Sine", series[2].title)
    }

    @Test
    fun plotlessAndEmptyScriptsYieldNoSeries() {
        assertTrue(PlotSeriesParser.parse("").isEmpty())
        assertTrue(PlotSeriesParser.parse("set grid\nset title \"No plot\"").isEmpty())
    }

    @Test
    fun fallbackTitleUsesExpressionWhenNoExplicitTitleExists() {
        val series = PlotSeriesParser.parse("plot sin(x) with lines lw 2")
        assertEquals(1, series.size)
        assertEquals("sin(x)", series.single().title)
        assertTrue(series.single().inLegend)
    }
}
