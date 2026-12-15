package dev.podbridge.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.podbridge.ui.components.LocalPodLook
import dev.podbridge.ui.components.rememberPodLook

@Immutable
data class Palette(
    val background: Color,
    val card: Color,
    val cardPressed: Color,
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val separator: Color,
    val fill: Color,
    val accent: Color,
    val green: Color,
    val orange: Color,
    val red: Color,
    val indigo: Color,
    val teal: Color,
    val gray: Color,
    val pink: Color,
    val budBody: Color,
    val budShade: Color,
    val dark: Boolean,
)

val LightPalette = Palette(
    background = Color(0xFFF2F2F7), card = Color.White, cardPressed = Color(0xFFE5E5EA),
    label = Color.Black, secondaryLabel = Color(0x993C3C43), tertiaryLabel = Color(0x4D3C3C43),
    separator = Color(0x4A3C3C43), fill = Color(0x33787880),
    accent = Color(0xFF007AFF), green = Color(0xFF34C759), orange = Color(0xFFFF9500), red = Color(0xFFFF3B30),
    indigo = Color(0xFF5856D6), teal = Color(0xFF30B0C7), gray = Color(0xFF8E8E93), pink = Color(0xFFFF2D55),
    budBody = Color(0xFFFFFFFF), budShade = Color(0xFFCDCDD2), dark = false,
)

val DarkPalette = Palette(
    background = Color.Black, card = Color(0xFF1C1C1E), cardPressed = Color(0xFF2C2C2E),
    label = Color.White, secondaryLabel = Color(0x99EBEBF5), tertiaryLabel = Color(0x4DEBEBF5),
    separator = Color(0x99545458), fill = Color(0x5C787880),
    accent = Color(0xFF0A84FF), green = Color(0xFF30D158), orange = Color(0xFFFF9F0A), red = Color(0xFFFF453A),
    indigo = Color(0xFF5E5CE6), teal = Color(0xFF40C8E0), gray = Color(0xFF8E8E93), pink = Color(0xFFFF375F),
    budBody = Color(0xFFFFFFFF), budShade = Color(0xFFD2D2D7), dark = true,
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

object Type {
    val largeTitle = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.37.sp, lineHeight = 41.sp)
    val title2 = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.35.sp)
    val title3 = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.38.sp)
    val headline = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.41).sp)
    val body = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Normal, letterSpacing = (-0.41).sp, lineHeight = 22.sp)
    val callout = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal, letterSpacing = (-0.32).sp)
    val subhead = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal, letterSpacing = (-0.24).sp)
    val footnote = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, letterSpacing = (-0.08).sp, lineHeight = 18.sp)
    val caption = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal)
    val captionBold = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun PodTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) darkColorScheme(
        primary = p.accent, background = p.background, surface = p.card, onSurface = p.label, onBackground = p.label,
    ) else lightColorScheme(
        primary = p.accent, background = p.background, surface = p.card, onSurface = p.label, onBackground = p.label,
    )
    CompositionLocalProvider(LocalPalette provides p, LocalPodLook provides rememberPodLook()) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
