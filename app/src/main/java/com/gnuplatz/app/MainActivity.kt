package com.gnuplatz.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.gnuplatz.ui.EngineDemoRoute
import com.gnuplatz.ui.theme.GnuplatzTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GnuplatzTheme {
                EngineDemoRoute()
            }
        }
    }
}
