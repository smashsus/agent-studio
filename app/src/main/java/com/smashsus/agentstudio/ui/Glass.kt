package com.smashsus.agentstudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val PillShape = RoundedCornerShape(percent = 50)

/** Full-screen ambient gradient backdrop, in the spirit of Square's blurred art backgrounds. */
@Composable
fun AmbientBackdrop(colors: List<Color>, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        drawRect(brush = Brush.verticalGradient(listOf(Color(0xFF0B0E11), Ink, Color(0xFF050607))))

        fun blob(cx: Float, cy: Float, radius: Float, color: Color, alpha: Float) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        color.copy(alpha = alpha),
                        color.copy(alpha = alpha * 0.45f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = radius
                ),
                radius = radius,
                center = Offset(cx, cy)
            )
        }

        val w = size.width
        val h = size.height
        blob(w * 0.12f, h * 0.10f, w * 0.95f, colors[0], 0.50f)
        blob(w * 0.98f, h * 0.30f, w * 0.80f, colors[1 % colors.size], 0.36f)
        blob(w * 0.55f, h * 0.98f, w * 1.10f, colors[2 % colors.size], 0.30f)
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color(0x59000000), Color.Transparent, Color(0xB8050607)),
                startY = 0f,
                endY = h
            )
        )
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(26.dp),
    padding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0x26FFFFFF), Color(0x0DFFFFFF), Color(0x14FFFFFF))
                )
            )
            .border(
                1.dp,
                Brush.verticalGradient(listOf(Color(0x52FFFFFF), Color(0x12FFFFFF))),
                shape
            )
            .padding(padding),
        content = content
    )
}

@Composable
fun GlassDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(Color(0x1FFFFFFF)))
}

@Composable
fun TagButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    danger: Boolean = false,
    accent: Color = LocalAccent.current,
    enabled: Boolean = true
) {
    val shape = RoundedCornerShape(13.dp)
    val background = when {
        !enabled -> Color(0x14FFFFFF)
        danger -> Color(0x2EFF6B6B)
        filled -> accent
        else -> Color(0x1AFFFFFF)
    }
    val foreground = when {
        !enabled -> Muted.copy(alpha = 0.6f)
        danger -> Danger
        filled -> LocalOnAccent.current
        else -> InkText
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(background)
            .then(
                if (filled || danger || !enabled) Modifier
                else Modifier.border(1.dp, Color(0x3DFFFFFF), shape)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = foreground,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            letterSpacing = 0.8.sp,
            maxLines = 1
        )
    }
}

@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    prominent: Boolean = false,
    accent: Color = LocalAccent.current,
    enabled: Boolean = true
) {
    val shape = RoundedCornerShape(18.dp)
    val foreground = when {
        !enabled -> Muted.copy(alpha = 0.6f)
        prominent -> LocalOnAccent.current
        else -> InkText
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (prominent && enabled) accent else Color(0x1FFFFFFF))
            .then(
                if (prominent || !enabled) Modifier
                else Modifier.border(1.dp, Color(0x40FFFFFF), shape)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = foreground,
            fontFamily = SpaceGrotesk,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun SectionLabel(title: String, trailing: String? = null, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = SoftText,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            letterSpacing = 1.5.sp
        )
        if (trailing != null) {
            Spacer(Modifier.weight(1f))
            Text(
                text = trailing,
                color = Muted,
                fontFamily = JetBrainsMono,
                fontSize = 10.sp,
                letterSpacing = 0.8.sp
            )
        }
    }
}

@Composable
fun StatusCapsule(text: String, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(PillShape)
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.38f), PillShape)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(6.dp).clip(PillShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            color = color,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            letterSpacing = 1.0.sp,
            maxLines = 1
        )
    }
}

@Composable
fun InfoChip(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(PillShape)
            .background(Color(0x1AFFFFFF))
            .border(1.dp, Color(0x2EFFFFFF), PillShape)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = SoftText,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            letterSpacing = 0.8.sp,
            maxLines = 1
        )
    }
}

@Composable
fun PageHeader(
    overline: String,
    title: String,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = overline,
                color = Muted,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = 1.6.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = title,
                color = InkText,
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.Bold,
                fontSize = 30.sp,
                letterSpacing = (-0.6).sp,
                lineHeight = 34.sp
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
fun SubPageHeader(
    title: String,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(PillShape)
                .background(Color(0x1FFFFFFF))
                .border(1.dp, Color(0x3DFFFFFF), PillShape)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "←",
                color = InkText,
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.Medium,
                fontSize = 19.sp
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            color = InkText,
            fontFamily = SpaceGrotesk,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            letterSpacing = (-0.5).sp,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) trailing()
    }
}

/** Thin glass slider with a circular white thumb, matching the Square settings controls. */
@Composable
fun GlassSlider(
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    accent: Color = Color.White
) {
    val span = (range.endInclusive - range.start).takeIf { it > 0f } ?: 1f
    var trackWidth by remember { mutableStateOf(1f) }
    val latestOnChange by rememberUpdatedState(onChange)
    val fraction = ((value - range.start) / span).coerceIn(0f, 1f)

    fun updateFromX(x: Float) {
        val f = (x / trackWidth).coerceIn(0f, 1f)
        latestOnChange(range.start + f * span)
    }

    Box(
        modifier = modifier
            .height(36.dp)
            .fillMaxWidth()
            .onSizeChanged { trackWidth = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(range, span) {
                detectTapGestures { offset -> updateFromX(offset.x) }
            }
            .pointerInput(range, span) {
                detectHorizontalDragGestures { change, _ ->
                    updateFromX(change.position.x)
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val pad = 11.dp.toPx()
            val left = pad
            val right = size.width - pad
            val trackW = (right - left).coerceAtLeast(1f)
            val trackH = 4.dp.toPx()
            val trackY = cy - trackH / 2f
            drawRoundRect(
                color = Color(0x3DFFFFFF),
                topLeft = Offset(left, trackY),
                size = Size(trackW, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )
            val activeW = trackW * fraction
            if (activeW > 0f) {
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(left, trackY),
                    size = Size(activeW.coerceAtLeast(trackH), trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                )
            }
            val thumbR = 10.dp.toPx()
            val cx = left + trackW * fraction
            drawCircle(
                color = Color(0x33000000),
                radius = thumbR + 2.dp.toPx(),
                center = Offset(cx, cy + 1.dp.toPx())
            )
            drawCircle(color = Color.White, radius = thumbR, center = Offset(cx, cy))
        }
    }
}

@Composable
fun GlassSwitch(
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = LocalAccent.current
) {
    Box(
        modifier = modifier
            .width(52.dp)
            .height(30.dp)
            .clip(PillShape)
            .background(if (checked) accent else Color(0x33FFFFFF))
            .then(if (checked) Modifier else Modifier.border(1.dp, Color(0x40FFFFFF), PillShape))
            .clickable { onChange(!checked) }
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            Modifier
                .size(24.dp)
                .clip(PillShape)
                .background(Color.White)
        )
    }
}

@Composable
fun GlassField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    mono: Boolean = true,
    secret: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Done,
    onDone: (() -> Unit)? = null
) {
    val fieldShape = RoundedCornerShape(16.dp)
    val typeface = if (mono) JetBrainsMono else SpaceGrotesk
    Column(modifier.fillMaxWidth()) {
        Text(
            text = label,
            color = Muted,
            fontFamily = JetBrainsMono,
            fontSize = 10.sp,
            letterSpacing = 1.2.sp
        )
        Spacer(Modifier.height(7.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                color = InkText,
                fontFamily = typeface,
                fontSize = if (mono) 14.sp else 15.sp
            ),
            cursorBrush = SolidColor(LocalAccent.current),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
            keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(fieldShape)
                        .background(Color(0x1FFFFFFF))
                        .border(1.dp, Color(0x33FFFFFF), fieldShape)
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = Muted.copy(alpha = 0.8f),
                            fontFamily = typeface,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                    innerTextField()
                }
            }
        )
    }
}

enum class TabIconKind { Agent, Models, Overlay, Prompt }

@Composable
fun TabGlyph(kind: TabIconKind, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(
            width = 1.8.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        when (kind) {
            TabIconKind.Agent -> {
                val cx = w / 2f
                val cy = h / 2f
                val r = w * 0.44f
                val inner = r * 0.34f
                val path = Path().apply {
                    moveTo(cx, cy - r)
                    lineTo(cx + inner, cy - inner)
                    lineTo(cx + r, cy)
                    lineTo(cx + inner, cy + inner)
                    lineTo(cx, cy + r)
                    lineTo(cx - inner, cy + inner)
                    lineTo(cx - r, cy)
                    lineTo(cx - inner, cy - inner)
                    close()
                }
                drawPath(path, color)
            }
            TabIconKind.Models -> {
                val cx = w / 2f
                fun diamond(cy: Float, rx: Float, ry: Float, filled: Boolean) {
                    val p = Path().apply {
                        moveTo(cx, cy - ry)
                        lineTo(cx + rx, cy)
                        lineTo(cx, cy + ry)
                        lineTo(cx - rx, cy)
                        close()
                    }
                    if (filled) drawPath(p, color) else drawPath(p, color, style = stroke)
                }
                diamond(h * 0.32f, w * 0.40f, h * 0.18f, true)
                diamond(h * 0.60f, w * 0.40f, h * 0.18f, false)
                val chevron = Path().apply {
                    moveTo(cx - w * 0.36f, h * 0.80f)
                    lineTo(cx, h * 0.96f)
                    lineTo(cx + w * 0.36f, h * 0.80f)
                }
                drawPath(chevron, color, style = stroke)
            }
            TabIconKind.Overlay -> {
                val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.08f, h * 0.12f),
                    size = Size(w * 0.56f, h * 0.50f),
                    cornerRadius = corner,
                    style = stroke
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.34f, h * 0.38f),
                    size = Size(w * 0.58f, h * 0.50f),
                    cornerRadius = corner
                )
            }
            TabIconKind.Prompt -> {
                val chevron = Path().apply {
                    moveTo(w * 0.20f, h * 0.26f)
                    lineTo(w * 0.46f, h * 0.50f)
                    lineTo(w * 0.20f, h * 0.74f)
                }
                drawPath(chevron, color, style = stroke)
                drawLine(
                    color = color,
                    start = Offset(w * 0.54f, h * 0.74f),
                    end = Offset(w * 0.82f, h * 0.74f),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

/** Wraps a warning or status message in a tinted glass strip. */
@Composable
fun NoticeStrip(message: String, modifier: Modifier = Modifier, tint: Color = Warn) {
    val shape = RoundedCornerShape(16.dp)
    Text(
        text = message,
        color = InkText,
        fontFamily = SpaceGrotesk,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tint.copy(alpha = 0.15f))
            .border(1.dp, tint.copy(alpha = 0.32f), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    )
}
