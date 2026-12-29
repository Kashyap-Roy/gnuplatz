package com.gnuplatz.playground

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gnuplatz.data.CanvasPreset
import com.gnuplatz.data.GnuplatzDatabase
import com.gnuplatz.data.RunOptions
import com.gnuplatz.engine.PlotResult
import com.gnuplatz.ui.playground.PlaygroundViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(AndroidJUnit4::class)
class PlaygroundViewModelInstrumentedTest {
    private lateinit var app: Application
    private var savedId: Long? = null
    private val prefix = "VM test ${UUID.randomUUID()}-"

    @Before
    fun clearDraft() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences(DRAFT_PREFS, Context.MODE_PRIVATE).edit().clear().commit()
    }

    @After
    fun cleanUp() {
        runBlocking {
            savedId?.let { GnuplatzDatabase.getInstance(app).scriptDao().deleteById(it) }
            app.getSharedPreferences(DRAFT_PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @Test
    fun editsHistoryDataFilesOptionsRunSaveAndDraftWork() = runBlocking {
        var created: PlaygroundViewModel? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            created = PlaygroundViewModel(app)
        }
        val viewModel = created!!

        // Fresh draft starts from the damped-oscillation example.
        val initial = viewModel.state.value
        assertEquals("Damped oscillation", initial.title)
        assertFalse(initial.isDirty)
        assertFalse(initial.canUndo)
        assertTrue(initial.initialized)

        // Typing coalesces into undo steps; redo restores the edit.
        val edited = "plot sin(x)\n"
        viewModel.onScriptChange(edited, edited.length, edited.length)
        assertTrue(viewModel.state.value.isDirty)
        assertTrue(viewModel.state.value.canUndo)
        viewModel.undo()
        assertEquals(initial.script, viewModel.state.value.script)
        assertTrue(viewModel.state.value.canRedo)
        viewModel.redo()
        assertEquals(edited, viewModel.state.value.script)

        // Snippet insertion is a separate undo step that clears redo.
        val single = "plot sin(x)"
        viewModel.onScriptChange(single, single.length, single.length)
        viewModel.insertSnippet("set grid", "Grid")
        assertTrue(viewModel.state.value.script.contains("set grid"))
        assertFalse(viewModel.state.value.canRedo)
        viewModel.undo()
        assertEquals(single, viewModel.state.value.script)

        // Data files are validated with the same rules as the engine.
        assertNotNull(viewModel.addDataFile("bad name.dat", "0 0"))
        assertNotNull(viewModel.addDataFile("out.svg", "0 0"))
        assertNull(viewModel.addDataFile("points.dat", "0 0\n1 1\n"))
        assertNotNull(viewModel.addDataFile("POINTS.DAT", "0 0"))
        val huge = "x".repeat(2 * 1024 * 1024 + 1)
        assertNotNull(viewModel.updateDataFile("points.dat", "points.dat", huge))
        assertNull(viewModel.updateDataFile("points.dat", "points.txt", "0 0\n2 4\n"))
        assertEquals("points.txt", viewModel.state.value.dataFiles.single().name)

        // Run with a data file and non-default canvas/time options.
        val dataScript = "plot 'points.txt' using 1:2 with linespoints"
        viewModel.onScriptChange(dataScript, dataScript.length, dataScript.length)
        viewModel.setRunOptions(RunOptions(canvas = CanvasPreset.SQUARE, timeoutMs = 3_000L))
        viewModel.run()
        val finished = withTimeout(15_000L) {
            viewModel.state.first { !it.running && it.lastRun != null }
        }
        val run = finished.lastRun!!
        assertTrue("run failed: ${run.result}", run.result is PlotResult.Success)
        val success = run.result as PlotResult.Success
        assertTrue(success.svg.contains("<svg"))
        assertEquals(800, run.options.canvas.width)
        assertEquals(800, run.options.canvas.height)
        assertEquals(3_000L, run.options.timeoutMs)
        assertFalse(finished.previewIsStale)
        assertEquals(1, finished.history.size)
        assertTrue(finished.history.first().success)

        // Editing after a run marks the preview stale.
        val cos = "plot cos(x)"
        viewModel.onScriptChange(cos, cos.length, cos.length)
        assertTrue(viewModel.state.value.previewIsStale)

        // Save as creates a library entry with script and data files.
        val title = prefix + "saved"
        viewModel.saveAs(title)
        val saved = withTimeout(5_000L) {
            viewModel.state.first { it.openScriptId != null && !it.isDirty }
        }
        val id = saved.openScriptId!!
        savedId = id
        val entity = GnuplatzDatabase.getInstance(app).scriptDao().getById(id)!!
        assertEquals(title, entity.title)
        assertEquals(cos, entity.script)
        assertEquals("points.txt", entity.dataFiles.single().name)
        assertEquals("0 0\n2 4\n", entity.dataFiles.single().content)
        assertEquals(RunOptions(canvas = CanvasPreset.SQUARE, timeoutMs = 3_000L), saved.options)

        // Restoring history brings back the earlier script, data and options.
        val entry = finished.history.first()
        viewModel.restoreHistory(entry)
        val restored = viewModel.state.value
        assertNull(restored.lastRun)
        assertEquals(dataScript, restored.script)
        assertEquals("points.txt", restored.dataFiles.single().name)
        assertEquals(CanvasPreset.SQUARE, restored.options.canvas)
        assertTrue(restored.isDirty)
        assertTrue(restored.canUndo)
        viewModel.undo()
        assertEquals(cos, viewModel.state.value.script)

        // The draft is persisted with the unsaved working state.
        viewModel.flushDraft()
        val prefs = app.getSharedPreferences(DRAFT_PREFS, Context.MODE_PRIVATE)
        assertEquals(cos, prefs.getString("script", null))
        assertEquals(id, prefs.getLong("open_script_id", 0L))
        assertEquals("SQUARE", prefs.getString("canvas", null))
        assertEquals(3_000L, prefs.getLong("timeout_ms", 0L))

        // A fresh ViewModel restores the persisted draft (same baseline, files
        // and run options) instead of reseeding the default example.
        var reopened: PlaygroundViewModel? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            reopened = PlaygroundViewModel(app)
        }
        val restoredDraft = reopened!!.state.value
        assertEquals(cos, restoredDraft.script)
        assertEquals(title, restoredDraft.title)
        assertEquals(id, restoredDraft.openScriptId)
        assertEquals("points.txt", restoredDraft.dataFiles.single().name)
        assertEquals(RunOptions(canvas = CanvasPreset.SQUARE, timeoutMs = 3_000L), restoredDraft.options)
        assertFalse(restoredDraft.isDirty)
        assertTrue(restoredDraft.initialized)

        viewModel.removeDataFile("points.txt")
        assertTrue(viewModel.state.value.dataFiles.isEmpty())
    }

    private fun newViewModel(): PlaygroundViewModel {
        var created: PlaygroundViewModel? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            created = PlaygroundViewModel(app)
        }
        return created!!
    }

    @Test
    fun graphNavigationReRangesWithoutHistoryAndResetRestoresView() = runBlocking {
        val viewModel = newViewModel()
        val script = "set xrange [-2:2]\nset yrange [-2:2]\nplot sin(x) with lines"
        viewModel.onScriptChange(script, script.length, script.length)
        assertTrue(viewModel.run())
        val finished = withTimeout(15_000L) {
            viewModel.state.first { !it.running && it.lastRun != null }
        }
        val baseRun = finished.lastRun!!
        val baseSuccess = baseRun.result as? PlotResult.Success
            ?: throw AssertionError("initial run failed: ${baseRun.result}")
        val baseMeta = baseSuccess.metadata ?: throw AssertionError("metadata missing")
        assertTrue(baseRun.navigable)
        assertTrue(finished.graphNavigable)
        assertTrue(finished.graphAtInitialView)
        assertEquals(1, finished.history.size)
        assertFalse(finished.previewIsStale)
        val baselineRevision = finished.graphRevision

        val launched = AtomicBoolean(false)
        val concurrentBlocked = AtomicBoolean(false)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            launched.set(viewModel.zoomGraphOut())
            concurrentBlocked.set(!viewModel.zoomGraphIn())
        }
        assertTrue("zoom out should launch a navigation run", launched.get())
        assertTrue("a second navigation while running must be rejected", concurrentBlocked.get())

        val afterZoom = withTimeout(15_000L) {
            viewModel.state.first { !it.running && it.graphRevision > baselineRevision }
        }
        assertEquals("navigation must not add run history entries", 1, afterZoom.history.size)
        assertFalse(afterZoom.previewIsStale)
        val zoomedRun = afterZoom.lastRun!!
        assertEquals(script, zoomedRun.script)
        assertEquals("reset baseline must stay the first run's metadata", baseMeta, zoomedRun.initialMetadata)
        val zoomedSuccess = zoomedRun.result as PlotResult.Success
        val zoomedMeta = zoomedSuccess.metadata ?: throw AssertionError("metadata missing after zoom")
        assertEquals(-2.5, zoomedMeta.viewport.xMin, 1e-4)
        assertEquals(2.5, zoomedMeta.viewport.xMax, 1e-4)
        assertEquals(-2.5, zoomedMeta.viewport.yMin, 1e-4)
        assertEquals(2.5, zoomedMeta.viewport.yMax, 1e-4)
        assertFalse(afterZoom.graphAtInitialView)
        assertTrue("zooming out must re-render different SVG", zoomedSuccess.svg != baseSuccess.svg)

        val navRevision = afterZoom.graphRevision
        val resetLaunched = AtomicBoolean(false)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            resetLaunched.set(viewModel.resetGraphView())
        }
        assertTrue("reset should launch a navigation run", resetLaunched.get())
        val afterReset = withTimeout(15_000L) {
            viewModel.state.first { !it.running && it.graphRevision > navRevision }
        }
        assertEquals(1, afterReset.history.size)
        val resetRun = afterReset.lastRun!!
        assertEquals(baseMeta, resetRun.initialMetadata)
        val resetSuccess = resetRun.result as PlotResult.Success
        val resetMeta = resetSuccess.metadata!!
        assertEquals(-2.0, resetMeta.viewport.xMin, 1e-4)
        assertEquals(2.0, resetMeta.viewport.xMax, 1e-4)
        assertTrue(afterReset.graphAtInitialView)
        assertTrue("reset must re-render back to the initial window", resetSuccess.svg != zoomedSuccess.svg)

        // Reset is a no-op once the graph is already at the initial view.
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            assertFalse(viewModel.resetGraphView())
        }
    }

    @Test
    fun failedGraphNavigationKeepsOldGraphAndReportsMessage() = runBlocking {
        val viewModel = newViewModel()
        // The conditional loop only runs after gnuplot has updated GPVAL_X_MAX
        // for a zoomed-out window, so the initial run succeeds while navigation
        // hits the console-log limit.
        val script = """
            set xrange [-2:2]
            set yrange [-2:2]
            plot sin(x) with lines
            if (GPVAL_X_MAX > 2.1) {
              do for [i=1:20000] {
                print "navigation-failure-log-padding-xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx"
              }
            }
        """.trimIndent()
        viewModel.onScriptChange(script, script.length, script.length)
        assertTrue(viewModel.run())
        val finished = withTimeout(15_000L) {
            viewModel.state.first { !it.running && it.lastRun != null }
        }
        val baseRun = finished.lastRun!!
        val baseSuccess = baseRun.result as? PlotResult.Success
            ?: throw AssertionError("initial run failed: ${baseRun.result}")
        val baseMeta = baseSuccess.metadata ?: throw AssertionError("metadata missing")
        assertTrue(baseRun.navigable)
        assertEquals(1, finished.history.size)
        val baselineRevision = finished.graphRevision

        val launched = AtomicBoolean(false)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            launched.set(viewModel.zoomGraphOut())
        }
        assertTrue(launched.get())
        val afterFailure = withTimeout(15_000L) {
            viewModel.state.first { !it.running && it.graphRevision > baselineRevision }
        }
        val keptRun = afterFailure.lastRun!!
        assertTrue("the previous graph must remain displayed", keptRun.result is PlotResult.Success)
        val keptSuccess = keptRun.result as PlotResult.Success
        assertTrue("old SVG should be unchanged", keptSuccess.svg == baseSuccess.svg)
        assertEquals(baseMeta, keptSuccess.metadata)
        assertTrue(afterFailure.graphAtInitialView)
        assertEquals(1, afterFailure.history.size)
        assertEquals(baselineRevision + 1, afterFailure.graphRevision)

        val message = withTimeout(5_000L) { viewModel.messages.first() }
        assertTrue("unexpected message: $message", message.contains("Could not update the graph"))
    }

    private companion object {
        const val DRAFT_PREFS = "gnuplatz_playground_draft"
    }
}
