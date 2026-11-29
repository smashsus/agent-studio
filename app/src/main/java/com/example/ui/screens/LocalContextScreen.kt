package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Fill
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.fill.PushPin
import com.adamglin.phosphoricons.regular.ArrowsClockwise
import com.adamglin.phosphoricons.regular.CheckCircle
import com.adamglin.phosphoricons.regular.FileText
import com.adamglin.phosphoricons.regular.Folder
import com.adamglin.phosphoricons.regular.PencilSimple
import com.adamglin.phosphoricons.regular.Plus
import com.adamglin.phosphoricons.regular.PushPin
import com.adamglin.phosphoricons.regular.Trash
import com.example.context.ContextCategory
import com.example.context.ContextFileEntry
import com.example.settings.TokenEstimator
import com.example.ui.MainViewModel
import com.example.ui.components.SwissBadge
import com.example.ui.components.SwissDivider
import com.example.ui.components.SwissEmptyState
import com.example.ui.components.SwissOutlinedButton
import com.example.ui.components.SwissPrimaryButton
import com.example.ui.components.SwissSearchField
import com.example.ui.components.SwissSectionHeader
import com.example.ui.components.SwissSurfaceCard
import com.example.ui.components.SwissTopBar
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalSwissTokens
import com.example.ui.theme.SwissGeometry
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch

@Composable
fun LocalContextScreen(
    viewModel: MainViewModel,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSwissTokens.current
    val files by viewModel.contextFiles.collectAsStateWithLifecycle()
    val stageState by viewModel.contextStageState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val hazeState = remember { HazeState() }

    var selectedCategory by rememberSaveable { mutableStateOf(ContextCategory.ALL) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var editingPath by rememberSaveable { mutableStateOf<String?>(null) }
    var editorText by remember { mutableStateOf("") }
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshLocalContext()
    }

    val filteredFiles = remember(files, selectedCategory, searchQuery) {
        files.filter { entry ->
            val matchesCat = selectedCategory == ContextCategory.ALL || entry.category == selectedCategory
            val matchesQuery = searchQuery.isBlank() ||
                entry.title.contains(searchQuery, ignoreCase = true) ||
                entry.relativePath.contains(searchQuery, ignoreCase = true) ||
                entry.previewSnippet.contains(searchQuery, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        SwissTopBar(
            title = "Local Context",
            subtitle = "/local_context/ · ${stageState.ftsEngineLabel}",
            onBack = onBack,
            hazeState = hazeState,
            actions = {
                IconButton(
                    onClick = { viewModel.refreshLocalContext() },
                    modifier = Modifier.testTag("context_refresh_button")
                ) {
                    Icon(
                        PhosphorIcons.Regular.ArrowsClockwise,
                        contentDescription = "Rebuild FTS index",
                        tint = tokens.primaryText
                    )
                }
                IconButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("context_create_file_button")
                ) {
                    Icon(
                        PhosphorIcons.Regular.Plus,
                        contentDescription = "New Markdown file",
                        tint = tokens.primaryAccent
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .testTag("local_context_file_list"),
            contentPadding = PaddingValues(SwissGeometry.screenPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SwissSearchField(
                    query = searchQuery,
                    onQueryChange = { q ->
                        searchQuery = q
                        viewModel.searchContextSections(q)
                    },
                    placeholder = "Full-text search Markdown files & sections..."
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ContextCategory.entries.forEach { cat ->
                        val selected = selectedCategory == cat
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label, style = MaterialTheme.typography.labelSmall) },
                            shape = RoundedCornerShape(10.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = tokens.glassSurface(useSurface2 = true),
                                selectedContainerColor = tokens.primaryAccent.copy(alpha = 0.16f),
                                selectedLabelColor = tokens.primaryAccent
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = tokens.glassBorder(),
                                selectedBorderColor = tokens.primaryAccent.copy(alpha = 0.55f)
                            )
                        )
                    }
                }
            }

            // Active Context Window summary & auto-retrieval toggle
            item {
                SwissSurfaceCard(useSurface2 = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Dynamic Context Retrieval",
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.primaryText
                            )
                            Text(
                                text = "${stageState.includedExcerpts.size} staged · ~${stageState.selectedTokenCount}/${settings.localContextTokenBudget} tokens · Max ${settings.localContextMaxDocs} sections",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = tokens.secondaryText
                            )
                        }
                        Switch(
                            checked = settings.localContextAutoRetrieve,
                            onCheckedChange = { enabled ->
                                viewModel.setLocalContextPreferences(
                                    autoRetrieve = enabled,
                                    tokenBudget = settings.localContextTokenBudget,
                                    maxDocs = settings.localContextMaxDocs
                                )
                            }
                        )
                    }
                }
            }

            // Full-text matched sections when searching
            if (searchQuery.isNotBlank() && stageState.searchResults.isNotEmpty()) {
                item {
                    SwissSectionHeader(
                        title = "Matched Sections",
                        trailingText = "${stageState.searchResults.size} hits"
                    )
                }
                items(
                    stageState.searchResults.take(6),
                    key = { "hit_${it.relativePath}#${it.heading}#${it.lineStart}" }
                ) { sec ->
                    SwissSurfaceCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sec.heading, style = MaterialTheme.typography.titleSmall, color = tokens.primaryText)
                                Text(
                                    "${sec.relativePath} · ~${sec.estimatedTokens} tok",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = tokens.primaryAccent
                                )
                            }
                            SwissOutlinedButton(
                                text = "Stage",
                                icon = PhosphorIcons.Regular.Plus,
                                onClick = { viewModel.addContextSectionToStage(sec) }
                            )
                        }
                        Text(
                            text = sec.body.take(240),
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.secondaryText,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            item {
                SwissSectionHeader(
                    title = "Markdown Knowledge Tree",
                    trailingText = "${filteredFiles.size} files"
                )
            }

            if (filteredFiles.isEmpty()) {
                item {
                    SwissEmptyState(
                        icon = PhosphorIcons.Regular.Folder,
                        title = "No matching Markdown files",
                        description = "Tap + to create a new Markdown file inside /local_context/."
                    )
                }
            } else {
                items(filteredFiles, key = { it.relativePath }) { entry ->
                    ContextFileCard(
                        entry = entry,
                        onPin = { viewModel.togglePinContextFile(entry.relativePath) },
                        onStage = { viewModel.addContextFileToStage(entry.relativePath) },
                        onEdit = {
                            scope.launch {
                                editorText = viewModel.readContextMarkdown(entry.relativePath)
                                editingPath = entry.relativePath
                            }
                        },
                        onDelete = { viewModel.deleteContextMarkdown(entry.relativePath) }
                    )
                }
            }
        }
    }

    editingPath?.let { path ->
        val tokenEstimate = remember(editorText) { TokenEstimator.estimateTextTokens(editorText) }
        AlertDialog(
            onDismissRequest = { editingPath = null },
            containerColor = tokens.surface1,
            shape = RoundedCornerShape(SwissGeometry.radiusDialog),
            title = {
                Column {
                    Text("Edit Markdown", style = MaterialTheme.typography.titleLarge, color = tokens.primaryText)
                    Text(
                        "$path · ~$tokenEstimate tokens",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = tokens.primaryAccent
                    )
                }
            },
            text = {
                OutlinedTextField(
                    value = editorText,
                    onValueChange = { editorText = it },
                    minLines = 10,
                    maxLines = 18,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    shape = RoundedCornerShape(SwissGeometry.radiusSmall),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 220.dp, max = 380.dp)
                )
            },
            confirmButton = {
                SwissPrimaryButton(
                    text = "Save .md",
                    icon = PhosphorIcons.Regular.CheckCircle,
                    onClick = {
                        viewModel.saveContextMarkdown(path, editorText)
                        editingPath = null
                    }
                )
            },
            dismissButton = {
                SwissOutlinedButton(text = "Cancel", onClick = { editingPath = null })
            }
        )
    }

    if (showCreateDialog) {
        var newCategory by remember { mutableStateOf(ContextCategory.KNOWLEDGE) }
        var fileName by remember { mutableStateOf("") }
        var bodyText by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = tokens.surface1,
            shape = RoundedCornerShape(SwissGeometry.radiusDialog),
            title = { Text("New Context Markdown", style = MaterialTheme.typography.titleLarge, color = tokens.primaryText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            ContextCategory.PROJECTS,
                            ContextCategory.KNOWLEDGE,
                            ContextCategory.HISTORY,
                            ContextCategory.SKILLS,
                            ContextCategory.TEMP,
                            ContextCategory.ROOT
                        ).forEach { cat ->
                            FilterChip(
                                selected = newCategory == cat,
                                onClick = { newCategory = cat },
                                label = { Text(cat.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = fileName,
                        onValueChange = { fileName = it },
                        label = { Text("Filename (e.g., api_notes.md)") },
                        singleLine = true,
                        shape = RoundedCornerShape(SwissGeometry.radiusSmall),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bodyText,
                        onValueChange = { bodyText = it },
                        label = { Text("Initial Markdown content (optional)") },
                        minLines = 4,
                        maxLines = 8,
                        shape = RoundedCornerShape(SwissGeometry.radiusSmall),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                SwissPrimaryButton(
                    text = "Create",
                    onClick = {
                        viewModel.createContextMarkdown(newCategory, fileName, bodyText)
                        showCreateDialog = false
                    }
                )
            },
            dismissButton = {
                SwissOutlinedButton(text = "Cancel", onClick = { showCreateDialog = false })
            }
        )
    }
}

@Composable
private fun ContextFileCard(
    entry: ContextFileEntry,
    onPin: () -> Unit,
    onStage: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = LocalSwissTokens.current
    val isIndex = entry.relativePath.equals("INDEX.md", ignoreCase = true)

    SwissSurfaceCard(
        borderColor = if (entry.isPinned) tokens.primaryAccent.copy(alpha = 0.55f) else null
    ) {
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
                Surface(
                    color = tokens.primaryAccent.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            PhosphorIcons.Regular.FileText,
                            contentDescription = null,
                            tint = tokens.primaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${entry.relativePath} · ~${entry.estimatedTokens} tok",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = tokens.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                SwissBadge(text = entry.category.label, textColor = tokens.secondaryAccent)
                if (!isIndex) {
                    IconButton(onClick = onPin) {
                        Icon(
                            imageVector = if (entry.isPinned) PhosphorIcons.Fill.PushPin else PhosphorIcons.Regular.PushPin,
                            contentDescription = "Pin context file",
                            tint = if (entry.isPinned) tokens.primaryAccent else tokens.secondaryText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        if (entry.previewSnippet.isNotBlank()) {
            Text(
                text = entry.previewSnippet,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.secondaryText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        SwissDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SwissOutlinedButton(
                text = "Edit .md",
                icon = PhosphorIcons.Regular.PencilSimple,
                onClick = onEdit,
                modifier = Modifier.weight(1f)
            )
            if (!isIndex) {
                SwissOutlinedButton(
                    text = "Stage",
                    icon = PhosphorIcons.Regular.Plus,
                    onClick = onStage,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDelete) {
                    Icon(
                        PhosphorIcons.Regular.Trash,
                        contentDescription = "Delete file",
                        tint = tokens.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
