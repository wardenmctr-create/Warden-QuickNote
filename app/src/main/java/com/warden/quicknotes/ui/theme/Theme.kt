package com.warden.quicknotes.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.warden.quicknotes.data.AppSettings
import com.warden.quicknotes.data.ThemeMode

data class Accent(val name: String, val color: Color)

val Accents = listOf(
    Accent("Mavi", Color(0xFF2F6FED)),
    Accent("Turkuaz", Color(0xFF00897B)),
    Accent("Mor", Color(0xFF6A4FD8)),
    Accent("Yeşil", Color(0xFF2E9D4F)),
    Accent("Turuncu", Color(0xFFE8710A)),
    Accent("Pembe", Color(0xFFD6336C)),
)

/** Not renk kategorileri. 0 = renk yok. */
data class NoteColor(val name: String, val light: Color, val dark: Color)

val NoteColors = listOf(
    NoteColor("Yok", Color.Unspecified, Color.Unspecified),
    NoteColor("Kırmızı", Color(0xFFFFD9D6), Color(0xFF5C2B29)),
    NoteColor("Turuncu", Color(0xFFFFE5C2), Color(0xFF614A19)),
    NoteColor("Sarı", Color(0xFFFFF6B8), Color(0xFF635D19)),
    NoteColor("Yeşil", Color(0xFFD8F5D0), Color(0xFF345920)),
    NoteColor("Turkuaz", Color(0xFFCDF3EC), Color(0xFF16504B)),
    NoteColor("Mavi", Color(0xFFD6E6FF), Color(0xFF2D4C7C)),
    NoteColor("Mor", Color(0xFFE9DDFF), Color(0xFF472E5B)),
    NoteColor("Gri", Color(0xFFE8EAED), Color(0xFF3C3F43)),
)

data class UiPrefs(
    val dark: Boolean,
    val lite: Boolean,
    val reduceMotion: Boolean,
    val highContrast: Boolean,
)

val LocalUiPrefs = staticCompositionLocalOf { UiPrefs(dark = false, lite = false, reduceMotion = false, highContrast = false) }

fun noteColor(index: Int, dark: Boolean): Color {
    val c = NoteColors.getOrNull(index) ?: return Color.Unspecified
    return if (dark) c.dark else c.light
}

@Composable
fun WardenTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (settings.theme) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    val accent = Accents.getOrElse(settings.accent) { Accents[0] }.color
    var scheme = if (dark) {
        darkColorScheme(
            primary = lighten(accent),
            onPrimary = Color(0xFF0B1630),
            primaryContainer = accent.copy(alpha = 0.35f).compositeOver(Color(0xFF14181F)),
            onPrimaryContainer = Color(0xFFE3EBFF),
            secondary = lighten(accent),
            background = Color(0xFF101318),
            surface = Color(0xFF101318),
            surfaceVariant = Color(0xFF1E232B),
            surfaceContainer = Color(0xFF181C22),
            surfaceContainerHigh = Color(0xFF1F242C),
            surfaceContainerHighest = Color(0xFF262C35),
            surfaceContainerLow = Color(0xFF14181E),
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accent.copy(alpha = 0.14f).compositeOver(Color.White),
            onPrimaryContainer = Color(0xFF0B1B3F),
            secondary = accent,
            background = Color(0xFFF7F9FC),
            surface = Color(0xFFF7F9FC),
            surfaceVariant = Color(0xFFE7ECF3),
            surfaceContainer = Color(0xFFEFF2F7),
            surfaceContainerHigh = Color(0xFFE9EDF3),
            surfaceContainerHighest = Color(0xFFE2E7EE),
            surfaceContainerLow = Color(0xFFF3F5F9),
        )
    }
    if (settings.theme == ThemeMode.AMOLED) {
        scheme = scheme.copy(
            background = Color.Black, surface = Color.Black, surfaceContainerLow = Color.Black,
            surfaceContainer = Color(0xFF0A0A0A), surfaceVariant = Color(0xFF141414),
        )
    }
    if (settings.highContrast) {
        scheme = if (dark) scheme.copy(onSurface = Color.White, onBackground = Color.White, onSurfaceVariant = Color(0xFFE0E0E0), outline = Color.White)
        else scheme.copy(onSurface = Color.Black, onBackground = Color.Black, onSurfaceVariant = Color(0xFF202020), outline = Color.Black)
    }
    CompositionLocalProvider(LocalUiPrefs provides UiPrefs(dark, settings.liteMode, settings.reduceMotion || settings.liteMode, settings.highContrast)) {
        MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
    }
}

private fun lighten(c: Color): Color = Color(
    red = c.red + (1 - c.red) * 0.35f,
    green = c.green + (1 - c.green) * 0.35f,
    blue = c.blue + (1 - c.blue) * 0.35f,
)

private fun Color.compositeOver(bg: Color): Color = Color(
    red = red * alpha + bg.red * (1 - alpha),
    green = green * alpha + bg.green * (1 - alpha),
    blue = blue * alpha + bg.blue * (1 - alpha),
)
