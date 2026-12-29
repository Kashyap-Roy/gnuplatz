package com.gnuplatz.playground

import android.app.Application
import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gnuplatz.app.MainActivity
import com.gnuplatz.content.BuiltInExamples
import com.gnuplatz.data.GnuplatzDatabase
import com.gnuplatz.data.ScriptRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * Compose-driven phase 2 flows on the real MainActivity: save/rename/open/delete
 * a library script, add and edit a data file, and insert a syntax snippet.
 */
@RunWith(AndroidJUnit4::class)
class PlaygroundUiFlowTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val prefix = "UI test ${UUID.randomUUID()}-"
    private val previewDescription = "Gnuplot graph preview. Pinch to zoom and drag to pan."

    @After
    fun cleanUp() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            val repo = ScriptRepository(GnuplatzDatabase.getInstance(app).scriptDao())
            repo.observeScripts().first()
                .filter { it.title.startsWith(prefix) }
                .forEach { repo.deleteScript(it.id) }
            app.getSharedPreferences("gnuplatz_playground_draft", Context.MODE_PRIVATE).edit().clear().commit()
            app.getSharedPreferences("gnuplatz_theme", Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    private fun startNewScript() {
        compose.waitUntilAtLeastOneExists(hasTestTag("more-actions"), timeoutMillis = 10_000L)
        compose.onNodeWithTag("more-actions").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("menu-new-script"), timeoutMillis = 5_000L)
        compose.onNodeWithTag("menu-new-script").performClick()
        compose.waitForIdle()
        if (compose.onAllNodesWithTag("confirm-new-script").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithTag("confirm-new-script").performClick()
        }
        compose.waitUntilAtLeastOneExists(hasTestTag("script-editor"), timeoutMillis = 5_000L)
        compose.waitForIdle()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun saveRenameOpenAndDeleteFromLibrary() {
        val title = prefix + "saved"
        val renamed = prefix + "renamed"

        startNewScript()
        compose.onNodeWithTag("script-editor").performTextReplacement("plot sin(x)\n")
        compose.waitForIdle()

        compose.onNodeWithTag("save-script-button").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("save-title-field"), timeoutMillis = 5_000L)
        compose.onNodeWithTag("save-title-field").performTextReplacement(title)
        compose.onNodeWithTag("save-confirm").performClick()
        compose.waitUntilAtLeastOneExists(
            hasText("Saved \"$title\" to the library."),
            timeoutMillis = 10_000L,
        )

        compose.onNodeWithTag("nav-library").performClick()
        compose.waitUntilAtLeastOneExists(hasText(title), timeoutMillis = 10_000L)
        compose.onNodeWithText(title).assertExists()

        compose.onNodeWithContentDescription("Rename $title").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("rename-title-field"), timeoutMillis = 5_000L)
        compose.onNodeWithTag("rename-title-field").performTextReplacement(renamed)
        compose.onNodeWithTag("rename-confirm").performClick()
        compose.waitUntil(timeoutMillis = 10_000L) {
            compose.onAllNodesWithText(renamed).fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithContentDescription("Open $renamed").performClick()
        compose.waitForIdle()
        if (compose.onAllNodesWithTag("confirm-open-script").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithTag("confirm-open-script").performClick()
        }
        compose.waitUntilAtLeastOneExists(hasTestTag("script-editor"), timeoutMillis = 10_000L)
        compose.onNodeWithText(renamed).assertExists()
        compose.onNodeWithTag("script-editor").assertTextContains("plot sin(x)", substring = true)

        compose.onNodeWithTag("nav-library").performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("Delete $renamed"), timeoutMillis = 10_000L)
        compose.onNodeWithContentDescription("Delete $renamed").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("confirm-delete-script"), timeoutMillis = 5_000L)
        compose.onNodeWithTag("confirm-delete-script").performClick()
        compose.waitUntil(timeoutMillis = 10_000L) {
            compose.onAllNodesWithText(renamed).fetchSemanticsNodes().isEmpty()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun addAndEditDataFileThenRunWithIt() {
        startNewScript()
        val script = "plot 'points.dat' using 1:2 with linespoints\n"
        compose.onNodeWithTag("script-editor").performTextReplacement(script)
        compose.waitForIdle()

        compose.onNodeWithTag("data-files-button").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("add-data-file"), timeoutMillis = 5_000L)
        compose.onNodeWithTag("add-data-file").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("datafile-name"), timeoutMillis = 5_000L)
        compose.onNodeWithTag("datafile-name").performTextReplacement("points.dat")
        compose.onNodeWithTag("datafile-content").performTextReplacement("0 0\n1 1\n2 4\n")
        compose.onNodeWithTag("datafile-save").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("edit-data-file-points.dat"), timeoutMillis = 5_000L)

        compose.onNodeWithTag("edit-data-file-points.dat").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("datafile-content"), timeoutMillis = 5_000L)
        compose.onNodeWithTag("datafile-content").performTextReplacement("0 0\n1 1\n2 4\n3 9\n")
        compose.onNodeWithTag("datafile-save").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("edit-data-file-points.dat"), timeoutMillis = 5_000L)

        compose.onNodeWithTag("data-files-done").performClick()
        compose.waitUntil(timeoutMillis = 5_000L) {
            compose.onAllNodesWithTag("data-files-done").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithTag("run-button").performClick()
        compose.waitUntilAtLeastOneExists(
            hasContentDescription(previewDescription),
            timeoutMillis = 20_000L,
        )
        compose.onNodeWithContentDescription(previewDescription).assertExists()
        // The graph opens on its own tab, separate from the script editor.
        compose.onNodeWithTag("script-editor").assertDoesNotExist()
        compose.onNodeWithTag("nav-playground").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("script-editor"), timeoutMillis = 5_000L)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun openingAnExampleWithUnsavedChangesAsksToReplace() {
        startNewScript()
        compose.onNodeWithTag("script-editor").performTextReplacement("plot cos(x)\n")
        compose.waitForIdle()
        compose.onNodeWithText("Unsaved changes").assertExists()

        compose.onNodeWithTag("nav-examples").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("open-example-sine-cosine"), timeoutMillis = 10_000L)
        compose.onNodeWithTag("open-example-sine-cosine").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("confirm-open-example"), timeoutMillis = 5_000L)
        compose.onNodeWithTag("confirm-open-example").performClick()

        compose.waitUntilAtLeastOneExists(hasTestTag("script-editor"), timeoutMillis = 10_000L)
        compose.waitForIdle()
        compose.onNodeWithText("Sine and cosine").assertExists()
        compose.onNodeWithTag("script-editor")
            .assertTextContains("set title \"Sine and cosine\"", substring = true)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun runHistoryRestoresTheEarlierScriptAfterConfirmation() {
        startNewScript()
        compose.onNodeWithTag("script-editor").performTextReplacement("plot sin(x)\n")
        compose.waitForIdle()
        compose.onNodeWithTag("run-button").performClick()
        compose.waitUntilAtLeastOneExists(
            hasContentDescription(previewDescription),
            timeoutMillis = 20_000L,
        )

        // Return to the Playground to edit, then open the separate Graph tab to
        // see the earlier run marked stale.
        compose.onNodeWithTag("nav-playground").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("script-editor"), timeoutMillis = 5_000L)
        compose.onNodeWithTag("script-editor").performTextReplacement("plot cos(x)\n")
        compose.waitForIdle()
        compose.onNodeWithTag("nav-graph").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Earlier run", substring = true), timeoutMillis = 5_000L)

        compose.onNodeWithTag("nav-playground").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("run-button"), timeoutMillis = 5_000L)
        compose.onNodeWithTag("run-button").performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription(previewDescription), timeoutMillis = 20_000L)
        compose.waitUntil(timeoutMillis = 20_000L) {
            compose.onAllNodesWithText("Earlier run", substring = true).fetchSemanticsNodes().isEmpty()
        }

        compose.onNodeWithTag("nav-playground").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("more-actions"), timeoutMillis = 5_000L)
        compose.onNodeWithTag("more-actions").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("menu-run-history"), timeoutMillis = 5_000L)
        compose.onNodeWithTag("menu-run-history").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("restore-run-1"), timeoutMillis = 5_000L)
        compose.onNodeWithTag("restore-run-1").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("confirm-restore-history"), timeoutMillis = 5_000L)
        compose.onNodeWithTag("confirm-restore-history").performClick()

        compose.waitForIdle()
        compose.onNodeWithTag("script-editor")
            .assertTextContains("plot sin(x)", substring = true)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun syntaxSnippetIsInsertedAtTheCursor() {
        startNewScript()
        compose.onNodeWithTag("nav-syntax").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("syntax-category-PLOTTING"), timeoutMillis = 10_000L)
        compose.onNodeWithTag("syntax-category-PLOTTING").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("insert-snippet-plot-sin"), timeoutMillis = 10_000L)
        compose.onNodeWithTag("insert-snippet-plot-sin").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("script-editor"), timeoutMillis = 10_000L)
        compose.waitForIdle()
        compose.onNodeWithTag("script-editor")
            .assertTextContains("plot sin(x)", substring = true)
    }

    @OptIn(ExperimentalTestApi::class)
    private fun runAndOpenGraph(script: String) {
        compose.onNodeWithTag("script-editor").performTextReplacement(script)
        compose.waitForIdle()
        compose.onNodeWithTag("run-button").performClick()
        compose.waitUntilAtLeastOneExists(
            hasContentDescription(previewDescription),
            timeoutMillis = 20_000L,
        )
        compose.waitForIdle()
    }

    @OptIn(ExperimentalTestApi::class)
    private fun waitForExactRange(label: String) {
        compose.waitUntilAtLeastOneExists(hasText(label), timeoutMillis = 20_000L)
        compose.waitForIdle()
    }

    @OptIn(ExperimentalTestApi::class)
    private fun waitForRangeToLeave(label: String) {
        compose.waitUntil(timeoutMillis = 20_000L) {
            compose.onAllNodesWithText(label).fetchSemanticsNodes().isEmpty()
        }
        compose.waitForIdle()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun graphTabZoomsOutGesturesAndResetsWithRealRerenders() {
        startNewScript()
        runAndOpenGraph("set xrange [-2:2]\nset yrange [-2:2]\nplot sin(x) with lines\n")
        val initialLabel = "x -2..2 · y -2..2"
        val zoomedLabel = "x -2.5..2.5 · y -2.5..2.5"
        waitForExactRange(initialLabel)
        compose.onNodeWithContentDescription("Reset view").assertIsNotEnabled()
        val initialImage = compose.onNodeWithContentDescription(previewDescription)
            .captureToImage()
            .asAndroidBitmap()

        // Zooming out asks gnuplot for a wider axis window and re-renders.
        compose.onNodeWithContentDescription("Zoom out").performClick()
        waitForExactRange(zoomedLabel)
        compose.onNodeWithContentDescription("Reset view").assertIsEnabled()
        compose.onNodeWithContentDescription("Zoom in").assertIsEnabled()
        val zoomedImage = compose.onNodeWithContentDescription(previewDescription)
            .captureToImage()
            .asAndroidBitmap()
        assertFalse("zooming out must visibly change the graph", initialImage.sameAs(zoomedImage))

        compose.onNodeWithContentDescription("Reset view").performClick()
        waitForExactRange(initialLabel)
        compose.onNodeWithContentDescription("Reset view").assertIsNotEnabled()
        val resetImage = compose.onNodeWithContentDescription(previewDescription)
            .captureToImage()
            .asAndroidBitmap()
        assertFalse("reset must restore the initial graph", resetImage.sameAs(zoomedImage))

        // Pinching the graph triggers a real re-render around the pinch center.
        compose.onNodeWithContentDescription(previewDescription).performTouchInput {
            val c = center
            pinch(
                start0 = c + Offset(-80f, 0f),
                end0 = c + Offset(-200f, 0f),
                start1 = c + Offset(80f, 0f),
                end1 = c + Offset(200f, 0f),
                durationMillis = 400L,
            )
        }
        waitForRangeToLeave(initialLabel)
        compose.onNodeWithContentDescription("Reset view").assertIsEnabled()
        val pinchedImage = compose.onNodeWithContentDescription(previewDescription)
            .captureToImage()
            .asAndroidBitmap()
        assertFalse("pinching must visibly change the graph", resetImage.sameAs(pinchedImage))

        compose.onNodeWithContentDescription("Reset view").performClick()
        waitForExactRange(initialLabel)

        // Dragging pans the axis window, also via a fresh gnuplot render.
        compose.onNodeWithContentDescription(previewDescription).performTouchInput {
            swipeLeft(startX = right - 40f, endX = left + 40f, durationMillis = 300L)
        }
        waitForRangeToLeave(initialLabel)
        compose.onNodeWithContentDescription("Reset view").assertIsEnabled()
        val pannedImage = compose.onNodeWithContentDescription(previewDescription)
            .captureToImage()
            .asAndroidBitmap()
        assertFalse("dragging must visibly pan the graph", resetImage.sameAs(pannedImage))

        compose.onNodeWithContentDescription("Reset view").performClick()
        waitForExactRange(initialLabel)
        compose.onNodeWithContentDescription("Reset view").assertIsNotEnabled()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun themeToggleSwitchesAndPersistsChoice() {
        compose.waitUntilAtLeastOneExists(hasTestTag("theme-toggle"), timeoutMillis = 10_000L)
        val prefs = ApplicationProvider.getApplicationContext<Application>()
            .getSharedPreferences("gnuplatz_theme", Context.MODE_PRIVATE)
        val startedDark = compose.onAllNodes(
            androidx.compose.ui.test.hasContentDescription("Switch to light theme"),
        ).fetchSemanticsNodes().isNotEmpty()

        compose.onNodeWithTag("theme-toggle").performClick()
        compose.waitForIdle()
        val expected = if (startedDark) "LIGHT" else "DARK"
        assertTrue(
            "theme choice should be persisted, got ${prefs.getString("mode", null)}",
            prefs.getString("mode", null) == expected,
        )
        val newDescription = if (startedDark) "Switch to dark theme" else "Switch to light theme"
        compose.onNodeWithContentDescription(newDescription).assertExists()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun quickKeysAndOfflineAiWriteUpdateTheScript() {
        startNewScript()
        compose.onNodeWithTag("quick-key-0").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("script-editor")
            .assertTextContains("plot sin(x)", substring = true)

        compose.onNodeWithTag("ai-write-button").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("ai-write-prompt"), timeoutMillis = 5_000L)
        compose.onNodeWithTag("ai-write-prompt").performTextReplacement("contour map")
        compose.waitUntilAtLeastOneExists(hasText("3D contour map", substring = true), timeoutMillis = 5_000L)
        compose.onNodeWithTag("ai-write-apply").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("script-editor")
            .assertTextContains("splot", substring = true)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun dataFilePlotButtonLoadsRunsAndOpensGraph() {
        startNewScript()
        compose.onNodeWithTag("data-files-button").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("add-data-file"), timeoutMillis = 5_000L)
        compose.onNodeWithTag("add-data-file").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("datafile-name"), timeoutMillis = 5_000L)
        compose.onNodeWithTag("datafile-name").performTextReplacement("points.dat")
        compose.onNodeWithTag("datafile-content").performTextReplacement("0 0\n1 1\n2 4\n3 9\n")
        compose.onNodeWithTag("datafile-save").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("plot-data-file-points.dat"), timeoutMillis = 5_000L)
        compose.onNodeWithTag("plot-data-file-points.dat").performClick()
        compose.waitUntilAtLeastOneExists(
            hasContentDescription(previewDescription),
            timeoutMillis = 20_000L,
        )
        compose.onNodeWithTag("script-editor").assertDoesNotExist()
        compose.onNodeWithTag("graph-range").assertExists()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun nonNavigableScriptDisablesGraphNavigationControls() {
        startNewScript()
        val multiplot = BuiltInExamples.find("multiplot-dashboard")!!.script
        runAndOpenGraph(multiplot)
        compose.waitUntilAtLeastOneExists(
            hasText("Zoom and pan need a single plot script.", substring = true),
            timeoutMillis = 10_000L,
        )
        compose.onNodeWithTag("graph-range").assertExists()
        compose.onNodeWithContentDescription("Zoom out").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Zoom in").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Reset view").assertIsNotEnabled()
        assertTrue(
            compose.onAllNodesWithTag("graph-updating").fetchSemanticsNodes().isEmpty(),
        )
    }
}
