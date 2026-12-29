package com.gnuplatz.engine

import android.content.Context
import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gnuplatz.content.BuiltInExamples
import com.gnuplatz.svg.SvgRasterizer
import com.gnuplatz.ui.playground.GraphNavigator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Runs the real cross-compiled gnuplot 6.0.5 executable inside the Android
 * emulator/device and checks its output and sandbox behaviour.
 *
 * Run with:  ./gradlew connectedDebugAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class EngineInstrumentedTest {
    private lateinit var context: Context
    private lateinit var engine: AndroidGnuplotEngine

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        // Drop stale directories left by manual probes so each test starts clean;
        // checkNoRunDirectoriesLeak still verifies this test's own cleanup.
        File(context.cacheDir, "gnuplot-runs").deleteRecursively()
        engine = AndroidGnuplotEngine(context)
    }

    @After
    fun checkNoRunDirectoriesLeak() {
        val runsRoot = File(context.cacheDir, "gnuplot-runs")
        val leftovers = runsRoot.listFiles()?.map { it.name }.orEmpty()
        assertEquals("Run directories must be removed after every run", emptyList<String>(), leftovers)
    }

    private fun runScript(
        script: String,
        limits: EngineLimits = EngineLimits(),
        dataFiles: Map<String, ByteArray> = emptyMap(),
        darkTheme: Boolean = false,
    ): PlotResult = runBlocking {
        engine.run(GnuplotRequest(script, dataFiles, limits, darkTheme = darkTheme))
    }

    private fun PlotResult.success(): PlotResult.Success = when (this) {
        is PlotResult.Success -> this
        is PlotResult.Failure -> throw AssertionError("Expected success, got ${error.kind}: ${error.summary}\n${error.detail}")
    }

    private fun PlotResult.failure(): EngineError = when (this) {
        is PlotResult.Failure -> error
        is PlotResult.Success -> throw AssertionError("Expected failure, but gnuplot produced ${svg.length} chars of SVG")
    }

    private fun exampleFiles(id: String): Map<String, ByteArray> {
        val example = BuiltInExamples.find(id) ?: throw AssertionError("Missing built-in example $id")
        return example.dataFiles.associate { it.name to it.content.toByteArray(Charsets.UTF_8) }
    }

    private fun runNavigated(
        script: String,
        viewport: PlotViewport,
        is3D: Boolean,
        viewMap: Boolean = false,
        dataFiles: Map<String, ByteArray> = emptyMap(),
    ): PlotResult = runBlocking {
        engine.run(
            GnuplotRequest(
                script = script,
                dataFiles = dataFiles,
                navigation = PlotNavigation(viewport, is3D = is3D, viewMap = viewMap),
            ),
        )
    }

    @Test
    fun engineExecutableLivesInNativeLibraryDir() {
        val nativeDir = File(context.applicationInfo.nativeLibraryDir).canonicalFile
        val exe = File(nativeDir, "libgnuplot.so")
        assertTrue("missing ${exe.path}", exe.isFile)
        assertTrue("engine is not executable", exe.canExecute())
        assertEquals("engine must sit directly in nativeLibraryDir", nativeDir, exe.parentFile)
        val dataDir = context.dataDir.canonicalPath
        assertFalse(exe.path.startsWith(dataDir + File.separator))
        assertTrue("nativeLibraryDir should be the extracted lib dir", nativeDir.name == "lib" || nativeDir.path.contains("lib"))
    }

    @Test
    fun realGnuplotProducesSvgAndPng() {
        val result = runScript(
            """
            set title "GNUPLATZ phase 1"
            set grid
            plot sin(x) with lines lw 2 title "sine", cos(x) with lines dt 2 title "cosine"
            """.trimIndent(),
        )
        val success = result.success()
        assertTrue("not gnuplot SVG", success.svg.contains("<svg"))
        assertTrue("missing closing svg tag", success.svg.contains("</svg>"))
        assertTrue("gnuplot SVG generator missing", success.svg.contains("gnuplot"))
        assertTrue("SVG is suspiciously small: ${success.svg.length}", success.svg.length > 2_000)
        assertTrue("elapsed should be positive", success.elapsedMs > 0)

        val info = SvgRasterizer.inspect(success.svg)
        assertEquals(800f, info.width, 1f)
        assertEquals(600f, info.height, 1f)

        val png = SvgRasterizer.renderPng(success.svg, targetWidthPx = 1600)
        assertTrue("PNG magic missing", png.size > 8 && png[0] == 0x89.toByte() && png[1] == 'P'.code.toByte() &&
            png[2] == 'N'.code.toByte() && png[3] == 'G'.code.toByte())
        val bitmap = BitmapFactory.decodeByteArray(png, 0, png.size)
        assertNotNull("exported PNG does not decode", bitmap)
        assertEquals(1600, bitmap.width)
        assertEquals(1200, bitmap.height)
    }

    @Test
    fun darkThemeRendersNavyBackgroundWithStyledSeriesAndGrid() {
        val result = runScript(
            """
            set title "Dark graph"
            set grid
            plot sin(x) title "sine", cos(x) title "cosine"
            """.trimIndent(),
            darkTheme = true,
        )
        val success = result.success()
        val svg = success.svg.lowercase()
        assertTrue(
            "dark navy SVG background missing",
            svg.contains("#0b1220") || svg.contains("rgb(11,18,32)") || svg.contains("rgb(11, 18, 32)"),
        )
        assertTrue(
            "dark teal series colour missing",
            Regex("""2dd4bf|rgb\(\s*45,\s*212,\s*191\s*\)""").containsMatchIn(svg),
        )
        assertTrue(
            "dark amber second series colour missing",
            Regex("""fbbf24|rgb\(\s*251,\s*191,\s*36\s*\)""").containsMatchIn(svg),
        )
        assertTrue(success.elapsedMs > 0)
        assertNotNull("dark SVG should still carry navigation metadata", success.metadata)
    }

    @Test
    fun onlyTheSvgTerminalIsCompiledIn() {
        // `set terminal` writes the list of compiled terminals to the console and
        // produces no graph, so the engine reports a "no output" failure whose
        // detail contains the terminal list.
        val error = runScript("set terminal").failure()
        assertEquals(EngineErrorKind.SCRIPT, error.kind)
        assertTrue("terminal list should mention svg: ${error.detail}", error.detail.contains("svg"))
        val banned = listOf("pngcairo", "png terminal", "dumb", "domterm", "x11", "qt", "wxt", "cairolatex", "postscript")
        for (term in banned) {
            assertFalse("unexpected terminal '$term' in: ${error.detail}", error.detail.contains(term))
        }
    }

    @Test
    fun changingTerminalOrOutputIsRefusedOrHasNoEffect() {
        // Only SVG is available, so asking for a raster terminal must fail.
        val termError = runScript("set terminal pngcairo\nplot sin(x)").failure()
        assertEquals(EngineErrorKind.SCRIPT, termError.kind)
        assertTrue("expected SVG-only explanation: ${termError.summary}", termError.summary.contains("Only the SVG terminal"))
        assertTrue(termError.detail.contains("unknown or ambiguous terminal type", ignoreCase = true))

        // The managed SVG output is the only writable path.
        val writeError = runScript("set output 'stolen.svg'\nplot sin(x)").failure()
        assertEquals(EngineErrorKind.SANDBOX, writeError.kind)
        assertTrue(writeError.detail.contains("write is restricted to out.svg", ignoreCase = true))

        // The absolute output path is the same denied case.
        val runDirGuess = File(context.cacheDir, "gnuplot-runs/run-x/absolute.svg").absolutePath
        val absError = runScript("set output '$runDirGuess'\nplot sin(x)").failure()
        assertEquals(EngineErrorKind.SANDBOX, absError.kind)
    }

    @Test
    fun shellCommandsAreBlocked() {
        // A bare shell escape produces no graph, so it is reported as a sandbox failure.
        val bareBang = runScript("!id").failure()
        assertEquals(EngineErrorKind.SANDBOX, bareBang.kind)
        assertTrue("expected sandbox shell message: ${bareBang.detail}", bareBang.detail.contains("shell access is disabled"))

        // Even when a graph follows, a refused shell escape makes the whole run
        // fail closed instead of silently returning a success with a warning.
        val bangPlot = runScript("!id\nplot sin(x)").failure()
        assertEquals(EngineErrorKind.SANDBOX, bangPlot.kind)
        assertTrue("expected sandbox shell message: ${bangPlot.detail}",
            bangPlot.detail.contains("shell access is disabled"))

        // system() is compiled without pipe support (so no process is spawned) and
        // popen/system are also link-wrapped to fail closed. It executes nothing,
        // and the run fails closed because a shell command was attempted.
        val systemResult = runScript("x = system(\"id\")\nplot sin(x)").failure()
        assertEquals(EngineErrorKind.SANDBOX, systemResult.kind)
        assertTrue(
            "expected system() block: ${systemResult.detail}",
            systemResult.detail.contains("system() requires support for pipes") ||
                systemResult.detail.contains("shell access is disabled"),
        )

        // A file/pipe data source must not launch a process.
        val pipe = runScript("plot '<id' with lines").failure()
        assertTrue(
            "pipe source should be blocked: ${pipe.detail}",
            pipe.kind == EngineErrorKind.SANDBOX || pipe.detail.contains("popen failed") ||
                pipe.detail.contains("pipe input is disabled"),
        )
    }

    @Test
    fun fileReadsOutsideTheRunDirectoryAreBlocked() {
        val hosts = runScript("plot '/etc/hosts' with lines").failure()
        assertEquals(EngineErrorKind.SANDBOX, hosts.kind)
        assertTrue(hosts.detail.contains("read outside the run directory is blocked", ignoreCase = true))

        val passwd = runScript("plot '/etc/passwd' using 1:3 with lines").failure()
        assertEquals(EngineErrorKind.SANDBOX, passwd.kind)

        // A relative path that climbs out of the run directory and reaches an
        // existing file is resolved with realpath and refused.
        val traversal = runScript("plot '../../../../../../../etc/hosts' with lines").failure()
        assertEquals(EngineErrorKind.SANDBOX, traversal.kind)
        assertTrue("traversal not blocked: ${traversal.detail}",
            traversal.detail.contains("read outside the run directory is blocked", ignoreCase = true))

        // Missing relative paths simply do not exist inside the run directory.
        val missing = runScript("plot '../not-here.dat' with lines").failure()
        assertEquals(EngineErrorKind.DATA, missing.kind)

        // load must not be able to source a file outside the run directory.
        val load = runScript("load '/etc/hosts'").failure()
        assertEquals(EngineErrorKind.SANDBOX, load.kind)
    }

    @Test
    fun dataFilesInsideTheRunDirectoryWork() {
        val data = """
            0 0
            1 1
            2 4
            3 9
            4 16
        """.trimIndent().toByteArray()
        val limits = EngineLimits()
        val result = runScript(
            script = "plot 'points.dat' using 1:2 with linespoints pt 7 title 'squares'",
            limits = limits,
            dataFiles = mapOf("points.dat" to data),
        )
        val success = result.success()
        assertTrue(success.svg.contains("squares"))
        assertFalse("no warnings expected", success.warnings.any { it.contains("cannot open") })

        // Missing data file gives a normal gnuplot data error, not a crash.
        val missing = runScript("plot 'missing.dat' with lines").failure()
        assertEquals(EngineErrorKind.DATA, missing.kind)

        // Path traversal and reserved names are rejected before launch.
        for (name in listOf("../escape.dat", "sub/dir.dat", "out.svg", "script.gp", "", ".hidden", "a b.dat")) {
            val error = runScript("plot sin(x)", dataFiles = mapOf(name to byteArrayOf(1))).failure()
            assertEquals("name '$name' must be rejected", EngineErrorKind.INVALID_INPUT, error.kind)
        }
    }

    @Test
    fun invalidInputIsRejectedBeforeLaunch() {
        assertEquals(EngineErrorKind.INVALID_INPUT, runScript("   \n\t ").failure().kind)
        assertEquals(EngineErrorKind.INVALID_INPUT, runScript("plot sin(x)\u0000").failure().kind)
        val tiny = EngineLimits(maxScriptBytes = 1_024)
        val error = runScript("plot sin(x)\n".repeat(200), tiny).failure()
        assertEquals(EngineErrorKind.INVALID_INPUT, error.kind)
        assertTrue(error.summary.contains("larger than", ignoreCase = true))
        val tinyData = EngineLimits(maxDataBytes = 1_024)
        val dataError = runScript("plot 'a.dat'", tinyData, mapOf("a.dat" to ByteArray(1025))).failure()
        assertEquals(EngineErrorKind.INVALID_INPUT, dataError.kind)
    }

    @Test
    fun scriptErrorsReportTheUsersLineNumber() {
        val script = "set title 'ok'\nset ylabel 'ok'\nset xlabel 'ok'\nplot sin(x)\nthis_is_not_a_command"
        val error = runScript(script).failure()
        assertEquals(EngineErrorKind.SCRIPT, error.kind)
        assertEquals("error should point at user line 5", 5, error.line)
        assertTrue("message missing: ${error.detail}", error.summary.isNotBlank())
        assertFalse("error detail should not contain the managed preamble", error.detail.contains("set terminal svg size"))
    }

    @Test
    fun infiniteLoopHitsTheTimeLimit() {
        val limits = EngineLimits(timeoutMs = 1_000L)
        val started = System.nanoTime()
        val error = runScript("x = 0\nwhile (1) { x = x + 1 }\nplot sin(x)", limits).failure()
        val elapsedMs = (System.nanoTime() - started) / 1_000_000L
        assertEquals(EngineErrorKind.TIMEOUT, error.kind)
        assertTrue("took too long to stop: $elapsedMs ms", elapsedMs < 4_000L)
        assertTrue("timeout message should quote the limit", error.summary.contains("1.0 s"))
    }

    @Test
    fun excessiveSvgOutputHitsTheOutputLimit() {
        val limits = EngineLimits(maxOutputBytes = 65_536)
        // About 120 KiB of script produces well over 64 KiB of SVG labels.
        val labels = (1..1500).joinToString("\n") { i ->
            "set label $i 'label-$i-abcdefghijklmnopqrstuvwxyz-0123456789' at graph 0.5,0.5"
        }
        val error = runScript(labels + "\nplot sin(x)", limits).failure()
        assertEquals(EngineErrorKind.OUTPUT_TOO_LARGE, error.kind)
        assertTrue("output limit message: ${error.summary}", error.summary.contains("64 KiB"))
    }

    @Test
    fun excessiveConsoleOutputHitsTheLogLimit() {
        val limits = EngineLimits(maxLogBytes = 4_096, timeoutMs = 10_000L)
        // Each iteration prints a warning to stderr, never producing a graph.
        val script = buildString {
            append("do for [i=1:20000] {\n")
            append("  print 'this line makes the console log much larger than four kilobytes per iteration'\n")
            append("}\n")
            append("plot sin(x)\n")
        }
        val error = runScript(script, limits).failure()
        assertEquals(EngineErrorKind.LOG_LIMIT, error.kind)
    }

    @Test
    fun hugeAllocationHitsTheMemoryLimit() {
        val limits = EngineLimits(timeoutMs = 8_000L, memoryBytes = 32L * 1024 * 1024)
        // 30 million array elements need far more than 32 MiB.
        val error = runScript("array huge[30000000]\nplot sin(x)", limits).failure()
        assertTrue(
            "expected memory or time limit, got ${error.kind}: ${error.summary}\n${error.detail}",
            error.kind == EngineErrorKind.MEMORY || error.kind == EngineErrorKind.TIMEOUT,
        )
    }

    @Test
    fun engineMetadataReportsSandboxInVersionOutput() {
        // `show version` prints to the console and produces no graph; the
        // failure detail therefore contains the version banner and our build ID.
        val detail = runScript("show version").failure().detail
        assertTrue("version banner missing: $detail", detail.contains("Version 6.0 patchlevel 5"))
        assertTrue("GNUPLATZ build id missing: $detail", detail.contains("GNUPLATZ sandbox build 2"))
        assertTrue("SVG-only marker missing: $detail", detail.contains("SVG-only"))
        assertTrue("modified-version contact missing: $detail",
            detail.contains("https://github.com/Kashyap-Roy/gnuplatz"))
    }

    @Test
    fun twoRunsAreIsolatedFromEachOther() {
        val first = runScript("plot 'only-in-first.dat' with lines", dataFiles = mapOf("only-in-first.dat" to "0 0\n1 1\n".toByteArray())).success()
        assertTrue(first.svg.contains("<svg"))
        val second = runScript("plot 'only-in-first.dat' with lines").failure()
        assertEquals(EngineErrorKind.DATA, second.kind)
    }

    @Test
    fun concurrentRunsEachGetTheirOwnDirectory() {
        val scripts = listOf("plot sin(x)", "plot cos(x)", "plot x**2", "plot tan(x)")
        val results = runBlocking {
            scripts.map { script ->
                async(Dispatchers.IO) {
                    engine.run(GnuplotRequest(script))
                }
            }.map { it.await() }
        }
        results.forEach { result ->
            val svg = (result as? PlotResult.Success)?.svg
                ?: throw AssertionError("concurrent run failed: ${(result as PlotResult.Failure).error}")
            assertTrue(svg.contains("<svg"))
        }
    }

    @Test
    fun metadataIsCapturedAndStrippedFromWarningsAndFailures() {
        val success = runScript("set xrange [-2:2]\nplot sin(x)").success()
        val meta = success.metadata ?: throw AssertionError("GPVAL metadata was not captured")
        assertFalse(meta.is3D)
        assertFalse(meta.viewMap)
        assertEquals(-2.0, meta.viewport.xMin, 1e-6)
        assertEquals(2.0, meta.viewport.xMax, 1e-6)
        assertTrue(meta.viewport.yMax > meta.viewport.yMin)
        assertNull(meta.viewport.zMin)
        assertNull(meta.viewport.zMax)
        assertNull(meta.viewport.xLogBase)
        assertNull(meta.viewport.yLogBase)
        assertEquals(800f, meta.documentWidth, 1f)
        assertEquals(600f, meta.documentHeight, 1f)
        assertTrue("plot box left: ${meta.plotLeft}", meta.plotLeft >= 0f)
        assertTrue("plot box right: ${meta.plotRight}", meta.plotRight <= 800f && meta.plotRight > meta.plotLeft)
        assertTrue("plot box top: ${meta.plotTop}", meta.plotTop >= 0f)
        assertTrue("plot box bottom: ${meta.plotBottom}", meta.plotBottom <= 600f && meta.plotBottom > meta.plotTop)
        assertTrue(
            "metadata leaked into warnings: ${success.warnings}",
            success.warnings.none {
                it.contains(EngineMetadata.BLOCK_BEGIN) || it.contains(EngineMetadata.BLOCK_END) ||
                    it.contains(EngineMetadata.VIEW_PREFIX) || it.contains("logscaling")
            },
        )

        val failure = runScript("plot 'missing.dat'").failure()
        assertFalse(failure.detail.contains(EngineMetadata.BLOCK_BEGIN))
        assertFalse(failure.detail.contains(EngineMetadata.BLOCK_END))
        assertFalse(failure.detail.contains(EngineMetadata.VIEW_PREFIX))
        assertFalse(failure.detail.contains("logscaling"))
    }

    @Test
    fun navigationReRangesExplicit2dPlot() {
        val script = "set xrange [-2:2]\nset yrange [-2:2]\nplot sin(x) with lines"
        val initial = runScript(script).success()
        val meta = initial.metadata!!
        assertEquals(-2.0, meta.viewport.xMin, 1e-6)
        assertEquals(2.0, meta.viewport.xMax, 1e-6)
        val target = GraphNavigator.zoom(meta, 0.4)!!
        assertEquals(-5.0, target.xMin, 1e-9)
        assertEquals(5.0, target.xMax, 1e-9)
        assertEquals(-5.0, target.yMin, 1e-9)
        assertEquals(5.0, target.yMax, 1e-9)

        val navigated = runNavigated(script, target, is3D = false).success()
        val newMeta = navigated.metadata ?: throw AssertionError("navigation lost metadata")
        assertEquals(target.xMin, newMeta.viewport.xMin, 1e-6)
        assertEquals(target.xMax, newMeta.viewport.xMax, 1e-6)
        assertEquals(target.yMin, newMeta.viewport.yMin, 1e-6)
        assertEquals(target.yMax, newMeta.viewport.yMax, 1e-6)
        assertTrue("zooming out must re-render the graph", navigated.svg != initial.svg)
    }

    @Test
    fun navigationOverridesInlinePlotRanges() {
        val script = "absolute(x) = x < 0 ? -x : x\nplot [-3:3] [-2:2] absolute(x) with lines"
        val initial = runScript(script).success()
        val meta = initial.metadata!!
        assertEquals(-3.0, meta.viewport.xMin, 1e-6)
        assertEquals(3.0, meta.viewport.xMax, 1e-6)
        assertEquals(-2.0, meta.viewport.yMin, 1e-6)
        assertEquals(2.0, meta.viewport.yMax, 1e-6)

        val target = GraphNavigator.zoom(meta, 0.5)!!
        assertEquals(-6.0, target.xMin, 1e-9)
        assertEquals(6.0, target.xMax, 1e-9)
        assertEquals(-4.0, target.yMin, 1e-9)
        assertEquals(4.0, target.yMax, 1e-9)
        val navigated = runNavigated(script, target, is3D = false).success()
        val newMeta = navigated.metadata!!
        assertEquals(-6.0, newMeta.viewport.xMin, 1e-6)
        assertEquals(6.0, newMeta.viewport.xMax, 1e-6)
        assertEquals(-4.0, newMeta.viewport.yMin, 1e-6)
        assertEquals(4.0, newMeta.viewport.yMax, 1e-6)
        assertTrue(navigated.svg != initial.svg)
    }

    @Test
    fun navigationScalesLogAxesInLogSpace() {
        val script = "set logscale y 2\nset xrange [1:5]\nset yrange [1:16]\nplot 2**x"
        val initial = runScript(script).success()
        val meta = initial.metadata!!
        assertNull("x axis is linear", meta.viewport.xLogBase)
        assertEquals(2.0, meta.viewport.yLogBase!!, 1e-9)

        val target = GraphNavigator.zoom(meta, 0.5)!!
        assertEquals(0.25, target.yMin, 1e-9)
        assertEquals(64.0, target.yMax, 1e-9)
        val navigated = runNavigated(script, target, is3D = false).success()
        val newMeta = navigated.metadata!!
        assertEquals(2.0, newMeta.viewport.yLogBase!!, 1e-9)
        assertEquals(0.25, newMeta.viewport.yMin, 1e-6)
        assertEquals(64.0, newMeta.viewport.yMax, 1e-6)
        assertEquals(target.xMin, newMeta.viewport.xMin, 1e-6)
        assertEquals(target.xMax, newMeta.viewport.xMax, 1e-6)
        assertTrue(navigated.svg != initial.svg)
    }

    @Test
    fun navigationKeepsEpochRangesForTimeSeries() {
        val example = BuiltInExamples.find("data-time-series")!!
        val files = exampleFiles("data-time-series")
        val initial = runScript(example.script, dataFiles = files).success()
        val meta = initial.metadata ?: throw AssertionError("time series metadata missing")
        assertTrue("time x range should be epoch seconds: ${meta.viewport.xMin}",
            meta.viewport.xMin > 1_700_000_000.0)

        val target = GraphNavigator.zoom(meta, 0.5)!!
        val navigated = runNavigated(example.script, target, is3D = false, dataFiles = files).success()
        val newMeta = navigated.metadata!!
        assertEquals(target.xMin, newMeta.viewport.xMin, 1e-3)
        assertEquals(target.xMax, newMeta.viewport.xMax, 1e-3)
        assertEquals(target.yMin, newMeta.viewport.yMin, 1e-6)
        assertEquals(target.yMax, newMeta.viewport.yMax, 1e-6)
        assertTrue(navigated.svg != initial.svg)
    }

    @Test
    fun navigationRotatesAndZooms3dSurface() {
        val example = BuiltInExamples.find("surface-saddle")!!
        val files = exampleFiles("surface-saddle")
        val initial = runScript(example.script, dataFiles = files).success()
        val meta = initial.metadata ?: throw AssertionError("3D metadata missing")
        assertTrue(meta.is3D)
        assertFalse(meta.viewMap)
        assertEquals(60.0, meta.viewport.rotX, 1e-4)
        assertEquals(30.0, meta.viewport.rotZ, 1e-4)
        assertEquals(-4.0, meta.viewport.zMin!!, 1e-4)
        assertEquals(4.0, meta.viewport.zMax!!, 1e-4)

        val rotatedTarget = GraphNavigator.rotate(meta, dxPixels = 100.0, dyPixels = 50.0)!!
        assertEquals(75.0, rotatedTarget.rotX, 1e-9)
        assertEquals(0.0, rotatedTarget.rotZ, 1e-9)
        val rotated = runNavigated(
            example.script,
            rotatedTarget,
            is3D = true,
            viewMap = false,
            dataFiles = files,
        ).success()
        val rotatedMeta = rotated.metadata!!
        assertTrue(rotatedMeta.is3D)
        assertFalse(rotatedMeta.viewMap)
        assertEquals(75.0, rotatedMeta.viewport.rotX, 1e-3)
        assertEquals(0.0, rotatedMeta.viewport.rotZ, 1e-3)
        assertEquals(meta.viewport.xMin, rotatedMeta.viewport.xMin, 1e-4)
        assertTrue(rotated.svg != initial.svg)

        val zoomTarget = GraphNavigator.zoom(rotatedMeta, 2.0)!!
        assertEquals(-1.0, zoomTarget.xMin, 1e-9)
        assertEquals(1.0, zoomTarget.xMax, 1e-9)
        assertEquals(-2.0, zoomTarget.zMin!!, 1e-9)
        assertEquals(2.0, zoomTarget.zMax!!, 1e-9)
        val zoomed = runNavigated(
            example.script,
            zoomTarget,
            is3D = true,
            viewMap = false,
            dataFiles = files,
        ).success()
        val zoomedMeta = zoomed.metadata!!
        assertEquals(-1.0, zoomedMeta.viewport.xMin, 1e-4)
        assertEquals(1.0, zoomedMeta.viewport.xMax, 1e-4)
        assertEquals(-2.0, zoomedMeta.viewport.zMin!!, 1e-4)
        assertEquals(2.0, zoomedMeta.viewport.zMax!!, 1e-4)
        assertEquals(75.0, zoomedMeta.viewport.rotX, 1e-3)
        assertTrue(zoomed.svg != rotated.svg)
    }

    @Test
    fun navigationPansContourMapIn2d() {
        val example = BuiltInExamples.find("contour-map")!!
        val files = exampleFiles("contour-map")
        val initial = runScript(example.script, dataFiles = files).success()
        val meta = initial.metadata ?: throw AssertionError("map metadata missing")
        assertTrue(meta.is3D)
        assertTrue(meta.viewMap)
        assertNull("map contours pan in 2D instead of rotating", GraphNavigator.rotate(meta, 50.0, 20.0))

        val target = GraphNavigator.transform(
            metadata = meta,
            scale = 1.0,
            offsetX = -60.0,
            offsetY = 0.0,
            viewportWidth = 800,
            viewportHeight = 600,
        )!!
        assertTrue("dragging left should reveal larger x values", target.xMin > meta.viewport.xMin)
        val navigated = runNavigated(
            example.script,
            target,
            is3D = true,
            viewMap = true,
            dataFiles = files,
        ).success()
        val newMeta = navigated.metadata!!
        assertTrue(newMeta.is3D)
        assertTrue(newMeta.viewMap)
        assertEquals(target.xMin, newMeta.viewport.xMin, 1e-3)
        assertEquals(target.xMax, newMeta.viewport.xMax, 1e-3)
        assertEquals(target.yMin, newMeta.viewport.yMin, 1e-3)
        assertEquals(target.yMax, newMeta.viewport.yMax, 1e-3)
        assertTrue(navigated.svg != initial.svg)
    }

    @Test
    fun navigationWorksForPolarAndParametricExamples() {
        val polar = BuiltInExamples.find("polar-rose")!!
        val polarFiles = exampleFiles("polar-rose")
        val polarInitial = runScript(polar.script, dataFiles = polarFiles).success()
        val polarMeta = polarInitial.metadata ?: throw AssertionError("polar metadata missing")
        assertFalse(polarMeta.is3D)
        val polarTarget = GraphNavigator.zoom(polarMeta, 0.5)!!
        val polarNavigated = runNavigated(
            polar.script,
            polarTarget,
            is3D = false,
            dataFiles = polarFiles,
        ).success()
        val polarNew = polarNavigated.metadata!!
        assertEquals(polarTarget.xMin, polarNew.viewport.xMin, 1e-4)
        assertEquals(polarTarget.xMax, polarNew.viewport.xMax, 1e-4)
        assertEquals(polarTarget.yMin, polarNew.viewport.yMin, 1e-4)
        assertEquals(polarTarget.yMax, polarNew.viewport.yMax, 1e-4)
        assertTrue(polarNavigated.svg != polarInitial.svg)

        val param = BuiltInExamples.find("lissajous")!!
        val paramInitial = runScript(param.script).success()
        val paramMeta = paramInitial.metadata ?: throw AssertionError("parametric metadata missing")
        assertEquals(-1.2, paramMeta.viewport.xMin, 1e-4)
        assertEquals(1.2, paramMeta.viewport.xMax, 1e-4)
        val paramTarget = GraphNavigator.zoom(paramMeta, 0.5)!!
        assertEquals(-2.4, paramTarget.xMin, 1e-9)
        assertEquals(2.4, paramTarget.xMax, 1e-9)
        val paramNavigated = runNavigated(param.script, paramTarget, is3D = false).success()
        val paramNew = paramNavigated.metadata!!
        assertEquals(-2.4, paramNew.viewport.xMin, 1e-4)
        assertEquals(2.4, paramNew.viewport.xMax, 1e-4)
        assertTrue(paramNavigated.svg != paramInitial.svg)
    }

    @Test
    fun navigationRejectsMultiplotMultiplePlotAndPlotlessScripts() {
        val viewport = PlotViewport(-1.0, 1.0, -1.0, 1.0)
        val multiplot = BuiltInExamples.find("multiplot-dashboard")!!
        val multiError = runNavigated(multiplot.script, viewport, is3D = false).failure()
        assertEquals(EngineErrorKind.INVALID_INPUT, multiError.kind)
        assertTrue(multiError.summary, multiError.summary.contains("Zoom and pan are unavailable"))

        val twoPlots = runNavigated("plot sin(x)\nplot cos(x)", viewport, is3D = false).failure()
        assertEquals(EngineErrorKind.INVALID_INPUT, twoPlots.kind)

        val noPlot = runNavigated("set grid", viewport, is3D = false).failure()
        assertEquals(EngineErrorKind.INVALID_INPUT, noPlot.kind)
    }

    @Test
    fun navigationRewriteRespectsScriptSizeLimit() {
        val limits = EngineLimits(maxScriptBytes = 1_024)
        val base = "plot sin(x)\n"
        val padLen = 1_024 - base.length - 2
        val script = "#" + "x".repeat(padLen) + "\n" + base
        assertEquals(1_024, script.toByteArray(Charsets.UTF_8).size)

        val viewport = PlotViewport(-12_345.678, 98_765.432, -1.0, 1.0)
        val error = runBlocking {
            engine.run(
                GnuplotRequest(
                    script = script,
                    limits = limits,
                    navigation = PlotNavigation(viewport, is3D = false, viewMap = false),
                ),
            )
        }.failure()
        assertEquals(EngineErrorKind.INVALID_INPUT, error.kind)
        assertTrue(error.summary, error.summary.contains("larger than"))

        // Without navigation the same script is within the limit and runs.
        val plain = runBlocking { engine.run(GnuplotRequest(script, limits = limits)) }.success()
        assertTrue(plain.svg.contains("<svg"))
    }
}
