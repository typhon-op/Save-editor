package com.typhon.peseditor.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp

object Cyber {
    val Background = Color(0xFF05070C)
    val BackgroundAlt = Color(0xFF080C14)
    val Surface = Color(0xFF0B1119)
    val Panel = Color(0xFF0E1620)
    val PanelHigh = Color(0xFF121C28)
    val Border = Color(0xFF1B2A3A)
    val Cyan = Color(0xFF00E5FF)
    val CyanDim = Color(0xFF0A8FA8)
    val Purple = Color(0xFF7C4DFF)
    val PurpleDim = Color(0xFF3D2A7A)
    val Magenta = Color(0xFFFF3D71)
    val Lime = Color(0xFFB2FF59)
    val Amber = Color(0xFFFFC400)
    val Text = Color(0xFFE7F1FF)
    val TextMuted = Color(0xFF7E90A6)
    val TextFaint = Color(0xFF4A5A6E)
    val Glass = Color(0x1417C8FF)
}

enum class Accent(val label: String, val color: Color, val secondary: Color) {
    CYAN("Cyan", Cyber.Cyan, Cyber.Purple),
    PURPLE("Violet", Cyber.Purple, Cyber.Cyan),
    MAGENTA("Magenta", Cyber.Magenta, Cyber.Purple),
    LIME("Lime", Cyber.Lime, Cyber.Cyan)
}

private val DisplayFamily = FontFamily.SansSerif
private val MonoFamily = FontFamily.Monospace

val CyberTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = DisplayFamily, fontWeight = FontWeight.Black, fontSize = 42.sp,
        letterSpacing = (-0.5).sp, color = Cyber.Text
    ),
    headlineLarge = TextStyle(
        fontFamily = DisplayFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp,
        letterSpacing = 0.2.sp, color = Cyber.Text
    ),
    headlineMedium = TextStyle(
        fontFamily = DisplayFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp,
        color = Cyber.Text
    ),
    titleLarge = TextStyle(
        fontFamily = DisplayFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
        color = Cyber.Text
    ),
    titleMedium = TextStyle(
        fontFamily = DisplayFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp,
        color = Cyber.Text
    ),
    bodyLarge = TextStyle(
        fontFamily = DisplayFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp,
        color = Cyber.Text
    ),
    bodyMedium = TextStyle(
        fontFamily = DisplayFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp,
        color = Cyber.TextMuted
    ),
    bodySmall = TextStyle(
        fontFamily = DisplayFamily, fontWeight = FontWeight.Normal, fontSize = 11.sp,
        color = Cyber.TextMuted
    ),
    labelLarge = TextStyle(
        fontFamily = DisplayFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp,
        letterSpacing = 1.4.sp, color = Cyber.Text
    ),
    labelMedium = TextStyle(
        fontFamily = MonoFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp,
        letterSpacing = 0.8.sp, color = Cyber.TextMuted, textAlign = TextAlign.Start
    ),
    labelSmall = TextStyle(
        fontFamily = MonoFamily, fontWeight = FontWeight.Normal, fontSize = 9.sp,
        letterSpacing = 1.sp, color = Cyber.TextFaint
    )
)

val NumberStyle = TextStyle(fontFamily = MonoFamily, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)

private val scheme = darkColorScheme(
    primary = Cyber.Cyan,
    onPrimary = Cyber.Background,
    secondary = Cyber.Purple,
    background = Cyber.Background,
    onBackground = Cyber.Text,
    surface = Cyber.Surface,
    onSurface = Cyber.Text,
    surfaceVariant = Cyber.Panel,
    onSurfaceVariant = Cyber.TextMuted,
    error = Cyber.Magenta
)

@Composable
fun TyphonTheme(content: @Composable () -> Unit) {
    @Suppress("UNUSED_EXPRESSION")
    isSystemInDarkTheme()
    MaterialTheme(colorScheme = scheme, typography = CyberTypography, content = content)
}
