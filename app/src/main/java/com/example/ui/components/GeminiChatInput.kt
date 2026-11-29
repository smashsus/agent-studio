package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Fill
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.fill.ArrowUp
import com.adamglin.phosphoricons.fill.Stop
import com.adamglin.phosphoricons.regular.Clock
import com.adamglin.phosphoricons.regular.Microphone
import com.adamglin.phosphoricons.regular.Paperclip
import com.adamglin.phosphoricons.regular.Plus
import com.adamglin.phosphoricons.regular.X
import com.example.ui.PendingAttachment
import com.example.ui.theme.LocalGlassConfig
import com.example.ui.theme.LocalSwissTokens
import com.example.ui.theme.SwissGeometry
import com.example.ui.theme.SwissMotion
import com.example.ui.theme.SwissOpacity
import com.example.ui.theme.glassChromeBlur
import dev.chrisbanes.haze.HazeState

@Composable
fun GeminiChatInputArea(
    inputText: String,
    onInputChange: (String) -> Unit,
    placeholder: String,
    isRunning: Boolean,
    pendingAttachment: PendingAttachment?,
    onClearAttachment: () -> Unit,
    onAttach: () -> Unit,
    onVoice: () -> Unit,
    onSend: () -> Unit,
    onScheduleBackground: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    applyNavigationBarsPadding: Boolean = true,
    inputTestTag: String = "prompt_input_field",
    githubAttachmentLabel: String? = null,
    onClearGitHubAttachment: (() -> Unit)? = null,
    rawChatMode: Boolean = true,
    hazeState: HazeState? = null
) {
    val tokens = LocalSwissTokens.current
    val glassConfig = LocalGlassConfig.current
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) tokens.primaryAccent.copy(alpha = 0.78f) else tokens.glassBorder(),
        animationSpec = tween(150, easing = SwissMotion.standardEasing),
        label = "gemini_input_border"
    )
    val containerColor by animateColorAsState(
        targetValue = if (isFocused) {
            tokens.surface1.copy(alpha = (tokens.glassTranslucency + 0.08f).coerceIn(0.6f, 0.96f))
        } else {
            tokens.glassSurface(useSurface2 = false)
        },
        animationSpec = tween(150, easing = SwissMotion.standardEasing),
        label = "gemini_input_bg"
    )
    val canHaze = hazeState != null && tokens.glassBlurEnabled && glassConfig.blurEnabled

    val containerModifier = modifier
        .fillMaxWidth()
        .background(Color.Transparent)
        .then(if (applyNavigationBarsPadding) Modifier.navigationBarsPadding() else Modifier)
        .padding(horizontal = SwissGeometry.screenPadding, vertical = 8.dp)

    Column(modifier = containerModifier) {
        val composerShape = RoundedCornerShape(24.dp)
        Surface(
            color = if (canHaze) Color.Transparent else containerColor,
            shape = composerShape,
            border = BorderStroke(SwissGeometry.borderWidth, borderColor),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clip(composerShape)
                .glassChromeBlur(
                    hazeState = hazeState,
                    useSurface2 = false,
                    fallbackAlphaOverride = containerColor.alpha
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AnimatedVisibility(
                    visible = pendingAttachment != null || !githubAttachmentLabel.isNullOrBlank(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        pendingAttachment?.let { att ->
                            Surface(
                                color = tokens.primaryAccent.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(0.75.dp, tokens.primaryAccent.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.Regular.Paperclip,
                                        contentDescription = null,
                                        tint = tokens.primaryAccent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = att.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = tokens.primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = onClearAttachment,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = PhosphorIcons.Regular.X,
                                            contentDescription = "Remove attachment",
                                            tint = tokens.secondaryText,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (!githubAttachmentLabel.isNullOrBlank()) {
                            Surface(
                                color = tokens.secondaryAccent.copy(alpha = 0.13f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(0.75.dp, tokens.secondaryAccent.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.Regular.Paperclip,
                                        contentDescription = null,
                                        tint = tokens.secondaryAccent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "GitHub: $githubAttachmentLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = tokens.primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (onClearGitHubAttachment != null) {
                                        IconButton(
                                            onClick = onClearGitHubAttachment,
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = PhosphorIcons.Regular.X,
                                                contentDescription = "Remove GitHub attachment",
                                                tint = tokens.secondaryText,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Multi-line prompt field
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 28.dp, max = 148.dp)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (inputText.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = tokens.mutedText.copy(alpha = SwissOpacity.placeholder)
                        )
                    }
                    BasicTextField(
                        value = inputText,
                        onValueChange = onInputChange,
                        interactionSource = interactionSource,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = tokens.primaryText),
                        cursorBrush = SolidColor(tokens.primaryAccent),
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(inputTestTag)
                    )
                }

                // Bottom Action Toolbar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(SwissGeometry.minTouchTarget)
                                .clip(CircleShape)
                                .clickable(onClick = onAttach)
                                .testTag("attach_document_button")
                        ) {
                            Surface(
                                color = tokens.surface2,
                                shape = CircleShape,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = PhosphorIcons.Regular.Plus,
                                        contentDescription = "Attach Document",
                                        tint = tokens.primaryText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = onVoice,
                            modifier = Modifier
                                .size(SwissGeometry.minTouchTarget)
                                .testTag("voice_input_button")
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Regular.Microphone,
                                contentDescription = "Voice Input",
                                tint = tokens.secondaryText,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        AnimatedVisibility(
                            visible = !rawChatMode && !isRunning && inputText.isNotBlank(),
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            Surface(
                                color = tokens.glassSurface(useSurface2 = true),
                                shape = CircleShape,
                                border = BorderStroke(0.6.dp, tokens.glassBorder()),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onScheduleBackground)
                                    .testTag("schedule_workmanager_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.Regular.Clock,
                                        contentDescription = "Schedule Background Execution",
                                        tint = tokens.secondaryText,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Queue",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.secondaryText
                                    )
                                }
                            }
                        }
                    }

                    if (isRunning) {
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onStop()
                            },
                            modifier = Modifier
                                .size(SwissGeometry.minTouchTarget)
                                .testTag("stop_execution_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(tokens.error.copy(alpha = 0.16f))
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.Fill.Stop,
                                    contentDescription = "Stop Execution",
                                    tint = tokens.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else {
                        val canSend = inputText.isNotBlank() || pendingAttachment != null
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSend()
                            },
                            enabled = canSend,
                            modifier = Modifier
                                .size(SwissGeometry.minTouchTarget)
                                .testTag("send_prompt_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(if (canSend) tokens.primaryAccent else tokens.surface3)
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.Fill.ArrowUp,
                                    contentDescription = "Send",
                                    tint = if (canSend) tokens.onPrimaryAccent else tokens.mutedText,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
