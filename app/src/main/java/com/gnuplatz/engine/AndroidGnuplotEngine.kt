package com.gnuplatz.engine

import android.content.Context
import android.system.Os
import android.system.OsConstants
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Runs the real, hardened gnuplot 6.0.5 executable that ships inside the APK
 * as jniLibs/<abi>/libgnuplot.so.
 *
 * Security model:
 *  - The executable is taken only from applicationInfo.nativeLibraryDir and is
 *    refused if that path resolves into writable app data or external storage.
 *  - Each run gets a fresh private directory under cacheDir. The native
 *    constructor enters it, installs rlimits + seccomp and confines all file
 *    I/O to that directory before gnuplot's main() executes.
 *  - The parent enforces wall time, console-output size, SVG size and parses
 *    failures into readable errors. Every run directory is deleted afterwards.
 */
class AndroidGnuplotEngine(context: Context) : GnuplotEngine {
    private val appContext = context.applicationContext

    private data class ScriptBundle(val source: String, val preambleLines: Int)

    override suspend fun run(request: GnuplotRequest): PlotResult = withContext(Dispatchers.IO) {
        validateRequest(request)?.let { return@withContext PlotResult.Failure(it) }
        val navigation = request.navigation
        val sourceScript = if (navigation != null) {
            PlotScriptRewriter.withNavigation(request.script, navigation, request.darkTheme)
                ?: return@withContext PlotResult.Failure(
                    EngineError(
                        kind = EngineErrorKind.INVALID_INPUT,
                        summary = "Zoom and pan are unavailable for this script.",
                        detail = "Interactive re-ranging needs a single plot or splot command without multiplot or replot.",
                    ),
                )
        } else {
            request.script
        }
        // The user script was already checked; the navigation copy adds range
        // overrides, so it must stay within the same limit before launch.
        if (navigation != null &&
            sourceScript.toByteArray(Charsets.UTF_8).size > request.limits.maxScriptBytes
        ) {
            return@withContext PlotResult.Failure(
                EngineError(
                    kind = EngineErrorKind.INVALID_INPUT,
                    summary = "The script is larger than ${request.limits.maxScriptBytes / 1024} KiB.",
                    detail = "Adding the zoom/pan ranges would exceed the script size limit.",
                ),
            )
        }
        val executable = resolveExecutable()
            ?: return@withContext PlotResult.Failure(
                EngineError(
                    kind = EngineErrorKind.UNAVAILABLE,
                    summary = "The on-device gnuplot engine is not available in this build.",
                    detail = "Expected an executable at applicationInfo.nativeLibraryDir/libgnuplot.so.",
                ),
            )

        val runsRoot = File(appContext.cacheDir, "gnuplot-runs")
        if (!runsRoot.exists() && !runsRoot.mkdirs()) {
            return@withContext PlotResult.Failure(
                EngineError(
                    kind = EngineErrorKind.INTERNAL,
                    summary = "Could not create a private run directory.",
                    detail = runsRoot.absolutePath,
                ),
            )
        }
        val runDir = File(runsRoot, "run-" + UUID.randomUUID().toString())
        if (!runDir.mkdirs()) {
            return@withContext PlotResult.Failure(
                EngineError(
                    kind = EngineErrorKind.INTERNAL,
                    summary = "Could not create a private run directory.",
                    detail = runDir.absolutePath,
                ),
            )
        }

        try {
            runInDirectory(executable, runDir, request, sourceScript, runsRoot)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (t: Throwable) {
            PlotResult.Failure(
                EngineError(
                    kind = EngineErrorKind.INTERNAL,
                    summary = "The gnuplot engine failed unexpectedly.",
                    detail = t.message ?: t.javaClass.simpleName,
                ),
            )
        } finally {
            runDir.deleteRecursively()
        }
    }

    private fun validateRequest(request: GnuplotRequest): EngineError? {
        if (request.script.isEmpty() || request.script.isBlank()) {
            return EngineError(
                EngineErrorKind.INVALID_INPUT,
                "The script is empty. Write a gnuplot command such as: plot sin(x)",
                "",
            )
        }
        if (request.script.contains('\u0000')) {
            return EngineError(EngineErrorKind.INVALID_INPUT, "The script contains a NUL character.", "")
        }
        val scriptBytes = request.script.toByteArray(Charsets.UTF_8).size
        if (scriptBytes > request.limits.maxScriptBytes) {
            return EngineError(
                EngineErrorKind.INVALID_INPUT,
                "The script is larger than ${request.limits.maxScriptBytes / 1024} KiB.",
                "",
            )
        }
        var totalData = 0L
        for ((name, bytes) in request.dataFiles) {
            if (!DATA_FILE_NAME.matches(name) || name.contains("..") ||
                name.equals("out.svg", ignoreCase = true) || name.equals("script.gp", ignoreCase = true)
            ) {
                return EngineError(
                    EngineErrorKind.INVALID_INPUT,
                    "Invalid data file name: \"$name\". Use letters, digits, '.', '_' or '-' (max 64 chars).",
                    "",
                )
            }
            totalData += bytes.size
        }
        if (totalData > request.limits.maxDataBytes) {
            return EngineError(
                EngineErrorKind.INVALID_INPUT,
                "Data files exceed the ${request.limits.maxDataBytes / 1024} KiB input limit.",
                "",
            )
        }
        return null
    }

    /**
     * Returns the packaged executable only if it lives in Android's native
     * library directory and not in writable app data, cache or external storage.
     */
    private fun resolveExecutable(): File? {
        val nativeDir = File(appContext.applicationInfo.nativeLibraryDir)
        val candidate = File(nativeDir, "libgnuplot.so")
        return try {
            val canonicalNative = nativeDir.canonicalFile
            val canonical = candidate.canonicalFile
            if (!canonical.isFile || !canonical.canExecute()) return null
            if (canonical.parentFile != canonicalNative) return null
            val path = canonical.path
            val writableRoots = listOfNotNull(
                appContext.dataDir,
                appContext.cacheDir,
                appContext.codeCacheDir,
                appContext.noBackupFilesDir,
                appContext.getExternalFilesDir(null),
                appContext.externalCacheDir,
            ).mapNotNull { runCatching { it.canonicalPath }.getOrNull() }
            if (writableRoots.any { path == it || path.startsWith(it + File.separator) }) return null
            if (path.startsWith("/data/local/tmp") || path.startsWith("/sdcard") ||
                path.startsWith("/storage/") || path.startsWith("/mnt/sdcard")
            ) return null
            canonical
        } catch (_: IOException) {
            null
        }
    }

    private fun runInDirectory(
        executable: File,
        runDir: File,
        request: GnuplotRequest,
        sourceScript: String,
        runsRoot: File,
    ): PlotResult {
        val limits = request.limits
        val canonicalRun = runDir.canonicalFile
        val canonicalRunsRoot = runsRoot.canonicalFile
        require(canonicalRun.parentFile == canonicalRunsRoot) { "run directory escaped its root" }

        val bundle = buildScript(sourceScript, limits, request.darkTheme)
        File(canonicalRun, SCRIPT_NAME).writeText(bundle.source, Charsets.UTF_8)
        for ((name, bytes) in request.dataFiles) {
            File(canonicalRun, name).writeBytes(bytes)
        }

        val outFile = File(canonicalRun, OUTPUT_NAME)
        val command = listOf(executable.path, "-d", SCRIPT_NAME)
        val processBuilder = ProcessBuilder(command).directory(canonicalRun).redirectErrorStream(true)
        val environment = processBuilder.environment()
        environment.clear()
        environment["HOME"] = canonicalRun.path
        environment["TMPDIR"] = canonicalRun.path
        environment["LANG"] = "C.UTF-8"
        environment["LC_ALL"] = "C.UTF-8"
        environment["PATH"] = ""
        environment["GNUPLATZ_SANDBOX_DIR"] = canonicalRun.path
        environment["GNUPLATZ_CPU_SECONDS"] = limits.cpuSeconds.toString()
        environment["GNUPLATZ_MEMORY_BYTES"] = limits.memoryBytes.toString()
        environment["GNUPLATZ_OUTPUT_BYTES"] = limits.maxOutputBytes.toString()
        environment["GNUPLATZ_STACK_BYTES"] = limits.stackBytes.toString()
        environment["GNUPLATZ_NOFILE"] = "32"

        val startedAt = System.nanoTime()
        val process = try {
            processBuilder.start()
        } catch (e: IOException) {
            return PlotResult.Failure(
                EngineError(
                    kind = EngineErrorKind.UNAVAILABLE,
                    summary = "Android refused to start the packaged gnuplot executable.",
                    detail = e.message ?: "start failed",
                ),
            )
        }

        // gnuplot reads its script from script.gp, never from stdin.
        runCatching { process.outputStream.close() }

        val log = ByteArrayOutputStream()
        val logLimitHit = AtomicBoolean(false)
        val reader = Thread({
            val buffer = ByteArray(4096)
            try {
                process.inputStream.use { input ->
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        synchronized(log) {
                            val remaining = limits.maxLogBytes - log.size()
                            if (remaining > 0) log.write(buffer, 0, minOf(n, remaining))
                            if (n > remaining && logLimitHit.compareAndSet(false, true)) {
                                process.destroyForcibly()
                            }
                        }
                    }
                }
            } catch (_: IOException) {
                // Stream closes when the child is killed; the exit/log state is handled below.
            }
        }, "gnuplot-log-reader")
        reader.isDaemon = true
        reader.start()

        var timedOut = false
        try {
            val finished = process.waitFor(limits.timeoutMs, TimeUnit.MILLISECONDS)
            timedOut = !finished
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            timedOut = true
        }
        if (timedOut || logLimitHit.get()) {
            process.destroyForcibly()
            runCatching { process.waitFor(1_000L, TimeUnit.MILLISECONDS) }
        }
        reader.join(2_000L)

        val logText = synchronized(log) { log.toString(Charsets.UTF_8.name()) }
        val cleanLog = EngineMetadata.strip(logText)
        val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L
        val exitCode = when {
            process.isAlive -> -1
            else -> runCatching { process.exitValue() }.getOrDefault(-1)
        }

        if (timedOut) {
            return PlotResult.Failure(EngineErrorMapper.timeout(limits.timeoutMs, cleanLog))
        }
        if (logLimitHit.get()) {
            return PlotResult.Failure(EngineErrorMapper.logLimit(limits.maxLogBytes, cleanLog))
        }

        val outputSize = if (outFile.isFile) outFile.length() else -1L
        if (outputSize >= limits.maxOutputBytes.toLong()) {
            return PlotResult.Failure(EngineErrorMapper.outputTooLarge(limits.maxOutputBytes, cleanLog))
        }
        if (exitCode != 0) {
            val error = EngineErrorMapper.mapProcessFailure(cleanLog, exitCode, bundle.preambleLines)
            return PlotResult.Failure(error)
        }
        // Fail closed: gnuplot can exit 0 after a refused shell escape, pipe
        // request or blocked file operation. Any sandbox notice in the log
        // makes the whole run a sandbox failure, even if a graph was written.
        EngineErrorMapper.sandboxSummary(cleanLog)?.let { summary ->
            return PlotResult.Failure(
                EngineError(
                    kind = EngineErrorKind.SANDBOX,
                    summary = summary,
                    detail = EngineErrorMapper.clean(cleanLog),
                    exitCode = exitCode,
                ),
            )
        }
        if (!outFile.isFile || outFile.length() == 0L) {
            return PlotResult.Failure(EngineErrorMapper.noOutput(exitCode, cleanLog))
        }

        val svg = outFile.readBytes().toString(Charsets.UTF_8)
        if (!svg.contains("<svg") || !svg.contains("</svg>")) {
            return PlotResult.Failure(EngineErrorMapper.invalidSvg(exitCode, cleanLog))
        }
        val warnings = EngineErrorMapper.extractWarnings(cleanLog)
        val metadata = EngineMetadata.parse(logText)
        return PlotResult.Success(
            svg = svg,
            elapsedMs = elapsedMs,
            warnings = warnings,
            metadata = metadata,
        )
    }

    private fun buildScript(userScript: String, limits: EngineLimits, darkTheme: Boolean): ScriptBundle {
        val background = if (darkTheme) "#0b1220" else "#ffffff"
        val series = if (darkTheme) {
            listOf("#2dd4bf", "#fbbf24", "#f472b6", "#60a5fa", "#a3e635", "#c084fc", "#f87171", "#22d3ee")
        } else {
            listOf("#0d9488", "#d97706", "#db2777", "#2563eb", "#65a30d", "#9333ea", "#dc2626", "#0891b2")
        }
        val scriptUsesGrid = PlotScriptRewriter.scriptUsesGrid(userScript)
        val preamble = buildList {
            add("# GNUPLATZ managed preamble")
            add("set encoding utf8")
            add(
                "set terminal svg size ${limits.graphWidth},${limits.graphHeight} enhanced font 'sans,11' " +
                    "rounded background rgb '$background'",
            )
            add("set output 'out.svg'")
            // Consistent teal/orange/pink series palette that reads well on both themes.
            series.forEachIndexed { index, color ->
                add("set linetype ${index + 1} lc rgb '$color' lw 2")
            }
            if (scriptUsesGrid) {
                add(if (darkTheme) "set grid lc rgb '#334155'" else "set grid lc rgb '#cbd5e1'")
            }
            if (darkTheme) {
                add("set border lc rgb '#94a3b8'")
                add("set tics textcolor rgb '#cbd5e1'")
                add("set key textcolor rgb '#e2e8f0'")
                add("set title textcolor rgb '#f8fafc'")
                add("set xlabel textcolor rgb '#e2e8f0'")
                add("set ylabel textcolor rgb '#e2e8f0'")
                add("set y2label textcolor rgb '#e2e8f0'")
                add("set zlabel textcolor rgb '#e2e8f0'")
            }
        }
        val viewFormat = List(22) { "%.17g" }.joinToString("|")
        val viewArgs = listOf(
            "GPVAL_PLOT",
            "GPVAL_SPLOT",
            "GPVAL_VIEW_MAP",
            "GPVAL_X_MIN",
            "GPVAL_X_MAX",
            "GPVAL_Y_MIN",
            "GPVAL_Y_MAX",
            "GPVAL_Z_MIN",
            "GPVAL_Z_MAX",
            "GPVAL_TERM_XMIN",
            "GPVAL_TERM_XMAX",
            "GPVAL_TERM_YMIN",
            "GPVAL_TERM_YMAX",
            "GPVAL_TERM_XSIZE * 1.0 / GPVAL_TERM_SCALE",
            "GPVAL_TERM_YSIZE * 1.0 / GPVAL_TERM_SCALE",
            "GPVAL_VIEW_ROT_X",
            "GPVAL_VIEW_ROT_Z",
            "GPVAL_VIEW_SCALE",
            "GPVAL_VIEW_ZSCALE",
            "GPVAL_X_LOG",
            "GPVAL_Y_LOG",
            "GPVAL_Z_LOG",
        ).joinToString(", ")
        val builder = StringBuilder()
        preamble.forEach { builder.append(it).append('\n') }
        builder.append(userScript)
        if (!userScript.endsWith('\n')) builder.append('\n')
        builder.append("# GNUPLATZ managed epilogue\n")
        builder.append("print \"${EngineMetadata.BLOCK_BEGIN}\"\n")
        builder.append(
            "if (exists(\"GPVAL_PLOT\") && exists(\"GPVAL_X_MIN\") && exists(\"GPVAL_TERM_XMIN\")) " +
                "print sprintf(\"${EngineMetadata.VIEW_PREFIX}$viewFormat\", $viewArgs)\n",
        )
        builder.append("show logscale\n")
        builder.append("print \"${EngineMetadata.BLOCK_END}\"\n")
        builder.append("set output\n")
        return ScriptBundle(builder.toString(), preamble.size)
    }

    private companion object {
        const val SCRIPT_NAME = "script.gp"
        const val OUTPUT_NAME = "out.svg"
        val DATA_FILE_NAME = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$")
    }
}
