package com.gnuplatz.ui.playground

import java.util.Locale

enum class SyntaxTokenType {
    COMMENT,
    STRING,
    NUMBER,
    COMMAND,
    KEYWORD,
    FUNCTION,
}

/** Half-open range [start, end) inside the script text. */
data class SyntaxToken(
    val start: Int,
    val end: Int,
    val type: SyntaxTokenType,
)

/** Half-open range [start, end) of one line, excluding its newline. */
data class LineSpan(val start: Int, val end: Int)

/**
 * Lightweight gnuplot tokenizer used only for editor colouring and error-line
 * highlighting. It never alters the text, so the editor's cursor mapping stays
 * the identity mapping. Pure Kotlin for JVM tests.
 */
object GnuplotSyntax {
    private val COMMANDS = setOf(
        "plot", "splot", "replot", "refresh", "set", "unset", "show", "reset",
        "fit", "stats", "print", "do", "if", "else", "while", "load", "save",
        "call", "array", "undefine", "test", "help", "exit", "quit", "clear",
        "pause", "bind", "cd", "evaluate", "lower", "raise", "reread",
    )

    private val KEYWORDS = setOf(
        "with", "using", "title", "notitle", "lines", "points", "linespoints",
        "dots", "impulses", "steps", "fsteps", "histeps", "boxes", "boxxyerror",
        "filledcurves", "yerrorbars", "xerrorbars", "xyerrorbars", "errorbars",
        "image", "rgbimage", "pm3d", "lw", "lc", "dt", "pt", "ps", "rgb",
        "linestyle", "linewidth", "linecolor", "dashtype", "pointtype",
        "pointsize", "grid", "key", "xlabel", "ylabel", "zlabel", "xrange",
        "yrange", "zrange", "xdata", "ydata", "zdata", "timefmt", "format",
        "logscale", "border", "tics", "xtics", "ytics", "ztics",
        "samples", "isosamples", "parametric", "polar", "multiplot", "hidden3d",
        "contour", "cntrparam", "view", "map", "base", "surface", "palette",
        "style", "fill", "solid", "transparent", "noborder", "arrow", "label",
        "origin", "size", "terminal", "output", "encoding", "datafile",
        "separator", "autoscale", "cbrange", "cbtics", "colorbox", "levels",
        "prefix", "via", "every", "index", "smooth", "csplines", "bezier",
        "font", "enhanced", "rounded", "square", "nomirror", "rotate", "by",
        "opaque", "box", "top", "bottom", "left", "right", "center", "at",
        "from", "to", "graph", "first", "second", "offset", "front", "back",
        "noweb", "screen", "multiscreen", "layout", "rowsfirst", "columnsfirst",
        "downwards", "upwards", "scale", "functions", "variables",
    )

    /** Returns non-overlapping tokens in ascending order. */
    fun tokenize(text: String): List<SyntaxToken> {
        val tokens = mutableListOf<SyntaxToken>()
        var i = 0
        val n = text.length
        while (i < n) {
            val c = text[i]
            when {
                c == '#' -> {
                    val start = i
                    while (i < n && text[i] != '\n') i++
                    tokens += SyntaxToken(start, i, SyntaxTokenType.COMMENT)
                }

                c == '"' || c == '\'' -> {
                    val quote = c
                    val start = i
                    i++
                    while (i < n && text[i] != '\n') {
                        if (text[i] == '\\' && i + 1 < n && text[i + 1] != '\n') {
                            i += 2
                            continue
                        }
                        if (text[i] == quote) {
                            i++
                            break
                        }
                        i++
                    }
                    tokens += SyntaxToken(start, i, SyntaxTokenType.STRING)
                }

                c.isDigit() || (c == '.' && i + 1 < n && text[i + 1].isDigit()) -> {
                    val start = i
                    if (c == '0' && i + 1 < n && (text[i + 1] == 'x' || text[i + 1] == 'X')) {
                        i += 2
                        while (i < n && (text[i].isDigit() || text[i].lowercaseChar() in 'a'..'f')) i++
                    } else {
                        while (i < n && text[i].isDigit()) i++
                        if (i < n && text[i] == '.') {
                            i++
                            while (i < n && text[i].isDigit()) i++
                        }
                        if (i < n && (text[i] == 'e' || text[i] == 'E')) {
                            var j = i + 1
                            if (j < n && (text[j] == '+' || text[j] == '-')) j++
                            if (j < n && text[j].isDigit()) {
                                i = j
                                while (i < n && text[i].isDigit()) i++
                            }
                        }
                    }
                    tokens += SyntaxToken(start, i, SyntaxTokenType.NUMBER)
                }

                c.isLetter() || c == '_' -> {
                    val start = i
                    i++
                    while (i < n && (text[i].isLetterOrDigit() || text[i] == '_')) i++
                    val lower = text.substring(start, i).lowercase(Locale.ROOT)
                    val type = when {
                        lower in COMMANDS -> SyntaxTokenType.COMMAND
                        lower in KEYWORDS -> SyntaxTokenType.KEYWORD
                        isFunctionCall(text, i) -> SyntaxTokenType.FUNCTION
                        else -> null
                    }
                    if (type != null) tokens += SyntaxToken(start, i, type)
                }

                else -> i++
            }
        }
        return tokens
    }

    /**
     * Returns the character range of the 1-based line in [text], excluding the
     * newline. Empty lines and out-of-range line numbers return null.
     */
    fun lineSpan(text: String, line: Int): LineSpan? {
        if (line < 1) return null
        var current = 1
        var start = 0
        var i = 0
        while (i <= text.length) {
            if (i == text.length || text[i] == '\n') {
                if (current == line) {
                    return if (i > start) LineSpan(start, i) else null
                }
                current++
                start = i + 1
            }
            i++
        }
        return null
    }

    private fun isFunctionCall(text: String, afterWord: Int): Boolean {
        var i = afterWord
        while (i < text.length && (text[i] == ' ' || text[i] == '\t')) i++
        return i < text.length && text[i] == '('
    }
}
