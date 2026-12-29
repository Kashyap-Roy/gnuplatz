package com.gnuplatz.ui.playground

import com.gnuplatz.engine.PlotMetadata
import com.gnuplatz.engine.PlotViewport
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * Pure math for live graph navigation. A gesture on the preview becomes a new
 * data window which gnuplot then renders from scratch, so zooming out reveals
 * more of the graph instead of shrinking a finished picture.
 */
object GraphNavigator {
    private const val ROTATION_DEGREES_PER_PIXEL = 0.30
    private const val MIN_VIEW_FACTOR_DELTA = 0.02

    private data class Axis(val min: Double, val max: Double, val logBase: Double?)

    fun zoom(metadata: PlotMetadata, factor: Double): PlotViewport? {
        if (!factor.isFinite() || factor <= 0.0) return null
        val viewport = metadata.viewport
        val x = scaleAxis(Axis(viewport.xMin, viewport.xMax, viewport.xLogBase), factor) ?: return null
        val y = scaleAxis(Axis(viewport.yMin, viewport.yMax, viewport.yLogBase), factor) ?: return null
        val scaleZ = metadata.is3D && !metadata.viewMap
        val z = if (scaleZ) {
            val zMin = viewport.zMin ?: return null
            val zMax = viewport.zMax ?: return null
            scaleAxis(Axis(zMin, zMax, viewport.zLogBase), factor) ?: return null
        } else {
            null
        }
        return viewport.copy(
            xMin = x.min,
            xMax = x.max,
            yMin = y.min,
            yMax = y.max,
            zMin = if (scaleZ) z!!.min else viewport.zMin,
            zMax = if (scaleZ) z!!.max else viewport.zMax,
        )
    }

    /**
     * Applies the accumulated visual pan/zoom transform from the fitted
     * preview to the current data viewport.
     *
     * For 2D/map plots the visible document rectangle is mapped back through
     * the plot box to axis coordinates (in log space for log axes).
     * For 3D plots a pinch zooms the x/y/z ranges, while a one-finger drag
     * rotates the gnuplot view angles.
     */
    fun transform(
        metadata: PlotMetadata,
        scale: Double,
        offsetX: Double,
        offsetY: Double,
        viewportWidth: Int,
        viewportHeight: Int,
    ): PlotViewport? {
        if (!scale.isFinite() || scale <= 0.0) return null
        if (!offsetX.isFinite() || !offsetY.isFinite()) return null
        if (viewportWidth <= 0 || viewportHeight <= 0) return null
        if (metadata.is3D && !metadata.viewMap) {
            return if (abs(scale - 1.0) > MIN_VIEW_FACTOR_DELTA) {
                zoom(metadata, scale)
            } else {
                rotate(metadata, offsetX, offsetY)
            }
        }

        val docWidth = metadata.documentWidth.toDouble()
        val docHeight = metadata.documentHeight.toDouble()
        val plotWidth = metadata.plotWidth.toDouble()
        val plotHeight = metadata.plotHeight.toDouble()
        if (!(docWidth > 0.0) || !(docHeight > 0.0) || !(plotWidth > 0.0) || !(plotHeight > 0.0)) return null
        val fit = min(viewportWidth / docWidth, viewportHeight / docHeight)
        if (!(fit > 0.0)) return null
        val docCenterX = docWidth / 2.0
        val docCenterY = docHeight / 2.0
        // The refitted graph keeps gnuplot's plot box at the same place in the
        // SVG. Find which old document coordinates currently sit under that
        // box after the gesture's visual scale/offset transform.
        val docLeft = docCenterX + (metadata.plotLeft - docCenterX - offsetX / fit) / scale
        val docRight = docCenterX + (metadata.plotRight - docCenterX - offsetX / fit) / scale
        val docTop = docCenterY + (metadata.plotTop - docCenterY - offsetY / fit) / scale
        val docBottom = docCenterY + (metadata.plotBottom - docCenterY - offsetY / fit) / scale

        val viewport = metadata.viewport
        val xAxis = Axis(viewport.xMin, viewport.xMax, viewport.xLogBase)
        val yAxis = Axis(viewport.yMin, viewport.yMax, viewport.yLogBase)
        val tLeft = (docLeft - metadata.plotLeft) / plotWidth
        val tRight = (docRight - metadata.plotLeft) / plotWidth
        val tTop = (docTop - metadata.plotTop) / plotHeight
        val tBottom = (docBottom - metadata.plotTop) / plotHeight

        val xMin = valueOnAxis(xAxis, tLeft) ?: return null
        val xMax = valueOnAxis(xAxis, tRight) ?: return null
        val yMax = valueOnAxis(yAxis, 1.0 - tTop) ?: return null
        val yMin = valueOnAxis(yAxis, 1.0 - tBottom) ?: return null
        if (!(xMax > xMin) || !(yMax > yMin)) return null
        return viewport.copy(xMin = xMin, xMax = xMax, yMin = yMin, yMax = yMax)
    }

    fun rotate(metadata: PlotMetadata, dxPixels: Double, dyPixels: Double): PlotViewport? {
        if (!metadata.is3D || metadata.viewMap) return null
        if (!dxPixels.isFinite() || !dyPixels.isFinite()) return null
        if (dxPixels == 0.0 && dyPixels == 0.0) return null
        val viewport = metadata.viewport
        val newRotZ = wrapDegrees(viewport.rotZ - dxPixels * ROTATION_DEGREES_PER_PIXEL)
        val newRotX = (viewport.rotX + dyPixels * ROTATION_DEGREES_PER_PIXEL).coerceIn(1.0, 179.0)
        if (close(newRotZ, viewport.rotZ) && close(newRotX, viewport.rotX)) return null
        return viewport.copy(rotX = newRotX, rotZ = newRotZ)
    }

    fun sameView(a: PlotViewport, b: PlotViewport): Boolean =
        close(a.xMin, b.xMin) && close(a.xMax, b.xMax) &&
            close(a.yMin, b.yMin) && close(a.yMax, b.yMax) &&
            nullableClose(a.zMin, b.zMin) && nullableClose(a.zMax, b.zMax) &&
            close(a.rotX, b.rotX) && close(a.rotZ, b.rotZ) &&
            close(a.viewScale, b.viewScale) && close(a.viewZScale, b.viewZScale)

    fun rangeLabel(metadata: PlotMetadata): String {
        val viewport = metadata.viewport
        val base = "x ${format(viewport.xMin)}..${format(viewport.xMax)} · y ${format(viewport.yMin)}..${format(viewport.yMax)}"
        return if (metadata.is3D && !metadata.viewMap && viewport.zMin != null && viewport.zMax != null) {
            "$base · z ${format(viewport.zMin)}..${format(viewport.zMax)}"
        } else {
            base
        }
    }

    /** Zoom ratio relative to the first run, shown in the Graph tab badge. */
    fun zoomFactor(initial: PlotMetadata?, current: PlotMetadata?): Double {
        if (initial == null || current == null) return 1.0
        val a = initial.viewport
        val b = current.viewport
        val ratios = listOfNotNull(
            spanRatio(a.xMin, a.xMax, b.xMin, b.xMax, a.xLogBase),
            spanRatio(a.yMin, a.yMax, b.yMin, b.yMax, a.yLogBase),
        ).filter { it.isFinite() && it > 0.0 }
        if (ratios.isEmpty()) return 1.0
        val factor = exp(ratios.sumOf { ln(it) } / ratios.size)
        return if (factor.isFinite() && factor > 0.0) factor else 1.0
    }

    fun plotKindLabel(metadata: PlotMetadata): String = when {
        !metadata.is3D -> "2D CARTESIAN"
        metadata.viewMap -> "3D CONTOUR MAP"
        else -> "3D SURFACE"
    }

    data class Sample(val x: Double, val y: Double)

    /**
     * Maps a tap on the fitted preview back to data coordinates using the
     * plotted box and logarithmic axes from GPVAL metadata.
     */
    fun sample(
        metadata: PlotMetadata,
        screenX: Double,
        screenY: Double,
        viewportWidth: Int,
        viewportHeight: Int,
    ): Sample? {
        if (metadata.is3D && !metadata.viewMap) return null
        if (!screenX.isFinite() || !screenY.isFinite()) return null
        if (viewportWidth <= 0 || viewportHeight <= 0) return null
        val docWidth = metadata.documentWidth.toDouble()
        val docHeight = metadata.documentHeight.toDouble()
        val plotWidth = metadata.plotWidth.toDouble()
        val plotHeight = metadata.plotHeight.toDouble()
        if (!(docWidth > 0.0) || !(docHeight > 0.0) || !(plotWidth > 0.0) || !(plotHeight > 0.0)) return null
        val fit = min(viewportWidth / docWidth, viewportHeight / docHeight)
        if (!(fit > 0.0)) return null
        val docX = docWidth / 2.0 + (screenX - viewportWidth / 2.0) / fit
        val docY = docHeight / 2.0 + (screenY - viewportHeight / 2.0) / fit
        val tx = (docX - metadata.plotLeft) / plotWidth
        val ty = 1.0 - (docY - metadata.plotTop) / plotHeight
        if (tx < 0.0 || tx > 1.0 || ty < 0.0 || ty > 1.0) return null
        val viewport = metadata.viewport
        val x = valueOnAxis(Axis(viewport.xMin, viewport.xMax, viewport.xLogBase), tx) ?: return null
        val y = valueOnAxis(Axis(viewport.yMin, viewport.yMax, viewport.yLogBase), ty) ?: return null
        return Sample(x, y)
    }

    fun formatValue(value: Double): String = format(value)

    private fun spanRatio(
        aMin: Double,
        aMax: Double,
        bMin: Double,
        bMax: Double,
        logBase: Double?,
    ): Double? {
        if (!(bMax > bMin)) return null
        return if (logBase != null) {
            if (!(aMin > 0.0) || !(aMax > 0.0) || !(bMin > 0.0) || !(bMax > 0.0)) return null
            (ln(aMax) - ln(aMin)) / (ln(bMax) - ln(bMin))
        } else {
            (aMax - aMin) / (bMax - bMin)
        }
    }

    private fun scaleAxis(axis: Axis, factor: Double): Axis? {
        if (!axis.min.isFinite() || !axis.max.isFinite() || !(axis.max > axis.min)) return null
        return if (axis.logBase != null) {
            if (!(axis.min > 0.0) || !(axis.max > 0.0)) return null
            val lo = ln(axis.min)
            val hi = ln(axis.max)
            val center = (lo + hi) / 2.0
            val half = (hi - lo) / (2.0 * factor)
            if (!half.isFinite() || half <= 0.0) return null
            val newLo = center - half
            val newHi = center + half
            if (newLo < -690.0 || newHi > 690.0) return null
            val newMin = exp(newLo)
            val newMax = exp(newHi)
            if (!(newMin > 0.0) || !newMax.isFinite() || !(newMax > newMin)) return null
            Axis(newMin, newMax, axis.logBase)
        } else {
            val center = (axis.min + axis.max) / 2.0
            val half = (axis.max - axis.min) / (2.0 * factor)
            val newMin = center - half
            val newMax = center + half
            if (!newMin.isFinite() || !newMax.isFinite() || !(newMax > newMin)) return null
            Axis(newMin, newMax, null)
        }
    }

    private fun valueOnAxis(axis: Axis, t: Double): Double? {
        if (!t.isFinite()) return null
        return if (axis.logBase != null) {
            if (!(axis.min > 0.0) || !(axis.max > 0.0)) return null
            val lo = ln(axis.min)
            val hi = ln(axis.max)
            val value = lo + t * (hi - lo)
            if (value < -690.0 || value > 690.0) return null
            exp(value).takeIf { it > 0.0 && it.isFinite() }
        } else {
            val value = axis.min + t * (axis.max - axis.min)
            value.takeIf { it.isFinite() }
        }
    }

    private fun wrapDegrees(degrees: Double): Double {
        var wrapped = (degrees + 180.0) % 360.0
        if (wrapped < 0.0) wrapped += 360.0
        return wrapped - 180.0
    }

    private fun close(a: Double, b: Double): Boolean =
        abs(a - b) <= 1e-6 * max(1.0, max(abs(a), abs(b)))

    private fun nullableClose(a: Double?, b: Double?): Boolean = when {
        a == null && b == null -> true
        a == null || b == null -> false
        else -> close(a, b)
    }

    private fun format(value: Double): String {
        if (!value.isFinite()) return value.toString()
        if (value == 0.0) return "0"
        val raw = String.format(Locale.US, "%.4g", value)
        val exponentAt = raw.indexOfFirst { it == 'e' || it == 'E' }
        if (exponentAt < 0) {
            return if (raw.contains('.')) raw.trimEnd('0').trimEnd('.') else raw
        }
        val mantissa = raw.substring(0, exponentAt).let {
            if (it.contains('.')) it.trimEnd('0').trimEnd('.') else it
        }
        val exponent = raw.substring(exponentAt + 1).toIntOrNull() ?: return raw
        return if (exponent in -3..6) {
            java.math.BigDecimal(raw.replace('E', 'e')).stripTrailingZeros().toPlainString()
        } else {
            "${mantissa}e$exponent"
        }
    }
}
