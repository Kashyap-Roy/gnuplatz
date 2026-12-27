package com.gnuplatz.ui.playground

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gnuplatz.data.RunOptions
import com.gnuplatz.engine.PlotResult
import com.gnuplatz.svg.SvgRasterizer
import com.gnuplatz.ui.components.ConfirmDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PlaygroundRoute(
    viewModel: PlaygroundViewModel,
    onOpenExamples: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingPng by remember { mutableStateOf<ByteArray?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) viewModel.flushDraft()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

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

    PlaygroundScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onScriptChange = viewModel::onScriptChange,
        onUndo = viewModel::undo,
        onRedo = viewModel::redo,
        onRun = viewModel::run,
        onSave = viewModel::saveExisting,
        onSaveAs = viewModel::saveAs,
        onNewScript = viewModel::newScript,
        onOptionsChange = viewModel::setRunOptions,
        onAddDataFile = viewModel::addDataFile,
        onUpdateDataFile = viewModel::updateDataFile,
        onDeleteDataFile = viewModel::removeDataFile,
        onRestoreHistory = viewModel::restoreHistory,
        onOpenExamples = onOpenExamples,
        onExportPng = {
            val snapshot = state.lastRun
            val success = snapshot?.result as? PlotResult.Success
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
fun PlaygroundScreen(
    state: PlaygroundUiState,
    snackbarHostState: SnackbarHostState,
    onScriptChange: (String, Int, Int) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onRun: () -> Unit,
    onSave: () -> Unit,
    onSaveAs: (String) -> Unit,
    onNewScript: () -> Unit,
    onOptionsChange: (RunOptions) -> Unit,
    onAddDataFile: (String, String) -> String?,
    onUpdateDataFile: (String, String, String) -> String?,
    onDeleteDataFile: (String) -> Unit,
    onRestoreHistory: (RunHistoryEntry) -> Unit,
    onOpenExamples: () -> Unit,
    onExportPng: () -> Unit,
) {
    var overflowOpen by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var saveAsCopy by remember { mutableStateOf(false) }
    var showOptions by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showDataFiles by remember { mutableStateOf(false) }
    var pendingNewScript by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<RunHistoryEntry?>(null) }

    val errorLine = state.lastRun
        ?.takeIf { !state.previewIsStale }
        ?.let { it.result as? PlotResult.Failure }
        ?.error?.line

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
                            text = "Playground",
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
                    IconButton(
                        onClick = {
                            if (state.openScriptId == null) {
                                saveAsCopy = false
                                showSaveDialog = true
                            } else {
                                onSave()
                            }
                        },
                        enabled = !state.running,
                        modifier = Modifier.testTag("save-script-button"),
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = "Save script")
                    }
                    IconButton(
                        onClick = { overflowOpen = true },
                        enabled = !state.running,
                        modifier = Modifier.testTag("more-actions"),
                    ) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More actions")
                    }
                    DropdownMenu(
                        expanded = overflowOpen,
                        onDismissRequest = { overflowOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Save as…") },
                            onClick = {
                                overflowOpen = false
                                saveAsCopy = true
                                showSaveDialog = true
                            },
                            enabled = !state.running,
                            modifier = Modifier.testTag("menu-save-as"),
                        )
                        DropdownMenuItem(
                            text = { Text("Run options") },
                            onClick = {
                                overflowOpen = false
                                showOptions = true
                            },
                            enabled = !state.running,
                            modifier = Modifier.testTag("menu-run-options"),
                        )
                        DropdownMenuItem(
                            text = { Text("Run history (${state.history.size})") },
                            onClick = {
                                overflowOpen = false
                                showHistory = true
                            },
                            enabled = !state.running,
                            modifier = Modifier.testTag("menu-run-history"),
                        )
                        DropdownMenuItem(
                            text = { Text("New script") },
                            onClick = {
                                overflowOpen = false
                                if (state.isDirty) pendingNewScript = true else onNewScript()
                            },
                            enabled = !state.running,
                            modifier = Modifier.testTag("menu-new-script"),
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
                        state = state,
                        errorLine = errorLine,
                        onScriptChange = onScriptChange,
                        onUndo = onUndo,
                        onRedo = onRedo,
                        onRun = onRun,
                        onOpenExamples = onOpenExamples,
                        onOpenDataFiles = { showDataFiles = true },
                        onOpenOptions = { showOptions = true },
                    )
                    GraphPreviewPane(
                        modifier = Modifier.weight(1.25f).fillMaxHeight(),
                        result = state.lastRun?.result,
                        running = state.running,
                        stale = state.previewIsStale,
                        onExportPng = onExportPng,
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    EditorPane(
                        modifier = Modifier.fillMaxWidth().weight(0.9f),
                        state = state,
                        errorLine = errorLine,
                        onScriptChange = onScriptChange,
                        onUndo = onUndo,
                        onRedo = onRedo,
                        onRun = onRun,
                        onOpenExamples = onOpenExamples,
                        onOpenDataFiles = { showDataFiles = true },
                        onOpenOptions = { showOptions = true },
                    )
                    GraphPreviewPane(
                        modifier = Modifier.fillMaxWidth().weight(1.1f),
                        result = state.lastRun?.result,
                        running = state.running,
                        stale = state.previewIsStale,
                        onExportPng = onExportPng,
                    )
                }
            }
        }
    }

    if (showSaveDialog) {
        SaveScriptDialog(
            initialTitle = state.title,
            asCopy = saveAsCopy || state.openScriptId != null,
            onDismiss = { showSaveDialog = false },
            onConfirm = { title ->
                showSaveDialog = false
                onSaveAs(title)
            },
        )
    }
    if (showOptions) {
        RunOptionsDialog(
            current = state.options,
            onDismiss = { showOptions = false },
            onApply = { options ->
                showOptions = false
                onOptionsChange(options)
            },
        )
    }
    if (showHistory) {
        RunHistorySheet(
            entries = state.history,
            onDismiss = { showHistory = false },
            onRestore = { entry ->
                showHistory = false
                if (state.isDirty) pendingRestore = entry else onRestoreHistory(entry)
            },
        )
    }
    if (showDataFiles) {
        DataFilesSheet(
            files = state.dataFiles,
            running = state.running,
            onDismiss = { showDataFiles = false },
            onAdd = onAddDataFile,
            onUpdate = onUpdateDataFile,
            onDelete = onDeleteDataFile,
        )
    }
    if (pendingNewScript) {
        ConfirmDialog(
            title = "Start a new script?",
            text = "Your unsaved changes to this draft will be replaced by a blank starter script.",
            confirmLabel = "New script",
            destructive = true,
            confirmTestTag = "confirm-new-script",
            onConfirm = {
                pendingNewScript = false
                onNewScript()
            },
            onDismiss = { pendingNewScript = false },
        )
    }
    pendingRestore?.let { entry ->
        ConfirmDialog(
            title = "Restore script from history?",
            text = "Your current script and data files will be replaced by the earlier version. You can undo the text change.",
            confirmLabel = "Restore",
            confirmTestTag = "confirm-restore-history",
            onConfirm = {
                pendingRestore = null
                onRestoreHistory(entry)
            },
            onDismiss = { pendingRestore = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorPane(
    modifier: Modifier,
    state: PlaygroundUiState,
    errorLine: Int?,
    onScriptChange: (String, Int, Int) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onRun: () -> Unit,
    onOpenExamples: () -> Unit,
    onOpenDataFiles: () -> Unit,
    onOpenOptions: () -> Unit,
) {
    val statusText = when {
        state.isDirty -> "Unsaved changes"
        state.openScriptId == null -> "Not saved yet"
        else -> "Saved"
    }
    val statusColor = when {
        state.isDirty -> MaterialTheme.colorScheme.tertiary
        state.openScriptId == null -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.primary
    }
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
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    modifier = Modifier.testTag("script-status"),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${state.script.count { it == '\n' } + 1} lines",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 4.dp),
                )
                IconButton(
                    onClick = onUndo,
                    enabled = !state.running && state.canUndo,
                    modifier = Modifier.size(36.dp).testTag("undo-button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                }
                IconButton(
                    onClick = onRedo,
                    enabled = !state.running && state.canRedo,
                    modifier = Modifier.size(36.dp).testTag("redo-button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val compactPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 10.dp,
                    vertical = 5.dp,
                )
                TextButton(
                    onClick = onOpenExamples,
                    enabled = !state.running,
                    contentPadding = compactPadding,
                    modifier = Modifier.height(36.dp).testTag("open-examples-button"),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Examples")
                }
                OutlinedButton(
                    onClick = onOpenDataFiles,
                    enabled = !state.running,
                    contentPadding = compactPadding,
                    modifier = Modifier.height(36.dp).testTag("data-files-button"),
                ) {
                    Text("Data (${state.dataFiles.size})")
                }
                OutlinedButton(
                    onClick = onOpenOptions,
                    enabled = !state.running,
                    contentPadding = compactPadding,
                    modifier = Modifier.height(36.dp).testTag("run-options-button"),
                ) {
                    Text(
                        "${state.options.canvas.width}×${state.options.canvas.height} · " +
                            RunOptions.timeoutLabel(state.options.timeoutMs),
                    )
                }
            }
            ScriptEditor(
                script = state.script,
                selectionStart = state.selectionStart,
                selectionEnd = state.selectionEnd,
                errorLine = errorLine,
                enabled = !state.running,
                onValueChange = onScriptChange,
                modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onRun,
                    enabled = !state.running && state.script.isNotBlank(),
                    modifier = Modifier.weight(1f).testTag("run-button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    if (state.running) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(17.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(19.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(if (state.running) "Running…" else "Run")
                }
            }
            if (state.running) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(3.dp),
                )
            } else {
                Text(
                    text = "Sandbox: ${state.options.timeoutMs / 1000} s wall · 256 MiB memory · " +
                        "4 MiB SVG · 2 MiB data",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}
