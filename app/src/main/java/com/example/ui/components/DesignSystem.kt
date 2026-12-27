package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import com.example.ui.theme.liquidGlassSurface
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.ArrowLeft
import com.adamglin.phosphoricons.regular.MagnifyingGlass
import com.adamglin.phosphoricons.regular.X
import com.example.ui.theme.GlassShapes
import com.example.ui.theme.LocalSwissTokens
import com.example.ui.theme.SwissGeometry
import com.example.ui.theme.SwissMotion
import com.example.ui.theme.SwissOpacity
import com.example.ui.theme.glassChromeBlur
import dev.chrisbanes.haze.HazeState

/**
 * Fluent 2 Canvas Backdrop (clean neutral Mica-inspired background canvas).
 */
@Composable
fun GlassAmbientBackdrop(
    modifier: Modifier = Modifier,
    showAmbientOrbs: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalSwissTokens.current
    val transition = rememberInfiniteTransition(label = "ambient_glass")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(18000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ambient_drift"
    )
    Box(modifier = modifier.background(tokens.background)) {
        if (showAmbientOrbs) {
            // Two slow, heavily blurred colour fields: the page behind the glass
            // needs something to refract, like Square's artwork-tinted ground.
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                val orb1 = Offset(w * (0.18f + 0.12f * drift), h * (0.10f + 0.08f * drift))
                val orb2 = Offset(w * (0.88f - 0.16f * drift), h * (0.42f + 0.10f * drift))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(tokens.glassOrbPrimary, Color.Transparent),
                        center = orb1,
                        radius = w * 0.75f
                    ),
                    center = orb1,
                    radius = w * 0.75f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(tokens.glassOrbSecondary, Color.Transparent),
                        center = orb2,
                        radius = w * 0.85f
                    ),
                    center = orb2,
                    radius = w * 0.85f
                )
            }
        }
        content()
    }
}

@Composable
fun SwissDivider(modifier: Modifier = Modifier) {
    val tokens = LocalSwissTokens.current
    HorizontalDivider(
        modifier = modifier,
        thickness = SwissGeometry.borderWidth,
        color = tokens.border.copy(alpha = SwissOpacity.divider)
    )
}

@Composable
fun SwissTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    hazeState: HazeState? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val tokens = LocalSwissTokens.current
    val openDrawer = LocalGlassDrawerOpener.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassChromeBlur(hazeState = hazeState, useSurface2 = false)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(SwissGeometry.minTouchTarget)
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.Regular.ArrowLeft,
                            contentDescription = "Back",
                            tint = tokens.primaryText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                } else if (openDrawer != null) {
                    GlassDrawerToggleButton(onClick = openDrawer)
                    Spacer(Modifier.width(4.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = tokens.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.secondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                content = actions
            )
        }
        SwissDivider()
    }
}

@Composable
fun SwissSectionHeader(
    title: String,
    trailingText: String? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSwissTokens.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = tokens.primaryText,
            modifier = Modifier.semantics { heading() }
        )
        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.mutedText
            )
        }
    }
}

@Composable
fun SwissSurfaceCard(
    modifier: Modifier = Modifier,
    useSurface2: Boolean = false,
    borderColor: Color? = null,
    padding: PaddingValues = PaddingValues(SwissGeometry.cardPadding),
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                Modifier.liquidGlassSurface(
                    shape = RoundedCornerShape(24.dp),
                    highlightAlpha = if (useSurface2) 0.60f else 0.45f
                )
            )
    ) {
        Column(
            modifier = Modifier.padding(padding),
            verticalArrangement = Arrangement.spacedBy(SwissGeometry.spacing),
            content = content
        )
    }
}

@Composable
fun SwissStatusIndicator(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val baseModifier = modifier
        .clip(CircleShape)
        .then(
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
        )
    Surface(
        modifier = baseModifier.defaultMinSize(minHeight = 32.dp),
        color = color.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.28f)),
        shape = CircleShape
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SwissBadge(
    text: String,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = textColor.copy(alpha = 0.12f),
        shape = RoundedCornerShape(SwissGeometry.radiusSmall)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SwissSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSwissTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val indicatorColor by animateColorAsState(
        targetValue = if (isFocused || query.isNotEmpty()) tokens.primaryAccent else tokens.strokeAccessible.copy(alpha = 0.4f),
        animationSpec = tween(SwissMotion.fadeDurationMs),
        label = "fluent_search_indicator"
    )
    val indicatorThickness by animateDpAsState(
        targetValue = if (isFocused) 2.dp else 1.dp,
        animationSpec = tween(SwissMotion.fadeDurationMs),
        label = "fluent_search_thickness"
    )
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .liquidGlassSurface(shape = shape, highlightAlpha = 0.45f)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = PhosphorIcons.Regular.MagnifyingGlass,
                    contentDescription = null,
                    tint = if (isFocused) tokens.primaryAccent else tokens.mutedText,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.mutedText
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        interactionSource = interactionSource,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.primaryText),
                        cursorBrush = SolidColor(tokens.primaryAccent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.Regular.X,
                            contentDescription = "Clear search",
                            tint = tokens.secondaryText,
                            modifier = Modifier.size(16.dp)
                        )
                    }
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

@Composable
fun SwissSettingRow(
    icon: ImageVector,
    title: String,
    description: String? = null,
    currentValue: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSwissTokens.current
    val rowMod = modifier
        .fillMaxWidth()
        .defaultMinSize(minHeight = 56.dp)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(horizontal = SwissGeometry.cardPadding, vertical = 12.dp)

    Row(
        modifier = rowMod,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tokens.secondaryText,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = tokens.primaryText
            )
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.secondaryText
                )
            }
            if (!currentValue.isNullOrBlank()) {
                Text(
                    text = currentValue,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.primaryAccent
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun SwissPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val tokens = LocalSwissTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = tween(SwissMotion.pressDurationMs, easing = SwissMotion.standardEasing),
        label = "fluent_btn_press"
    )
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(GlassShapes.medium.let { 16.dp }),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = tokens.primaryAccent,
            contentColor = tokens.onPrimaryAccent,
            disabledContainerColor = tokens.surface3,
            disabledContentColor = tokens.mutedText
        ),
        modifier = modifier
            .defaultMinSize(minHeight = 44.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SwissOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    tint: Color? = null
) {
    val tokens = LocalSwissTokens.current
    val contentColor = tint ?: tokens.primaryText
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = tint?.copy(alpha = 0.42f) ?: if (tokens.isDark) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.85f)
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (tokens.isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.50f),
            contentColor = contentColor
        ),
        modifier = modifier.defaultMinSize(minHeight = 44.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun SwissEmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSwissTokens.current
    SwissSurfaceCard(modifier = modifier, useSurface2 = false) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tokens.primaryAccent,
                modifier = Modifier.size(22.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = tokens.primaryText)
                Text(description, style = MaterialTheme.typography.bodySmall, color = tokens.secondaryText)
            }
        }
    }
}
