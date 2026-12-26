package com.gnuplatz.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import com.gnuplatz.svg.SvgRasterizer
import kotlin.math.min

@Stable
class SvgZoomState {
    var scale by mutableFloatStateOf(1f)
        internal set
    var offset by mutableStateOf(Offset.Zero)
        internal set

    val isAtDefault: Boolean
        get() = scale == 1f && offset == Offset.Zero

    fun reset() {
        scale = 1f
        offset = Offset.Zero
    }
}

private const val MIN_SCALE = 1f
private const val MAX_SCALE = 8f

private fun clampOffset(offset: Offset, scale: Float, container: IntSize, doc: SvgRasterizer.DocumentInfo): Offset {
    if (container.width <= 0 || container.height <= 0) return Offset.Zero
    val fit = min(container.width / doc.width, container.height / doc.height)
    val maxX = ((fit * doc.width * scale - container.width) / 2f).coerceAtLeast(0f)
    val maxY = ((fit * doc.height * scale - container.height) / 2f).coerceAtLeast(0f)
    return Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
}

/**
 * Renders gnuplot's SVG with AndroidSVG and adds pinch-zoom / drag-pan.
 * The Drawing is vector-based, so edges and text stay crisp while zoomed.
 * Pinching keeps the graph point under the gesture focal point stationary.
 */
@Composable
fun ZoomableSvg(
    svg: String,
    modifier: Modifier = Modifier,
    zoomState: SvgZoomState = remember { SvgZoomState() },
) {
    val parsed = remember(svg) { runCatching { SvgRasterizer.preparePreview(svg) } }
    val preview = parsed.getOrNull()
    if (preview == null) {
        Box(modifier.background(Color.White)) {
            androidx.compose.material3.Text(
                text = "This SVG could not be rendered: ${parsed.exceptionOrNull()?.message ?: "unknown error"}",
                color = Color(0xFF7A2E2E),
                modifier = Modifier.fillMaxSize().then(Modifier),
            )
        }
        return
    }

    var container by remember { mutableStateOf(IntSize.Zero) }

    Canvas(
        modifier = modifier
            .clipToBounds()
            .background(Color.White)
            .onSizeChanged { container = it }
            .semantics { contentDescription = "Gnuplot graph preview. Pinch to zoom and drag to pan." }
            .pointerInput(svg) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val oldScale = zoomState.scale
                    val newScale = (oldScale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
                    val ratio = newScale / oldScale
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val oldOffset = zoomState.offset
                    val candidate = Offset(
                        centroid.x - center.x - (centroid.x - center.x - oldOffset.x) * ratio + pan.x,
                        centroid.y - center.y - (centroid.y - center.y - oldOffset.y) * ratio + pan.y,
                    )
                    zoomState.scale = newScale
                    zoomState.offset = clampOffset(
                        candidate,
                        newScale,
                        IntSize(size.width, size.height),
                        preview.document,
                    )
                }
            },
    ) {
        val doc = preview.document
        val fit = min(size.width / doc.width, size.height / doc.height)
        val drawScale = fit * zoomState.scale
        withTransform({
            translate(size.width / 2f + zoomState.offset.x, size.height / 2f + zoomState.offset.y)
            scale(drawScale, drawScale, pivot = Offset.Zero)
            translate(-doc.width / 2f, -doc.height / 2f)
        }) {
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawPicture(preview.picture)
            }
        }
    }
}
