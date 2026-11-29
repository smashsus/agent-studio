package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.adamglin.phosphoricons.Duotone
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.duotone.Code
import com.adamglin.phosphoricons.regular.ArrowLeft
import com.adamglin.phosphoricons.regular.CaretDown
import com.adamglin.phosphoricons.regular.ChatsCircle
import com.adamglin.phosphoricons.regular.CheckCircle
import com.adamglin.phosphoricons.regular.DownloadSimple
import com.adamglin.phosphoricons.regular.FileCode
import com.adamglin.phosphoricons.regular.FileText
import com.adamglin.phosphoricons.regular.Folder
import com.adamglin.phosphoricons.regular.LockSimple
import com.adamglin.phosphoricons.regular.Paperclip
import com.adamglin.phosphoricons.regular.PencilSimple
import com.adamglin.phosphoricons.regular.Plus
import com.adamglin.phosphoricons.regular.ShareNetwork
import com.adamglin.phosphoricons.regular.ShieldCheck
import com.adamglin.phosphoricons.regular.X
import com.example.github.GitHubAuthState
import com.example.github.GitHubBranch
import com.example.github.GitHubCodeSearchHit
import com.example.github.GitHubCommit
import com.example.github.GitHubContentEntry
import com.example.github.GitHubContextAttachment
import com.example.github.GitHubFileContent
import com.example.github.GitHubIssue
import com.example.github.GitHubPullRequest
import com.example.github.GitHubRepo
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalSwissTokens
import com.example.ui.theme.SwissGeometry

/**
 * Modular GitHub repository & file browser with multi-file Agent Context selection,
 * workspace pulling, and direct push/PR workflows.
 */
@Composable
fun GitHubRepositoryBrowser(
    auth: GitHubAuthState.Authenticated,
    repos: List<GitHubRepo>,
    selectedRepo: GitHubRepo?,
    branches: List<GitHubBranch>,
    selectedBranch: String,
    entries: List<GitHubContentEntry>,
    currentPath: String,
    fileContent: GitHubFileContent?,
    readme: GitHubFileContent?,
    commits: List<GitHubCommit>,
    issues: List<GitHubIssue>,
    pullRequests: List<GitHubPullRequest>,
    codeHits: List<GitHubCodeSearchHit>,
    contextAttachments: List<GitHubContextAttachment>,
    directAgentAccess: Boolean,
    isLoading: Boolean,
    onToggleDirectAgentAccess: (Boolean) -> Unit,
    onSearchRepos: (String) -> Unit,
    onSelectRepo: (GitHubRepo) -> Unit,
    onClearSelectedRepo: () -> Unit,
    onSelectBranch: (String) -> Unit,
    onNavigatePath: (String) -> Unit,
    onNavigateUp: () -> Unit,
    onOpenFile: (String) -> Unit,
    onCloseFile: () -> Unit,
    onSearchCode: (String) -> Unit,
    onToggleFileContext: (String) -> Unit,
    onAttachOpenedFileToContext: (GitHubFileContent) -> Unit,
    onRemoveContextFile: (String, String) -> Unit,
    onClearAllContextFiles: () -> Unit,
    onUseContextInChat: () -> Unit,
    onPullRepoToWorkspace: () -> Unit,
    onOpenCreateFileDialog: () -> Unit,
    onOpenEditFileDialog: (GitHubFileContent) -> Unit,
    onOpenCreateBranchDialog: () -> Unit,
    onOpenCreatePrDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSwissTokens.current
    var repoSearchQuery by rememberSaveable { mutableStateOf("") }
    var codeSearchQuery by rememberSaveable { mutableStateOf("") }
    var activeRepoTab by rememberSaveable { mutableIntStateOf(0) }
    var branchMenuExpanded by remember { mutableStateOf(false) }

    val selectedPathsInCurrentRepo = remember(contextAttachments, selectedRepo) {
        val fullName = selectedRepo?.fullName ?: return@remember emptySet()
        contextAttachments
            .filter { it.repoFullName == fullName }
            .map { it.path }
            .toSet()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("github_repository_browser"),
        contentPadding = PaddingValues(SwissGeometry.screenPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Selected Agent Context Strip (visible whenever user picks >= 1 file across repos)
        if (contextAttachments.isNotEmpty()) {
            item(key = "selected_context_summary") {
                SwissSurfaceCard(
                    borderColor = tokens.primaryAccent.copy(alpha = 0.55f),
                    useSurface2 = true
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Regular.Paperclip,
                                contentDescription = null,
                                tint = tokens.primaryAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Agent Context (${contextAttachments.size} selected)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.primaryText
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SwissOutlinedButton(
                                text = "Clear",
                                onClick = onClearAllContextFiles,
                                modifier = Modifier.testTag("github_clear_context_button")
                            )
                            SwissPrimaryButton(
                                text = "Use in Chat",
                                icon = PhosphorIcons.Regular.ChatsCircle,
                                onClick = onUseContextInChat,
                                modifier = Modifier.testTag("github_use_in_chat_button")
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        contextAttachments.forEach { att ->
                            Surface(
                                color = tokens.primaryAccent.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(0.75.dp, tokens.primaryAccent.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${att.repoFullName.substringAfter('/')}/${att.path}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = tokens.primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    IconButton(
                                        onClick = { onRemoveContextFile(att.repoFullName, att.path) },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = PhosphorIcons.Regular.X,
                                            contentDescription = "Remove ${att.path}",
                                            tint = tokens.secondaryText,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectedRepo == null) {
            item(key = "auth_summary_card") {
                SwissSurfaceCard(useSurface2 = true) {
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
                            Icon(
                                PhosphorIcons.Regular.LockSimple,
                                contentDescription = null,
                                tint = tokens.success,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    "${auth.displayName} (@${auth.login})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = tokens.primaryText
                                )
                                Text(
                                    "Scopes: ${auth.scopeSummary} · Android Keystore",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.secondaryText
                                )
                            }
                        }
                        SwissBadge(text = "Connected", textColor = tokens.success)
                    }
                    SwissDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                "Direct Agent Push & Pull",
                                style = MaterialTheme.typography.labelLarge,
                                color = tokens.primaryText
                            )
                            Text(
                                "Let the AI agent read, pull, commit, branch, and open PRs directly without approval hurdles",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.secondaryText
                            )
                        }
                        Switch(
                            checked = directAgentAccess,
                            onCheckedChange = onToggleDirectAgentAccess,
                            modifier = Modifier.testTag("github_direct_agent_switch")
                        )
                    }
                }
            }

            item(key = "repo_search_bar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SwissSearchField(
                        query = repoSearchQuery,
                        onQueryChange = { repoSearchQuery = it },
                        placeholder = "Search GitHub repositories...",
                        modifier = Modifier.weight(1f)
                    )
                    SwissPrimaryButton(
                        text = "Find",
                        onClick = { onSearchRepos(repoSearchQuery) }
                    )
                }
            }

            item(key = "repo_list_header") {
                SwissSectionHeader(
                    title = "Repositories",
                    trailingText = "${repos.size} loaded"
                )
            }

            if (repos.isEmpty()) {
                item(key = "repo_empty_state") {
                    SwissEmptyState(
                        icon = PhosphorIcons.Duotone.Code,
                        title = "No repositories loaded",
                        description = "Tap refresh or search for a repository by name."
                    )
                }
            } else {
                items(repos, key = { it.id }) { repo ->
                    SwissSurfaceCard(
                        modifier = Modifier
                            .clickable { onSelectRepo(repo) }
                            .testTag("github_repo_card_${repo.name}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = repo.fullName,
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.primaryText,
                                modifier = Modifier.weight(1f)
                            )
                            SwissBadge(
                                text = if (repo.isPrivate) "Private" else "Public",
                                textColor = if (repo.isPrivate) tokens.warning else tokens.primaryAccent
                            )
                        }
                        if (repo.description.isNotBlank()) {
                            Text(
                                text = repo.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.secondaryText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "Branch: ${repo.defaultBranch} · ★ ${repo.starsCount} · Issues: ${repo.openIssuesCount} · Updated ${repo.updatedAt}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = tokens.mutedText
                        )
                    }
                }
            }
        } else {
            val repo = selectedRepo
            // Selected Repo Header + Branch Selector + Pull to Workspace
            item(key = "selected_repo_header") {
                SwissSurfaceCard(useSurface2 = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(SwissGeometry.minTouchTarget)
                                    .clip(CircleShape)
                                    .clickable(onClick = onClearSelectedRepo)
                                    .testTag("github_back_to_repos_button")
                            ) {
                                Icon(
                                    PhosphorIcons.Regular.ArrowLeft,
                                    contentDescription = "Back to repositories",
                                    tint = tokens.primaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = repo.fullName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = tokens.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "★ ${repo.starsCount} · ${repo.openIssuesCount} open issues",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.secondaryText
                                )
                            }
                        }

                        Box {
                            Surface(
                                color = tokens.primaryAccent.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(0.75.dp, tokens.primaryAccent.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { branchMenuExpanded = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = selectedBranch,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = tokens.primaryAccent
                                    )
                                    Icon(
                                        PhosphorIcons.Regular.CaretDown,
                                        contentDescription = "Select branch",
                                        tint = tokens.primaryAccent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = branchMenuExpanded,
                                onDismissRequest = { branchMenuExpanded = false }
                            ) {
                                branches.forEach { br ->
                                    DropdownMenuItem(
                                        text = { Text(br.name) },
                                        onClick = {
                                            branchMenuExpanded = false
                                            onSelectBranch(br.name)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SwissOutlinedButton(
                            text = if (currentPath.isBlank()) "Pull Repo to Workspace" else "Pull Folder",
                            icon = PhosphorIcons.Regular.DownloadSimple,
                            enabled = !isLoading,
                            onClick = onPullRepoToWorkspace,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("github_pull_workspace_button")
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Files", "README", "Commits", "Issues & PRs").forEachIndexed { idx, label ->
                            FilterChip(
                                selected = activeRepoTab == idx,
                                onClick = { activeRepoTab = idx },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                shape = RoundedCornerShape(10.dp)
                            )
                        }
                    }
                }
            }

            // Quick repo switcher strip
            if (repos.size > 1) {
                item(key = "repo_switcher_strip") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        repos.take(10).forEach { r ->
                            FilterChip(
                                selected = r.id == repo.id,
                                onClick = { onSelectRepo(r) },
                                label = { Text(r.name, style = MaterialTheme.typography.labelSmall) },
                                shape = RoundedCornerShape(10.dp)
                            )
                        }
                    }
                }
            }

            when (activeRepoTab) {
                // 0. Files + Multi-File Context Selection + Viewer/Editor
                0 -> {
                    item(key = "code_search_row") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SwissSearchField(
                                query = codeSearchQuery,
                                onQueryChange = { codeSearchQuery = it },
                                placeholder = "Search code in ${repo.name}...",
                                modifier = Modifier.weight(1f)
                            )
                            SwissOutlinedButton(
                                text = "Search",
                                onClick = { onSearchCode(codeSearchQuery) }
                            )
                        }
                    }

                    if (codeHits.isNotEmpty()) {
                        item(key = "code_hits_header") {
                            SwissSectionHeader(title = "Code Search Results", trailingText = "${codeHits.size}")
                        }
                        items(codeHits, key = { "hit_${it.path}" }) { hit ->
                            val isSelectedForContext = hit.path in selectedPathsInCurrentRepo
                            SwissSurfaceCard(
                                borderColor = if (isSelectedForContext) tokens.primaryAccent.copy(alpha = 0.5f) else null,
                                modifier = Modifier.clickable { onOpenFile(hit.path) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(hit.name, style = MaterialTheme.typography.titleSmall, color = tokens.primaryText)
                                        Text(
                                            hit.path,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                            color = tokens.primaryAccent
                                        )
                                    }
                                    Checkbox(
                                        checked = isSelectedForContext,
                                        onCheckedChange = { onToggleFileContext(hit.path) }
                                    )
                                }
                            }
                        }
                    }

                    val openedFile = fileContent
                    if (openedFile != null) {
                        item(key = "opened_file_preview") {
                            val inContext = openedFile.path in selectedPathsInCurrentRepo
                            SwissSurfaceCard(borderColor = tokens.primaryAccent.copy(alpha = 0.5f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(openedFile.path, style = MaterialTheme.typography.titleSmall, color = tokens.primaryText)
                                        Text(
                                            "${openedFile.sizeBytes} bytes · sha ${openedFile.sha.take(7)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                            color = tokens.mutedText
                                        )
                                    }
                                    IconButton(onClick = onCloseFile) {
                                        Icon(PhosphorIcons.Regular.X, contentDescription = "Close file", tint = tokens.secondaryText)
                                    }
                                }
                                Surface(
                                    color = tokens.glassSurface(useSurface2 = true),
                                    shape = RoundedCornerShape(SwissGeometry.radiusSmall),
                                    border = BorderStroke(0.75.dp, tokens.glassBorder()),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = openedFile.content.take(12_000),
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = tokens.primaryText,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SwissOutlinedButton(
                                        text = if (inContext) "In Context ✓" else "Add to Context",
                                        icon = if (inContext) PhosphorIcons.Regular.CheckCircle else PhosphorIcons.Regular.Paperclip,
                                        onClick = {
                                            if (inContext) onRemoveContextFile(repo.fullName, openedFile.path)
                                            else onAttachOpenedFileToContext(openedFile)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    SwissPrimaryButton(
                                        text = "Edit & Commit",
                                        icon = PhosphorIcons.Regular.PencilSimple,
                                        onClick = { onOpenEditFileDialog(openedFile) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    } else {
                        item(key = "path_breadcrumbs") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (currentPath.isNotBlank()) {
                                        SwissOutlinedButton(
                                            text = "Up",
                                            icon = PhosphorIcons.Regular.ArrowLeft,
                                            onClick = onNavigateUp
                                        )
                                    }
                                    Text(
                                        text = "/$currentPath",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                        color = tokens.secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                SwissOutlinedButton(
                                    text = "New File",
                                    icon = PhosphorIcons.Regular.Plus,
                                    onClick = onOpenCreateFileDialog
                                )
                            }
                        }

                        items(entries, key = { it.path }) { entry ->
                            val isSelected = !entry.isDirectory && entry.path in selectedPathsInCurrentRepo
                            SwissSurfaceCard(
                                borderColor = if (isSelected) tokens.primaryAccent.copy(alpha = 0.55f) else null,
                                modifier = Modifier
                                    .clickable {
                                        if (entry.isDirectory) onNavigatePath(entry.path)
                                        else onOpenFile(entry.path)
                                    }
                                    .testTag("github_entry_${entry.name}")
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
                                        Icon(
                                            imageVector = if (entry.isDirectory) PhosphorIcons.Regular.Folder else PhosphorIcons.Regular.FileCode,
                                            contentDescription = null,
                                            tint = if (entry.isDirectory) tokens.primaryAccent else tokens.secondaryAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = tokens.primaryText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (entry.isDirectory) "Directory" else "${entry.sizeBytes} B · Tap to view",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tokens.mutedText
                                            )
                                        }
                                    }

                                    if (entry.isDirectory) {
                                        SwissBadge(text = "Dir", textColor = tokens.mutedText)
                                    } else {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            AnimatedVisibility(visible = isSelected) {
                                                SwissBadge(
                                                    text = "Context",
                                                    textColor = tokens.primaryAccent,
                                                    modifier = Modifier.padding(end = 4.dp)
                                                )
                                            }
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .defaultMinSize(minWidth = SwissGeometry.minTouchTarget, minHeight = SwissGeometry.minTouchTarget)
                                            ) {
                                                Checkbox(
                                                    checked = isSelected,
                                                    onCheckedChange = { onToggleFileContext(entry.path) },
                                                    modifier = Modifier.testTag("github_select_context_${entry.name}")
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 1. README
                1 -> {
                    val rm = readme
                    item(key = "readme_card") {
                        if (rm == null) {
                            SwissEmptyState(
                                icon = PhosphorIcons.Regular.FileText,
                                title = "No README found",
                                description = "This branch does not contain a README file."
                            )
                        } else {
                            val inContext = rm.path in selectedPathsInCurrentRepo
                            SwissSurfaceCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(rm.name, style = MaterialTheme.typography.titleMedium, color = tokens.primaryText)
                                    SwissOutlinedButton(
                                        text = if (inContext) "In Context ✓" else "Add to Context",
                                        icon = if (inContext) PhosphorIcons.Regular.CheckCircle else PhosphorIcons.Regular.Paperclip,
                                        onClick = {
                                            if (inContext) onRemoveContextFile(repo.fullName, rm.path)
                                            else onAttachOpenedFileToContext(rm)
                                        }
                                    )
                                }
                                SwissDivider()
                                Text(
                                    text = rm.content,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.secondaryText
                                )
                            }
                        }
                    }
                }

                // 2. Commits
                2 -> {
                    item(key = "commits_header") {
                        SwissSectionHeader(title = "Recent Commits ($selectedBranch)", trailingText = "${commits.size}")
                    }
                    items(commits, key = { it.sha }) { c ->
                        SwissSurfaceCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = c.message,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = tokens.primaryText,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                SwissBadge(text = c.shortSha, textColor = tokens.primaryAccent)
                            }
                            Text(
                                text = "${c.authorName} · ${c.date}",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.mutedText
                            )
                        }
                    }
                }

                // 3. Issues & Pull Requests + Branch/PR Creation
                3 -> {
                    item(key = "write_ops_card") {
                        SwissSurfaceCard(useSurface2 = true) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    PhosphorIcons.Regular.ShieldCheck,
                                    contentDescription = null,
                                    tint = tokens.warning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    "Manual Branch & PR Actions",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = tokens.primaryText
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SwissOutlinedButton(
                                    text = "New Branch",
                                    icon = PhosphorIcons.Regular.Plus,
                                    onClick = onOpenCreateBranchDialog,
                                    modifier = Modifier.weight(1f)
                                )
                                SwissPrimaryButton(
                                    text = "Open PR",
                                    icon = PhosphorIcons.Regular.ShareNetwork,
                                    onClick = onOpenCreatePrDialog,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    item(key = "prs_header") {
                        SwissSectionHeader(title = "Open Pull Requests", trailingText = "${pullRequests.size}")
                    }
                    if (pullRequests.isEmpty()) {
                        item(key = "prs_empty") {
                            Text("No open pull requests.", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                        }
                    } else {
                        items(pullRequests, key = { "pr_${it.number}" }) { pr ->
                            SwissSurfaceCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "#${pr.number} ${pr.title}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = tokens.primaryText,
                                        modifier = Modifier.weight(1f)
                                    )
                                    SwissBadge(text = pr.state, textColor = tokens.success)
                                }
                                Text(
                                    "${pr.headBranch} -> ${pr.baseBranch} · @${pr.author} · ${pr.updatedAt}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = tokens.mutedText
                                )
                            }
                        }
                    }

                    item(key = "issues_header") {
                        SwissSectionHeader(title = "Open Issues", trailingText = "${issues.size}")
                    }
                    if (issues.isEmpty()) {
                        item(key = "issues_empty") {
                            Text("No open issues.", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                        }
                    } else {
                        items(issues, key = { "iss_${it.number}" }) { issue ->
                            SwissSurfaceCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "#${issue.number} ${issue.title}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = tokens.primaryText,
                                        modifier = Modifier.weight(1f)
                                    )
                                    SwissBadge(text = issue.state, textColor = tokens.primaryAccent)
                                }
                                Text(
                                    "@${issue.author} · ${issue.updatedAt}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.mutedText
                                )
                                if (issue.bodyPreview.isNotBlank()) {
                                    Text(
                                        issue.bodyPreview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.secondaryText,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
