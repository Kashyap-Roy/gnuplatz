package com.gnuplatz.ui.playground

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gnuplatz.engine.EngineError
import com.gnuplatz.engine.PlotResult
import com.gnuplatz.ui.components.ZoomableSvg
import java.util.Locale

/**
 * Live graph card: gestures/buttons request a re-rendered gnuplot window so
 * zooming out reveals more of the graph instead of shrinking a static image.
 * PNG export, warning details and typed engine errors live here too.
 */
@Composable
fun GraphPreviewPane(
    result: PlotResult?,
    running: Boolean,
    onExportPng: () -> Unit,
    modifier: Modifier = Modifier,
    stale: Boolean = false,
    navigable: Boolean = false,
    atInitialView: Boolean = true,
    resetKey: Any? = result,
    onZoomIn: () -> Unit = {},
    onZoomOut: () -> Unit = {},
    onResetView: () -> Unit = {},
    onTransform: (scale: Double, offsetX: Double, offsetY: Double, viewportWidth: Int, viewportHeight: Int) -> Boolean =
        { _, _, _, _, _ -> false },
) {
    val success = result as? PlotResult.Success
    val metadata = success?.metadata
    val isRotating3D = metadata != null && metadata.is3D && !metadata.viewMap
    val canInteract = success != null && navigable && !running
    var showWarnings by remember(result) { mutableStateOf(false) }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Preview",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (stale && success != null) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                        Text(
                            text = "Earlier run",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                if (success != null) {
                    TextButton(
                        onClick = onExportPng,
                        enabled = !running,
                        modifier = Modifier.testTag("export-png-button"),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PNG")
                    }
                }
            }

            val shape = RoundedCornerShape(14.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 8.dp)
                    .clip(shape)
                    .background(Color.White)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    .testTag("preview-surface"),
            ) {
                when {
                    success != null -> ZoomableSvg(
                        svg = success.svg,
                        modifier = Modifier.fillMaxSize(),
                        interactive = canInteract,
                        resetKey = resetKey,
                        onGestureEnd = { scale, offsetX, offsetY, width, height ->
                            canInteract && onTransform(
                                scale.toDouble(),
                                offsetX.toDouble(),
                                offsetY.toDouble(),
                                width,
                                height,
                            )
                        },
                    )
                    result is PlotResult.Failure -> ErrorPanel(result.error, Modifier.fillMaxSize())
                    running -> EmptyPreview(Modifier.fillMaxSize(), running = true)
                    else -> EmptyPreview(Modifier.fillMaxSize(), running = false)
                }
            }

            when {
                success != null -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onZoomOut,
                            enabled = canInteract,
                            modifier = Modifier.size(36.dp).testTag("zoom-out-button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ZoomOut,
                                contentDescription = "Zoom out",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = onZoomIn,
                            enabled = canInteract,
                            modifier = Modifier.size(36.dp).testTag("zoom-in-button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ZoomIn,
                                contentDescription = "Zoom in",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = onResetView,
                            enabled = canInteract && !atInitialView,
                            modifier = Modifier.size(36.dp).testTag("zoom-reset-button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CenterFocusStrong,
                                contentDescription = "Reset view",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        val rangeLabel = metadata?.let { GraphNavigator.rangeLabel(it) } ?: "Graph ready"
                        Text(
                            text = rangeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(min = 48.dp).weight(1f).testTag("graph-range"),
                        )
                        if (success.warnings.isNotEmpty()) {
                            TextButton(onClick = { showWarnings = true }) {
                                Text("Warnings (${success.warnings.size})", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    if (running) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(2.dp).testTag("graph-updating"),
                        )
                    }
                    val hint = when {
                        !navigable -> "Zoom and pan need a single plot script."
                        isRotating3D -> "Drag to rotate, pinch or +/- to zoom"
                        else -> "Pinch or +/- to zoom, drag to pan"
                    }
                    val footer = buildString {
                        if (stale) append("Earlier run | ")
                        if (running) append("Updating graph\u2026 | ")
                        append(hint)
                        append(" | ${success.elapsedMs} ms")
                    }
                    Text(
                        text = footer,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (success.warnings.isNotEmpty()) {
                        Text(
                            text = success.warnings.first(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                result is PlotResult.Failure -> Text(
                    text = "Nothing from the previous run is shown after an error.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                else -> Text(
                    text = "Run your script to render a live gnuplot graph here. Zooming out shows more of the plot.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }

    if (showWarnings && success != null) {
        AlertDialog(
            onDismissRequest = { showWarnings = false },
            title = { Text("Engine warnings") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    success.warnings.forEach { warning ->
                        SelectionContainer { Text(warning, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showWarnings = false }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun EmptyPreview(modifier: Modifier = Modifier, running: Boolean) {
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ShowChart,
            contentDescription = null,
            tint = Color(0xFF0B6E4F),
            modifier = Modifier.size(54.dp),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = if (running) "Running gnuplot\u2026" else "No graph yet",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF181D1A),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (running) {
                "The sandboxed engine is rendering your script."
            } else {
                "Edit the script in the Playground tab, tap Run, and the live graph opens here."
            },
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF404942),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ErrorPanel(error: EngineError, modifier: Modifier = Modifier) {
    var expanded by remember(error) { mutableStateOf(false) }
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.errorContainer)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = error.kind.label().uppercase(Locale.US),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = error.summary,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                if (error.line != null) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        Text(
                            text = "Line ${error.line}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
        if (error.detail.isNotBlank()) {
            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                )
                Spacer(Modifier.width(6.dp))
                Text(if (expanded) "Hide engine output" else "Show engine output")
            }
            if (expanded) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SelectionContainer {
                        Text(
                            text = error.detail,
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            }
        }
        if (error.exitCode != null && error.exitCode >= 0) {
            Text(
                text = "gnuplot exit code ${error.exitCode}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}
