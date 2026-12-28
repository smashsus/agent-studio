package com.smashsus.agentstudio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smashsus.agentstudio.data.OverlaySettings
import kotlin.math.roundToInt

@Composable
fun OverlayTab(
    settings: OverlaySettings,
    running: Boolean,
    onChange: (OverlaySettings) -> Unit
) {
    val accent = Color(settings.accentArgb)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .navigationBarsPadding()
    ) {
        Spacer(Modifier.height(14.dp))
        PageHeader(overline = "FLOATING WINDOW", title = "Overlay") {
            StatusCapsule(
                text = if (running) "LIVE" else "PREVIEW",
                color = if (running) Success else Muted
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Make the console yours. Every change applies live to the running overlay and is saved for next time.",
            color = SoftText,
            fontFamily = SpaceGrotesk,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Spacer(Modifier.height(18.dp))

        OverlayPreview(settings)

        Spacer(Modifier.height(22.dp))
        SectionLabel("SIZE & SHAPE")
        Spacer(Modifier.height(6.dp))
        GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
            SettingSlider(
                label = "Width",
                valueLabel = "${settings.widthDp} dp",
                value = settings.widthDp.toFloat(),
                range = OverlaySettings.MIN_WIDTH_DP.toFloat()..OverlaySettings.MAX_WIDTH_DP.toFloat(),
                accent = accent,
                onChange = { onChange(settings.copy(widthDp = it.roundToInt())) }
            )
            GlassDivider()
            SettingSlider(
                label = "Opacity",
                valueLabel = "${settings.opacityPercent}%",
                value = settings.opacityPercent.toFloat(),
                range = OverlaySettings.MIN_OPACITY.toFloat()..OverlaySettings.MAX_OPACITY.toFloat(),
                accent = accent,
                onChange = { onChange(settings.copy(opacityPercent = it.roundToInt())) }
            )
            GlassDivider()
            SettingSlider(
                label = "Corner radius",
                valueLabel = "${settings.cornerDp} dp",
                value = settings.cornerDp.toFloat(),
                range = OverlaySettings.MIN_CORNER_DP.toFloat()..OverlaySettings.MAX_CORNER_DP.toFloat(),
                accent = accent,
                onChange = { onChange(settings.copy(cornerDp = it.roundToInt())) }
            )
        }

        Spacer(Modifier.height(22.dp))
        SectionLabel("BEHAVIOUR")
        Spacer(Modifier.height(6.dp))
        GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
            SettingToggle(
                title = "Collapse while working",
                subtitle = "Fold the console into a slim bar when a command starts.",
                checked = settings.autoCollapse,
                accent = accent,
                onChange = { onChange(settings.copy(autoCollapse = it)) }
            )
            GlassDivider()
            SettingToggle(
                title = "Start near the bottom",
                subtitle = "Place the console low on screen until you drag it somewhere else.",
                checked = settings.startAtBottom,
                accent = accent,
                onChange = {
                    onChange(
                        settings.copy(
                            startAtBottom = it,
                            offsetX = OverlaySettings.NO_OFFSET,
                            offsetY = OverlaySettings.NO_OFFSET
                        )
                    )
                }
            )
            GlassDivider()
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Position",
                        color = InkText,
                        fontFamily = SpaceGrotesk,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Drag the console header to move it. Position is remembered.",
                        color = Muted,
                        fontFamily = SpaceGrotesk,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
                Spacer(Modifier.width(10.dp))
                TagButton(
                    text = "RESET",
                    onClick = {
                        onChange(
                            settings.copy(
                                offsetX = OverlaySettings.NO_OFFSET,
                                offsetY = OverlaySettings.NO_OFFSET
                            )
                        )
                    }
                )
            }
        }

        Spacer(Modifier.height(22.dp))
        SectionLabel("ACCENT")
        Spacer(Modifier.height(6.dp))
        GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OverlaySettings.ACCENTS.forEach { argb ->
                    val selected = argb == settings.accentArgb
                    val swatchShape = PillShape
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(swatchShape)
                            .then(
                                if (selected) Modifier.border(2.dp, Color.White, swatchShape)
                                else Modifier.border(1.dp, Color(0x26FFFFFF), swatchShape)
                            )
                            .clickable { onChange(settings.copy(accentArgb = argb)) }
                            .padding(6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clip(swatchShape)
                                .background(Color(argb))
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Used for the status label, send button and slider fill on the console.",
                color = Muted,
                fontFamily = SpaceGrotesk,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }

        Spacer(Modifier.height(22.dp))
        GlassButton(
            text = "Reset to defaults",
            onClick = { onChange(OverlaySettings.DEFAULT) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(118.dp))
    }
}

@Composable
private fun OverlayPreview(settings: OverlaySettings) {
    val accent = Color(settings.accentArgb)
    val shape = RoundedCornerShape(settings.cornerDp.dp)
    val alpha = settings.opacityPercent / 100f
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(162.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF181C20).copy(alpha = alpha),
                        Color(0xFF07090B).copy(alpha = alpha)
                    )
                )
            )
            .border(1.dp, Color(0x47FFFFFF), shape)
            .padding(16.dp)
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(3.dp)).background(accent))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "AGENT STUDIO",
                    color = Muted,
                    fontFamily = JetBrainsMono,
                    fontSize = 9.sp,
                    letterSpacing = 1.4.sp
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "READY",
                    color = accent,
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    letterSpacing = 0.8.sp
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "×",
                    color = Muted,
                    fontFamily = SpaceGrotesk,
                    fontSize = 18.sp
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Type a command and watch the agent work.",
                color = InkText,
                fontFamily = SpaceGrotesk,
                fontSize = 15.sp,
                lineHeight = 21.sp
            )
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0x1FFFFFFF))
                    .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(14.dp))
                    .padding(horizontal = 13.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = "Type a command…",
                    color = SoftText,
                    fontFamily = SpaceGrotesk,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
private fun SettingSlider(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onChange: (Float) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                color = InkText,
                fontFamily = SpaceGrotesk,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = valueLabel,
                color = SoftText,
                fontFamily = JetBrainsMono,
                fontSize = 12.sp
            )
        }
        Spacer(Modifier.height(2.dp))
        GlassSlider(
            value = value,
            onChange = { raw ->
                val snapped = raw.roundToInt().toFloat()
                onChange(snapped.coerceIn(range.start, range.endInclusive))
            },
            range = range,
            accent = accent
        )
    }
}

@Composable
private fun SettingToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                color = InkText,
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = Muted,
                fontFamily = SpaceGrotesk,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
        GlassSwitch(checked = checked, onChange = onChange, accent = accent)
    }
}
