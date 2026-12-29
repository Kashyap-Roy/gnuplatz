package com.gnuplatz.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag

/** User-selectable appearance. The default follows the Android system setting. */
enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    ;

    companion object {
        fun fromStored(name: String?): ThemeMode =
            entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

/**
 * Persisted manual theme choice. The prominent top-bar toggle always switches
 * directly between light and dark, like the reference Gnuplot Studio app.
 */
class ThemeController(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var mode: ThemeMode by mutableStateOf(ThemeMode.fromStored(prefs.getString(KEY_MODE, null)))
        private set

    fun chooseMode(mode: ThemeMode) {
        this.mode = mode
        prefs.edit().putString(KEY_MODE, mode.name).apply()
    }

    fun toggle(currentlyDark: Boolean) {
        chooseMode(if (currentlyDark) ThemeMode.LIGHT else ThemeMode.DARK)
    }

    companion object {
        const val PREFS_NAME = "gnuplatz_theme"
        private const val KEY_MODE = "mode"
    }
}

val LocalThemeController = staticCompositionLocalOf<ThemeController?> { null }

/** True when the effective app theme is dark, including the rendered graph. */
val LocalGnuplatzDark = staticCompositionLocalOf { false }

/** Brand + graph colours shared by the graph surface and the gnuplot output. */
object GraphPalette {
    val DarkBackground = Color(0xFF0B1220)
    val LightBackground = Color(0xFFFFFFFF)
    val DarkSeries = listOf(
        Color(0xFF2DD4BF),
        Color(0xFFFBBF24),
        Color(0xFFF472B6),
        Color(0xFF60A5FA),
        Color(0xFFA3E635),
        Color(0xFFC084FC),
        Color(0xFFF87171),
        Color(0xFF22D3EE),
    )
    val LightSeries = listOf(
        Color(0xFF0D9488),
        Color(0xFFD97706),
        Color(0xFFDB2777),
        Color(0xFF2563EB),
        Color(0xFF65A30D),
        Color(0xFF9333EA),
        Color(0xFFDC2626),
        Color(0xFF0891B2),
    )

    fun series(dark: Boolean): List<Color> = if (dark) DarkSeries else LightSeries

    fun parseHex(hex: String?, fallback: Color): Color {
        val raw = hex?.trim()?.removePrefix("#") ?: return fallback
        return when (raw.length) {
            3 -> runCatching {
                val r = raw[0].digitToInt(16) * 17
                val g = raw[1].digitToInt(16) * 17
                val b = raw[2].digitToInt(16) * 17
                Color(r, g, b)
            }.getOrDefault(fallback)
            6 -> runCatching { Color(0xFF000000L or raw.toLong(16)) }.getOrDefault(fallback)
            8 -> runCatching { Color(raw.toLong(16)) }.getOrDefault(fallback)
            else -> fallback
        }
    }
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF0F766E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCCFBF1),
    onPrimaryContainer = Color(0xFF042F2E),
    secondary = Color(0xFF475569),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2E8F0),
    onSecondaryContainer = Color(0xFF0F172A),
    tertiary = Color(0xFFC2410C),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFEDD5),
    onTertiaryContainer = Color(0xFF431407),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF450A0A),
    background = Color(0xFFF4F8FB),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFFCBD5E1),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8FBFD),
    surfaceContainer = Color(0xFFEEF4F8),
    surfaceContainerHigh = Color(0xFFE6EEF5),
    surfaceContainerHighest = Color(0xFFDCE6EF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF042F2E),
    primaryContainer = Color(0xFF115E59),
    onPrimaryContainer = Color(0xFFCCFBF1),
    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = Color(0xFF1E293B),
    onSecondaryContainer = Color(0xFFCBD5E1),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF451A03),
    tertiaryContainer = Color(0xFF78350F),
    onTertiaryContainer = Color(0xFFFEF3C7),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2),
    background = Color(0xFF08111F),
    onBackground = Color(0xFFE2E8F0),
    surface = Color(0xFF0B1628),
    onSurface = Color(0xFFE2E8F0),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF64748B),
    outlineVariant = Color(0xFF1E293B),
    surfaceContainerLowest = Color(0xFF060D18),
    surfaceContainerLow = Color(0xFF0C182B),
    surfaceContainer = Color(0xFF0F1D33),
    surfaceContainerHigh = Color(0xFF15243D),
    surfaceContainerHighest = Color(0xFF1C2F4A),
)

/* Backwards-compatible boolean overload used by preview tests and previews. */
@Composable
fun GnuplatzTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalGnuplatzDark provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            content = content,
        )
    }
}

@Composable
fun GnuplatzTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    CompositionLocalProvider(LocalGnuplatzDark provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            content = content,
        )
    }
}

@Composable
fun ThemeToggleButton(modifier: Modifier = Modifier) {
    val controller = LocalThemeController.current ?: return
    val dark = LocalGnuplatzDark.current
    IconButton(
        onClick = { controller.toggle(dark) },
        modifier = modifier.testTag("theme-toggle"),
    ) {
        Icon(
            imageVector = if (dark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
            contentDescription = if (dark) "Switch to light theme" else "Switch to dark theme",
            tint = if (dark) Color(0xFFFBBF24) else MaterialTheme.colorScheme.primary,
        )
    }
}
