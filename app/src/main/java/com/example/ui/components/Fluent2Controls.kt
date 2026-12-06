package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.Check
import com.example.ui.theme.LocalSwissTokens
import com.example.ui.theme.SwissGeometry
import com.example.ui.theme.SwissMotion
import com.example.ui.theme.SwissOpacity
import kotlin.math.roundToInt

/**
 * Fluent 2 Toggle Switch (44x24dp pill track inside 48dp accessible hit target).
 */
@Composable
fun Fluent2Switch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val tokens = LocalSwissTokens.current
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled && checked -> tokens.surface3
            checked -> tokens.primaryAccent
            else -> Color.Transparent
        },
        animationSpec = tween(SwissMotion.fadeDurationMs, easing = SwissMotion.standardEasing),
        label = "fluent_switch_track"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> tokens.border
            checked -> tokens.primaryAccent
            else -> tokens.strokeAccessible
        },
        animationSpec = tween(SwissMotion.fadeDurationMs, easing = SwissMotion.standardEasing),
        label = "fluent_switch_border"
    )
    val thumbColor by animateColorAsState(
        targetValue = when {
            !enabled -> tokens.mutedText
            checked -> tokens.onPrimaryAccent
            else -> tokens.strokeAccessible
        },
        animationSpec = tween(SwissMotion.fadeDurationMs, easing = SwissMotion.standardEasing),
        label = "fluent_switch_thumb"
    )
    val thumbSize by animateDpAsState(
        targetValue = if (checked) 18.dp else 14.dp,
        animationSpec = tween(SwissMotion.fadeDurationMs, easing = SwissMotion.standardEasing),
        label = "fluent_switch_thumb_size"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 23.dp else 4.dp,
        animationSpec = tween(SwissMotion.fadeDurationMs, easing = SwissMotion.standardEasing),
        label = "fluent_switch_thumb_offset"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minWidth = SwissGeometry.minTouchTarget, minHeight = SwissGeometry.minTouchTarget)
            .clip(RoundedCornerShape(8.dp))
            .clickable(
                enabled = enabled,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) }
            )
            .semantics {
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
            }
    ) {
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(24.dp)
                .clip(CircleShape)
                .background(trackColor)
                .border(1.5.dp, borderColor, CircleShape),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(thumbSize)
                    .clip(CircleShape)
                    .background(thumbColor)
            )
        }
    }
}

/**
 * Fluent 2 Slider: slim 4dp track with crisp circular ring thumb and accessible 48dp hit height.
 */
@Composable
fun Fluent2Slider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val tokens = LocalSwissTokens.current
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    fun snapAndEmit(rawFraction: Float) {
        val clamped = rawFraction.coerceIn(0f, 1f)
        val stepped = if (steps > 0) {
            val segments = steps + 1
            (clamped * segments).roundToInt().toFloat() / segments.toFloat()
        } else {
            clamped
        }
        currentOnValueChange(valueRange.start + stepped * span)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 40.dp)
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val thumbRadiusDp = 10.dp
        val thumbRadiusPx = with(density) { thumbRadiusDp.toPx() }
        val totalWidthPx = with(density) { maxWidth.toPx() }
        val usableWidthPx = (totalWidthPx - thumbRadiusPx * 2f).coerceAtLeast(1f)

        val interactionModifier = if (enabled) {
            Modifier
                .pointerInput(valueRange, steps, usableWidthPx) {
                    detectTapGestures { offset ->
                        val nextFrac = (offset.x - thumbRadiusPx) / usableWidthPx
                        snapAndEmit(nextFrac)
                        currentOnFinished?.invoke()
                    }
                }
                .pointerInput(valueRange, steps, usableWidthPx) {
                    detectHorizontalDragGestures(
                        onDragEnd = { currentOnFinished?.invoke() },
                        onDragCancel = { currentOnFinished?.invoke() }
                    ) { change, _ ->
                        change.consume()
                        val nextFrac = (change.position.x - thumbRadiusPx) / usableWidthPx
                        snapAndEmit(nextFrac)
                    }
                }
        } else {
            Modifier
        }

        val activeColor = if (enabled) tokens.primaryAccent else tokens.mutedText
        val inactiveColor = tokens.surface3
        val centerColor = tokens.surface1

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .then(interactionModifier)
        ) {
            val centerY = size.height / 2f
            val trackHeight = 4.dp.toPx()
            val trackLeft = thumbRadiusPx
            val trackWidth = (size.width - thumbRadiusPx * 2f).coerceAtLeast(1f)
            val thumbX = trackLeft + trackWidth * fraction

            drawRoundRect(
                color = inactiveColor,
                topLeft = Offset(trackLeft, centerY - trackHeight / 2f),
                size = Size(trackWidth, trackHeight),
                cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            )
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(trackLeft, centerY - trackHeight / 2f),
                size = Size((thumbX - trackLeft).coerceAtLeast(0f), trackHeight),
                cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            )

            // Outer ring
            drawCircle(
                color = activeColor,
                radius = thumbRadiusPx,
                center = Offset(thumbX, centerY)
            )
            // Inner center dot (classic Fluent 2 thumb anatomy)
            drawCircle(
                color = centerColor,
                radius = thumbRadiusPx * 0.52f,
                center = Offset(thumbX, centerY)
            )
        }
    }
}

/**
 * Fluent 2 Radio Button (20dp outer ring + 10dp Brand Blue inner dot).
 */
@Composable
fun Fluent2RadioButton(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val tokens = LocalSwissTokens.current
    val strokeColor by animateColorAsState(
        targetValue = when {
            !enabled -> tokens.mutedText
            selected -> tokens.primaryAccent
            else -> tokens.strokeAccessible
        },
        animationSpec = tween(SwissMotion.fadeDurationMs),
        label = "fluent_radio_stroke"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minWidth = SwissGeometry.minTouchTarget, minHeight = SwissGeometry.minTouchTarget)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(20.dp)
                .border(1.5.dp, strokeColor, CircleShape)
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(strokeColor)
                )
            }
        }
    }
}

/**
 * Fluent 2 Checkbox (18dp, 4dp corner radius, crisp Brand Blue check fill).
 */
@Composable
fun Fluent2Checkbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val tokens = LocalSwissTokens.current
    val boxShape = RoundedCornerShape(4.dp)
    val bg by animateColorAsState(
        targetValue = if (checked) tokens.primaryAccent else Color.Transparent,
        animationSpec = tween(SwissMotion.fadeDurationMs),
        label = "fluent_checkbox_bg"
    )
    val border by animateColorAsState(
        targetValue = when {
            !enabled -> tokens.mutedText
            checked -> tokens.primaryAccent
            else -> tokens.strokeAccessible
        },
        animationSpec = tween(SwissMotion.fadeDurationMs),
        label = "fluent_checkbox_border"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minWidth = SwissGeometry.minTouchTarget, minHeight = SwissGeometry.minTouchTarget)
            .clip(RoundedCornerShape(8.dp))
            .clickable(
                enabled = enabled,
                role = Role.Checkbox,
                onClick = { onCheckedChange(!checked) }
            )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(18.dp)
                .clip(boxShape)
                .background(bg)
                .border(1.5.dp, border, boxShape)
        ) {
            if (checked) {
                Icon(
                    imageVector = PhosphorIcons.Regular.Check,
                    contentDescription = null,
                    tint = tokens.onPrimaryAccent,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

/**
 * Fluent 2 Pill / Filter Chip (`CircleShape` pill with Brand Tint selection).
 */
@Composable
fun Fluent2Chip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    val tokens = LocalSwissTokens.current
    val bg by animateColorAsState(
        targetValue = when {
            !enabled -> tokens.surface2
            selected -> tokens.brandTint
            else -> tokens.surface1
        },
        animationSpec = tween(SwissMotion.fadeDurationMs),
        label = "fluent_chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> tokens.border
            selected -> tokens.brandBorder
            else -> tokens.border
        },
        animationSpec = tween(SwissMotion.fadeDurationMs),
        label = "fluent_chip_border"
    )
    val contentColor = when {
        !enabled -> tokens.mutedText
        selected -> tokens.primaryAccent
        else -> tokens.secondaryText
    }

    Surface(
        color = bg,
        shape = CircleShape,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingIcon != null) {
                leadingIcon()
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (trailingIcon != null) {
                trailingIcon()
            }
        }
    }
}

/**
 * Fluent 2 Input Field: crisp 8dp filled surface with 2dp Brand Blue bottom accent bar on focus.
 */
@Composable
fun Fluent2TextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    textStyle: TextStyle? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    isError: Boolean = false
) {
    val tokens = LocalSwissTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val indicatorColor by animateColorAsState(
        targetValue = when {
            isError -> tokens.error
            isFocused -> tokens.primaryAccent
            else -> tokens.strokeAccessible.copy(alpha = 0.45f)
        },
        animationSpec = tween(SwissMotion.fadeDurationMs),
        label = "fluent_input_indicator"
    )
    val indicatorThickness by animateDpAsState(
        targetValue = if (isFocused || isError) 2.dp else 1.dp,
        animationSpec = tween(SwissMotion.fadeDurationMs),
        label = "fluent_input_thickness"
    )
    val resolvedStyle = (textStyle ?: MaterialTheme.typography.bodyMedium).copy(
        color = if (enabled) tokens.primaryText else tokens.mutedText
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = when {
                    isError -> tokens.error
                    isFocused -> tokens.primaryAccent
                    else -> tokens.secondaryText
                }
            )
        }
        val fieldShape = RoundedCornerShape(SwissGeometry.radiusStandard)
        Surface(
            color = tokens.surface2,
            shape = fieldShape,
            border = BorderStroke(1.dp, tokens.border),
            modifier = Modifier
                .fillMaxWidth()
                .clip(fieldShape)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 44.dp)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (leadingIcon != null) {
                        leadingIcon()
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        if (value.isEmpty() && !placeholder.isNullOrBlank()) {
                            Text(
                                text = placeholder,
                                style = resolvedStyle.copy(
                                    color = tokens.mutedText.copy(alpha = SwissOpacity.placeholder)
                                ),
                                maxLines = if (singleLine) 1 else 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = value,
                            onValueChange = onValueChange,
                            enabled = enabled,
                            singleLine = singleLine,
                            minLines = minLines,
                            maxLines = maxLines,
                            textStyle = resolvedStyle,
                            visualTransformation = visualTransformation,
                            cursorBrush = SolidColor(tokens.primaryAccent),
                            interactionSource = interactionSource,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (trailingIcon != null) {
                        trailingIcon()
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(indicatorThickness)
                        .background(indicatorColor)
                )
            }
        }
    }
}

/**
 * Fluent 2 Dialog: elevated 12dp card with hairline border and command actions.
 */
@Composable
fun Fluent2Dialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSwissTokens.current
    val shape = RoundedCornerShape(SwissGeometry.radiusDialog)
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = tokens.surface1,
            shape = shape,
            border = BorderStroke(1.dp, tokens.border),
            shadowElevation = if (tokens.isDark) 0.dp else 16.dp,
            modifier = modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 520.dp)
                .padding(vertical = 16.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                title()
                text()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (dismissButton != null) {
                        dismissButton()
                    }
                    confirmButton()
                }
            }
        }
    }
}

/**
 * Fluent 2 Bottom Sheet with 36x4dp pill drag handle and 16dp top radius.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Fluent2BottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalSwissTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = tokens.surface1,
        contentColor = tokens.primaryText,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        scrimColor = if (tokens.isDark) Color.Black.copy(alpha = 0.62f) else tokens.primaryText.copy(alpha = 0.24f),
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(tokens.border)
                )
            }
        },
        modifier = modifier,
        content = content
    )
}

/**
 * Fluent 2 2dp linear progress bar.
 */
@Composable
fun Fluent2ProgressBar(
    modifier: Modifier = Modifier,
    progress: Float? = null,
    color: Color? = null
) {
    val tokens = LocalSwissTokens.current
    val resolvedColor = color ?: tokens.primaryAccent
    if (progress != null) {
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            color = resolvedColor,
            trackColor = tokens.surface3,
            modifier = modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .clip(CircleShape)
        )
    } else {
        LinearProgressIndicator(
            color = resolvedColor,
            trackColor = tokens.surface3,
            modifier = modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .clip(CircleShape)
        )
    }
}

/**
 * Fluent 2 Dropdown Menu with 8dp rounded crisp surface and hairline border.
 */
@Composable
fun Fluent2DropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalSwissTokens.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(SwissGeometry.radiusStandard),
        containerColor = tokens.surface1,
        tonalElevation = 0.dp,
        shadowElevation = if (tokens.isDark) 0.dp else 8.dp,
        border = BorderStroke(1.dp, tokens.border),
        modifier = modifier,
        content = content
    )
}

@Composable
fun Fluent2DropdownItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color? = null
) {
    val tokens = LocalSwissTokens.current
    val resolvedTint = tint ?: tokens.primaryText
    DropdownMenuItem(
        text = {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = resolvedTint
            )
        },
        leadingIcon = icon?.let {
            {
                Icon(
                    imageVector = it,
                    contentDescription = null,
                    tint = tint ?: tokens.secondaryText,
                    modifier = Modifier.size(18.dp)
                )
            }
        },
        onClick = onClick,
        modifier = modifier
    )
}
