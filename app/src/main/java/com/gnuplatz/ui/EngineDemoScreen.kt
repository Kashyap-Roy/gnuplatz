package com.gnuplatz.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gnuplatz.engine.EngineError
import com.gnuplatz.engine.EngineErrorKind
import com.gnuplatz.engine.EngineLimits
import com.gnuplatz.engine.PlotResult
import com.gnuplatz.svg.SvgRasterizer
import com.gnuplatz.ui.components.SvgZoomState
import com.gnuplatz.ui.components.ZoomableSvg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun EngineDemoRoute(viewModel: EngineDemoViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingPng by remember { mutableStateOf<ByteArray?>(null) }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png"),
    ) { uri ->
        val bytes = pendingPng
        pendingPng = null
        if (uri != null && bytes != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                            ?: error("Could not open the selected file")
                    }.isSuccess
                }
                snackbarHostState.showSnackbar(if (saved) "PNG graph exported." else "Could not save the PNG file.")
            }
        }
    }

    EngineDemoScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onScriptChange = viewModel::onScriptChange,
        onRun = viewModel::run,
        onResetSample = viewModel::resetSample,
        onExportPng = {
            (state.result as? PlotResult.Success)?.let { success ->
                scope.launch {
                    val rendered = withContext(Dispatchers.Default) {
                        runCatching { SvgRasterizer.renderPng(success.svg, targetWidthPx = 1600) }
                    }
                    rendered.onSuccess { bytes ->
                        pendingPng = bytes
                        saveLauncher.launch("gnuplatz-graph.png")
                    }.onFailure { error ->
                        snackbarHostState.showSnackbar("PNG export failed: ${error.message ?: "unknown error"}")
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EngineDemoScreen(
    state: EngineUiState,
    snackbarHostState: SnackbarHostState,
    onScriptChange: (String) -> Unit,
    onRun: () -> Unit,
    onResetSample: () -> Unit,
    onExportPng: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "GNUPLATZ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 2.sp,
                        )
                        Text(
                            text = "Engine lab · gnuplot 6.0.5 · on device",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
        ) {
            if (maxWidth >= 840.dp) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    EditorPane(
                        modifier = Modifier.weight(0.95f).fillMaxHeight(),
                        script = state.script,
                        running = state.running,
                        onScriptChange = onScriptChange,
                        onRun = onRun,
                        onResetSample = onResetSample,
                    )
                    PreviewPane(
                        modifier = Modifier.weight(1.25f).fillMaxHeight(),
                        result = state.result,
                        running = state.running,
                        onExportPng = onExportPng,
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    EditorPane(
                        modifier = Modifier.fillMaxWidth().weight(0.88f),
                        script = state.script,
                        running = state.running,
                        onScriptChange = onScriptChange,
                        onRun = onRun,
                        onResetSample = onResetSample,
                    )
                    PreviewPane(
                        modifier = Modifier.fillMaxWidth().weight(1.12f),
                        result = state.result,
                        running = state.running,
                        onExportPng = onExportPng,
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorPane(
    modifier: Modifier,
    script: String,
    running: Boolean,
    onScriptChange: (String) -> Unit,
    onRun: () -> Unit,
    onResetSample: () -> Unit,
) {
    val limits = remember { EngineLimits() }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Script",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "SVG · sandboxed",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
            OutlinedTextField(
                value = script,
                onValueChange = onScriptChange,
                enabled = !running,
                modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp),
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                ),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    disabledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
                placeholder = { Text("plot sin(x)") },
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onRun,
                    enabled = !running && script.isNotBlank(),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    if (running) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(17.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(19.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(if (running) "Running…" else "Run")
                }
                OutlinedButton(
                    onClick = onResetSample,
                    enabled = !running,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Sample")
                }
            }
            if (running) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(3.dp),
                )
            } else {
                Text(
                    text = "Limits: ${limits.timeoutMs / 1000} s · ${limits.memoryBytes / (1024 * 1024)} MiB · " +
                        "${limits.maxOutputBytes / (1024 * 1024)} MiB SVG",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 9.dp),
                )
            }
        }
    }
}

@Composable
private fun PreviewPane(
    modifier: Modifier,
    result: PlotResult?,
    running: Boolean,
    onExportPng: () -> Unit,
) {
    val success = result as? PlotResult.Success
    val svg = success?.svg
    val zoomState = remember(svg) { SvgZoomState() }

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
                    modifier = Modifier.weight(1f),
                )
                if (success != null) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.1f×", zoomState.scale),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                    IconButton(
                        onClick = zoomState::reset,
                        enabled = !zoomState.isAtDefault,
                    ) {
                        Icon(Icons.Rounded.CenterFocusStrong, contentDescription = "Reset zoom")
                    }
                    TextButton(onClick = onExportPng, enabled = !running) {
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
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
            ) {
                when {
                    success != null -> ZoomableSvg(
                        svg = success.svg,
                        modifier = Modifier.fillMaxSize(),
                        zoomState = zoomState,
                    )
                    result is PlotResult.Failure -> ErrorPanel(result.error, Modifier.fillMaxSize())
                    else -> EmptyPreview(Modifier.fillMaxSize())
                }
            }

            when {
                success != null -> {
                    val footer = buildString {
                        append("Pinch to zoom · drag to pan · ${success.elapsedMs} ms")
                        if (success.warnings.isNotEmpty()) append(" · ${success.warnings.size} warning(s)")
                    }
                    Text(
                        text = footer,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    success.warnings.firstOrNull()?.let { warning ->
                        Text(
                            text = warning,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 3.dp),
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
                    text = "PNG export is rendered from the same SVG at 1600 px wide.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyPreview(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Rounded.ShowChart,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(54.dp),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "No graph yet",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF181D1A),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Tap Run to execute the sample script with the real gnuplot engine on this device — no network needed.",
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
            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f))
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
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        Text(
                            text = "Line ${error.line}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

private fun EngineErrorKind.label(): String = when (this) {
    EngineErrorKind.INVALID_INPUT -> "Check input"
    EngineErrorKind.SANDBOX -> "Sandbox blocked"
    EngineErrorKind.SCRIPT -> "Script error"
    EngineErrorKind.DATA -> "Data error"
    EngineErrorKind.TIMEOUT -> "Time limit"
    EngineErrorKind.OUTPUT_TOO_LARGE -> "Output limit"
    EngineErrorKind.MEMORY -> "Memory limit"
    EngineErrorKind.LOG_LIMIT -> "Console limit"
    EngineErrorKind.UNAVAILABLE -> "Engine unavailable"
    EngineErrorKind.INTERNAL -> "Engine error"
}
