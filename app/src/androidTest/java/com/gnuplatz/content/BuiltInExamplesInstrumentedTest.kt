package com.gnuplatz.content

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gnuplatz.engine.AndroidGnuplotEngine
import com.gnuplatz.engine.EngineLimits
import com.gnuplatz.engine.GnuplotRequest
import com.gnuplatz.engine.PlotResult
import com.gnuplatz.svg.SvgRasterizer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Runs every built-in example through the real sandboxed gnuplot engine so the
 * catalogue cannot drift into scripts that fail on the SVG-only Android build.
 */
@RunWith(AndroidJUnit4::class)
class BuiltInExamplesInstrumentedTest {
    @Test
    fun everyExampleRunsWithTheRealEngine() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        File(context.cacheDir, "gnuplot-runs").deleteRecursively()
        val engine = AndroidGnuplotEngine(context)
        val failures = mutableListOf<String>()
        val limits = EngineLimits()

        for (example in BuiltInExamples.all) {
            val request = GnuplotRequest(
                script = example.script,
                dataFiles = example.dataFiles.associate { it.name to it.content.toByteArray(Charsets.UTF_8) },
                limits = limits,
            )
            when (val result = engine.run(request)) {
                is PlotResult.Success -> {
                    if (!result.svg.contains("<svg") || !result.svg.contains("</svg>")) {
                        failures += "${example.id}: output is not SVG"
                    }
                    runCatching { SvgRasterizer.inspect(result.svg) }
                        .onSuccess { info ->
                            if (info.width != 800f || info.height != 600f) {
                                failures += "${example.id}: unexpected size ${info.width}x${info.height}"
                            }
                        }
                        .onFailure { failures += "${example.id}: invalid SVG (${it.message})" }
                }
                is PlotResult.Failure -> {
                    failures += "${example.id}: ${result.error.kind}: ${result.error.summary}\n${result.error.detail}"
                }
            }
        }

        assertEquals(
            "Built-in examples failed on the real engine:\n\n" + failures.joinToString("\n\n"),
            emptyList<String>(),
            failures,
        )
        val leftovers = File(context.cacheDir, "gnuplot-runs").listFiles()?.map { it.name }.orEmpty()
        assertTrue("run directories must be cleaned up: $leftovers", leftovers.isEmpty())
    }
}
