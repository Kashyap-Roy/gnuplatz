package com.gnuplatz.ui.playground

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gnuplatz.engine.PlotResult
import com.gnuplatz.svg.SvgRasterizer
import com.gnuplatz.ui.theme.ThemeToggleButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Dedicated Graph tab. The preview is not embedded under the script editor,
 * so zoom/pan gestures have the whole screen and never compete with editor
 * scrolling or touch handling.
 */
@Composable
fun GraphRoute(
    viewModel: PlaygroundViewModel,
    onOpenPlayground: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingPng by remember { mutableStateOf<ByteArray?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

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
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(if (saved) "PNG graph exported." else "Could not save the PNG file.")
            }
        }
    }

    GraphScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onOpenPlayground = onOpenPlayground,
        onZoomIn = { viewModel.zoomGraphIn() },
        onZoomOut = { viewModel.zoomGraphOut() },
        onResetView = { viewModel.resetGraphView() },
        onToggleGrid = { viewModel.toggleGraphGrid() },
        onTransform = { scale, offsetX, offsetY, width, height ->
            viewModel.panZoomGraph(scale, offsetX, offsetY, width, height)
        },
        onExportPng = {
            val success = state.lastRun?.result as? PlotResult.Success
            if (success != null) {
                scope.launch {
                    val rendered = withContext(Dispatchers.Default) {
                        runCatching { SvgRasterizer.renderPng(success.svg, targetWidthPx = 1600) }
                    }
                    rendered.onSuccess { bytes ->
                        pendingPng = bytes
                        saveLauncher.launch("gnuplatz-graph.png")
                    }.onFailure { error ->
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar("PNG export failed: ${error.message ?: "unknown error"}")
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GraphScreen(
    state: PlaygroundUiState,
    snackbarHostState: SnackbarHostState,
    onOpenPlayground: () -> Unit,
    onExportPng: () -> Unit,
    onZoomIn: () -> Unit = {},
    onZoomOut: () -> Unit = {},
    onResetView: () -> Unit = {},
    onToggleGrid: () -> Unit = {},
    onTransform: (scale: Double, offsetX: Double, offsetY: Double, viewportWidth: Int, viewportHeight: Int) -> Boolean =
        { _, _, _, _, _ -> false },
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = {
                    Column {
                        Text(
                            text = "Graph",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = state.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    ThemeToggleButton()
                    IconButton(onClick = onOpenPlayground) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit script")
                    }
                },
            )
        },
    ) { innerPadding ->
        GraphPreviewPane(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
            result = state.lastRun?.result,
            running = state.running,
            stale = state.previewIsStale,
            navigable = state.graphNavigable,
            atInitialView = state.graphAtInitialView,
            resetKey = state.graphRevision,
            gridOn = state.graphGridOn,
            gridCanToggle = state.graphNavigable,
            onToggleGrid = onToggleGrid,
            series = state.lastRun?.let { PlotSeriesParser.parse(it.script) } ?: emptyList(),
            initialMetadata = state.lastRun?.initialMetadata,
            onZoomIn = onZoomIn,
            onZoomOut = onZoomOut,
            onResetView = onResetView,
            onTransform = onTransform,
            onExportPng = onExportPng,
        )
    }
}
