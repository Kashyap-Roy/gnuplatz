package com.gnuplatz.engine

/**
 * Resource limits for one gnuplot process. Values are clamped again in the
 * native sandbox constructor, so a bad value can never remove a limit.
 */
data class EngineLimits(
    val timeoutMs: Long = 5_000L,
    val memoryBytes: Long = 256L * 1024L * 1024L,
    val maxOutputBytes: Int = 4 * 1024 * 1024,
    val maxLogBytes: Int = 32 * 1024,
    val maxScriptBytes: Int = 256 * 1024,
    val maxDataBytes: Int = 2 * 1024 * 1024,
    val stackBytes: Long = 8L * 1024L * 1024L,
    val graphWidth: Int = 800,
    val graphHeight: Int = 600,
) {
    init {
        require(timeoutMs in 250L..55_000L) { "timeoutMs must be between 250 and 55000" }
        require(memoryBytes in (32L * 1024L * 1024L)..(2L * 1024L * 1024L * 1024L)) {
            "memoryBytes must be between 32 MiB and 2 GiB"
        }
        require(maxOutputBytes in 65_536..(32 * 1024 * 1024)) {
            "maxOutputBytes must be between 64 KiB and 32 MiB"
        }
        require(maxLogBytes in 1_024..(1024 * 1024)) { "maxLogBytes must be between 1 KiB and 1 MiB" }
        require(maxScriptBytes in 1_024..(1024 * 1024)) { "maxScriptBytes must be between 1 KiB and 1 MiB" }
        require(maxDataBytes in 1_024..(16 * 1024 * 1024)) { "maxDataBytes must be between 1 KiB and 16 MiB" }
        require(stackBytes in (1L * 1024L * 1024L)..(64L * 1024L * 1024L)) {
            "stackBytes must be between 1 MiB and 64 MiB"
        }
        require(graphWidth in 200..2_400) { "graphWidth must be between 200 and 2400" }
        require(graphHeight in 150..2_400) { "graphHeight must be between 150 and 2400" }
    }

    /** Hard CPU limit used by RLIMIT_CPU; the wall-clock timeout is enforced separately. */
    val cpuSeconds: Int
        get() = ((timeoutMs + 999L) / 1000L).toInt().coerceIn(1, 59) + 1
}

data class GnuplotRequest(
    val script: String,
    /** Relative data files made available read-only inside the run directory. */
    val dataFiles: Map<String, ByteArray> = emptyMap(),
    val limits: EngineLimits = EngineLimits(),
    /**
     * When set, the engine re-renders the script with these explicit axis
     * ranges (and 3D view angles) injected immediately before the plot
     * command. The user's script itself is not modified.
     */
    val navigation: PlotNavigation? = null,
    /** Render gnuplot's SVG with the dark navy graph theme. */
    val darkTheme: Boolean = false,
)

data class PlotNavigation(
    val viewport: PlotViewport,
    val is3D: Boolean,
    val viewMap: Boolean,
    /** Force the grid on/off for this re-render; null keeps the script's own setting. */
    val gridOverride: Boolean? = null,
)

/** The coordinate window of one rendered plot, in data and SVG units. */
data class PlotViewport(
    val xMin: Double,
    val xMax: Double,
    val yMin: Double,
    val yMax: Double,
    val zMin: Double? = null,
    val zMax: Double? = null,
    val rotX: Double = 60.0,
    val rotZ: Double = 30.0,
    val viewScale: Double = 1.0,
    val viewZScale: Double = 1.0,
    val xLogBase: Double? = null,
    val yLogBase: Double? = null,
    val zLogBase: Double? = null,
) {
    val xSpan: Double get() = xMax - xMin
    val ySpan: Double get() = yMax - yMin
    val zSpan: Double? get() = if (zMin != null && zMax != null) zMax - zMin else null
}

/**
 * Axes and geometry captured from gnuplot's GPVAL_* variables after a run.
 * The plot box is expressed in SVG/document pixels so gestures can be mapped
 * back to the data coordinates gnuplot actually drew.
 */
data class PlotMetadata(
    val is3D: Boolean,
    val viewMap: Boolean,
    val viewport: PlotViewport,
    val plotLeft: Float,
    val plotRight: Float,
    val plotTop: Float,
    val plotBottom: Float,
    val documentWidth: Float,
    val documentHeight: Float,
) {
    val plotWidth: Float get() = plotRight - plotLeft
    val plotHeight: Float get() = plotBottom - plotTop

    fun withViewport(viewport: PlotViewport): PlotMetadata = copy(viewport = viewport)
}

enum class EngineErrorKind {
    INVALID_INPUT,
    SANDBOX,
    SCRIPT,
    DATA,
    TIMEOUT,
    OUTPUT_TOO_LARGE,
    MEMORY,
    LOG_LIMIT,
    UNAVAILABLE,
    INTERNAL,
}

data class EngineError(
    val kind: EngineErrorKind,
    /** Short, user-facing explanation. */
    val summary: String,
    /** Cleaned gnuplot/sandbox output for the expandable details view. */
    val detail: String,
    /** 1-based line in the user's script, or null when unavailable. */
    val line: Int? = null,
    val exitCode: Int? = null,
)

sealed interface PlotResult {
    data class Success(
        val svg: String,
        val elapsedMs: Long,
        val warnings: List<String> = emptyList(),
        val metadata: PlotMetadata? = null,
    ) : PlotResult

    data class Failure(val error: EngineError) : PlotResult
}

interface GnuplotEngine {
    suspend fun run(request: GnuplotRequest): PlotResult
}
