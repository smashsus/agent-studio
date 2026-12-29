package com.smashsus.agentstudio.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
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

val Ink = Color(0xFFFFFFFF)
val InkText = Color(0xFF0F1214)
val SoftText = Color(0xFF3B4449)
val Muted = Color(0xFF7B868C)
val Accent = Color(0xFFC9562A)
val OnAccent = Color(0xFFFFFFFF)
val Success = Color(0xFF2E9B4F)
val Warn = Color(0xFFA96A12)
val Danger = Color(0xFFD14343)
val Hairline = Color(0xFFE5E8EB)
val SoftFill = Color(0xFFF1F3F5)

val SpaceGrotesk = FontFamily(Font(R.font.space_grotesk))
val JetBrainsMono = FontFamily(Font(R.font.jetbrains_mono))

val LocalModelPalette = staticCompositionLocalOf { ModelPalette.DEFAULT }
val LocalAccent = staticCompositionLocalOf { Accent }
val LocalOnAccent = staticCompositionLocalOf { OnAccent }

/** Fill colours for gradients and the Gooey mark on a white surface. */
fun ModelPalette.composeColors(): List<Color> = surfaceColors.map { Color(it) }

/** Makes the active model's palette available to every component below [content]. */
@Composable
fun ProvideModelPalette(palette: ModelPalette, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalModelPalette provides palette,
        LocalAccent provides Color(palette.inkAccent),
        LocalOnAccent provides Color(palette.onAccent),
        content = content
    )
}

private val AgentColors = lightColorScheme(
    primary = Accent,
    onPrimary = OnAccent,
    secondary = Success,
    background = Ink,
    onBackground = InkText,
    surface = Ink,
    onSurface = InkText,
    surfaceVariant = SoftFill,
    onSurfaceVariant = SoftText,
    outline = Hairline,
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
