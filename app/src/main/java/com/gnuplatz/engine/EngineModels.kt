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
)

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
    ) : PlotResult

    data class Failure(val error: EngineError) : PlotResult
}

interface GnuplotEngine {
    suspend fun run(request: GnuplotRequest): PlotResult
}
