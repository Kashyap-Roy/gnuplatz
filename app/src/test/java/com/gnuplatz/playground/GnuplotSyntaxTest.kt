package com.gnuplatz.playground

import com.gnuplatz.ui.playground.GnuplotSyntax
import com.gnuplatz.ui.playground.LineSpan
import com.gnuplatz.ui.playground.SyntaxToken
import com.gnuplatz.ui.playground.SyntaxTokenType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GnuplotSyntaxTest {
    private fun textOf(source: String, token: SyntaxToken): String =
        source.substring(token.start, token.end)

    @Test
    fun commentsRunToEndOfLineOnly() {
        val source = "set title 'a # not a comment' # real comment\nplot sin(x)"
        val tokens = GnuplotSyntax.tokenize(source)
        val comments = tokens.filter { it.type == SyntaxTokenType.COMMENT }
        assertEquals(1, comments.size)
        assertEquals("# real comment", textOf(source, comments.single()))

        val strings = tokens.filter { it.type == SyntaxTokenType.STRING }
        assertEquals("'a # not a comment'", textOf(source, strings.single()))
        assertTrue(tokens.any { it.type == SyntaxTokenType.COMMAND && textOf(source, it) == "plot" })
    }

    @Test
    fun stringsHandleEscapesAndBothQuotes() {
        val source = """set label 1 "say \"hi\"" at 0,0; set title 'it\'s'"""
        val tokens = GnuplotSyntax.tokenize(source).filter { it.type == SyntaxTokenType.STRING }
        assertEquals(
            listOf("\"say \\\"hi\\\"\"", "'it\\'s'"),
            tokens.map { textOf(source, it) },
        )
    }

    @Test
    fun numbersIncludeDecimalsExponentsAndHex() {
        val source = "plot 1.5*x + .25 + 2e-3 + 7E+2 + 0xFF"
        val tokens = GnuplotSyntax.tokenize(source).filter { it.type == SyntaxTokenType.NUMBER }
        assertEquals(
            listOf("1.5", ".25", "2e-3", "7E+2", "0xFF"),
            tokens.map { textOf(source, it) },
        )
    }

    @Test
    fun commandsKeywordsAndFunctionsAreClassified() {
        val source = "set grid\nplot sin(x) with lines lw 2 title \"sine\""
        val tokens = GnuplotSyntax.tokenize(source)
        val byText = tokens.associate { textOf(source, it) to it.type }
        assertEquals(SyntaxTokenType.COMMAND, byText["set"])
        assertEquals(SyntaxTokenType.COMMAND, byText["plot"])
        assertEquals(SyntaxTokenType.KEYWORD, byText["grid"])
        assertEquals(SyntaxTokenType.FUNCTION, byText["sin"])
        assertEquals(SyntaxTokenType.KEYWORD, byText["with"])
        assertEquals(SyntaxTokenType.KEYWORD, byText["lines"])
        assertEquals(SyntaxTokenType.KEYWORD, byText["lw"])
        assertEquals(SyntaxTokenType.KEYWORD, byText["title"])
        assertEquals(SyntaxTokenType.STRING, byText["\"sine\""])
        // Bare variables such as x are left uncoloured.
        assertTrue(tokens.none { textOf(source, it) == "x" })
    }

    @Test
    fun tokensAreSortedNonOverlappingAndInBounds() {
        val source = """
            # header comment
            f(x) = a*x + 1.5 # inline
            set title "plot me"
            plot f(x) with linespoints pt 7
        """.trimIndent()
        val tokens = GnuplotSyntax.tokenize(source)
        assertTrue(tokens.isNotEmpty())
        var previousEnd = 0
        for (token in tokens) {
            assertTrue("out of order token $token", token.start >= previousEnd)
            assertTrue("empty token $token", token.end > token.start)
            assertTrue("out of bounds token $token", token.end <= source.length)
            previousEnd = token.end
        }
    }

    @Test
    fun lineSpanFindsLinesAndRejectsEmptyOrMissingOnes() {
        val text = "first\n\nthird line\n"
        assertEquals(LineSpan(0, 5), GnuplotSyntax.lineSpan(text, 1))
        assertNull(GnuplotSyntax.lineSpan(text, 2))
        assertEquals(LineSpan(7, 17), GnuplotSyntax.lineSpan(text, 3))
        assertNull(GnuplotSyntax.lineSpan(text, 4))
        assertNull(GnuplotSyntax.lineSpan(text, 0))
        assertNull(GnuplotSyntax.lineSpan(text, 99))
    }
}
