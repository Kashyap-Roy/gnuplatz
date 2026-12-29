package com.gnuplatz.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gnuplatz.svg.SvgRasterizer
import kotlin.math.abs
import kotlin.math.min

private const val MIN_VISUAL_SCALE = 0.02f
private const val MAX_VISUAL_SCALE = 50f
private const val DOUBLE_TAP_TIMEOUT_MS = 320L

/**
 * Renders gnuplot's SVG with AndroidSVG. While a gesture is in progress the
 * current vector picture is transformed for immediate feedback; when the
 * gesture ends the accumulated scale/offset is reported so the caller can
 * re-render the real graph with the new data window and reset this transform.
 * Taps report fitted preview pixels for Inspect, and double-tap resets view.
 */
@Composable
fun ZoomableSvg(
    svg: String,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    resetKey: Any? = svg,
    background: Color = Color.White,
    crosshair: Offset? = null,
    onTap: ((Offset) -> Unit)? = null,
    onDoubleTap: (() -> Unit)? = null,
    onGestureEnd: (scale: Float, offsetX: Float, offsetY: Float, viewportWidth: Int, viewportHeight: Int) -> Boolean =
        { _, _, _, _, _ -> false },
) {
    val parsed = remember(svg) { runCatching { SvgRasterizer.preparePreview(svg) } }
    val preview = parsed.getOrNull()
    if (preview == null) {
        Box(modifier.background(background)) {
            androidx.compose.material3.Text(
                text = "This SVG could not be rendered: ${parsed.exceptionOrNull()?.message ?: "unknown error"}",
                color = if (background.luminance() < 0.5f) Color(0xFFFCA5A5) else Color(0xFF7A2E2E),
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val currentOnGestureEnd by rememberUpdatedState(onGestureEnd)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)

    LaunchedEffect(resetKey) {
        scale = 1f
        offset = Offset.Zero
    }

    val gestureModifier = if (interactive) {
        Modifier.pointerInput(preview, interactive) {
            var lastTapTime = 0L
            var lastTapPosition: Offset? = null
            awaitEachGesture {
                var zoomAccum = 1f
                var panAccum = Offset.Zero
                var pastTouchSlop = false
                val touchSlop = viewConfiguration.touchSlop
                val down = awaitFirstDown(requireUnconsumed = false)
                var canceled = false
                do {
                    val event = awaitPointerEvent()
                    canceled = event.changes.any { it.isConsumed }
                    // The final pointer-up event has no pressed pointers, so
                    // calculateCentroid() returns Offset.Unspecified (NaN).
                    // Only transform while at least one finger is still down.
                    if (!canceled && event.changes.any { it.pressed }) {
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        if (!pastTouchSlop) {
                            zoomAccum *= zoomChange
                            panAccum += panChange
                            val centroidSize = event.calculateCentroidSize(useCurrent = false)
                            val zoomMotion = abs(1f - zoomAccum) * centroidSize
                            if (zoomMotion > touchSlop || panAccum.getDistance() > touchSlop) {
                                pastTouchSlop = true
                            }
                        }
                        if (pastTouchSlop) {
                            val centroid = event.calculateCentroid(useCurrent = false)
                            val oldScale = scale
                            val newScale = (oldScale * zoomChange).coerceIn(MIN_VISUAL_SCALE, MAX_VISUAL_SCALE)
                            val ratio = newScale / oldScale
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val oldOffset = offset
                            val candidate = Offset(
                                centroid.x - center.x - (centroid.x - center.x - oldOffset.x) * ratio + panChange.x,
                                centroid.y - center.y - (centroid.y - center.y - oldOffset.y) * ratio + panChange.y,
                            )
                            scale = newScale
                            offset = candidate
                            event.changes.forEach { it.consume() }
                        }
                    }
                } while (!canceled && event.changes.any { it.pressed })
                if (!canceled && pastTouchSlop) {
                    val accepted = currentOnGestureEnd(scale, offset.x, offset.y, size.width, size.height)
                    if (!accepted) {
                        // No re-render was scheduled; snap back to the fitted
                        // view instead of leaving a stale transformed picture.
                        scale = 1f
                        offset = Offset.Zero
                    }
                } else if (!canceled) {
                    val pos = down.position
                    val now = System.currentTimeMillis()
                    val prior = lastTapPosition
                    val isDoubleTap = prior != null &&
                        now - lastTapTime <= DOUBLE_TAP_TIMEOUT_MS &&
                        (pos - prior).getDistance() <= 48.dp.toPx()
                    if (isDoubleTap) {
                        lastTapPosition = null
                        lastTapTime = 0L
                        currentOnDoubleTap?.invoke()
                    } else {
                        lastTapPosition = pos
                        lastTapTime = now
                        currentOnTap?.invoke(pos)
                    }
                }
            }
        }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .clipToBounds()
            .background(background)
            .semantics { contentDescription = "Gnuplot graph preview. Pinch to zoom and drag to pan." }
            .then(gestureModifier),
    ) {
        val doc = preview.document
        val fit = min(size.width / doc.width, size.height / doc.height)
        val drawScale = fit * scale
        withTransform({
            translate(size.width / 2f + offset.x, size.height / 2f + offset.y)
            scale(drawScale, drawScale, pivot = Offset.Zero)
            translate(-doc.width / 2f, -doc.height / 2f)
        }) {
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawPicture(preview.picture)
            }
        }
        crosshair?.let { point ->
            val accent = Color(0xFF2DD4BF)
            val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
            drawLine(accent.copy(alpha = 0.65f), Offset(0f, point.y), Offset(size.width, point.y), 1.dp.toPx(), pathEffect = dash)
            drawLine(accent.copy(alpha = 0.65f), Offset(point.x, 0f), Offset(point.x, size.height), 1.dp.toPx(), pathEffect = dash)
            drawCircle(Color.White, radius = 5.dp.toPx(), center = point)
            drawCircle(accent, radius = 5.dp.toPx(), center = point, style = Stroke(2.dp.toPx()))
        }
    }
}
