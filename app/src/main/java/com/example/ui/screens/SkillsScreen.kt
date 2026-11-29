package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.ArrowsClockwise
import com.adamglin.phosphoricons.regular.CheckCircle
import com.adamglin.phosphoricons.regular.DownloadSimple
import com.adamglin.phosphoricons.regular.PencilSimple
import com.adamglin.phosphoricons.regular.Plus
import com.adamglin.phosphoricons.regular.ShareNetwork
import com.adamglin.phosphoricons.regular.ShieldCheck
import com.adamglin.phosphoricons.regular.Trash
import com.adamglin.phosphoricons.regular.Wrench
import com.example.skills.SkillDefinition
import com.example.ui.MainViewModel
import com.example.ui.components.SwissBadge
import com.example.ui.components.SwissDivider
import com.example.ui.components.SwissEmptyState
import com.example.ui.components.SwissOutlinedButton
import com.example.ui.components.SwissPrimaryButton
import com.example.ui.components.SwissSearchField
import com.example.ui.components.SwissSectionHeader
import com.example.ui.components.SwissSettingRow
import com.example.ui.components.SwissSurfaceCard
import com.example.ui.components.SwissTopBar
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalSwissTokens
import com.example.ui.theme.SwissGeometry
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

@Composable
fun SkillsScreen(
    viewModel: MainViewModel,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSwissTokens.current
    val skills by viewModel.skills.collectAsStateWithLifecycle()
    val armedIds by viewModel.manuallyArmedSkillIds.collectAsStateWithLifecycle()
    val lastActivated by viewModel.lastActivatedSkills.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val hazeState = remember { HazeState() }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var editingSkill by remember { mutableStateOf<SkillDefinition?>(null) }
    var editingMarkdown by remember { mutableStateOf("") }
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var pendingExportSkillId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.refreshSkills()
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importSkillUri(uri)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        val skillId = pendingExportSkillId
        pendingExportSkillId = null
        if (uri != null && skillId != null) {
            viewModel.exportSkillUri(skillId, uri)
        }
    }

    val filteredSkills = remember(skills, searchQuery) {
        if (searchQuery.isBlank()) skills
        else skills.filter {
            it.name.contains(searchQuery, true) ||
                it.description.contains(searchQuery, true) ||
                it.triggers.any { t -> t.contains(searchQuery, true) }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        SwissTopBar(
            title = "Skills",
            subtitle = "/skills/ · Modular SKILL.md definitions",
            onBack = onBack,
            hazeState = hazeState,
            actions = {
                IconButton(
                    onClick = { importLauncher.launch(arrayOf("text/markdown", "text/plain", "*/*")) },
                    modifier = Modifier.testTag("skills_import_button")
                ) {
                    Icon(
                        PhosphorIcons.Regular.DownloadSimple,
                        contentDescription = "Import SKILL.md",
                        tint = tokens.primaryText
                    )
                }
                IconButton(
                    onClick = { viewModel.refreshSkills() },
                    modifier = Modifier.testTag("skills_refresh_button")
                ) {
                    Icon(
                        PhosphorIcons.Regular.ArrowsClockwise,
                        contentDescription = "Re-index skills",
                        tint = tokens.primaryText
                    )
                }
                IconButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("skills_create_button")
                ) {
                    Icon(
                        PhosphorIcons.Regular.Plus,
                        contentDescription = "New Custom Skill",
                        tint = tokens.primaryAccent
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .testTag("skills_list"),
            contentPadding = PaddingValues(SwissGeometry.screenPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SwissSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Search skills or trigger keywords..."
                )
            }

            // Policy separation & selective activation banner
            item {
                SwissSurfaceCard(useSurface2 = true, padding = PaddingValues(0.dp)) {
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.ShieldCheck,
                        title = "Auto-Match Relevant Skills",
                        description = "Only relevant or manually armed SKILL.md files inject into a prompt; tool permissions remain separate",
                        currentValue = if (settings.skillsAutoMatch) "Selective keyword matching on" else "Manual arming only",
                        trailing = {
                            Switch(
                                checked = settings.skillsAutoMatch,
                                onCheckedChange = { viewModel.setSkillsAutoMatch(it) },
                                modifier = Modifier.testTag("skills_automatch_switch")
                            )
                        }
                    )
                }
            }

            if (lastActivated.isNotEmpty()) {
                item {
                    SwissSectionHeader(
                        title = "Activated on Last Request",
                        trailingText = "${lastActivated.size} active"
                    )
                    SwissSurfaceCard {
                        lastActivated.forEachIndexed { idx, info ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(info.name, style = MaterialTheme.typography.titleSmall, color = tokens.primaryText)
                                    Text(info.reason, style = MaterialTheme.typography.bodySmall, color = tokens.secondaryText)
                                }
                                SwissBadge(text = "~${info.estimatedTokens} tok", textColor = tokens.primaryAccent)
                            }
                            if (idx < lastActivated.lastIndex) SwissDivider()
                        }
                    }
                }
            }

            item {
                SwissSectionHeader(
                    title = "Installed Skills",
                    trailingText = "${filteredSkills.count { it.enabled }}/${filteredSkills.size} enabled"
                )
            }

            if (filteredSkills.isEmpty()) {
                item {
                    SwissEmptyState(
                        icon = PhosphorIcons.Regular.Wrench,
                        title = "No skills matched",
                        description = "Tap + to create a custom SKILL.md or import one."
                    )
                }
            } else {
                items(filteredSkills, key = { it.id }) { skill ->
                    val armed = skill.id in armedIds
                    SkillCard(
                        skill = skill,
                        isArmed = armed,
                        onToggleEnabled = { enabled -> viewModel.toggleSkillEnabled(skill.id, enabled) },
                        onToggleArmed = { viewModel.toggleManuallyArmedSkill(skill.id) },
                        onEdit = {
                            editingMarkdown = skill.markdownContent
                            editingSkill = skill
                        },
                        onExport = {
                            pendingExportSkillId = skill.id
                            exportLauncher.launch("${skill.folderPath.substringAfterLast('/')}-SKILL.md")
                        },
                        onDelete = if (!skill.isBuiltIn) {
                            { viewModel.deleteCustomSkill(skill.id) }
                        } else null
                    )
                }
            }
        }
    }

    editingSkill?.let { skill ->
        AlertDialog(
            onDismissRequest = { editingSkill = null },
            containerColor = tokens.surface1,
            shape = RoundedCornerShape(SwissGeometry.radiusDialog),
            title = {
                Column {
                    Text("Edit SKILL.md", style = MaterialTheme.typography.titleLarge, color = tokens.primaryText)
                    Text(
                        text = "${skill.folderPath}/SKILL.md",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = tokens.primaryAccent
                    )
                }
            },
            text = {
                OutlinedTextField(
                    value = editingMarkdown,
                    onValueChange = { editingMarkdown = it },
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
                    text = "Save SKILL.md",
                    icon = PhosphorIcons.Regular.CheckCircle,
                    onClick = {
                        viewModel.saveSkillMarkdown(skill.folderPath, editingMarkdown)
                        editingSkill = null
                    }
                )
            },
            dismissButton = {
                SwissOutlinedButton(text = "Cancel", onClick = { editingSkill = null })
            }
        )
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var slug by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        var triggersCsv by remember { mutableStateOf("") }
        var instructions by remember { mutableStateOf("- Keep responses focused and accurate.\n") }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = tokens.surface1,
            shape = RoundedCornerShape(SwissGeometry.radiusDialog),
            title = { Text("Create Custom Skill", style = MaterialTheme.typography.titleLarge, color = tokens.primaryText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Skill Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = slug,
                        onValueChange = { slug = it },
                        label = { Text("Folder Slug (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = triggersCsv,
                        onValueChange = { triggersCsv = it },
                        label = { Text("Triggers (comma-separated)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = instructions,
                        onValueChange = { instructions = it },
                        label = { Text("Markdown Instructions") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                SwissPrimaryButton(
                    text = "Create Skill",
                    onClick = {
                        viewModel.createCustomSkill(slug, name, description, triggersCsv, instructions)
                        showCreateDialog = false
                    },
                    enabled = name.isNotBlank()
                )
            },
            dismissButton = {
                SwissOutlinedButton(text = "Cancel", onClick = { showCreateDialog = false })
            }
        )
    }
}

@Composable
private fun SkillCard(
    skill: SkillDefinition,
    isArmed: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleArmed: () -> Unit,
    onEdit: () -> Unit,
    onExport: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val tokens = LocalSwissTokens.current
    SwissSurfaceCard(
        borderColor = when {
            isArmed -> tokens.primaryAccent.copy(alpha = 0.65f)
            skill.enabled -> null
            else -> tokens.border.copy(alpha = 0.4f)
        }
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
                            PhosphorIcons.Regular.Wrench,
                            contentDescription = null,
                            tint = tokens.primaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = skill.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${skill.folderPath}/SKILL.md · ~${skill.estimatedTokens} tok",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = tokens.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Switch(
                checked = skill.enabled,
                onCheckedChange = onToggleEnabled
            )
        }

        Text(
            text = skill.description,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.secondaryText
        )

        if (skill.triggers.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SwissBadge(
                    text = if (skill.isBuiltIn) "Built-in" else "Custom",
                    textColor = tokens.secondaryAccent
                )
                skill.triggers.take(6).forEach { trigger ->
                    SwissBadge(text = trigger, textColor = tokens.mutedText)
                }
            }
        }

        SwissDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = isArmed,
                enabled = skill.enabled,
                onClick = onToggleArmed,
                label = {
                    Text(
                        if (isArmed) "Armed" else "Arm Next",
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                shape = RoundedCornerShape(10.dp),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = tokens.glassSurface(useSurface2 = true),
                    selectedContainerColor = tokens.primaryAccent.copy(alpha = 0.16f),
                    selectedLabelColor = tokens.primaryAccent
                )
            )
            SwissOutlinedButton(
                text = "Edit",
                icon = PhosphorIcons.Regular.PencilSimple,
                onClick = onEdit,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onExport) {
                Icon(
                    PhosphorIcons.Regular.ShareNetwork,
                    contentDescription = "Export SKILL.md",
                    tint = tokens.secondaryText,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(
                        PhosphorIcons.Regular.Trash,
                        contentDescription = "Delete custom skill",
                        tint = tokens.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
