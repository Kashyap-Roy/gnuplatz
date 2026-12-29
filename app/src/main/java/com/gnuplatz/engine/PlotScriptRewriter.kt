package com.gnuplatz.engine

import java.util.Locale
import kotlin.math.max

/**
 * Pure analysis and rewriting of a user's gnuplot script for live graph
 * navigation. Interactive zoom/pan never edits the visible script: a managed
 * navigation copy inserts `set xrange/yrange/zrange/view` immediately before
 * the single plot command and removes inline plot ranges from that command so
 * the new window always wins.
 */
object PlotScriptRewriter {
    data class PlotScriptAnalysis(
        val plotCommandCount: Int,
        val hasMultiplot: Boolean,
        val hasReplot: Boolean,
        val navigable: Boolean,
        val reason: String? = null,
    )

    private data class Command(
        val start: Int,
        val end: Int,
        val keyword: String,
        val keywordEnd: Int,
        val text: String,
    )

    private data class PlotCommand(
        val start: Int,
        val end: Int,
        val keyword: String,
        val keywordEnd: Int,
    )

    private val multiplotRegex = Regex("""^(?:set|unset)\s+multiplot\b""", RegexOption.IGNORE_CASE)

    fun analyze(script: String): PlotScriptAnalysis {
        var plotCount = 0
        var hasMultiplot = false
        var hasReplot = false
        for (command in scanCommands(script)) {
            if (multiplotRegex.containsMatchIn(command.text.trim())) hasMultiplot = true
            when (command.keyword) {
                "plot", "splot" -> plotCount++
                "replot", "refresh" -> hasReplot = true
            }
        }
        val navigable = plotCount == 1 && !hasMultiplot && !hasReplot
        val reason = when {
            hasMultiplot -> "Zoom and pan are unavailable for multiplot scripts."
            hasReplot -> "Zoom and pan are unavailable for scripts that use replot or refresh."
            plotCount == 0 -> "Zoom and pan need a plot or splot command."
            plotCount > 1 -> "Zoom and pan need a single plot command."
            else -> null
        }
        return PlotScriptAnalysis(
            plotCommandCount = plotCount,
            hasMultiplot = hasMultiplot,
            hasReplot = hasReplot,
            navigable = navigable,
            reason = reason,
        )
    }

    /**
     * Returns a rewritten script for navigation, or null when the script has
     * no single plot command that can be safely re-ranged.
     */
    fun withNavigation(
        script: String,
        navigation: PlotNavigation,
        darkTheme: Boolean = false,
    ): String? {
        val analysis = analyze(script)
        if (!analysis.navigable) return null
        val command = scanCommands(script)
            .firstOrNull { it.keyword == "plot" || it.keyword == "splot" }
            ?: return null
        val plotCommand = PlotCommand(command.start, command.end, command.keyword, command.keywordEnd)
        val viewport = navigation.viewport
        if (!validViewport(viewport, navigation.is3D, navigation.viewMap)) return null

        val gridOverride = navigation.gridOverride
        val overrides = buildList {
            add("set xrange [${format(viewport.xMin)}:${format(viewport.xMax)}]")
            add("set yrange [${format(viewport.yMin)}:${format(viewport.yMax)}]")
            if (navigation.is3D && !navigation.viewMap && plotCommand.keyword == "splot") {
                val zMin = viewport.zMin ?: return null
                val zMax = viewport.zMax ?: return null
                add("set zrange [${format(zMin)}:${format(zMax)}]")
                add(
                    "set view ${format(viewport.rotX)}, ${format(viewport.rotZ)}, " +
                        "${format(viewport.viewScale)}, ${format(viewport.viewZScale)}",
                )
            }
            when (gridOverride) {
                false -> add("unset grid")
                true -> if (!scriptUsesGrid(script)) {
                    val gridColor = if (darkTheme) "#334155" else "#cbd5e1"
                    add("set grid lc rgb '$gridColor'")
                }
                null -> Unit
            }
        }
        val prefix = overrides.joinToString(separator = "; ") + "; "

        // Remove only optional inline axis ranges directly after plot/splot.
        val (rangeStart, rangeEnd) = stripRangeSpan(script, plotCommand)
        val blanked = if (rangeEnd > rangeStart) {
            script.substring(plotCommand.keywordEnd, rangeEnd).map { ch ->
                if (ch == '\n' || ch == '\r' || ch == '\\') ch else ' '
            }.joinToString("")
        } else {
            ""
        }
        val head = script.substring(0, plotCommand.start)
        val keywordPart = script.substring(plotCommand.start, plotCommand.keywordEnd)
        val tail = script.substring(rangeEnd)
        return head + prefix + keywordPart + blanked + tail
    }

    /** Effective grid state after running the script's own `set/unset grid` commands. */
    fun scriptUsesGrid(script: String): Boolean {
        var grid = false
        for (command in scanCommands(script)) {
            val normalized = command.text.trim().lowercase(Locale.US)
            if (normalized == "set grid" || normalized.startsWith("set grid ") || normalized.startsWith("set grid\t")) {
                grid = true
            } else if (normalized == "unset grid" || normalized.startsWith("unset grid ") ||
                normalized.startsWith("unset grid\t")
            ) {
                grid = false
            }
        }
        return grid
    }

    private fun stripRangeSpan(script: String, command: PlotCommand): Pair<Int, Int> {
        var pos = command.keywordEnd
        var found = false
        while (true) {
            var q = pos
            while (q < command.end && script[q].isWhitespace()) q++
            if (q < command.end && script[q] == '[') {
                val close = findMatchingBracket(script, q, command.end)
                if (close < 0) break
                pos = close + 1
                found = true
            } else {
                break
            }
        }
        return if (found) command.keywordEnd to pos else command.keywordEnd to command.keywordEnd
    }

    private fun findMatchingBracket(script: String, open: Int, limit: Int): Int {
        var depth = 0
        var quote: Char? = null
        var i = open
        while (i < limit) {
            val c = script[i]
            if (quote != null) {
                if (c == '\\' && i + 1 < limit) {
                    i += 2
                    continue
                }
                if (c == quote) quote = null
                i++
                continue
            }
            when (c) {
                '\'', '"' -> quote = c
                '[' -> depth++
                ']' -> {
                    depth--
                    if (depth == 0) return i
                }
            }
            i++
        }
        return -1
    }

    private fun validViewport(viewport: PlotViewport, is3D: Boolean, viewMap: Boolean): Boolean {
        if (!viewport.xMin.isFinite() || !viewport.xMax.isFinite() || !(viewport.xMax > viewport.xMin)) return false
        if (!viewport.yMin.isFinite() || !viewport.yMax.isFinite() || !(viewport.yMax > viewport.yMin)) return false
        if (viewport.xLogBase != null && !(viewport.xMin > 0.0 && viewport.xMax > 0.0)) return false
        if (viewport.yLogBase != null && !(viewport.yMin > 0.0 && viewport.yMax > 0.0)) return false
        if (is3D && !viewMap) {
            val zMin = viewport.zMin ?: return false
            val zMax = viewport.zMax ?: return false
            if (!zMin.isFinite() || !zMax.isFinite() || !(zMax > zMin)) return false
            if (viewport.zLogBase != null && !(zMin > 0.0 && zMax > 0.0)) return false
            if (!viewport.rotX.isFinite() || !viewport.rotZ.isFinite()) return false
            if (!viewport.viewScale.isFinite() || !viewport.viewZScale.isFinite()) return false
            if (viewport.viewScale <= 0.0 || viewport.viewZScale <= 0.0) return false
        }
        return true
    }

    private fun format(value: Double): String {
        // Double.toString() is exact round-trip, unlike Java's %g which pads
        // values such as 3.0 with trailing zeros. gnuplot accepts e notation.
        var text = value.toString().replace('E', 'e')
        if (text.endsWith(".0")) text = text.dropLast(2)
        return if (text == "-0") "0" else text
    }

    private fun scanCommands(script: String): List<Command> {
        val commands = mutableListOf<Command>()
        var cmdStart = -1
        var quote: Char? = null
        var comment = false
        var depth = 0
        var i = 0

        fun finish(end: Int) {
            if (cmdStart >= 0 && end > cmdStart) {
                val start = cmdStart
                var k = start
                while (k < end && (script[k].isLetter() || script[k] == '_')) k++
                val keyword = script.substring(start, k).lowercase(Locale.US)
                commands += Command(
                    start = start,
                    end = end,
                    keyword = keyword,
                    keywordEnd = k,
                    text = script.substring(start, end),
                )
            }
            cmdStart = -1
        }

        while (i < script.length) {
            val c = script[i]
            if (comment) {
                if (c == '\n') {
                    comment = false
                    if (depth == 0) finish(i)
                }
                i++
                continue
            }
            if (quote != null) {
                if (c == '\\' && i + 1 < script.length) {
                    i += 2
                    continue
                }
                if (c == quote) quote = null
                i++
                continue
            }
            if (c == '#') {
                comment = true
                i++
                continue
            }
            if (c == '\'' || c == '"') {
                if (cmdStart < 0) cmdStart = i
                quote = c
                i++
                continue
            }
            if (c == '\\' && i + 1 < script.length) {
                val next = script[i + 1]
                if (next == '\n') {
                    i += 2
                    continue
                }
                if (next == '\r' && i + 2 < script.length && script[i + 2] == '\n') {
                    i += 3
                    continue
                }
            }
            when (c) {
                '(', '[', '{' -> {
                    if (cmdStart < 0) cmdStart = i
                    depth++
                    i++
                }
                ')', ']', '}' -> {
                    depth = max(0, depth - 1)
                    i++
                }
                '\n', ';' -> {
                    if (depth == 0) {
                        finish(i)
                    } else if (cmdStart < 0) {
                        // Keep scanning; whitespace inside a bracket expression.
                    }
                    i++
                }
                else -> {
                    if (!c.isWhitespace() && cmdStart < 0) cmdStart = i
                    i++
                }
            }
        }
        finish(script.length)
        return commands
    }
}
