package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.Brain
import com.adamglin.phosphoricons.regular.CaretRight
import com.adamglin.phosphoricons.regular.ChatsCircle
import com.example.memory.ContextMateBundle
import com.example.memory.ContextMateChatEntry
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalSwissTokens
import com.example.ui.theme.SwissGeometry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContextMateSheet(
    enabled: Boolean,
    chatDepth: Int,
    activeModelId: String,
    bundle: ContextMateBundle?,
    onDismiss: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectChatDepth: (Int) -> Unit,
    onOpenConversation: (Long) -> Unit
) {
    val tokens = LocalSwissTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val linked = bundle?.matchedChats.orEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surface1,
        contentColor = tokens.primaryText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SwissGeometry.screenPadding)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = tokens.primaryAccent.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = PhosphorIcons.Regular.Brain,
                                contentDescription = null,
                                tint = tokens.primaryAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Context Mate",
                            style = MaterialTheme.typography.headlineSmall,
                            color = tokens.primaryText
                        )
                        Text(
                            text = "Links at least the last $chatDepth chats for the same model",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.secondaryText
                        )
                    }
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("context_mate_sheet_switch")
                )
            }

            Surface(
                color = tokens.surface2.copy(alpha = 0.72f),
                shape = RoundedCornerShape(SwissGeometry.radiusCard),
                border = BorderStroke(SwissGeometry.borderWidth, tokens.border.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Target Model",
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.primaryText
                        )
                        SwissBadge(
                            text = activeModelId.ifBlank { "No model selected" },
                            textColor = if (activeModelId.isBlank()) tokens.warning else tokens.primaryAccent
                        )
                    }

                    Text(
                        text = "Same-Model Chat Depth (minimum 10 chats)",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.secondaryText
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(10, 15, 20, 25).forEach { count ->
                            val selected = chatDepth == count
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectChatDepth(count) },
                                label = {
                                    Text(
                                        text = "Last $count",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = tokens.surface1,
                                    selectedContainerColor = tokens.primaryAccent.copy(alpha = 0.14f),
                                    selectedLabelColor = tokens.primaryAccent
                                )
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (enabled) "Linked Prior Chats (${linked.size}/$chatDepth)" else "Context Mate Paused",
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.primaryText
                )
                if (enabled && linked.isNotEmpty()) {
                    SwissBadge(text = "Active in Prompt", textColor = tokens.success)
                }
            }

            if (!enabled) {
                SwissEmptyState(
                    icon = PhosphorIcons.Regular.Brain,
                    title = "Context Mate is off",
                    description = "Turn on Context Mate above to automatically include context from your last $chatDepth chats on the same model."
                )
            } else if (linked.isEmpty()) {
                SwissEmptyState(
                    icon = PhosphorIcons.Regular.ChatsCircle,
                    title = "No prior chats for this model yet",
                    description = "Once you have other threads using '${activeModelId.ifBlank { "this model" }}', Context Mate will link up to the last $chatDepth chats automatically."
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(linked, key = { it.conversationId }) { entry ->
                        ContextMateChatCard(
                            entry = entry,
                            onClick = {
                                onOpenConversation(entry.conversationId)
                                onDismiss()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContextMateChatCard(
    entry: ContextMateChatEntry,
    onClick: () -> Unit
) {
    val tokens = LocalSwissTokens.current
    val timeLabel = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(entry.updatedAt))
    Surface(
        color = tokens.surface2.copy(alpha = 0.65f),
        shape = RoundedCornerShape(SwissGeometry.radiusStandard),
        border = BorderStroke(SwissGeometry.borderWidth, tokens.border.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(SwissGeometry.radiusStandard))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "${entry.turnCount} msgs · $timeLabel",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = tokens.mutedText,
                        maxLines = 1
                    )
                }
                Text(
                    text = entry.digestText.replace("\n", " "),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.secondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = PhosphorIcons.Regular.CaretRight,
                contentDescription = "Open linked chat",
                tint = tokens.mutedText,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
