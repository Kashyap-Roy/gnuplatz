package com.gnuplatz.engine

import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Reads the small metadata block printed by the managed gnuplot epilogue and
 * removes it from console logs so it can never show up as a user warning.
 * Kept free of Android classes so it is covered by JVM tests.
 */
object EngineMetadata {
    const val BLOCK_BEGIN = "GNUPLATZ_META_BEGIN"
    const val BLOCK_END = "GNUPLATZ_META_END"
    const val VIEW_PREFIX = "GNUPLATZ_VIEW|"

    fun parse(log: String): PlotMetadata? {
        val lines = normalizedLines(log)
        val block = extractBlock(lines) ?: return null
        val viewLine = block.firstOrNull { it.startsWith(VIEW_PREFIX) } ?: return null
        val fields = viewLine.removePrefix(VIEW_PREFIX).split('|')
        if (fields.size != 22) return null
        val values = fields.map { it.trim().toDoubleOrNull() ?: return null }
        if (values.any { !it.isFinite() }) return null

        val is3D = values[1] >= 0.5
        val viewMap = values[2] >= 0.5
        val xMin = values[3]
        val xMax = values[4]
        val yMin = values[5]
        val yMax = values[6]
        val zMin = values[7]
        val zMax = values[8]
        val termXMin = values[9]
        val termXMax = values[10]
        val termYMin = values[11]
        val termYMax = values[12]
        val docWidth = values[13]
        val docHeight = values[14]
        if (!(xMax > xMin) || !(yMax > yMin)) return null
        if (is3D && !(zMax > zMin)) return null
        if (!(docWidth > 0.0) || !(docHeight > 0.0)) return null

        val logAxes = parseLogAxes(block)
        val xLogBase = if (logAxes.first && xMin > 0.0 && values[19] > 1.0) values[19] else null
        val yLogBase = if (logAxes.second && yMin > 0.0 && values[20] > 1.0) values[20] else null
        val zLogBase = if (is3D && logAxes.third && zMin > 0.0 && values[21] > 1.0) values[21] else null
        if (logAxes.first && xLogBase == null && xMin <= 0.0) return null
        if (logAxes.second && yLogBase == null && yMin <= 0.0) return null

        val x1 = termXMin.toFloat()
        val x2 = termXMax.toFloat()
        val yFromBottom = (docHeight - termYMax).toFloat()
        val yFromTop = (docHeight - termYMin).toFloat()
        val plotLeft = min(x1, x2)
        val plotRight = max(x1, x2)
        val plotTop = min(yFromBottom, yFromTop)
        val plotBottom = max(yFromBottom, yFromTop)
        if (!(plotRight > plotLeft) || !(plotBottom > plotTop)) return null

        val viewport = PlotViewport(
            xMin = xMin,
            xMax = xMax,
            yMin = yMin,
            yMax = yMax,
            zMin = if (is3D) zMin else null,
            zMax = if (is3D) zMax else null,
            rotX = values[15],
            rotZ = values[16],
            viewScale = values[17],
            viewZScale = values[18],
            xLogBase = xLogBase,
            yLogBase = yLogBase,
            zLogBase = zLogBase,
        )
        return PlotMetadata(
            is3D = is3D,
            viewMap = viewMap,
            viewport = viewport,
            plotLeft = plotLeft,
            plotRight = plotRight,
            plotTop = plotTop,
            plotBottom = plotBottom,
            documentWidth = docWidth.toFloat(),
            documentHeight = docHeight.toFloat(),
        )
    }

    /** Removes the managed metadata block (and its marker lines) from a log. */
    fun strip(log: String): String {
        if (!log.contains(BLOCK_BEGIN) && !log.contains(BLOCK_END)) return log
        val output = StringBuilder()
        var inBlock = false
        for (line in log.split('\n')) {
            val marker = line.trim()
            when {
                marker == BLOCK_BEGIN -> inBlock = true
                marker == BLOCK_END -> inBlock = false
                !inBlock -> {
                    if (output.isNotEmpty()) output.append('\n')
                    output.append(line)
                }
            }
        }
        return output.toString()
    }

    private fun normalizedLines(log: String): List<String> =
        log.replace("\r\n", "\n").replace('\r', '\n').split('\n')

    private fun extractBlock(lines: List<String>): List<String>? {
        var begin = -1
        var end = -1
        for (i in lines.indices) {
            val marker = lines[i].trim()
            if (marker == BLOCK_BEGIN) begin = i
            if (marker == BLOCK_END && begin >= 0) end = i
        }
        if (begin < 0 || end < begin) return null
        return lines.subList(begin + 1, end)
    }

    /** Returns which of the primary x, y and z axes have logarithmic scaling. */
    private fun parseLogAxes(block: List<String>): Triple<Boolean, Boolean, Boolean> {
        val line = block.firstOrNull { it.contains("logscaling", ignoreCase = true) } ?: return Triple(false, false, false)
        val afterOn = line.substringAfter("logscaling", "").substringAfter("on", "").trim()
        val tokens = afterOn
            .replace(Regex("\\([^)]*\\)"), " ")
            .lowercase(Locale.US)
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        if (tokens.contains("none")) return Triple(false, false, false)
        val x = tokens.any { it == "x" || it == "x1" }
        val y = tokens.any { it == "y" || it == "y1" }
        val z = tokens.any { it == "z" }
        return Triple(x, y, z)
    }
}
