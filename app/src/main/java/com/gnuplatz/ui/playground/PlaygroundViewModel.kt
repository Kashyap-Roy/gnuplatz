package com.gnuplatz.ui.playground

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gnuplatz.content.BuiltInExamples
import com.gnuplatz.content.GnuplotExample
import com.gnuplatz.content.STARTER_SCRIPT
import com.gnuplatz.data.DataFile
import com.gnuplatz.data.DataFileRules
import com.gnuplatz.data.GnuplatzDatabase
import com.gnuplatz.data.PlaygroundDraft
import com.gnuplatz.data.PlaygroundDraftStore
import com.gnuplatz.data.RunOptions
import com.gnuplatz.data.ScriptEntity
import com.gnuplatz.data.ScriptRepository
import com.gnuplatz.data.ScriptTitleRules
import com.gnuplatz.engine.AndroidGnuplotEngine
import com.gnuplatz.engine.EngineError
import com.gnuplatz.engine.EngineErrorKind
import com.gnuplatz.engine.GnuplotRequest
import com.gnuplatz.engine.PlotMetadata
import com.gnuplatz.engine.PlotNavigation
import com.gnuplatz.engine.PlotResult
import com.gnuplatz.engine.PlotScriptRewriter
import com.gnuplatz.engine.PlotViewport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The inputs and outcome of one run, kept so the preview can flag stale results. */
data class RunSnapshot(
    val title: String,
    val script: String,
    val dataFiles: List<DataFile>,
    val options: RunOptions,
    val result: PlotResult,
    val initialMetadata: PlotMetadata? = null,
    val navigable: Boolean = false,
)

/** Session-only run history entry. SVG output is deliberately not retained. */
data class RunHistoryEntry(
    val id: Long,
    val timestamp: Long,
    val title: String,
    val script: String,
    val dataFiles: List<DataFile>,
    val options: RunOptions,
    val success: Boolean,
    val outcome: String,
)

data class PlaygroundUiState(
    val title: String = "Untitled script",
    val script: String = STARTER_SCRIPT,
    val dataFiles: List<DataFile> = emptyList(),
    val options: RunOptions = RunOptions(),
    val openScriptId: Long? = null,
    val selectionStart: Int = 0,
    val selectionEnd: Int = 0,
    val baselineTitle: String = "Untitled script",
    val baselineScript: String = STARTER_SCRIPT,
    val baselineDataFiles: List<DataFile> = emptyList(),
    val running: Boolean = false,
    val lastRun: RunSnapshot? = null,
    val history: List<RunHistoryEntry> = emptyList(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val initialized: Boolean = false,
    val graphRevision: Int = 0,
    val graphDark: Boolean = false,
    val graphGridOverride: Boolean? = null,
) {
    val graphSuccess: PlotResult.Success?
        get() = lastRun?.result as? PlotResult.Success

    val graphMetadata: PlotMetadata?
        get() = graphSuccess?.metadata

    val graphNavigable: Boolean
        get() = lastRun?.navigable == true && graphMetadata != null

    val graphAtInitialView: Boolean
        get() {
            val initial = lastRun?.initialMetadata?.viewport ?: return true
            val current = graphMetadata?.viewport ?: return true
            return GraphNavigator.sameView(current, initial)
        }

    /** Whether the grid is currently on for the graph tab (script default or manual override). */
    val graphGridOn: Boolean
        get() {
            val run = lastRun ?: return false
            return graphGridOverride ?: PlotScriptRewriter.scriptUsesGrid(run.script)
        }

    /** Current zoom relative to the initial run (1.0 on first render or rotation-only 3D). */
    val graphZoomFactor: Double
        get() = GraphNavigator.zoomFactor(lastRun?.initialMetadata, graphMetadata)

    /** True when the editor differs from the last loaded or saved library state. */
    val isDirty: Boolean
        get() = title != baselineTitle ||
            script != baselineScript ||
            dataFiles != baselineDataFiles

    /** True when the preview belongs to a different script than the editor holds. */
    val previewIsStale: Boolean
        get() {
            val run = lastRun ?: return false
            return run.script != script || run.dataFiles != dataFiles || run.options != options
        }
}

class PlaygroundViewModel(application: Application) : AndroidViewModel(application) {
    private val engine = AndroidGnuplotEngine(application)
    private val repository = ScriptRepository(GnuplatzDatabase.getInstance(application).scriptDao())
    private val draftStore = PlaygroundDraftStore(application)
    private val editHistory = EditHistory()
    private val _state = MutableStateFlow(PlaygroundUiState())
    val state: StateFlow<PlaygroundUiState> = _state.asStateFlow()

    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = messageChannel.receiveAsFlow()

    private var draftJob: Job? = null
    private var nextHistoryId = 1L

    init {
        restoreOrSeedDraft()
    }

    private fun restoreOrSeedDraft() {
        val stored = draftStore.load()
        if (stored != null) {
            val cursor = stored.cursor.coerceIn(0, stored.script.length)
            _state.value = PlaygroundUiState(
                title = stored.title,
                script = stored.script,
                dataFiles = stored.dataFiles,
                options = stored.options,
                openScriptId = stored.openScriptId,
                selectionStart = cursor,
                selectionEnd = cursor,
                baselineTitle = stored.baselineTitle,
                baselineScript = stored.baselineScript,
                baselineDataFiles = stored.baselineDataFiles,
                initialized = true,
            )
            editHistory.reset()
            persistDraft()
            return
        }
        val example = BuiltInExamples.find(DEFAULT_EXAMPLE_ID) ?: BuiltInExamples.all.first()
        _state.value = PlaygroundUiState(
            title = example.title,
            script = example.script,
            dataFiles = example.dataFiles,
            options = RunOptions(),
            openScriptId = null,
            selectionStart = 0,
            selectionEnd = 0,
            baselineTitle = example.title,
            baselineScript = example.script,
            baselineDataFiles = example.dataFiles,
            initialized = true,
        )
        editHistory.reset()
        persistDraft()
    }

    // ---- Editor ----------------------------------------------------------

    fun onScriptChange(newScript: String, selectionStart: Int, selectionEnd: Int) {
        val current = _state.value
        if (current.running) return
        val start = selectionStart.coerceIn(0, newScript.length)
        val end = selectionEnd.coerceIn(0, newScript.length)
        if (newScript == current.script) {
            if (current.selectionStart != start || current.selectionEnd != end) {
                _state.update { it.copy(selectionStart = start, selectionEnd = end) }
                scheduleDraftSave()
            }
            return
        }
        editHistory.record(
            before = EditHistory.Snapshot(current.script, current.selectionStart, current.selectionEnd),
            now = System.currentTimeMillis(),
            mergeWithPrevious = true,
        )
        _state.update {
            it.copy(
                script = newScript,
                selectionStart = start,
                selectionEnd = end,
                canUndo = editHistory.canUndo,
                canRedo = editHistory.canRedo,
            )
        }
        scheduleDraftSave()
    }

    fun undo() {
        val current = _state.value
        if (current.running) return
        val target = editHistory.undo(EditHistory.Snapshot(current.script, current.selectionStart, current.selectionEnd)) ?: return
        applyHistoryTarget(target)
    }

    fun redo() {
        val current = _state.value
        if (current.running) return
        val target = editHistory.redo(EditHistory.Snapshot(current.script, current.selectionStart, current.selectionEnd)) ?: return
        applyHistoryTarget(target)
    }

    private fun applyHistoryTarget(target: EditHistory.Snapshot) {
        _state.update {
            it.copy(
                script = target.text,
                selectionStart = target.selectionStart.coerceIn(0, target.text.length),
                selectionEnd = target.selectionEnd.coerceIn(0, target.text.length),
                canUndo = editHistory.canUndo,
                canRedo = editHistory.canRedo,
            )
        }
        scheduleDraftSave()
    }

    fun insertSnippet(snippet: String, title: String? = null) {
        val current = _state.value
        if (current.running) return
        val text = current.script
        val rawStart = minOf(current.selectionStart, current.selectionEnd).coerceIn(0, text.length)
        val rawEnd = maxOf(current.selectionStart, current.selectionEnd).coerceIn(0, text.length)
        val body = snippet.trim().trimEnd()
        val insertion = buildString {
            if (rawStart > 0 && text[rawStart - 1] != '\n') append('\n')
            append(body)
            append('\n')
        }
        val newScript = text.substring(0, rawStart) + insertion + text.substring(rawEnd)
        val cursor = rawStart + insertion.length
        editHistory.record(
            before = EditHistory.Snapshot(text, current.selectionStart, current.selectionEnd),
            now = System.currentTimeMillis(),
            mergeWithPrevious = false,
        )
        _state.update {
            it.copy(
                script = newScript,
                selectionStart = cursor,
                selectionEnd = cursor,
                canUndo = editHistory.canUndo,
                canRedo = editHistory.canRedo,
            )
        }
        scheduleDraftSave()
        val label = title?.takeIf { it.isNotBlank() }?.let { " \"$it\"" }.orEmpty()
        emit("Inserted$label into the script.")
    }

    /** Inserts literal text at the cursor (used by editor quick keys). */
    fun insertTextAtCursor(text: String) {
        val current = _state.value
        if (current.running) return
        val body = current.script
        val start = minOf(current.selectionStart, current.selectionEnd).coerceIn(0, body.length)
        val end = maxOf(current.selectionStart, current.selectionEnd).coerceIn(0, body.length)
        val newScript = body.substring(0, start) + text + body.substring(end)
        val cursor = start + text.length
        editHistory.record(
            before = EditHistory.Snapshot(body, current.selectionStart, current.selectionEnd),
            now = System.currentTimeMillis(),
            mergeWithPrevious = false,
        )
        _state.update {
            it.copy(
                script = newScript,
                selectionStart = cursor,
                selectionEnd = cursor,
                canUndo = editHistory.canUndo,
                canRedo = editHistory.canRedo,
            )
        }
        scheduleDraftSave()
    }

    /** Applies an offline AI Write template or guided lesson script as an undoable edit. */
    fun applyGeneratedScript(
        title: String,
        script: String,
        dataFiles: List<DataFile> = emptyList(),
        sourceLabel: String = "template",
    ) {
        val current = _state.value
        if (current.running) return
        editHistory.record(
            before = EditHistory.Snapshot(current.script, current.selectionStart, current.selectionEnd),
            now = System.currentTimeMillis(),
            mergeWithPrevious = false,
        )
        _state.update {
            it.copy(
                title = title,
                script = script,
                dataFiles = dataFiles,
                openScriptId = null,
                selectionStart = 0,
                selectionEnd = 0,
                baselineTitle = title,
                baselineScript = script,
                baselineDataFiles = dataFiles,
                lastRun = null,
                graphGridOverride = null,
                canUndo = editHistory.canUndo,
                canRedo = editHistory.canRedo,
            )
        }
        persistDraftNow()
        emit("Loaded $sourceLabel \"$title\".")
    }

    /** Builds a ready-to-run plot command for one of the script's attached data files. */
    fun plotDataFile(name: String) {
        val current = _state.value
        if (current.running) return
        val safeTitle = name.replace('"', '\'')
        val script = buildString {
            append("set title \"$safeTitle\"\n")
            append("set xlabel \"x\"\n")
            append("set ylabel \"y\"\n")
            append("set grid\n")
            append("plot '$name' using 1:2 with linespoints lw 2 title '$safeTitle'\n")
        }
        editHistory.record(
            before = EditHistory.Snapshot(current.script, current.selectionStart, current.selectionEnd),
            now = System.currentTimeMillis(),
            mergeWithPrevious = false,
        )
        _state.update {
            it.copy(
                script = script,
                selectionStart = script.length,
                selectionEnd = script.length,
                lastRun = null,
                graphGridOverride = null,
                canUndo = editHistory.canUndo,
                canRedo = editHistory.canRedo,
            )
        }
        scheduleDraftSave()
        emit("Loaded a plot command for \"$name\".")
    }

    // ---- Script lifecycle ------------------------------------------------

    fun loadExample(exampleId: String) {
        val example = BuiltInExamples.find(exampleId) ?: return
        loadExample(example)
    }

    fun loadExample(example: GnuplotExample) {
        if (_state.value.running) return
        editHistory.reset()
        _state.update {
            it.copy(
                title = example.title,
                script = example.script,
                dataFiles = example.dataFiles,
                openScriptId = null,
                selectionStart = 0,
                selectionEnd = 0,
                baselineTitle = example.title,
                baselineScript = example.script,
                baselineDataFiles = example.dataFiles,
                lastRun = null,
                graphGridOverride = null,
                canUndo = false,
                canRedo = false,
            )
        }
        persistDraftNow()
        emit("Loaded example \"${example.title}\".")
    }

    fun newScript() {
        if (_state.value.running) return
        editHistory.reset()
        _state.update {
            it.copy(
                title = "Untitled script",
                script = STARTER_SCRIPT,
                dataFiles = emptyList(),
                openScriptId = null,
                selectionStart = 0,
                selectionEnd = 0,
                baselineTitle = "Untitled script",
                baselineScript = STARTER_SCRIPT,
                baselineDataFiles = emptyList(),
                lastRun = null,
                graphGridOverride = null,
                canUndo = false,
                canRedo = false,
            )
        }
        persistDraftNow()
        emit("Started a new script.")
    }

    fun loadSavedScript(entity: ScriptEntity) {
        if (_state.value.running) return
        val files = entity.dataFiles
        editHistory.reset()
        _state.update {
            it.copy(
                title = entity.title,
                script = entity.script,
                dataFiles = files,
                openScriptId = entity.id,
                selectionStart = 0,
                selectionEnd = 0,
                baselineTitle = entity.title,
                baselineScript = entity.script,
                baselineDataFiles = files,
                lastRun = null,
                graphGridOverride = null,
                canUndo = false,
                canRedo = false,
            )
        }
        persistDraftNow()
        emit("Opened \"${entity.title}\" from the library.")
    }

    fun saveExisting() {
        val current = _state.value
        if (current.running) return
        val id = current.openScriptId
        if (id == null) {
            emit("Use Save as to name this script before saving it to the library.")
            return
        }
        val title = ScriptTitleRules.normalize(current.title)
        ScriptTitleRules.validate(title)?.let {
            emit(it)
            return
        }
        val script = current.script
        val files = current.dataFiles
        viewModelScope.launch {
            val updated = repository.updateScript(id, title, script, files)
            if (updated) {
                applySavedBaseline(id, title, script, files)
                emit("Saved \"$title\".")
            } else {
                val newId = repository.createScript(title, script, files)
                applySavedBaseline(newId, title, script, files)
                emit("The old library entry was gone; saved \"$title\" as a new script.")
            }
        }
    }

    fun saveAs(titleInput: String) {
        val current = _state.value
        if (current.running) return
        ScriptTitleRules.validate(titleInput)?.let {
            emit(it)
            return
        }
        val title = ScriptTitleRules.normalize(titleInput)
        val script = current.script
        val files = current.dataFiles
        viewModelScope.launch {
            val newId = repository.createScript(title, script, files)
            applySavedBaseline(newId, title, script, files)
            emit("Saved \"$title\" to the library.")
        }
    }

    private fun applySavedBaseline(id: Long, title: String, script: String, files: List<DataFile>) {
        _state.update {
            it.copy(
                title = title,
                openScriptId = id,
                baselineTitle = title,
                baselineScript = script,
                baselineDataFiles = files,
            )
        }
        persistDraftNow()
    }

    // ---- Data files ------------------------------------------------------

    fun addDataFile(name: String, content: String): String? {
        val current = _state.value
        if (current.running) return "Wait for the current run to finish."
        DataFileRules.validateName(name, current.dataFiles.map { it.name }.toSet())?.let { return it }
        val candidate = current.dataFiles + DataFile(name = name, content = content)
        DataFileRules.validateTotalBytes(candidate)?.let { return it }
        _state.update { it.copy(dataFiles = candidate) }
        scheduleDraftSave()
        return null
    }

    fun updateDataFile(originalName: String, newName: String, content: String): String? {
        val current = _state.value
        if (current.running) return "Wait for the current run to finish."
        val index = current.dataFiles.indexOfFirst { it.name == originalName }
        if (index < 0) return "That data file no longer exists."
        val existing = current.dataFiles.filterIndexed { i, _ -> i != index }.map { it.name }.toSet()
        DataFileRules.validateName(newName, existing)?.let { return it }
        val candidate = current.dataFiles.toMutableList().also {
            it[index] = DataFile(name = newName, content = content)
        }
        DataFileRules.validateTotalBytes(candidate)?.let { return it }
        _state.update { it.copy(dataFiles = candidate) }
        scheduleDraftSave()
        return null
    }

    fun removeDataFile(name: String) {
        if (_state.value.running) return
        _state.update { current -> current.copy(dataFiles = current.dataFiles.filterNot { it.name == name }) }
        scheduleDraftSave()
    }

    // ---- Run options, runs and history -----------------------------------

    fun setRunOptions(options: RunOptions) {
        _state.update { it.copy(options = options) }
        scheduleDraftSave()
    }

    /** Starts a run and returns true when it was launched. */
    fun run(): Boolean {
        val current = _state.value
        if (current.running) return false
        if (current.script.isBlank()) {
            emit("The script is empty. Add a command such as: plot sin(x)")
            return false
        }
        DataFileRules.validateTotalBytes(current.dataFiles)?.let {
            emit(it)
            return false
        }
        val request = GnuplotRequest(
            script = current.script,
            dataFiles = current.dataFiles.associate { it.name to it.content.toByteArray(Charsets.UTF_8) },
            limits = current.options.toLimits(),
            darkTheme = current.graphDark,
        )
        _state.update { it.copy(running = true) }
        viewModelScope.launch {
            val result = try {
                engine.run(request)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (throwable: Throwable) {
                PlotResult.Failure(
                    EngineError(
                        kind = EngineErrorKind.INTERNAL,
                        summary = "The gnuplot engine failed unexpectedly.",
                        detail = throwable.message ?: throwable.javaClass.simpleName,
                    ),
                )
            }
            val metadata = (result as? PlotResult.Success)?.metadata
            val navigable = metadata != null && PlotScriptRewriter.analyze(current.script).navigable
            val snapshot = RunSnapshot(
                title = current.title,
                script = current.script,
                dataFiles = current.dataFiles,
                options = current.options,
                result = result,
                initialMetadata = metadata,
                navigable = navigable,
            )
            val outcome = when (result) {
                is PlotResult.Success -> buildString {
                    append("Rendered in ${result.elapsedMs} ms")
                    if (result.warnings.isNotEmpty()) append(" · ${result.warnings.size} warning(s)")
                }
                is PlotResult.Failure -> "${result.error.kind.label()} · ${result.error.summary}"
            }
            val entry = RunHistoryEntry(
                id = nextHistoryId++,
                timestamp = System.currentTimeMillis(),
                title = current.title,
                script = current.script,
                dataFiles = current.dataFiles,
                options = current.options,
                success = result is PlotResult.Success,
                outcome = outcome,
            )
            _state.update { state ->
                state.copy(
                    running = false,
                    lastRun = snapshot,
                    history = (listOf(entry) + state.history).take(MAX_HISTORY),
                    graphRevision = state.graphRevision + 1,
                    graphGridOverride = null,
                )
            }
        }
        return true
    }

    // ---- Live graph navigation ------------------------------------------

    fun zoomGraphIn(): Boolean = navigateGraph { metadata -> GraphNavigator.zoom(metadata, ZOOM_STEP) }

    fun zoomGraphOut(): Boolean = navigateGraph { metadata -> GraphNavigator.zoom(metadata, 1.0 / ZOOM_STEP) }

    fun panZoomGraph(
        scale: Double,
        offsetX: Double,
        offsetY: Double,
        viewportWidth: Int,
        viewportHeight: Int,
    ): Boolean = navigateGraph { metadata ->
        GraphNavigator.transform(metadata, scale, offsetX, offsetY, viewportWidth, viewportHeight)
    }

    fun resetGraphView(): Boolean = navigateGraph { snapshot, _ ->
        snapshot.initialMetadata?.viewport
    }

    /** Toggles the grid for the current graph by re-rendering with an injected set/unset grid. */
    fun toggleGraphGrid(): Boolean {
        val current = _state.value
        val snapshot = current.lastRun ?: return false
        if (!snapshot.navigable || current.running) return false
        return rerenderGraph(
            compute = { _, metadata -> metadata.viewport },
            allowSameView = true,
            gridOverride = !current.graphGridOn,
            navigationRequired = true,
            updateGridOverride = true,
        )
    }

    /** Re-renders the current graph when the app switches between light and dark mode. */
    fun setGraphDark(dark: Boolean) {
        val current = _state.value
        if (current.graphDark == dark) return
        _state.update { it.copy(graphDark = dark) }
        if (current.running) return
        val snapshot = current.lastRun ?: return
        if (snapshot.result !is PlotResult.Success) return
        rerenderGraph(
            compute = { _, metadata -> metadata.viewport },
            allowSameView = true,
            gridOverride = current.graphGridOverride,
            navigationRequired = snapshot.navigable,
            updateGridOverride = false,
        )
    }

    private fun navigateGraph(compute: (PlotMetadata) -> PlotViewport?): Boolean =
        navigateGraph { _, metadata -> compute(metadata) }

    private fun navigateGraph(compute: (RunSnapshot, PlotMetadata) -> PlotViewport?): Boolean =
        rerenderGraph(
            compute = compute,
            allowSameView = false,
            gridOverride = _state.value.graphGridOverride,
            navigationRequired = true,
            updateGridOverride = false,
        )

    private fun rerenderGraph(
        compute: (RunSnapshot, PlotMetadata) -> PlotViewport?,
        allowSameView: Boolean,
        gridOverride: Boolean?,
        navigationRequired: Boolean,
        updateGridOverride: Boolean,
    ): Boolean {
        val current = _state.value
        if (current.running) return false
        val snapshot = current.lastRun ?: return false
        if (navigationRequired && !snapshot.navigable) return false
        val success = snapshot.result as? PlotResult.Success ?: return false
        val metadata = success.metadata
        val target = if (navigationRequired) {
            val currentMetadata = metadata ?: return false
            val computed = compute(snapshot, currentMetadata) ?: return false
            if (!allowSameView && GraphNavigator.sameView(currentMetadata.viewport, computed)) return false
            computed
        } else {
            null
        }
        val navigation = if (navigationRequired && target != null && metadata != null) {
            PlotNavigation(
                viewport = target,
                is3D = metadata.is3D,
                viewMap = metadata.viewMap,
                gridOverride = gridOverride,
            )
        } else {
            null
        }
        val request = GnuplotRequest(
            script = snapshot.script,
            dataFiles = snapshot.dataFiles.associate { it.name to it.content.toByteArray(Charsets.UTF_8) },
            limits = snapshot.options.toLimits(),
            navigation = navigation,
            darkTheme = current.graphDark,
        )
        _state.update { it.copy(running = true) }
        viewModelScope.launch {
            val result = try {
                engine.run(request)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (throwable: Throwable) {
                PlotResult.Failure(
                    EngineError(
                        kind = EngineErrorKind.INTERNAL,
                        summary = "The gnuplot engine failed unexpectedly.",
                        detail = throwable.message ?: throwable.javaClass.simpleName,
                    ),
                )
            }
            val updatedSuccess = result as? PlotResult.Success
            val newMetadata = updatedSuccess?.metadata
            val accepted = updatedSuccess != null && (navigation == null || newMetadata != null)
            val failureMessage = when {
                accepted -> null
                result is PlotResult.Failure -> result.error.summary
                else -> "The updated graph did not include axis metadata."
            }
            _state.update { state ->
                val latest = state.lastRun
                state.copy(
                    running = false,
                    lastRun = if (accepted && latest != null) {
                        latest.copy(result = result)
                    } else {
                        latest
                    },
                    graphRevision = state.graphRevision + 1,
                    graphGridOverride = if (accepted && updateGridOverride) gridOverride else state.graphGridOverride,
                )
            }
            if (failureMessage != null) {
                emit("Could not update the graph: $failureMessage")
            }
        }
        return true
    }

    fun restoreHistory(entry: RunHistoryEntry) {
        val current = _state.value
        if (current.running) return
        editHistory.record(
            before = EditHistory.Snapshot(current.script, current.selectionStart, current.selectionEnd),
            now = System.currentTimeMillis(),
            mergeWithPrevious = false,
        )
        _state.update {
            it.copy(
                script = entry.script,
                dataFiles = entry.dataFiles,
                options = entry.options,
                selectionStart = 0,
                selectionEnd = 0,
                canUndo = editHistory.canUndo,
                canRedo = editHistory.canRedo,
                lastRun = null,
                graphGridOverride = null,
            )
        }
        scheduleDraftSave()
        emit("Restored script from history. Press Run to preview it.")
    }

    // ---- Draft persistence ----------------------------------------------

    fun flushDraft() {
        draftJob?.cancel()
        draftJob = null
        persistDraft()
    }

    override fun onCleared() {
        draftJob?.cancel()
        persistDraft()
        super.onCleared()
    }

    private fun scheduleDraftSave() {
        draftJob?.cancel()
        draftJob = viewModelScope.launch {
            delay(DRAFT_DEBOUNCE_MS)
            persistDraft()
        }
    }

    private fun persistDraftNow() {
        draftJob?.cancel()
        draftJob = null
        persistDraft()
    }

    private fun persistDraft() {
        val state = _state.value
        draftStore.save(
            PlaygroundDraft(
                title = state.title,
                script = state.script,
                dataFiles = state.dataFiles,
                options = state.options,
                openScriptId = state.openScriptId,
                cursor = state.selectionStart,
                baselineTitle = state.baselineTitle,
                baselineScript = state.baselineScript,
                baselineDataFiles = state.baselineDataFiles,
            ),
        )
    }

    private fun emit(message: String) {
        messageChannel.trySend(message)
    }

    private companion object {
        const val DEFAULT_EXAMPLE_ID = "damped-oscillation"
        const val MAX_HISTORY = 20
        const val DRAFT_DEBOUNCE_MS = 250L
        const val ZOOM_STEP = 1.25
    }
}
