package com.gnuplatz.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.gnuplatz.ui.GnuplatzApp
import com.gnuplatz.ui.theme.GnuplatzTheme
import com.gnuplatz.ui.theme.LocalThemeController
import com.gnuplatz.ui.theme.ThemeController

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val themeController = remember { ThemeController(context) }
            GnuplatzTheme(themeMode = themeController.mode) {
                CompositionLocalProvider(LocalThemeController provides themeController) {
                    GnuplatzApp()
                }
            }
        }
    }
}
