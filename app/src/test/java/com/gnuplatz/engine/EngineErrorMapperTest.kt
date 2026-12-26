package com.gnuplatz.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineErrorMapperTest {
    private val preamble = 4

    @Test
    fun scriptErrorLineIsRelativeToUserScript() {
        val log = """
            WARNING: Plotting with 'unknown' terminal.
            No output will be generated. Please select a terminal with 'set terminal'.

            this_is_not_a_command
            ^
            "script.gp" line 9: invalid command
        """.trimIndent()
        val error = EngineErrorMapper.mapProcessFailure(log, 1, preamble)
        assertEquals(EngineErrorKind.SCRIPT, error.kind)
        assertEquals(5, error.line)
        assertEquals("invalid command", error.summary)
        assertEquals(1, error.exitCode)
        assertTrue(error.detail.contains("this_is_not_a_command"))
    }

    @Test
    fun errorInManagedPreambleHasNoUserLine() {
        val log = "\"script.gp\" line 2: invalid command\n"
        val error = EngineErrorMapper.mapProcessFailure(log, 1, preamble)
        assertEquals(EngineErrorKind.SCRIPT, error.kind)
        assertNull(error.line)
    }

    @Test
    fun missingDataFilePrefersTheCannotOpenMessage() {
        val log = """
            "script.gp" line 6: warning: Cannot find or open file "points.dat"
            "script.gp" line 6: No data in plot
        """.trimIndent()
        val error = EngineErrorMapper.mapProcessFailure(log, 1, preamble)
        assertEquals(EngineErrorKind.DATA, error.kind)
        assertEquals(2, error.line)
        assertEquals("Cannot find or open file \"points.dat\"", error.summary)
    }

    @Test
    fun outOfMemoryIsClassifiedAsMemoryLimit() {
        val log = "\"script.gp\" line 3: out of memory for init_array\n"
        val error = EngineErrorMapper.mapProcessFailure(log, 1, preamble)
        assertEquals(EngineErrorKind.MEMORY, error.kind)
        assertTrue(error.summary.contains("memory limit", ignoreCase = true))
    }

    @Test
    fun scudoFailureTextsAlsoMapToMemory() {
        val log = "scudo: Scudo ERROR: internal map failure (error desc=Out of memory)\n"
        val error = EngineErrorMapper.mapProcessFailure(log, 134, preamble)
        assertEquals(EngineErrorKind.MEMORY, error.kind)
    }

    @Test
    fun fileSizeKillIsOutputLimit() {
        val error = EngineErrorMapper.mapProcessFailure("File size limit exceeded\n", 153, preamble)
        assertEquals(EngineErrorKind.OUTPUT_TOO_LARGE, error.kind)
    }

    @Test
    fun sandboxMessagesAreTranslated() {
        val shell = EngineErrorMapper.mapProcessFailure("GNUPLATZ sandbox: shell access is disabled\n", 1, preamble)
        assertEquals(EngineErrorKind.SANDBOX, shell.kind)
        assertEquals("Shell access is disabled in GNUPLATZ.", shell.summary)

        val write = EngineErrorMapper.mapProcessFailure(
            "GNUPLATZ sandbox: write is restricted to out.svg: stolen.svg\n\nset output 'stolen.svg'\n",
            1,
            preamble,
        )
        assertEquals(EngineErrorKind.SANDBOX, write.kind)
        assertEquals("File writes are restricted to the managed SVG output.", write.summary)

        val read = EngineErrorMapper.mapProcessFailure(
            "GNUPLATZ sandbox: read outside the run directory is blocked: /etc/hosts\n" +
                "\"script.gp\" line 5: warning: Cannot find or open file \"/etc/hosts\"\n",
            1,
            preamble,
        )
        assertEquals(EngineErrorKind.SANDBOX, read.kind)
        assertEquals("Files outside this run's private workspace cannot be read.", read.summary)

        val pipe = EngineErrorMapper.mapProcessFailure(
            "GNUPLATZ sandbox: pipe input is disabled: <id\n",
            1,
            preamble,
        )
        assertEquals(EngineErrorKind.SANDBOX, pipe.kind)
        assertEquals("Shell command pipes are disabled in GNUPLATZ.", pipe.summary)
    }

    @Test
    fun timeoutAndLimitSummariesMentionTheirLimits() {
        assertTrue(EngineErrorMapper.timeout(5_000L, "").summary.contains("5.0 s"))
        assertTrue(EngineErrorMapper.outputTooLarge(4 * 1024 * 1024).summary.contains("4096 KiB"))
        assertTrue(EngineErrorMapper.logLimit(32 * 1024).summary.contains("32 KiB"))
        assertEquals(EngineErrorKind.TIMEOUT, EngineErrorMapper.timeout(1_000L, "").kind)
        assertEquals(EngineErrorKind.OUTPUT_TOO_LARGE, EngineErrorMapper.outputTooLarge(65_536).kind)
        assertEquals(EngineErrorKind.LOG_LIMIT, EngineErrorMapper.logLimit(4_096).kind)
    }

    @Test
    fun noOutputHandlesSandboxAndUnknownTerminal() {
        val sandbox = EngineErrorMapper.noOutput(0, "GNUPLATZ sandbox: shell access is disabled\n")
        assertEquals(EngineErrorKind.SANDBOX, sandbox.kind)

        val terminal = EngineErrorMapper.noOutput(
            0,
            "set terminal pngcairo\n ^\n\"script.gp\" line 1: warning: unknown or ambiguous terminal type\n",
        )
        assertEquals(EngineErrorKind.SCRIPT, terminal.kind)
        assertTrue(terminal.summary.contains("Only the SVG terminal"))

        val plain = EngineErrorMapper.noOutput(0, "")
        assertEquals(EngineErrorKind.SCRIPT, plain.kind)
        assertTrue(plain.summary.contains("without producing an SVG"))
    }

    @Test
    fun invalidSvgIsAScriptError() {
        val error = EngineErrorMapper.invalidSvg(0, "warning: something")
        assertEquals(EngineErrorKind.SCRIPT, error.kind)
        assertTrue(error.summary.contains("valid SVG"))
    }

    @Test
    fun cleanNormalizesLineEndingsAndPrompts() {
        val cleaned = EngineErrorMapper.clean("line one  \r\ngnuplot> Terminal type set to 'unknown'\r\nline two\r\n\r\n")
        assertEquals("line one\nline two", cleaned)
    }

    @Test
    fun warningsExtractFromPrefixedAndPlainLines() {
        val log = """
            "script.gp" line 1: warning: system() requires support for pipes
            warning: plain warning
            GNUPLATZ sandbox: shell access is disabled
            WARNING: Plotting with 'unknown' terminal.
            some normal text
        """.trimIndent()
        val warnings = EngineErrorMapper.extractWarnings(log)
        assertEquals(
            listOf("system() requires support for pipes", "plain warning", "shell access is disabled"),
            warnings,
        )
    }

    @Test
    fun limitsValidateTheirRange() {
        val limits = EngineLimits()
        assertEquals(5_000L, limits.timeoutMs)
        assertEquals(6, limits.cpuSeconds)
        assertEquals(2, EngineLimits(timeoutMs = 250L).cpuSeconds)

        val bad = listOf(
            { EngineLimits(timeoutMs = 10L) },
            { EngineLimits(memoryBytes = 1024L) },
            { EngineLimits(maxOutputBytes = 10) },
            { EngineLimits(graphWidth = 10) },
            { EngineLimits(graphHeight = 5000) },
        )
        for (create in bad) {
            val threw = runCatching { create() }.isFailure
            assertTrue("expected IllegalArgumentException", threw)
        }
    }
}
