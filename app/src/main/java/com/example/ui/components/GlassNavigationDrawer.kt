package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Duotone
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.duotone.Sparkle
import com.adamglin.phosphoricons.regular.CaretRight
import com.adamglin.phosphoricons.regular.ClockCounterClockwise
import com.adamglin.phosphoricons.regular.Folder
import com.adamglin.phosphoricons.regular.House
import com.adamglin.phosphoricons.regular.PlugsConnected
import com.adamglin.phosphoricons.regular.X
import com.example.ui.theme.GlassShapes
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalGlassConfig
import com.example.ui.theme.LocalSwissTokens
import com.example.ui.theme.SwissGeometry
import com.example.ui.theme.SwissMotion
import com.example.ui.theme.glassBlurLayer
import com.example.ui.theme.glassSurface

/**
 * Provides an opener lambda for the root Glass Navigation Drawer to any screen top bar.
 */
val LocalGlassDrawerOpener = staticCompositionLocalOf<(() -> Unit)?> { null }

data class GlassDrawerPanelItem(
    val id: String,
    val label: String,
    val subtitle: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val isSelected: Boolean,
    val badgeText: String? = null,
    val testTag: String,
    val onClick: () -> Unit
)

data class GlassDrawerUtilityItem(
    val label: String,
    val icon: ImageVector,
    val testTag: String,
    val onClick: () -> Unit
)

@Composable
fun GlassDrawerToggleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "glass_drawer_toggle_button"
) {
    val tokens = LocalSwissTokens.current
    val glassConfig = LocalGlassConfig.current
    Surface(
        color = tokens.glassSurface(useSurface2 = true),
        shape = CircleShape,
        border = BorderStroke(
            width = glassConfig.borderWidth,
            brush = glassConfig.highlightBorderBrush(tokens = tokens)
        ),
        modifier = modifier
            .size(40.dp)
            .defaultMinSize(minWidth = SwissGeometry.minTouchTarget, minHeight = SwissGeometry.minTouchTarget)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(18.dp)) {
                val stroke = 2.dp.toPx()
                val w = size.width
                val h = size.height
                drawLine(
                    color = tokens.primaryText,
                    start = Offset(w * 0.14f, h * 0.28f),
                    end = Offset(w * 0.86f, h * 0.28f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tokens.primaryText,
                    start = Offset(w * 0.14f, h * 0.50f),
                    end = Offset(w * 0.68f, h * 0.50f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tokens.primaryText,
                    start = Offset(w * 0.14f, h * 0.72f),
                    end = Offset(w * 0.82f, h * 0.72f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
fun GlassNavigationDrawer(
    drawerState: DrawerState,
    gesturesEnabled: Boolean,
    panels: List<GlassDrawerPanelItem>,
    utilities: List<GlassDrawerUtilityItem>,
    activeModeLabel: String,
    activeModelLabel: String,
    themeLabel: String,
    onCloseDrawer: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val tokens = LocalSwissTokens.current
    val scrimColor = if (tokens.isDark) {
        Color.Black.copy(alpha = 0.56f)
    } else {
        tokens.primaryText.copy(alpha = 0.22f)
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = gesturesEnabled,
        scrimColor = scrimColor,
        modifier = modifier,
        drawerContent = {
            GlassNavigationDrawerSheet(
                panels = panels,
                utilities = utilities,
                activeModeLabel = activeModeLabel,
                activeModelLabel = activeModelLabel,
                themeLabel = themeLabel,
                onCloseDrawer = onCloseDrawer
            )
        },
        content = content
    )
}

@Composable
private fun GlassNavigationDrawerSheet(
    panels: List<GlassDrawerPanelItem>,
    utilities: List<GlassDrawerUtilityItem>,
    activeModeLabel: String,
    activeModelLabel: String,
    themeLabel: String,
    onCloseDrawer: () -> Unit
) {
    val tokens = LocalSwissTokens.current
    val glassConfig = LocalGlassConfig.current
    val sheetShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp)

    ModalDrawerSheet(
        drawerContainerColor = Color.Transparent,
        drawerContentColor = tokens.primaryText,
        drawerTonalElevation = 0.dp,
        drawerShape = sheetShape,
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier
            .fillMaxHeight()
            .widthIn(min = 276.dp, max = 320.dp)
            .testTag("glass_navigation_drawer_sheet")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassSurface(
                    shape = sheetShape,
                    elevated = false,
                    borderWidth = glassConfig.borderWidth
                )
        ) {
            // Subtle blurred ambient glow inside drawer backdrop while foreground stays razor-sharp
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .glassBlurLayer(
                        enabled = tokens.glassBlurEnabled && glassConfig.blurEnabled,
                        radius = glassConfig.orbBlurRadius
                    )
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 36.dp, y = (-24).dp)
                        .size(160.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(tokens.glassOrbPrimary, Color.Transparent)
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .offset(x = (-32).dp, y = 24.dp)
                        .size(180.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(tokens.glassOrbSecondary, Color.Transparent)
                            )
                        )
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .glassSurface(shape = GlassShapes.medium, elevated = true),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Duotone.Sparkle,
                                contentDescription = null,
                                tint = tokens.primaryAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Agent Studio",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = activeModelLabel.ifBlank { "No model selected" },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = tokens.secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = onCloseDrawer,
                        modifier = Modifier
                            .size(SwissGeometry.minTouchTarget)
                            .testTag("glass_drawer_close_button")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.Regular.X,
                            contentDescription = "Close navigation drawer",
                            tint = tokens.secondaryText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Active Mode & Theme pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SwissBadge(text = activeModeLabel, textColor = tokens.primaryAccent)
                    SwissBadge(text = themeLabel, textColor = tokens.secondaryAccent)
                }

                SwissDivider()

                Text(
                    text = "PANELS",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = tokens.mutedText,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                // 5 Core Panels
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    panels.forEach { item ->
                        GlassDrawerNavRow(item = item)
                    }
                }

                if (utilities.isNotEmpty()) {
                    SwissDivider()
                    Text(
                        text = "WORKSPACE & TOOLS",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = tokens.mutedText,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        utilities.forEach { util ->
                            GlassDrawerUtilityRow(item = util)
                        }
                    }
                }

                Spacer(Modifier.weight(1f, fill = false))
                Spacer(Modifier.height(4.dp))

                Surface(
                    color = tokens.glassSurface(useSurface2 = true),
                    shape = GlassShapes.medium,
                    border = BorderStroke(
                        width = glassConfig.borderWidth,
                        brush = glassConfig.highlightBorderBrush(tokens = tokens)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Zero Prior Context · Local Markdown & Skills remain opt-in.",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.secondaryText,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassDrawerNavRow(item: GlassDrawerPanelItem) {
    val tokens = LocalSwissTokens.current
    val glassConfig = LocalGlassConfig.current

    val containerColor by animateColorAsState(
        targetValue = if (item.isSelected) {
            tokens.primaryAccent.copy(alpha = if (tokens.isDark) 0.22f else 0.14f)
        } else {
            tokens.glassSurface(useSurface2 = false)
        },
        animationSpec = tween(SwissMotion.fadeDurationMs),
        label = "drawer_row_bg_${item.id}"
    )
    val borderColor = if (item.isSelected) {
        tokens.primaryAccent.copy(alpha = 0.48f)
    } else {
        null
    }

    Surface(
        color = containerColor,
        shape = GlassShapes.medium,
        border = BorderStroke(
            width = glassConfig.borderWidth,
            brush = glassConfig.highlightBorderBrush(tokens = tokens, customBorderColor = borderColor)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clip(GlassShapes.medium)
            .clickable(onClick = item.onClick)
            .testTag(item.testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(GlassShapes.small)
                    .background(
                        if (item.isSelected) {
                            tokens.primaryAccent.copy(alpha = 0.18f)
                        } else {
                            tokens.surface2.copy(alpha = 0.55f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (item.isSelected) item.selectedIcon else item.unselectedIcon,
                    contentDescription = item.label,
                    tint = if (item.isSelected) tokens.primaryAccent else tokens.secondaryText,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (item.isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (item.isSelected) tokens.primaryText else tokens.primaryText.copy(alpha = 0.90f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!item.badgeText.isNullOrBlank()) {
                SwissBadge(
                    text = item.badgeText,
                    textColor = if (item.isSelected) tokens.primaryAccent else tokens.secondaryText
                )
            }
        }
    }
}

@Composable
private fun GlassDrawerUtilityRow(item: GlassDrawerUtilityItem) {
    val tokens = LocalSwissTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SwissGeometry.minTouchTarget)
            .clip(GlassShapes.small)
            .clickable(onClick = item.onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(item.testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = item.label,
            tint = tokens.secondaryText,
            modifier = Modifier.size(17.dp)
        )
        Text(
            text = item.label,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.primaryText,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            imageVector = PhosphorIcons.Regular.CaretRight,
            contentDescription = null,
            tint = tokens.mutedText,
            modifier = Modifier.size(14.dp)
        )
    }
}

/**
 * Helper icons exported for consistent drawer secondary utilities.
 */
object GlassDrawerIcons {
    val Providers: ImageVector = PhosphorIcons.Regular.PlugsConnected
    val Workspace: ImageVector = PhosphorIcons.Regular.House
    val Activity: ImageVector = PhosphorIcons.Regular.ClockCounterClockwise
    val Files: ImageVector = PhosphorIcons.Regular.Folder
}
