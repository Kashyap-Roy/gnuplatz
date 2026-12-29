package com.gnuplatz.data

import android.content.Context
import com.gnuplatz.engine.EngineLimits

/** Canvas presets exposed in the playground's graph options dialog. */
enum class CanvasPreset(val label: String, val width: Int, val height: Int) {
    STANDARD("Standard · 800 × 600", 800, 600),
    WIDE("Wide · 1200 × 675", 1200, 675),
    SQUARE("Square · 800 × 800", 800, 800),
    TALL("Tall · 720 × 960", 720, 960),
    ;

    companion object {
        fun fromName(name: String?): CanvasPreset =
            entries.firstOrNull { it.name == name } ?: TALL
    }
}

/** Per-script run settings chosen in the playground. */
data class RunOptions(
    // Portrait-friendly default: the Graph tab is a tall phone canvas, so a
    // 3:4 graph fills it instead of leaving wide letterbox bands.
    val canvas: CanvasPreset = CanvasPreset.TALL,
    val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
) {
    init {
        require(timeoutMs in TIMEOUT_CHOICES) { "Unsupported playground time limit: $timeoutMs" }
    }

    fun toLimits(base: EngineLimits = EngineLimits()): EngineLimits = base.copy(
        graphWidth = canvas.width,
        graphHeight = canvas.height,
        timeoutMs = timeoutMs,
    )

    companion object {
        const val DEFAULT_TIMEOUT_MS = 5_000L
        val TIMEOUT_CHOICES = listOf(3_000L, 5_000L, 10_000L)

        fun timeoutLabel(ms: Long): String = "${ms / 1000} s"

        fun fromStored(canvasName: String?, timeoutMs: Long): RunOptions {
            val safeTimeout = timeoutMs.takeIf { it in TIMEOUT_CHOICES } ?: DEFAULT_TIMEOUT_MS
            return RunOptions(CanvasPreset.fromName(canvasName), safeTimeout)
        }
    }
}

/**
 * Everything needed to restore the working draft after the process is killed.
 * Baseline fields describe the last loaded/saved state and are used to warn
 * before replacing a draft that has changes not saved in the library.
 */
data class PlaygroundDraft(
    val title: String,
    val script: String,
    val dataFiles: List<DataFile>,
    val options: RunOptions,
    val openScriptId: Long?,
    val cursor: Int,
    val baselineTitle: String,
    val baselineScript: String,
    val baselineDataFiles: List<DataFile>,
)

class PlaygroundDraftStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): PlaygroundDraft? {
        if (!prefs.contains(KEY_TITLE) || !prefs.contains(KEY_SCRIPT)) return null
        val title = prefs.getString(KEY_TITLE, null) ?: return null
        val script = prefs.getString(KEY_SCRIPT, "") ?: ""
        val dataFiles = DataFilesCodec.decode(prefs.getString(KEY_DATA_FILES, "[]"))
        val openScriptId = prefs.getLong(KEY_OPEN_SCRIPT_ID, 0L).takeIf { it > 0L }
        val cursor = prefs.getInt(KEY_CURSOR, 0).coerceIn(0, script.length)
        val options = RunOptions.fromStored(
            canvasName = prefs.getString(KEY_CANVAS, null),
            timeoutMs = prefs.getLong(KEY_TIMEOUT_MS, RunOptions.DEFAULT_TIMEOUT_MS),
        )
        return PlaygroundDraft(
            title = title,
            script = script,
            dataFiles = dataFiles,
            options = options,
            openScriptId = openScriptId,
            cursor = cursor,
            baselineTitle = prefs.getString(KEY_BASE_TITLE, null) ?: title,
            baselineScript = prefs.getString(KEY_BASE_SCRIPT, null) ?: script,
            baselineDataFiles = DataFilesCodec.decode(prefs.getString(KEY_BASE_DATA_FILES, "[]")),
        )
    }

    fun save(draft: PlaygroundDraft) {
        prefs.edit()
            .putString(KEY_TITLE, draft.title)
            .putString(KEY_SCRIPT, draft.script)
            .putString(KEY_DATA_FILES, DataFilesCodec.encode(draft.dataFiles))
            .putString(KEY_CANVAS, draft.options.canvas.name)
            .putLong(KEY_TIMEOUT_MS, draft.options.timeoutMs)
            .putLong(KEY_OPEN_SCRIPT_ID, draft.openScriptId ?: 0L)
            .putInt(KEY_CURSOR, draft.cursor)
            .putString(KEY_BASE_TITLE, draft.baselineTitle)
            .putString(KEY_BASE_SCRIPT, draft.baselineScript)
            .putString(KEY_BASE_DATA_FILES, DataFilesCodec.encode(draft.baselineDataFiles))
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val PREFS_NAME = "gnuplatz_playground_draft"
        const val KEY_TITLE = "title"
        const val KEY_SCRIPT = "script"
        const val KEY_DATA_FILES = "data_files"
        const val KEY_CANVAS = "canvas"
        const val KEY_TIMEOUT_MS = "timeout_ms"
        const val KEY_OPEN_SCRIPT_ID = "open_script_id"
        const val KEY_CURSOR = "cursor"
        const val KEY_BASE_TITLE = "baseline_title"
        const val KEY_BASE_SCRIPT = "baseline_script"
        const val KEY_BASE_DATA_FILES = "baseline_data_files"
    }
}

object ScriptTitleRules {
    const val MAX_LENGTH = 80

    /** Returns a user-facing error, or null when [title] is acceptable. */
    fun validate(title: String): String? {
        val trimmed = title.trim()
        return when {
            trimmed.isEmpty() -> "Give the script a title."
            trimmed.length > MAX_LENGTH -> "Use $MAX_LENGTH characters or fewer."
            trimmed.contains('\n') || trimmed.contains('\r') -> "The title must be a single line."
            else -> null
        }
    }

    fun normalize(title: String): String = title.trim()
}
