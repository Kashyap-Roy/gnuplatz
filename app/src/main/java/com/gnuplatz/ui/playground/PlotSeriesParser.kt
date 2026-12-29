package com.gnuplatz.ui.playground

/** One legend/series entry derived from the script's plot command for Graph chips. */
data class PlotSeries(
    val title: String,
    val colorHex: String?,
    val inLegend: Boolean,
)

/**
 * Lightweight, forgiving parser for the titles and colours of plot items.
 * It only feeds the legend chips under the graph; gnuplot remains the single
 * source of truth for the rendered legend itself.
 */
object PlotSeriesParser {
    private val plotStart = Regex("""(?i)(?:^|[;\n])\s*(?:plot|splot)\b""")
    private val titleRegex = Regex("""(?i)\btitle\s+(?:"((?:[^"\\]|\\.)*)"|'([^']*)')""")
    private val colorRegex = Regex("""(?i)\b(?:lc|linecolor)\s+(?:rgb\s*)?["']?(#[0-9a-f]{3,8})["']?""")
    private val notitleRegex = Regex("""(?i)\bnotitle\b""")
    private val optionStartRegex = Regex("""(?i)\s+(?:with|using|title|lc|linecolor|linetype|lt|dt|dash|pt|ps|fs|fillstyle|axes|every|index|smooth|notitle)\b""")

    fun parse(script: String): List<PlotSeries> {
        val cleaned = clean(script)
        val match = plotStart.find(cleaned) ?: return emptyList()
        val bodyStart = match.range.last + 1
        val bodyEnd = findCommandEnd(cleaned, bodyStart)
        val body = cleaned.substring(bodyStart, bodyEnd)
        val items = splitTopLevel(body)
        return items.mapIndexedNotNull { index, raw ->
            val item = raw.trim()
            if (item.isEmpty()) return@mapIndexedNotNull null
            val notitle = notitleRegex.containsMatchIn(item)
            val titleMatch = titleRegex.find(item)
            val explicitTitle = titleMatch?.let {
                unescape(it.groupValues[1].ifEmpty { it.groupValues[2] })
            }?.takeIf { it.isNotBlank() }
            val title = explicitTitle ?: fallbackTitle(item, index)
            PlotSeries(
                title = title,
                colorHex = colorRegex.find(item)?.groupValues?.get(1),
                inLegend = !notitle,
            )
        }
    }

    private fun clean(script: String): String {
        val out = StringBuilder()
        var quote: Char? = null
        var i = 0
        while (i < script.length) {
            val c = script[i]
            if (quote != null) {
                out.append(c)
                if (c == '\\' && i + 1 < script.length) {
                    out.append(script[i + 1])
                    i += 2
                    continue
                }
                if (c == quote) quote = null
                i++
                continue
            }
            when {
                c == '\'' || c == '"' -> {
                    quote = c
                    out.append(c)
                    i++
                }
                c == '#' -> {
                    while (i < script.length && script[i] != '\n') i++
                }
                c == '\\' && i + 1 < script.length && script[i + 1] == '\n' -> {
                    out.append(' ')
                    i += 2
                }
                c == '\\' && i + 2 < script.length && script[i + 1] == '\r' && script[i + 2] == '\n' -> {
                    out.append(' ')
                    i += 3
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }

    private fun findCommandEnd(text: String, start: Int): Int {
        var quote: Char? = null
        var depth = 0
        var i = start
        while (i < text.length) {
            val c = text[i]
            if (quote != null) {
                if (c == '\\' && i + 1 < text.length) {
                    i += 2
                    continue
                }
                if (c == quote) quote = null
                i++
                continue
            }
            when (c) {
                '\'', '"' -> quote = c
                '(', '[', '{' -> depth++
                ')', ']', '}' -> if (depth > 0) depth--
                '\n', ';' -> if (depth == 0) return i
            }
            i++
        }
        return text.length
    }

    private fun splitTopLevel(body: String): List<String> {
        val items = mutableListOf<String>()
        val current = StringBuilder()
        var quote: Char? = null
        var depth = 0
        var i = 0
        while (i < body.length) {
            val c = body[i]
            if (quote != null) {
                current.append(c)
                if (c == '\\' && i + 1 < body.length) {
                    current.append(body[i + 1])
                    i += 2
                    continue
                }
                if (c == quote) quote = null
                i++
                continue
            }
            when (c) {
                '\'', '"' -> {
                    quote = c
                    current.append(c)
                }
                '(', '[', '{' -> {
                    depth++
                    current.append(c)
                }
                ')', ']', '}' -> {
                    if (depth > 0) depth--
                    current.append(c)
                }
                ',' -> {
                    if (depth == 0) {
                        items += current.toString()
                        current.clear()
                    } else {
                        current.append(c)
                    }
                }
                else -> current.append(c)
            }
            i++
        }
        items += current.toString()
        return items
    }

    private fun fallbackTitle(item: String, index: Int): String {
        val cutAt = optionStartRegex.find(item)?.range?.first ?: item.length
        var expression = item.substring(0, cutAt).trim()
        expression = expression.trim('\'', '"')
        if (expression.isEmpty()) expression = "Series ${index + 1}"
        return if (expression.length > 28) expression.take(27).trimEnd() + "…" else expression
    }

    private fun unescape(value: String): String =
        value.replace("\\\"", "\"").replace("\\'", "'").replace("\\\\", "\\")
}
