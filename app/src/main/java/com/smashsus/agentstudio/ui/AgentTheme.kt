package com.smashsus.agentstudio.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.smashsus.agentstudio.R

val Ink = Color(0xFF0B0D0F)
val Panel = Color(0xFF121619)
val PanelRaised = Color(0xFF1B2024)
val Border = Color(0xFF2C353A)
val BorderBright = Color(0xFF3D484E)
val InkText = Color(0xFFF3F0E8)
val SoftText = Color(0xFFB9C2C4)
val Muted = Color(0xFF8A969A)
val Accent = Color(0xFFFF6B35)
val OnAccent = Color(0xFF1B0B04)
val Success = Color(0xFF8BD450)
val Warn = Color(0xFFF2C14E)
val Danger = Color(0xFFFF6B6B)

val SpaceGrotesk = FontFamily(Font(R.font.space_grotesk))
val JetBrainsMono = FontFamily(Font(R.font.jetbrains_mono))

private val AgentColors = darkColorScheme(
    primary = Accent,
    onPrimary = OnAccent,
    secondary = Success,
    background = Ink,
    onBackground = InkText,
    surface = Panel,
    onSurface = InkText,
    surfaceVariant = PanelRaised,
    onSurfaceVariant = SoftText,
    outline = Border,
    error = Danger
)

@Composable
fun AgentStudioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AgentColors,
        typography = Typography(
            bodyLarge = TextStyle(fontFamily = SpaceGrotesk, fontSize = 16.sp, lineHeight = 23.sp),
            bodyMedium = TextStyle(fontFamily = SpaceGrotesk, fontSize = 14.sp, lineHeight = 20.sp),
            labelLarge = TextStyle(fontFamily = JetBrainsMono, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        ),
        content = content
    )
}
