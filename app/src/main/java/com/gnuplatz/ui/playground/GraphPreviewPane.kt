package com.gnuplatz.ui.playground

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material.icons.rounded.GridOff
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gnuplatz.engine.EngineError
import com.gnuplatz.engine.PlotMetadata
import com.gnuplatz.engine.PlotResult
import com.gnuplatz.ui.components.ZoomableSvg
import com.gnuplatz.ui.theme.GraphPalette
import com.gnuplatz.ui.theme.LocalGnuplatzDark
import java.util.Locale

/**
 * Live graph card: toolbar (grid, inspect, reset, PNG), real gnuplot SVG with
 * pan/pinch/double-tap gestures, axis range + zoom factor readouts, series
 * chips and inspect crosshair. Every navigation gesture re-renders gnuplot
 * with a new data window rather than pretending a static picture is a graph.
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
    gridOn: Boolean = false,
    gridCanToggle: Boolean = false,
    onToggleGrid: () -> Unit = {},
    series: List<PlotSeries> = emptyList(),
    initialMetadata: PlotMetadata? = null,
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
    val dark = LocalGnuplatzDark.current
    val graphBackground = if (dark) GraphPalette.DarkBackground else GraphPalette.LightBackground
    var showWarnings by remember(result) { mutableStateOf(false) }
    var inspectMode by remember { mutableStateOf(false) }
    var inspectAt by remember { mutableStateOf<Offset?>(null) }
    var inspectSample by remember { mutableStateOf<GraphNavigator.Sample?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val inspectSupported = success != null && metadata != null && !isRotating3D

    LaunchedEffect(resetKey, success?.svg) {
        inspectAt = null
        inspectSample = null
    }
    LaunchedEffect(running) {
        if (running) {
            inspectAt = null
            inspectSample = null
        }
    }
    LaunchedEffect(metadata) {
        if (metadata == null || (metadata.is3D && !metadata.viewMap)) {
            inspectMode = false
            inspectAt = null
            inspectSample = null
        }
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            // Reference-style plot toolbar sits directly above the graph.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(
                    selected = gridOn,
                    onClick = onToggleGrid,
                    enabled = gridCanToggle && !running,
                    label = { Text(if (gridOn) "Grid On" else "Grid Off", style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (gridOn) Icons.Rounded.GridOn else Icons.Rounded.GridOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    modifier = Modifier.height(36.dp).testTag("grid-toggle-button"),
                )
                FilterChip(
                    selected = inspectMode,
                    onClick = {
                        inspectMode = !inspectMode
                        if (!inspectMode) {
                            inspectAt = null
                            inspectSample = null
                        }
                    },
                    enabled = inspectSupported && !running,
                    label = { Text("Inspect", style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.MyLocation,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    modifier = Modifier.height(36.dp).testTag("inspect-toggle-button"),
                )
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = onResetView,
                    enabled = canInteract && !atInitialView,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("zoom-reset-button"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reset view", modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Reset", style = MaterialTheme.typography.labelSmall)
                }
                TextButton(
                    onClick = onExportPng,
                    enabled = success != null && !running,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("export-png-button"),
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Save PNG", style = MaterialTheme.typography.labelSmall)
                }
            }

            val shape = RoundedCornerShape(14.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 6.dp)
                    .clip(shape)
                    .background(graphBackground)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    .testTag("preview-surface"),
            ) {
                when {
                    success != null -> ZoomableSvg(
                        svg = success.svg,
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { canvasSize = it },
                        interactive = canInteract,
                        resetKey = resetKey,
                        background = graphBackground,
                        crosshair = if (inspectMode && inspectSupported) inspectAt else null,
                        onTap = { position ->
                            if (inspectMode && inspectSupported && metadata != null && !running) {
                                val sample = GraphNavigator.sample(
                                    metadata = metadata,
                                    screenX = position.x.toDouble(),
                                    screenY = position.y.toDouble(),
                                    viewportWidth = canvasSize.width,
                                    viewportHeight = canvasSize.height,
                                )
                                inspectAt = if (sample != null) position else null
                                inspectSample = sample
                            }
                        },
                        onDoubleTap = if (canInteract) {
                            {
                                inspectAt = null
                                inspectSample = null
                                onResetView()
                            }
                        } else {
                            null
                        },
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

            if (success != null && running) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(2.dp).testTag("graph-updating"),
                )
            }

            when {
                success != null -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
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
                        val rangeLabel = metadata?.let { GraphNavigator.rangeLabel(it) } ?: "Graph ready"
                        Text(
                            text = rangeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .widthIn(min = 48.dp)
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                                .testTag("graph-range"),
                        )
                        val zoomFactor = GraphNavigator.zoomFactor(initialMetadata, metadata)
                        val zoomLabel = if (zoomFactor >= 100.0) {
                            String.format(Locale.US, "%.0fx", zoomFactor)
                        } else {
                            String.format(Locale.US, "%.1fx", zoomFactor)
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = zoomLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("graph-zoom-factor"),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val kind = metadata?.let { GraphNavigator.plotKindLabel(it) } ?: "GRAPH"
                        val metaText = buildString {
                            append(kind)
                            if (series.isNotEmpty()) append(" · ${series.size} series")
                            append(" · ${success.elapsedMs} ms")
                        }
                        Text(
                            text = metaText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).testTag("graph-meta"),
                        )
                        if (success.warnings.isNotEmpty()) {
                            TextButton(
                                onClick = { showWarnings = true },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text("Warnings (${success.warnings.size})", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    val hint = when {
                        !navigable -> "Zoom and pan need a single plot script."
                        isRotating3D -> "Drag to rotate, pinch or +/- to zoom"
                        else -> "Pinch or +/- to zoom, drag to pan"
                    }
                    val footer = buildString {
                        if (stale) append("Earlier run · ")
                        if (running) append("Updating graph… · ")
                        append(hint)
                        if (navigable) append(" · Double-tap to reset")
                    }
                    Text(
                        text = footer,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )

                    if (inspectMode && inspectSupported) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .testTag("inspect-readout"),
                        ) {
                            val sample = inspectSample
                            Text(
                                text = if (sample != null) {
                                    "x = ${GraphNavigator.formatValue(sample.x)} · y = ${GraphNavigator.formatValue(sample.y)}"
                                } else {
                                    "Tap any point on a curve to inspect (x, y)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }

                    val legend = series.filter { it.inLegend }
                    if (legend.isNotEmpty()) {
                        val palette = GraphPalette.series(dark)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            series.forEachIndexed { index, item ->
                                if (!item.inLegend) return@forEachIndexed
                                val color = GraphPalette.parseHex(
                                    item.colorHex,
                                    palette[index % palette.size],
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.testTag("series-chip-$index"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(color),
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (success.warnings.isNotEmpty()) {
                        Text(
                            text = success.warnings.first(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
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
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(54.dp),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = if (running) "Running gnuplot…" else "No graph yet",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (running) {
                "The sandboxed engine is rendering your script."
            } else {
                "Edit the script in the Playground tab, tap Run, and the live graph opens here."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
