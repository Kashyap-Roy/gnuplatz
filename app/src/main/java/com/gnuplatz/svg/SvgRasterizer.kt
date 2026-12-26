package com.gnuplatz.svg

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Picture
import com.caverock.androidsvg.SVG
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/** SVG parsing, preview picture creation and high-resolution PNG export. */
object SvgRasterizer {
    data class DocumentInfo(val width: Float, val height: Float)

    fun inspect(svg: String): DocumentInfo {
        val document = SVG.getFromString(svg)
        val width = document.documentWidth
        val height = document.documentHeight
        require(width.isFinite() && height.isFinite() && width > 0f && height > 0f) {
            "SVG has no usable size"
        }
        return DocumentInfo(width, height)
    }

    /** A vector Picture for the zoomable Compose preview. */
    fun toPicture(svg: String): Picture {
        val document = SVG.getFromString(svg)
        return document.renderToPicture()
    }

    /** Parses once and returns the viewBox information plus a resolution-independent Picture. */
    fun preparePreview(svg: String): Preview {
        val document = SVG.getFromString(svg)
        val width = document.documentWidth
        val height = document.documentHeight
        require(width.isFinite() && height.isFinite() && width > 0f && height > 0f) {
            "SVG has no usable size"
        }
        return Preview(DocumentInfo(width, height), document.renderToPicture())
    }

    data class Preview(val document: DocumentInfo, val picture: Picture)

    /**
     * Rasterizes the SVG with the same renderer used by the preview. The
     * exported PNG has a white background and preserves aspect ratio.
     */
    fun renderPng(svg: String, targetWidthPx: Int = 1600): ByteArray {
        require(targetWidthPx in 128..4096) { "PNG width must be between 128 and 4096 px" }
        val document = SVG.getFromString(svg)
        val docWidth = document.documentWidth
        val docHeight = document.documentHeight
        require(docWidth > 0f && docHeight > 0f) { "SVG has no usable size" }
        val width = targetWidthPx
        val height = (targetWidthPx * (docHeight / docWidth)).roundToInt().coerceAtLeast(1)
        require(width <= 8192 && height <= 8192) { "PNG dimensions are too large" }

        val picture = document.renderToPicture(width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            canvas.drawPicture(picture)
            val output = ByteArrayOutputStream()
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) { "PNG compression failed" }
            return output.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }
}
