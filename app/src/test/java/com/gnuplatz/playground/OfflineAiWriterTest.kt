package com.gnuplatz.playground

import com.gnuplatz.content.BuiltInExamples
import com.gnuplatz.content.OfflineAiWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineAiWriterTest {
    @Test
    fun routesCommonPromptsToValidBundledTemplates() {
        assertEquals("log-scale", OfflineAiWriter.suggest("draw a log scale plot").id)
        assertEquals("surface-saddle", OfflineAiWriter.suggest("show a 3D surface").id)
        assertEquals("contour-map", OfflineAiWriter.suggest("contour map").id)
        assertEquals("polar-rose", OfflineAiWriter.suggest("polar rose").id)
        assertEquals("data-linear-fit", OfflineAiWriter.suggest("scatter fit").id)
        assertEquals("damped-oscillation", OfflineAiWriter.suggest("   ").id)
    }

    @Test
    fun everySuggestionRouteResolvesToBundledExample() {
        for (prompt in OfflineAiWriter.promptSuggestions) {
            val example = OfflineAiWriter.suggest(prompt)
            assertNotNull(prompt, BuiltInExamples.find(example.id))
            assertTrue(prompt, example.script.isNotBlank())
        }
    }
}
