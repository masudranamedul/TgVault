package com.masud.tgvault

import android.graphics.Color as AColor
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.core.graphics.ColorUtils

val PRESET_COLORS = intArrayOf(
    0xFF1E5FA8.toInt(), // নীল
    0xFF6A4FB3.toInt(), // বেগুনি
    0xFF2E7D5B.toInt(), // সবুজ
    0xFFC8651B.toInt(), // কমলা
    0xFFC2477E.toInt()  // গোলাপি
)

fun seedOf(s: AppSettings): Int =
    if (s.accent.value in 0..4) PRESET_COLORS[s.accent.value] else s.customColor.value

private fun hsv(h: Float, s: Float, v: Float): Int {
    val hh = ((h % 360f) + 360f) % 360f
    return AColor.HSVToColor(floatArrayOf(hh, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f)))
}

/** লেখার সাথে পটভূমির কনট্রাস্ট কম হলে রঙ গাঢ় বা হালকা করে. */
private fun withContrast(color: Int, against: Int, min: Double, darken: Boolean): Int {
    val h = FloatArray(3)
    AColor.colorToHSV(color, h)
    var c = color
    var guard = 0
    while (ColorUtils.calculateContrast(c, against) < min && guard++ < 40) {
        if (darken) {
            h[2] = (h[2] - 0.03f).coerceAtLeast(0f)
        } else {
            h[2] = (h[2] + 0.03f).coerceAtMost(1f)
            h[1] = (h[1] - 0.02f).coerceAtLeast(0f)
        }
        c = AColor.HSVToColor(h)
    }
    return c
}

fun schemeFromSeed(seed: Int, dark: Boolean): ColorScheme {
    val h = FloatArray(3)
    AColor.colorToHSV(seed, h)
    val hue = h[0]
    val sat = h[1].coerceIn(0.35f, 0.9f)
    return if (!dark) {
        val surface = hsv(hue, 0.02f, 0.99f)
        val primary = withContrast(hsv(hue, sat, 0.62f), surface, 4.5, true)
        lightColorScheme(
            primary = Color(primary), onPrimary = Color.White,
            primaryContainer = Color(hsv(hue, 0.14f, 0.97f)),
            onPrimaryContainer = Color(hsv(hue, 0.85f, 0.25f)),
            secondary = Color(hsv(hue, 0.35f, 0.45f)), onSecondary = Color.White,
            secondaryContainer = Color(hsv(hue, 0.10f, 0.94f)),
            onSecondaryContainer = Color(hsv(hue, 0.6f, 0.2f)),
            tertiary = Color(hsv(hue + 60f, 0.5f, 0.5f)), onTertiary = Color.White,
            tertiaryContainer = Color(hsv(hue + 60f, 0.14f, 0.95f)),
            onTertiaryContainer = Color(hsv(hue + 60f, 0.7f, 0.25f)),
            background = Color(surface), onBackground = Color(hsv(hue, 0.2f, 0.10f)),
            surface = Color(surface), onSurface = Color(hsv(hue, 0.2f, 0.10f)),
            surfaceVariant = Color(hsv(hue, 0.07f, 0.93f)),
            onSurfaceVariant = Color(hsv(hue, 0.15f, 0.35f)),
            outline = Color(hsv(hue, 0.12f, 0.55f)),
            outlineVariant = Color(hsv(hue, 0.08f, 0.82f)),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(hsv(hue, 0.03f, 0.975f)),
            surfaceContainer = Color(hsv(hue, 0.05f, 0.955f)),
            surfaceContainerHigh = Color(hsv(hue, 0.06f, 0.94f)),
            surfaceContainerHighest = Color(hsv(hue, 0.07f, 0.925f))
        )
    } else {
        val surface = hsv(hue, 0.08f, 0.10f)
        val primary = withContrast(hsv(hue, sat * 0.55f, 0.95f), surface, 4.5, false)
        darkColorScheme(
            primary = Color(primary), onPrimary = Color(hsv(hue, 0.7f, 0.18f)),
            primaryContainer = Color(hsv(hue, 0.6f, 0.30f)),
            onPrimaryContainer = Color(hsv(hue, 0.15f, 0.95f)),
            secondary = Color(hsv(hue, 0.25f, 0.85f)), onSecondary = Color(hsv(hue, 0.6f, 0.18f)),
            secondaryContainer = Color(hsv(hue, 0.35f, 0.28f)),
            onSecondaryContainer = Color(hsv(hue, 0.12f, 0.92f)),
            tertiary = Color(hsv(hue + 60f, 0.3f, 0.85f)), onTertiary = Color(hsv(hue + 60f, 0.6f, 0.18f)),
            tertiaryContainer = Color(hsv(hue + 60f, 0.4f, 0.28f)),
            onTertiaryContainer = Color(hsv(hue + 60f, 0.12f, 0.92f)),
            background = Color(surface), onBackground = Color(hsv(hue, 0.05f, 0.93f)),
            surface = Color(surface), onSurface = Color(hsv(hue, 0.05f, 0.93f)),
            surfaceVariant = Color(hsv(hue, 0.10f, 0.22f)),
            onSurfaceVariant = Color(hsv(hue, 0.08f, 0.78f)),
            outline = Color(hsv(hue, 0.08f, 0.55f)),
            outlineVariant = Color(hsv(hue, 0.10f, 0.30f)),
            surfaceContainerLowest = Color(hsv(hue, 0.08f, 0.07f)),
            surfaceContainerLow = Color(hsv(hue, 0.08f, 0.12f)),
            surfaceContainer = Color(hsv(hue, 0.09f, 0.15f)),
            surfaceContainerHigh = Color(hsv(hue, 0.10f, 0.19f)),
            surfaceContainerHighest = Color(hsv(hue, 0.10f, 0.23f))
        )
    }
}

@Composable
fun TgTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = when (settings.theme.value) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val ctx = LocalContext.current
    val scheme = if (settings.dynamic.value && Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else {
        schemeFromSeed(seedOf(settings), dark)
    }
    val d = LocalDensity.current
    val factor = when (settings.fontSize.value) {
        0 -> 0.9f
        2 -> 1.15f
        else -> 1f
    }
    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale * factor)) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
