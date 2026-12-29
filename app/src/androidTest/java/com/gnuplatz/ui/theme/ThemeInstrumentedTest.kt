package com.gnuplatz.ui.theme

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemeInstrumentedTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @After
    fun cleanUp() {
        context.getSharedPreferences(ThemeController.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun toggleSwitchesModeAndPersistsForNextLaunch() {
        val prefs = context.getSharedPreferences(ThemeController.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val first = ThemeController(context)
        assertEquals(ThemeMode.SYSTEM, first.mode)

        first.toggle(currentlyDark = false)
        assertEquals(ThemeMode.DARK, first.mode)
        assertEquals("DARK", prefs.getString("mode", null))

        val reopened = ThemeController(context)
        assertEquals(ThemeMode.DARK, reopened.mode)

        reopened.toggle(currentlyDark = true)
        assertEquals(ThemeMode.LIGHT, reopened.mode)
        assertEquals(ThemeMode.LIGHT, ThemeController(context).mode)
    }
}
