package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Fill
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.fill.PushPin
import com.adamglin.phosphoricons.regular.ArrowsClockwise
import com.adamglin.phosphoricons.regular.CheckCircle
import com.adamglin.phosphoricons.regular.FileText
import com.adamglin.phosphoricons.regular.Folder
import com.adamglin.phosphoricons.regular.Plus
import com.adamglin.phosphoricons.regular.PushPin
import com.adamglin.phosphoricons.regular.Trash
import com.adamglin.phosphoricons.regular.X
import com.example.context.ContextFileEntry
import com.example.context.ContextSection
import com.example.context.ContextStageState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalSwissTokens
import com.example.ui.theme.SwissGeometry
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalContextWindowSheet(
    draftQuery: String,
    stageState: ContextStageState,
    contextFiles: List<ContextFileEntry>,
    autoRetrieveEnabled: Boolean,
    tokenBudget: Int,
    maxDocs: Int,
    onDismiss: () -> Unit,
    onUpdatePreferences: (Boolean, Int, Int) -> Unit,
    onRefreshForDraft: (String) -> Unit,
    onEditExcerpt: (String, String) -> Unit,
    onSaveExcerptToDisk: (String) -> Unit,
    onToggleIncludeExcerpt: (String) -> Unit,
    onRemoveExcerpt: (String) -> Unit,
    onTogglePinFile: (String) -> Unit,
    onSearchSections: (String) -> Unit,
    onAddSection: (ContextSection) -> Unit,
    onAddFile: (String) -> Unit,
    onClearStaged: () -> Unit
) {
    val tokens = LocalSwissTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var budgetSlider by remember(tokenBudget) { mutableFloatStateOf(tokenBudget.toFloat()) }
    var maxDocsSlider by remember(maxDocs) { mutableFloatStateOf(maxDocs.toFloat()) }

    LaunchedEffect(Unit) {
        if (stageState.searchResults.isEmpty()) {
            onSearchSections("")
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surface1,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .testTag("local_context_window_sheet"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Local Context Window",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.primaryText
                        )
                        Text(
                            text = "${stageState.ftsEngineLabel} · Inspect & edit excerpts before sending",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.secondaryText
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(PhosphorIcons.Regular.X, contentDescription = "Close", tint = tokens.secondaryText)
                    }
                }
            }

            // Retrieval controls & Token Budget Meter
            item {
                SwissSurfaceCard(useSurface2 = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Automatic Relevance Retrieval",
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.primaryText
                            )
                            Text(
                                text = if (autoRetrieveEnabled) {
                                    "Retrieves top matching Markdown sections on send"
                                } else {
                                    "Off — only manually staged or pinned excerpts are attached"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.secondaryText
                            )
                        }
                        Switch(
                            checked = autoRetrieveEnabled,
                            onCheckedChange = { onUpdatePreferences(it, budgetSlider.roundToInt(), maxDocsSlider.roundToInt()) },
                            modifier = Modifier.testTag("local_context_auto_switch")
                        )
                    }

                    SwissDivider()

                    val used = stageState.selectedTokenCount
                    val budget = tokenBudget.coerceAtLeast(200)
                    val ratio = (used.toFloat() / budget.toFloat()).coerceIn(0f, 1f)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Staged Budget: ~$used / $budget tokens",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = if (used > budget) tokens.warning else tokens.primaryAccent
                        )
                        Text(
                            text = "Max ${maxDocsSlider.roundToInt()} sections",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.secondaryText
                        )
                    }
                    LinearProgressIndicator(
                        progress = { ratio },
                        color = if (used > budget) tokens.warning else tokens.primaryAccent,
                        trackColor = tokens.surface3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                    )

                    Text(
                        text = "Token Budget: ${budgetSlider.roundToInt()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.secondaryText
                    )
                    Slider(
                        value = budgetSlider,
                        onValueChange = { budgetSlider = it },
                        valueRange = 400f..4000f,
                        onValueChangeFinished = {
                            onUpdatePreferences(autoRetrieveEnabled, budgetSlider.roundToInt(), maxDocsSlider.roundToInt())
                        }
                    )

                    Text(
                        text = "Retrieval Limit: ${maxDocsSlider.roundToInt()} excerpts",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.secondaryText
                    )
                    Slider(
                        value = maxDocsSlider,
                        onValueChange = { maxDocsSlider = it },
                        valueRange = 1f..12f,
                        onValueChangeFinished = {
                            onUpdatePreferences(autoRetrieveEnabled, budgetSlider.roundToInt(), maxDocsSlider.roundToInt())
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SwissPrimaryButton(
                            text = if (draftQuery.isBlank()) "Retrieve Top" else "Match Draft",
                            icon = PhosphorIcons.Regular.ArrowsClockwise,
                            onClick = { onRefreshForDraft(draftQuery) },
                            modifier = Modifier.weight(1f).testTag("local_context_match_draft_button")
                        )
                        if (stageState.excerpts.isNotEmpty()) {
                            SwissOutlinedButton(
                                text = "Clear",
                                icon = PhosphorIcons.Regular.Trash,
                                onClick = onClearStaged,
                                tint = tokens.error
                            )
                        }
                    }
                }
            }

            // Staged / Retrieved Excerpts
            item {
                SwissSectionHeader(
                    title = "Excerpts for Next Request",
                    trailingText = "${stageState.includedExcerpts.size} active"
                )
            }

            if (stageState.excerpts.isEmpty()) {
                item {
                    SwissEmptyState(
                        icon = PhosphorIcons.Regular.FileText,
                        title = "No context excerpts attached",
                        description = "Raw Chat stays clean. Match your draft above or pick any Markdown section below."
                    )
                }
            } else {
                items(stageState.excerpts, key = { it.id }) { excerpt ->
                    SwissSurfaceCard(
                        borderColor = when {
                            excerpt.isDirty -> tokens.warning.copy(alpha = 0.65f)
                            excerpt.isIncluded -> tokens.primaryAccent.copy(alpha = 0.45f)
                            else -> null
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = excerpt.sectionHeading,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = tokens.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${excerpt.relativePath} · ~${excerpt.estimatedTokens} tok",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = tokens.mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { onTogglePinFile(excerpt.relativePath) }) {
                                    Icon(
                                        imageVector = if (excerpt.isPinned) PhosphorIcons.Fill.PushPin else PhosphorIcons.Regular.PushPin,
                                        contentDescription = "Pin file",
                                        tint = if (excerpt.isPinned) tokens.primaryAccent else tokens.secondaryText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Switch(
                                    checked = excerpt.isIncluded,
                                    onCheckedChange = { onToggleIncludeExcerpt(excerpt.id) }
                                )
                                IconButton(onClick = { onRemoveExcerpt(excerpt.id) }) {
                                    Icon(
                                        imageVector = PhosphorIcons.Regular.Trash,
                                        contentDescription = "Remove excerpt",
                                        tint = tokens.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = excerpt.content,
                            onValueChange = { onEditExcerpt(excerpt.id, it) },
                            label = { Text("Editable Markdown excerpt") },
                            minLines = 2,
                            maxLines = 8,
                            shape = RoundedCornerShape(SwissGeometry.radiusSmall),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (excerpt.isDirty) {
                                SwissBadge(text = "Modified", textColor = tokens.warning)
                            } else {
                                SwissBadge(
                                    text = if (excerpt.isIncluded) "Will inject" else "Excluded",
                                    textColor = if (excerpt.isIncluded) tokens.success else tokens.mutedText
                                )
                            }
                            SwissOutlinedButton(
                                text = "Save to .md",
                                icon = PhosphorIcons.Regular.CheckCircle,
                                onClick = { onSaveExcerptToDisk(excerpt.id) },
                                enabled = excerpt.isDirty
                            )
                        }
                    }
                }
            }

            // Search & Manually Select Sections or Files
            item {
                SwissSectionHeader(
                    title = "Add from /local_context/",
                    trailingText = "${contextFiles.size} files"
                )
                SwissSearchField(
                    query = searchQuery,
                    onQueryChange = {
                        searchQuery = it
                        onSearchSections(it)
                    },
                    placeholder = "Search Markdown sections (FTS)..."
                )
            }

            if (contextFiles.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        contextFiles.filter { !it.relativePath.equals("INDEX.md", true) }.forEach { entry ->
                            FilterChip(
                                selected = entry.isPinned,
                                onClick = { onAddFile(entry.relativePath) },
                                leadingIcon = {
                                    Icon(
                                        PhosphorIcons.Regular.Folder,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = "+ ${entry.relativePath}",
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = tokens.glassSurface(useSurface2 = true),
                                    selectedContainerColor = tokens.primaryAccent.copy(alpha = 0.14f)
                                )
                            )
                        }
                    }
                }
            }

            items(stageState.searchResults.take(10), key = { "${it.relativePath}#${it.heading}#${it.lineStart}" }) { sec ->
                Surface(
                    color = tokens.glassSurface(useSurface2 = true),
                    shape = RoundedCornerShape(SwissGeometry.radiusStandard),
                    border = BorderStroke(SwissGeometry.borderWidth, tokens.glassBorder()),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = sec.heading,
                                style = MaterialTheme.typography.labelLarge,
                                color = tokens.primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${sec.relativePath} · ~${sec.estimatedTokens} tok",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = tokens.mutedText
                            )
                            Text(
                                text = sec.body.replace("\n", " "),
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.secondaryText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onAddSection(sec) }) {
                            Icon(
                                imageVector = PhosphorIcons.Regular.Plus,
                                contentDescription = "Stage section",
                                tint = tokens.primaryAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
