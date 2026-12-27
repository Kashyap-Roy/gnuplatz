package com.gnuplatz.playground

import com.gnuplatz.content.BuiltInExamples
import com.gnuplatz.content.GnuplotReference
import com.gnuplatz.content.ExampleCategory
import com.gnuplatz.content.ReferenceCategory
import com.gnuplatz.data.CanvasPreset
import com.gnuplatz.data.DataFile
import com.gnuplatz.data.DataFileRules
import com.gnuplatz.data.DataFilesCodec
import com.gnuplatz.data.RunOptions
import com.gnuplatz.data.ScriptTitleRules
import com.gnuplatz.data.formatByteCount
import com.gnuplatz.engine.EngineLimits
import com.gnuplatz.ui.playground.EditHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaygroundLogicTest {
    @Test
    fun dataFileNamesFollowEngineRules() {
        assertNull(DataFileRules.validateName("points.dat"))
        assertNull(DataFileRules.validateName("A-1_2.csv"))
        assertNull(DataFileRules.validateName("a".repeat(64)))

        val bad = listOf(
            "", "a b.dat", "-leading.dat", ".hidden", "../escape.dat", "sub/dir.dat",
            "a".repeat(65), "out.svg", "OUT.SVG", "script.gp", "Script.GP", "caf\u00e9.dat",
        )
        for (name in bad) {
            assertNotNull("'$name' should be rejected", DataFileRules.validateName(name))
        }
    }

    @Test
    fun duplicateNamesAreCaseInsensitiveAndRenameExclusionWorks() {
        val existing = setOf("Data.dat", "other.txt")
        assertNotNull(DataFileRules.validateName("data.dat", existing))
        assertNotNull(DataFileRules.validateName("DATA.DAT", existing))
        assertNull(DataFileRules.validateName("renamed.dat", existing))
        // A data-file editor excludes the file being renamed from existing names.
        val others = existing.filterNot { it == "Data.dat" }.toSet()
        assertNull(DataFileRules.validateName("data.dat", others))
    }

    @Test
    fun totalSizeUsesUtf8AndEnforcesTwoMiBBudget() {
        val a = DataFile("a.dat", "abc")
        val unicode = DataFile("u.dat", "\u00e9")
        assertEquals(3, a.byteSize)
        assertEquals(2, unicode.byteSize)
        assertEquals(5, DataFileRules.totalBytes(listOf(a, unicode)))

        val under = listOf(DataFile("big.dat", "x".repeat(DataFileRules.MAX_TOTAL_BYTES)))
        assertNull(DataFileRules.validateTotalBytes(under))
        val over = under + DataFile("one-more.dat", "y")
        val error = DataFileRules.validateTotalBytes(over)
        assertNotNull(error)
        assertTrue(error!!.contains("2 MiB"))
        assertTrue(DataFileRules.totalBytes(over) > DataFileRules.MAX_TOTAL_BYTES)
    }

    @Test
    fun dataFilesCodecRoundTripsAndToleratesBadInput() {
        val files = listOf(
            DataFile("points.dat", "0 0\n1 1\n"),
            DataFile("quoted.csv", "name,value\n\"a,b\",2\n\u00e9,3\n"),
        )
        assertEquals(files, DataFilesCodec.decode(DataFilesCodec.encode(files)))
        assertEquals(emptyList<DataFile>(), DataFilesCodec.decode(null))
        assertEquals(emptyList<DataFile>(), DataFilesCodec.decode(""))
        assertEquals(emptyList<DataFile>(), DataFilesCodec.decode("not-json"))
        assertEquals(emptyList<DataFile>(), DataFilesCodec.decode("[{\"name\":\"\"},{\"content\":\"x\"}]"))
    }

    @Test
    fun byteFormattingIsHumanReadable() {
        assertEquals("0 B", formatByteCount(0))
        assertEquals("999 B", formatByteCount(999))
        assertEquals("1.0 KiB", formatByteCount(1024))
        assertEquals("1.50 MiB", formatByteCount(1024 * 1024 + 512 * 1024))
    }

    @Test
    fun runOptionsMapToEngineLimitsAndRejectBadValues() {
        val defaults = RunOptions()
        assertEquals(CanvasPreset.STANDARD, defaults.canvas)
        assertEquals(5_000L, defaults.timeoutMs)
        val limits = defaults.toLimits()
        assertEquals(800, limits.graphWidth)
        assertEquals(600, limits.graphHeight)
        assertEquals(5_000L, limits.timeoutMs)

        val tall = RunOptions(canvas = CanvasPreset.TALL, timeoutMs = 10_000L).toLimits()
        assertEquals(720, tall.graphWidth)
        assertEquals(960, tall.graphHeight)
        assertEquals(10_000L, tall.timeoutMs)
        assertEquals(256L * 1024 * 1024, tall.memoryBytes)
        assertEquals(4 * 1024 * 1024, tall.maxOutputBytes)

        assertEquals(
            RunOptions(canvas = CanvasPreset.TALL, timeoutMs = 10_000L),
            RunOptions.fromStored("TALL", 10_000L),
        )
        assertEquals(RunOptions.DEFAULT_TIMEOUT_MS, RunOptions.fromStored("bogus", 99_999L).timeoutMs)
        assertEquals(CanvasPreset.STANDARD, RunOptions.fromStored("bogus", 3_000L).canvas)

        val bad = runCatching { RunOptions(timeoutMs = 123L) }.isFailure
        assertTrue("unsupported timeout should throw", bad)
    }

    @Test
    fun scriptTitlesValidateAndNormalize() {
        assertNull(ScriptTitleRules.validate("Damped oscillation"))
        assertNotNull(ScriptTitleRules.validate("   "))
        assertNotNull(ScriptTitleRules.validate("a".repeat(ScriptTitleRules.MAX_LENGTH + 1)))
        assertNotNull(ScriptTitleRules.validate("two\nlines"))
        assertEquals("Tidy title", ScriptTitleRules.normalize("  Tidy title  "))
    }

    @Test
    fun editHistoryCoalescesTypingBursts() {
        val history = EditHistory(coalesceWindowMs = 800L)
        assertFalse(history.canUndo)
        assertNull(history.undo(EditHistory.Snapshot("", 0, 0)))

        history.record(EditHistory.Snapshot("", 0, 0), now = 1_000L)
        history.record(EditHistory.Snapshot("a", 1, 1), now = 1_200L)
        history.record(EditHistory.Snapshot("ab", 2, 2), now = 1_900L)
        // Pause longer than the window: the next keystroke starts a new step.
        history.record(EditHistory.Snapshot("abc", 3, 3), now = 2_800L)

        val first = history.undo(EditHistory.Snapshot("abcd", 4, 4))
        assertEquals("abc", first!!.text)
        assertTrue(history.canRedo)
        val second = history.undo(first)
        assertEquals("", second!!.text)
        assertNull(history.undo(second))
        assertFalse(history.canUndo)
    }

    @Test
    fun editHistoryRedoAndBarriersBehave() {
        val history = EditHistory()
        history.record(EditHistory.Snapshot("one", 3, 3), now = 1_000L, mergeWithPrevious = false)
        history.record(EditHistory.Snapshot("two", 3, 3), now = 1_100L, mergeWithPrevious = false)
        val undo1 = history.undo(EditHistory.Snapshot("three", 5, 5))!!
        assertEquals("two", undo1.text)
        val undo2 = history.undo(undo1)!!
        assertEquals("one", undo2.text)
        assertNull(history.undo(undo2))

        val redo1 = history.redo(undo2)!!
        assertEquals("two", redo1.text)
        assertEquals("three", history.redo(redo1)!!.text)
        assertFalse(history.canRedo)

        // A new edit after undo clears the redo branch.
        val back = history.undo(EditHistory.Snapshot("three", 5, 5))!!
        assertEquals("two", back.text)
        history.record(back, now = 5_000L, mergeWithPrevious = false)
        assertFalse(history.canRedo)
    }

    @Test
    fun editHistoryIsBounded() {
        val history = EditHistory(maxEntries = 2)
        for (i in 1..5) {
            history.record(EditHistory.Snapshot("v$i", 2, 2), now = i * 5_000L, mergeWithPrevious = false)
        }
        val one = history.undo(EditHistory.Snapshot("current", 7, 7))!!
        val two = history.undo(one)!!
        assertNull(history.undo(two))
        assertEquals("v5", one.text)
        assertEquals("v4", two.text)
    }

    @Test
    fun fitExampleSuppressesTheSandboxedLogFile() {
        val fit = BuiltInExamples.find("data-linear-fit")!!
        assertTrue("fit example must disable its log file under the sandbox", fit.script.contains("set fit nologfile"))
        assertTrue(fit.dataFiles.any { it.name == "scatter.dat" })
    }

    @Test
    fun builtInCatalogIsValidAndWithinEngineLimits() {
        val limits = EngineLimits()
        assertTrue(BuiltInExamples.all.size >= 12)
        assertEquals(BuiltInExamples.all.size, BuiltInExamples.all.map { it.id }.toSet().size)
        assertEquals(BuiltInExamples.all.size, BuiltInExamples.all.map { it.title }.toSet().size)
        assertEquals(ExampleCategory.entries.toSet(), BuiltInExamples.all.map { it.category }.toSet())

        val dataCategories = setOf("data-errorbars", "data-linear-fit", "data-bars", "data-time-series")
        for (example in BuiltInExamples.all) {
            assertTrue("${example.id} script blank", example.script.isNotBlank())
            assertTrue(
                "${example.id} script too large",
                example.script.toByteArray(Charsets.UTF_8).size <= limits.maxScriptBytes,
            )
            assertTrue("${example.id} summary blank", example.summary.isNotBlank())
            val fileNames = example.dataFiles.map { it.name }
            assertEquals("${example.id} has duplicate data names", fileNames.size, fileNames.toSet().size)
            for (file in example.dataFiles) {
                assertNull("${example.id}: bad data name ${file.name}", DataFileRules.validateName(file.name))
            }
            assertTrue(
                "${example.id} data too large",
                DataFileRules.totalBytes(example.dataFiles) <= limits.maxDataBytes,
            )
            if (example.id in dataCategories) {
                assertTrue("${example.id} should carry a data file", example.dataFiles.isNotEmpty())
            }
            assertEquals(example, BuiltInExamples.find(example.id))
        }
    }

    @Test
    fun referenceCatalogIsUniqueAndComplete() {
        assertTrue(GnuplotReference.snippets.size >= 20)
        assertEquals(GnuplotReference.snippets.size, GnuplotReference.snippets.map { it.id }.toSet().size)
        assertEquals(ReferenceCategory.entries.toSet(), GnuplotReference.snippets.map { it.category }.toSet())
        for (snippet in GnuplotReference.snippets) {
            assertTrue(snippet.title.isNotBlank())
            assertTrue("${snippet.id} syntax blank", snippet.syntax.isNotBlank())
            assertTrue("${snippet.id} description blank", snippet.description.isNotBlank())
            assertEquals(snippet, GnuplotReference.find(snippet.id))
        }
    }
}
