package com.smashsus.agentstudio.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.smashsus.agentstudio.R
import com.smashsus.agentstudio.data.ModelPalette

val Ink = Color(0xFF07090B)
val InkText = Color(0xFFF5F2EA)
val SoftText = Color(0xFFC3CBCB)
val Muted = Color(0xFF98A3A6)
val Accent = Color(0xFFFF6B35)
val OnAccent = Color(0xFF1A0C05)
val Success = Color(0xFF8BD450)
val Warn = Color(0xFFF2C14E)
val Danger = Color(0xFFFF6B6B)

val SpaceGrotesk = FontFamily(Font(R.font.space_grotesk))
val JetBrainsMono = FontFamily(Font(R.font.jetbrains_mono))

val LocalModelPalette = staticCompositionLocalOf { ModelPalette.DEFAULT }
val LocalAccent = staticCompositionLocalOf { Accent }
val LocalOnAccent = staticCompositionLocalOf { OnAccent }

/** Palette colours as Compose [Color]s for gradients and marks. */
fun ModelPalette.composeColors(): List<Color> = colors.map { Color(it) }

/** Makes the active model's palette available to every glass component below [content]. */
@Composable
fun ProvideModelPalette(palette: ModelPalette, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalModelPalette provides palette,
        LocalAccent provides Color(palette.primary),
        LocalOnAccent provides Color(palette.onPrimary),
        content = content
    )
}

private val AgentColors = darkColorScheme(
    primary = Accent,
    onPrimary = OnAccent,
    secondary = Success,
    background = Ink,
    onBackground = InkText,
    surface = Color(0xFF121619),
    onSurface = InkText,
    surfaceVariant = Color(0xFF1B2024),
    onSurfaceVariant = SoftText,
    outline = Color(0xFF3D484E),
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
