package com.gnuplatz.ui

import android.graphics.BitmapFactory
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import androidx.lifecycle.Lifecycle
import com.gnuplatz.app.MainActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/**
 * End-to-end UI test on the real MainActivity: load the damped-oscillation
 * example from the Examples tab, reset run options to the standard canvas, run
 * it with the packaged gnuplot, then export the PNG through the system
 * DocumentsUI picker.
 *
 * The test gives the document a unique file name in the picker so a file left
 * by an earlier run can never satisfy (or block) the save. DocumentsUI owns the
 * saved document (not this app), so the test reads it back through shell `cat`
 * instead of querying MediaStore under scoped storage.
 */
@RunWith(AndroidJUnit4::class)
class EngineDemoFlowTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val previewDescription = "Gnuplot graph preview. Pinch to zoom and drag to pan."
    private var exportName: String? = null

    private fun shellBytes(command: String): ByteArray {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        return automation.executeShellCommand(command).use { descriptor ->
            ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
                ByteArrayOutputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                    }
                    output.toByteArray()
                }
            }
        }
    }

    @After
    fun cleanUpExport() {
        val name = exportName ?: return
        runCatching { shellBytes("rm -f /sdcard/Download/$name") }
        // Also drop the MediaStore row if this app happens to own it.
        runCatching {
            InstrumentationRegistry.getInstrumentation().targetContext.contentResolver.delete(
                android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                "${android.provider.MediaStore.Downloads.DISPLAY_NAME} = ?",
                arrayOf(name),
            )
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun runExampleThenExportPngThroughDocumentsUi() {
        compose.waitUntilAtLeastOneExists(hasTestTag("nav-examples"), timeoutMillis = 10_000L)
        compose.onNodeWithTag("nav-examples").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("open-example-damped-oscillation"), timeoutMillis = 10_000L)
        compose.onNodeWithTag("open-example-damped-oscillation").performClick()
        compose.waitForIdle()
        if (compose.onAllNodesWithTag("confirm-open-example").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithTag("confirm-open-example").performClick()
        }
        compose.waitUntilAtLeastOneExists(hasTestTag("script-editor"), timeoutMillis = 10_000L)

        // Pin the canvas and time limit so a persisted draft from an earlier
        // test cannot change the expected PNG dimensions.
        compose.onNodeWithTag("run-options-button").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Standard · 800 × 600"), timeoutMillis = 5_000L)
        compose.onNodeWithText("Standard · 800 × 600").performClick()
        compose.onNodeWithText("5 s").performClick()
        compose.onNodeWithTag("options-apply").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("run-button").performClick()
        compose.waitUntilAtLeastOneExists(
            hasContentDescription(previewDescription),
            timeoutMillis = 20_000L,
        )
        compose.onNodeWithContentDescription(previewDescription).assertExists()
        compose.onNodeWithText("Save PNG").assertExists()

        compose.onNodeWithText("Save PNG").performClick()

        // DocumentsUI opens in Downloads with "gnuplatz-graph.png" prefilled.
        // Replace it with a unique name before pressing SAVE.
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val name = "gnuplatz-test-${System.currentTimeMillis()}.png"
        exportName = name
        val nameField = device.wait(
            Until.findObject(By.res("android:id/title").clazz("android.widget.EditText")),
            15_000L,
        )
        assertNotNull("DocumentsUI file-name field did not appear", nameField)
        nameField!!.text = name
        val save = device.wait(Until.findObject(By.res("android:id/button1")), 5_000L)
        assertNotNull("DocumentsUI SAVE button did not appear", save)
        save!!.click()

        // The app resumes and reports success through its snackbar. Wait for the
        // activity first: waitUntilAtLeastOneExists() throws if the Compose
        // hierarchy has not been re-attached yet after DocumentsUI closes.
        compose.waitUntil(timeoutMillis = 15_000L) {
            compose.activityRule.scenario.state == Lifecycle.State.RESUMED
        }
        compose.waitUntilAtLeastOneExists(hasText("PNG graph exported."), timeoutMillis = 10_000L)

        // The FUSE view of Downloads can lag a moment behind the SAF write.
        var saved = ByteArray(0)
        // executeShellCommand() tokenizes with Runtime.exec(), so pass plain
        // space-separated arguments without shell quoting or redirection.
        for (attempt in 0 until 30) {
            saved = shellBytes("cat /sdcard/Download/$name")
            if (saved.isNotEmpty()) break
            Thread.sleep(200L)
        }
        if (saved.isEmpty()) {
            val listing = shellBytes("ls -la /sdcard/Download/").decodeToString()
            throw AssertionError("exported PNG '$name' could not be read; Downloads:\n$listing")
        }
        assertTrue("exported PNG is too small: ${saved.size} bytes", saved.size > 5_000)
        assertTrue(
            "saved file is not a PNG",
            saved[0] == 0x89.toByte() && saved[1] == 'P'.code.toByte() &&
                saved[2] == 'N'.code.toByte() && saved[3] == 'G'.code.toByte(),
        )
        val bitmap = BitmapFactory.decodeByteArray(saved, 0, saved.size)
        assertNotNull("exported PNG does not decode", bitmap)
        assertEquals(1600, bitmap!!.width)
        assertEquals(1200, bitmap.height)
    }
}
