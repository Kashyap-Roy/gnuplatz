package com.gnuplatz.engine

import java.util.Locale

/**
 * Pure translation of gnuplot/sandbox output into readable, typed errors.
 * Kept free of Android classes so it can be unit-tested on the JVM.
 */
object EngineErrorMapper {
    private val lineMessage = Regex("""line\s+(\d+):\s*(.+)""")
    private val warningRegex = Regex("""(?:^|:\s*)warning:\s*(.+)$""", RegexOption.IGNORE_CASE)

    fun mapProcessFailure(
        log: String,
        exitCode: Int,
        preambleLines: Int,
    ): EngineError {
        val cleaned = clean(log)
        val lower = cleaned.lowercase(Locale.ROOT)

        sandboxSummary(lower)?.let { summary ->
            return EngineError(EngineErrorKind.SANDBOX, summary, cleaned, line = null, exitCode = exitCode)
        }
        if (lower.contains("file size limit exceeded") || lower.contains("file too large")) {
            return EngineError(
                EngineErrorKind.OUTPUT_TOO_LARGE,
                "The graph exceeded the maximum SVG output size.",
                cleaned,
                exitCode = exitCode,
            )
        }
        if (lower.contains("out of memory") || lower.contains("memory exhausted") ||
            lower.contains("cannot allocate memory") || lower.contains("bad_alloc") ||
            lower.contains("std::bad_alloc")
        ) {
            return EngineError(
                EngineErrorKind.MEMORY,
                "The script exceeded the memory limit. Reduce sample counts, data size or the number of plots.",
                cleaned,
                exitCode = exitCode,
            )
        }
        if (isMemoryOrResourceText(lower)) {
            // Defensive: this also matches messages like "Memory allocation failed".
            return EngineError(
                EngineErrorKind.MEMORY,
                "The script exceeded the memory limit.",
                cleaned,
                exitCode = exitCode,
            )
        }

        val reported = parseLineAndMessage(cleaned, preambleLines)
        val message = reported.second.ifBlank { firstMeaningfulLine(cleaned) }
        val dataLike = message.lowercase(Locale.ROOT).let {
            it.contains("cannot open") || it.contains("cannot find or open file") ||
                it.contains("no data in plot") || it.contains("no valid points") ||
                it.contains("data file") || it.contains("bad data") ||
                it.contains("x range") && it.contains("empty")
        }
        val kind = if (dataLike) EngineErrorKind.DATA else EngineErrorKind.SCRIPT
        val summary = message.ifBlank { "gnuplot could not run this script." }
        return EngineError(kind, summary, cleaned, line = reported.first, exitCode = exitCode)
    }

    fun timeout(timeoutMs: Long, log: String): EngineError = EngineError(
        kind = EngineErrorKind.TIMEOUT,
        summary = "Time limit exceeded (${String.format(Locale.US, "%.1f", timeoutMs / 1000.0)} s). " +
            "Check for endless loops or very high sample counts.",
        detail = clean(log),
    )

    fun outputTooLarge(maxBytes: Int, log: String = ""): EngineError = EngineError(
        kind = EngineErrorKind.OUTPUT_TOO_LARGE,
        summary = "The graph exceeded the ${maxBytes / 1024} KiB SVG output limit. Reduce sample counts or plotted elements.",
        detail = clean(log),
    )

    fun logLimit(maxBytes: Int, log: String = ""): EngineError = EngineError(
        kind = EngineErrorKind.LOG_LIMIT,
        summary = "The script produced more than ${maxBytes / 1024} KiB of console text and was stopped.",
        detail = clean(log),
    )

    fun noOutput(exitCode: Int, log: String): EngineError {
        sandboxSummary(log)?.let { summary ->
            return EngineError(EngineErrorKind.SANDBOX, summary, clean(log), exitCode = exitCode)
        }
        val lower = log.lowercase(Locale.ROOT)
        if (lower.contains("unknown or ambiguous terminal type") || lower.contains("plotting with 'unknown' terminal")) {
            return EngineError(
                kind = EngineErrorKind.SCRIPT,
                summary = "Only the SVG terminal is available in GNUPLATZ. Remove any 'set terminal' command from the script.",
                detail = clean(log),
                exitCode = exitCode,
            )
        }
        return EngineError(
            kind = EngineErrorKind.SCRIPT,
            summary = "The script finished without producing an SVG graph. Add a plot command and do not close or reset the managed output.",
            detail = clean(log),
            exitCode = exitCode,
        )
    }

    /**
     * Warning lines from gnuplot and sandbox notices, without their file/line
     * prefixes, for display next to a successful graph.
     */
    fun extractWarnings(log: String): List<String> {
        val result = mutableListOf<String>()
        for (raw in clean(log).lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("WARNING: Plotting with")) continue
            val warning = warningRegex.find(line)?.groupValues?.get(1)?.trim()
            if (!warning.isNullOrEmpty()) {
                result += warning
            } else if (line.startsWith("GNUPLATZ sandbox:")) {
                result += line.removePrefix("GNUPLATZ sandbox:").trim()
            }
        }
        return result
    }

    fun invalidSvg(exitCode: Int, log: String): EngineError = EngineError(
        kind = EngineErrorKind.SCRIPT,
        summary = "The script did not leave a valid SVG graph. Terminal changes and premature output commands can cause this.",
        detail = clean(log),
        exitCode = exitCode,
    )

    private fun isMemoryOrResourceText(lower: String): Boolean =
        lower.contains("memory allocation failed") || lower.contains("memory limit")

    /** Returns a friendly explanation when gnuplot was stopped by the sandbox. */
    fun sandboxSummary(log: String): String? {
        val lower = log.lowercase(Locale.ROOT)
        if (lower.contains("system() requires support for pipes")) {
            return "Shell commands and pipes are disabled in GNUPLATZ."
        }
        val at = lower.indexOf("gnuplatz sandbox:")
        if (at >= 0) {
            val line = lower.substring(at).lineSequence().firstOrNull().orEmpty()
            return when {
                line.contains("shell access is disabled") -> "Shell access is disabled in GNUPLATZ."
                line.contains("shell pipes are disabled") || line.contains("pipe input is disabled") ->
                    "Shell command pipes are disabled in GNUPLATZ."
                line.contains("write is restricted") ->
                    "File writes are restricted to the managed SVG output."
                line.contains("read outside the run directory") ->
                    "Files outside this run's private workspace cannot be read."
                line.contains("run directory") || line.contains("no_new_privs") || line.contains("seccomp") ->
                    "The hardened gnuplot sandbox could not start safely."
                else -> "Blocked by the GNUPLATZ sandbox."
            }
        }
        if (lower.contains("shell access is disabled") || lower.contains("shell pipes are disabled")) {
            return "Shell access is disabled in GNUPLATZ."
        }
        return null
    }

    private fun parseLineAndMessage(cleaned: String, preambleLines: Int): Pair<Int?, String> {
        val lines = cleaned.lines()
        var lastLine: Int? = null
        var lastMessage = ""
        var openLine: Int? = null
        var openMessage = ""
        for (line in lines) {
            val match = lineMessage.find(line.trim()) ?: continue
            val number = match.groupValues[1].toIntOrNull() ?: continue
            if (number <= 0) continue
            val message = cleanupMessage(match.groupValues[2])
            if (openLine == null && message.contains("cannot find or open file", ignoreCase = true)) {
                openLine = number
                openMessage = message
            }
            lastLine = number
            lastMessage = message
        }
        var rawLine = openLine ?: lastLine
        val message = if (openLine != null) openMessage else lastMessage
        var adjusted = rawLine
        if (adjusted != null && adjusted > preambleLines) {
            adjusted -= preambleLines
        } else if (adjusted != null && adjusted <= preambleLines) {
            // An error attributed to the managed preamble is an engine-level problem,
            // not a line the learner can edit.
            adjusted = null
        }
        rawLine = adjusted
        return rawLine to message
    }

    private fun cleanupMessage(message: String): String =
        message.trim()
            .removePrefix("warning: ")
            .replace("\t", " ")
            .trim()

    private fun firstMeaningfulLine(cleaned: String): String {
        val preferred = cleaned.lines().firstOrNull {
            val t = it.trim()
            t.isNotEmpty() && !t.startsWith("^") && !t.startsWith("GNUPLATZ sandbox:") &&
                !t.startsWith("WARNING: Plotting with") && !t.startsWith("No output will be generated") &&
                !t.startsWith("Available terminal types:") && !t.startsWith("gnuplot> ")
        }?.trim()
        return preferred ?: cleaned.lineSequence().firstOrNull()?.trim().orEmpty()
    }

    /** Normalizes line endings, strips trailing whitespace and drops prompts. */
    fun clean(log: String): String {
        val normalized = log.replace("\r\n", "\n").replace('\r', '\n')
        return normalized.lines()
            .map { it.trimEnd() }
            .filterNot { line ->
                val t = line.trim()
                t.startsWith("gnuplot> ") && t.contains("Terminal type set to")
            }
            .joinToString("\n")
            .trim()
    }
}
