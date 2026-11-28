package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Duotone
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.duotone.Code
import com.adamglin.phosphoricons.regular.ArrowLeft
import com.adamglin.phosphoricons.regular.ArrowSquareOut
import com.adamglin.phosphoricons.regular.ArrowsClockwise
import com.adamglin.phosphoricons.regular.CaretDown
import com.adamglin.phosphoricons.regular.CheckCircle
import com.adamglin.phosphoricons.regular.FileCode
import com.adamglin.phosphoricons.regular.FileText
import com.adamglin.phosphoricons.regular.Folder
import com.adamglin.phosphoricons.regular.Key
import com.adamglin.phosphoricons.regular.LockSimple
import com.adamglin.phosphoricons.regular.Paperclip
import com.adamglin.phosphoricons.regular.PencilSimple
import com.adamglin.phosphoricons.regular.PlugsConnected
import com.adamglin.phosphoricons.regular.Plus
import com.adamglin.phosphoricons.regular.ShareNetwork
import com.adamglin.phosphoricons.regular.ShieldCheck
import com.adamglin.phosphoricons.regular.SignOut
import com.adamglin.phosphoricons.regular.X
import com.example.github.GitHubAuthState
import com.example.github.PendingGitHubWriteAction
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

@Composable
fun GitHubScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tokens = LocalSwissTokens.current
    val authState by viewModel.gitHubAuthState.collectAsStateWithLifecycle()
    val repos by viewModel.gitHubRepos.collectAsStateWithLifecycle()
    val selectedRepo by viewModel.gitHubSelectedRepo.collectAsStateWithLifecycle()
    val branches by viewModel.gitHubBranches.collectAsStateWithLifecycle()
    val selectedBranch by viewModel.gitHubSelectedBranch.collectAsStateWithLifecycle()
    val entries by viewModel.gitHubEntries.collectAsStateWithLifecycle()
    val currentPath by viewModel.gitHubCurrentPath.collectAsStateWithLifecycle()
    val fileContent by viewModel.gitHubFileContent.collectAsStateWithLifecycle()
    val readme by viewModel.gitHubReadme.collectAsStateWithLifecycle()
    val commits by viewModel.gitHubCommits.collectAsStateWithLifecycle()
    val issues by viewModel.gitHubIssues.collectAsStateWithLifecycle()
    val pullRequests by viewModel.gitHubPullRequests.collectAsStateWithLifecycle()
    val codeHits by viewModel.gitHubCodeSearchHits.collectAsStateWithLifecycle()
    val isLoading by viewModel.gitHubIsLoading.collectAsStateWithLifecycle()
    val pendingWrite by viewModel.pendingGitHubWrite.collectAsStateWithLifecycle()

    var repoSearchQuery by rememberSaveable { mutableStateOf("") }
    var codeSearchQuery by rememberSaveable { mutableStateOf("") }
    var activeRepoTab by rememberSaveable { mutableIntStateOf(0) }
    var branchMenuExpanded by remember { mutableStateOf(false) }

    // Write dialogs state
    var showCreateFileDialog by remember { mutableStateOf(false) }
    var editingRemoteFile by remember { mutableStateOf(false) }
    var remoteEditContent by remember { mutableStateOf("") }
    var remoteCommitMessage by remember { mutableStateOf("") }
    var showCreateBranchDialog by remember { mutableStateOf(false) }
    var showCreatePrDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        SwissTopBar(
            title = "GitHub",
            subtitle = when (val auth = authState) {
                is GitHubAuthState.Authenticated -> "@${auth.login} · ${auth.authMethod}"
                is GitHubAuthState.DeviceFlowPending -> "OAuth Device Flow pending"
                GitHubAuthState.SignedOut -> "Connect with Keystore-encrypted token or OAuth"
            },
            actions = {
                if (authState is GitHubAuthState.Authenticated) {
                    IconButton(onClick = { viewModel.loadGitHubRepos() }) {
                        Icon(
                            PhosphorIcons.Regular.ArrowsClockwise,
                            contentDescription = "Refresh repositories",
                            tint = tokens.primaryText
                        )
                    }
                    IconButton(onClick = { viewModel.signOutGitHub() }) {
                        Icon(
                            PhosphorIcons.Regular.SignOut,
                            contentDescription = "Sign out of GitHub",
                            tint = tokens.error
                        )
                    }
                }
            }
        )

        if (isLoading) {
            LinearProgressIndicator(
                color = tokens.primaryAccent,
                trackColor = tokens.surface3,
                modifier = Modifier.fillMaxWidth()
            )
        }

        when (val auth = authState) {
            is GitHubAuthState.SignedOut,
            is GitHubAuthState.DeviceFlowPending -> {
                GitHubSignInView(
                    authState = auth,
                    isLoading = isLoading,
                    onSignInPat = { viewModel.signInGitHubPat(it) },
                    onStartDeviceFlow = { clientId, writeScope ->
                        viewModel.startGitHubDeviceFlow(clientId, writeScope)
                    },
                    onOpenVerificationUri = { url ->
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    onPollDeviceFlow = { viewModel.pollGitHubDeviceFlow() },
                    onCopyCode = { code -> viewModel.copyToClipboard("GitHub Device Code", code) }
                )
            }

            is GitHubAuthState.Authenticated -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("github_authenticated_list"),
                    contentPadding = PaddingValues(SwissGeometry.screenPadding),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (selectedRepo == null) {
                        item {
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
                                                "Scopes: ${auth.scopeSummary} · Stored in Android Keystore",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tokens.secondaryText
                                            )
                                        }
                                    }
                                    SwissBadge(text = "Encrypted", textColor = tokens.success)
                                }
                            }
                        }

                        item {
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
                                    onClick = { viewModel.searchGitHubRepos(repoSearchQuery) }
                                )
                            }
                        }

                        item {
                            SwissSectionHeader(
                                title = "Repositories",
                                trailingText = "${repos.size} loaded"
                            )
                        }

                        if (repos.isEmpty()) {
                            item {
                                SwissEmptyState(
                                    icon = PhosphorIcons.Duotone.Code,
                                    title = "No repositories loaded",
                                    description = "Tap refresh or search for a repository by name."
                                )
                            }
                        } else {
                            items(repos, key = { it.id }) { repo ->
                                SwissSurfaceCard(
                                    modifier = Modifier.clickable { viewModel.selectGitHubRepo(repo) }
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
                        val repo = selectedRepo!!
                        // Selected Repo Header + Branch Selector
                        item {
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
                                        IconButton(onClick = {
                                            viewModel.clearSelectedGitHubRepo()
                                        }) {
                                            Icon(
                                                PhosphorIcons.Regular.ArrowLeft,
                                                contentDescription = "Back to repositories",
                                                tint = tokens.primaryText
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
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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
                                                        viewModel.selectGitHubBranch(br.name)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                // Repo picker quick switcher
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

                        // Repo switcher strip
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                repos.take(8).forEach { r ->
                                    FilterChip(
                                        selected = r.id == repo.id,
                                        onClick = { viewModel.selectGitHubRepo(r) },
                                        label = { Text(r.name, style = MaterialTheme.typography.labelSmall) },
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                }
                            }
                        }

                        when (activeRepoTab) {
                            // 0. Files + Code Search + Viewer/Editor
                            0 -> {
                                item {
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
                                            onClick = { viewModel.searchGitHubCode(codeSearchQuery) }
                                        )
                                    }
                                }

                                if (codeHits.isNotEmpty()) {
                                    item {
                                        SwissSectionHeader(title = "Code Search Results", trailingText = "${codeHits.size}")
                                    }
                                    items(codeHits, key = { it.path }) { hit ->
                                        SwissSurfaceCard(
                                            modifier = Modifier.clickable { viewModel.openGitHubFile(hit.path) }
                                        ) {
                                            Text(hit.name, style = MaterialTheme.typography.titleSmall, color = tokens.primaryText)
                                            Text(
                                                hit.path,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                                color = tokens.primaryAccent
                                            )
                                        }
                                    }
                                }

                                val openedFile = fileContent
                                if (openedFile != null) {
                                    item {
                                        SwissSurfaceCard(borderColor = tokens.primaryAccent.copy(alpha = 0.5f)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(openedFile.path, style = MaterialTheme.typography.titleSmall, color = tokens.primaryText)
                                                    Text(
                                                        "Read-Only Preview · ${openedFile.sizeBytes} bytes · sha ${openedFile.sha.take(7)}",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                                        color = tokens.mutedText
                                                    )
                                                }
                                                IconButton(onClick = { viewModel.closeGitHubFile() }) {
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
                                                    text = "Attach to Chat",
                                                    icon = PhosphorIcons.Regular.Paperclip,
                                                    onClick = { viewModel.attachGitHubFileToChat(openedFile) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                                SwissPrimaryButton(
                                                    text = "Edit & Commit",
                                                    icon = PhosphorIcons.Regular.PencilSimple,
                                                    onClick = {
                                                        remoteEditContent = openedFile.content
                                                        remoteCommitMessage = "Update ${openedFile.name}"
                                                        editingRemoteFile = true
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    item {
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
                                                        onClick = { viewModel.navigateGitHubUp() }
                                                    )
                                                }
                                                Text(
                                                    text = "/${currentPath}",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                                    color = tokens.secondaryText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            SwissOutlinedButton(
                                                text = "New File",
                                                icon = PhosphorIcons.Regular.Plus,
                                                onClick = { showCreateFileDialog = true }
                                            )
                                        }
                                    }

                                    items(entries, key = { it.path }) { entry ->
                                        SwissSurfaceCard(
                                            modifier = Modifier.clickable {
                                                if (entry.isDirectory) viewModel.navigateGitHubPath(entry.path)
                                                else viewModel.openGitHubFile(entry.path)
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
                                                    Icon(
                                                        imageVector = if (entry.isDirectory) PhosphorIcons.Regular.Folder else PhosphorIcons.Regular.FileCode,
                                                        contentDescription = null,
                                                        tint = if (entry.isDirectory) tokens.primaryAccent else tokens.secondaryAccent,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Text(
                                                        text = entry.name,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        color = tokens.primaryText
                                                    )
                                                }
                                                SwissBadge(
                                                    text = if (entry.isDirectory) "Dir" else "${entry.sizeBytes} B",
                                                    textColor = tokens.mutedText
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 1. README
                            1 -> {
                                val rm = readme
                                item {
                                    if (rm == null) {
                                        SwissEmptyState(
                                            icon = PhosphorIcons.Regular.FileText,
                                            title = "No README found",
                                            description = "This branch does not contain a README file."
                                        )
                                    } else {
                                        SwissSurfaceCard {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(rm.name, style = MaterialTheme.typography.titleMedium, color = tokens.primaryText)
                                                SwissOutlinedButton(
                                                    text = "Attach to Chat",
                                                    icon = PhosphorIcons.Regular.Paperclip,
                                                    onClick = { viewModel.attachGitHubFileToChat(rm) }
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
                                item {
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
                                item {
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
                                                "Write Operations (Confirmation Required)",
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
                                                onClick = { showCreateBranchDialog = true },
                                                modifier = Modifier.weight(1f)
                                            )
                                            SwissPrimaryButton(
                                                text = "Open PR",
                                                icon = PhosphorIcons.Regular.ShareNetwork,
                                                onClick = { showCreatePrDialog = true },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }

                                item {
                                    SwissSectionHeader(title = "Open Pull Requests", trailingText = "${pullRequests.size}")
                                }
                                if (pullRequests.isEmpty()) {
                                    item {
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

                                item {
                                    SwissSectionHeader(title = "Open Issues", trailingText = "${issues.size}")
                                }
                                if (issues.isEmpty()) {
                                    item {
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
        }
    }

    // Edit Remote File Dialog -> triggers explicit PendingGitHubWriteAction confirmation
    if (editingRemoteFile && selectedRepo != null && fileContent != null) {
        val repo = selectedRepo!!
        val target = fileContent!!
        AlertDialog(
            onDismissRequest = { editingRemoteFile = false },
            containerColor = tokens.surface1,
            shape = RoundedCornerShape(SwissGeometry.radiusDialog),
            title = { Text("Edit ${target.path}", style = MaterialTheme.typography.titleLarge, color = tokens.primaryText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = remoteCommitMessage,
                        onValueChange = { remoteCommitMessage = it },
                        label = { Text("Commit message") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = remoteEditContent,
                        onValueChange = { remoteEditContent = it },
                        minLines = 8,
                        maxLines = 15,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 320.dp)
                    )
                }
            },
            confirmButton = {
                SwissPrimaryButton(
                    text = "Review Commit",
                    onClick = {
                        editingRemoteFile = false
                        viewModel.requestGitHubWriteConfirmation(
                            PendingGitHubWriteAction.CommitFile(
                                owner = repo.owner,
                                repo = repo.name,
                                branch = selectedBranch,
                                path = target.path,
                                content = remoteEditContent,
                                existingSha = target.sha,
                                commitMessage = remoteCommitMessage
                            )
                        )
                    }
                )
            },
            dismissButton = {
                SwissOutlinedButton(text = "Cancel", onClick = { editingRemoteFile = false })
            }
        )
    }

    // Create New File Dialog
    if (showCreateFileDialog && selectedRepo != null) {
        val repo = selectedRepo!!
        var newPath by remember { mutableStateOf(if (currentPath.isBlank()) "" else "$currentPath/") }
        var newBody by remember { mutableStateOf("") }
        var commitMsg by remember { mutableStateOf("Create file via Agent Studio") }

        AlertDialog(
            onDismissRequest = { showCreateFileDialog = false },
            containerColor = tokens.surface1,
            shape = RoundedCornerShape(SwissGeometry.radiusDialog),
            title = { Text("Create File in $selectedBranch", style = MaterialTheme.typography.titleLarge, color = tokens.primaryText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newPath,
                        onValueChange = { newPath = it },
                        label = { Text("Path (e.g., docs/notes.md)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = commitMsg,
                        onValueChange = { commitMsg = it },
                        label = { Text("Commit message") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newBody,
                        onValueChange = { newBody = it },
                        label = { Text("File contents") },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                SwissPrimaryButton(
                    text = "Review Commit",
                    enabled = newPath.isNotBlank(),
                    onClick = {
                        showCreateFileDialog = false
                        viewModel.requestGitHubWriteConfirmation(
                            PendingGitHubWriteAction.CommitFile(
                                owner = repo.owner,
                                repo = repo.name,
                                branch = selectedBranch,
                                path = newPath.trim('/'),
                                content = newBody,
                                existingSha = null,
                                commitMessage = commitMsg
                            )
                        )
                    }
                )
            },
            dismissButton = {
                SwissOutlinedButton(text = "Cancel", onClick = { showCreateFileDialog = false })
            }
        )
    }

    // Create Branch Dialog
    if (showCreateBranchDialog && selectedRepo != null) {
        val repo = selectedRepo!!
        var branchName by remember { mutableStateOf("") }
        val baseSha = branches.firstOrNull { it.name == selectedBranch }?.commitSha.orEmpty()

        AlertDialog(
            onDismissRequest = { showCreateBranchDialog = false },
            containerColor = tokens.surface1,
            shape = RoundedCornerShape(SwissGeometry.radiusDialog),
            title = { Text("Create Remote Branch", style = MaterialTheme.typography.titleLarge, color = tokens.primaryText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Base branch: $selectedBranch (${baseSha.take(7)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.secondaryText
                    )
                    OutlinedTextField(
                        value = branchName,
                        onValueChange = { branchName = it },
                        label = { Text("New branch name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                SwissPrimaryButton(
                    text = "Review Branch",
                    enabled = branchName.isNotBlank() && baseSha.isNotBlank(),
                    onClick = {
                        showCreateBranchDialog = false
                        viewModel.requestGitHubWriteConfirmation(
                            PendingGitHubWriteAction.CreateBranch(
                                owner = repo.owner,
                                repo = repo.name,
                                baseBranch = selectedBranch,
                                baseSha = baseSha,
                                newBranchName = branchName.trim()
                            )
                        )
                    }
                )
            },
            dismissButton = {
                SwissOutlinedButton(text = "Cancel", onClick = { showCreateBranchDialog = false })
            }
        )
    }

    // Create Pull Request Dialog
    if (showCreatePrDialog && selectedRepo != null) {
        val repo = selectedRepo!!
        var prTitle by remember { mutableStateOf("") }
        var prBody by remember { mutableStateOf("") }
        var headBranch by remember { mutableStateOf(selectedBranch) }
        var baseBranch by remember { mutableStateOf(repo.defaultBranch) }

        AlertDialog(
            onDismissRequest = { showCreatePrDialog = false },
            containerColor = tokens.surface1,
            shape = RoundedCornerShape(SwissGeometry.radiusDialog),
            title = { Text("Open Pull Request", style = MaterialTheme.typography.titleLarge, color = tokens.primaryText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = prTitle,
                        onValueChange = { prTitle = it },
                        label = { Text("PR Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = headBranch,
                        onValueChange = { headBranch = it },
                        label = { Text("Head branch (source)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = baseBranch,
                        onValueChange = { baseBranch = it },
                        label = { Text("Base branch (target)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = prBody,
                        onValueChange = { prBody = it },
                        label = { Text("Description") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                SwissPrimaryButton(
                    text = "Review PR",
                    enabled = prTitle.isNotBlank() && headBranch.isNotBlank() && baseBranch.isNotBlank(),
                    onClick = {
                        showCreatePrDialog = false
                        viewModel.requestGitHubWriteConfirmation(
                            PendingGitHubWriteAction.CreatePullRequest(
                                owner = repo.owner,
                                repo = repo.name,
                                titleText = prTitle,
                                bodyText = prBody,
                                headBranch = headBranch,
                                baseBranch = baseBranch
                            )
                        )
                    }
                )
            },
            dismissButton = {
                SwissOutlinedButton(text = "Cancel", onClick = { showCreatePrDialog = false })
            }
        )
    }

    // Explicit User Confirmation Dialog for all Write Operations
    pendingWrite?.let { action ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissPendingGitHubWrite() },
            containerColor = tokens.surface1,
            shape = RoundedCornerShape(SwissGeometry.radiusDialog),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(PhosphorIcons.Regular.ShieldCheck, contentDescription = null, tint = tokens.warning)
                    Text(action.title, style = MaterialTheme.typography.titleLarge, color = tokens.primaryText)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Confirm this write operation on GitHub:",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.secondaryText
                    )
                    Surface(
                        color = tokens.glassSurface(useSurface2 = true),
                        shape = RoundedCornerShape(SwissGeometry.radiusSmall),
                        border = BorderStroke(0.75.dp, tokens.glassBorder()),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = action.summary,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = tokens.primaryText,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            },
            confirmButton = {
                SwissPrimaryButton(
                    text = "Authorize & Push",
                    icon = PhosphorIcons.Regular.CheckCircle,
                    onClick = { viewModel.confirmPendingGitHubWrite() }
                )
            },
            dismissButton = {
                SwissOutlinedButton(
                    text = "Cancel",
                    onClick = { viewModel.dismissPendingGitHubWrite() }
                )
            }
        )
    }
}

@Composable
private fun GitHubSignInView(
    authState: GitHubAuthState,
    isLoading: Boolean,
    onSignInPat: (String) -> Unit,
    onStartDeviceFlow: (String, Boolean) -> Unit,
    onOpenVerificationUri: (String) -> Unit,
    onPollDeviceFlow: () -> Unit,
    onCopyCode: (String) -> Unit
) {
    val tokens = LocalSwissTokens.current
    var tokenInput by remember { mutableStateOf("") }
    var oauthClientId by remember { mutableStateOf("") }
    var requestWriteScope by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(SwissGeometry.screenPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SwissSurfaceCard(useSurface2 = true) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(PhosphorIcons.Regular.ShieldCheck, contentDescription = null, tint = tokens.primaryAccent)
                    Text(
                        "Zero-Exposure Credential Storage",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.primaryText
                    )
                }
                Text(
                    "GitHub tokens are encrypted in Android Keystore and are never exposed in chat history, tool logs, or AI prompts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.secondaryText
                )
            }
        }

        item {
            SwissSurfaceCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(PhosphorIcons.Regular.Key, contentDescription = null, tint = tokens.primaryAccent)
                    Text("Personal Access Token (Fine-Grained / Classic)", style = MaterialTheme.typography.titleSmall, color = tokens.primaryText)
                }
                Text(
                    "Use minimum required scopes (read-only Contents/Metadata for browsing, or Contents+Pull Requests if committing/opening PRs).",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.secondaryText
                )
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text("GitHub Token (github_pat_... or ghp_...)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(SwissGeometry.radiusSmall),
                    modifier = Modifier.fillMaxWidth().testTag("github_pat_input")
                )
                SwissPrimaryButton(
                    text = "Connect Token",
                    icon = PhosphorIcons.Regular.PlugsConnected,
                    enabled = !isLoading && tokenInput.isNotBlank(),
                    onClick = {
                        val t = tokenInput
                        tokenInput = ""
                        onSignInPat(t)
                    },
                    modifier = Modifier.align(Alignment.End).testTag("github_pat_submit")
                )
            }
        }

        item {
            SwissSurfaceCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(PhosphorIcons.Duotone.Code, contentDescription = null, tint = tokens.secondaryAccent)
                    Text("OAuth Device Flow", style = MaterialTheme.typography.titleSmall, color = tokens.primaryText)
                }
                if (authState is GitHubAuthState.DeviceFlowPending) {
                    Text(
                        "1. Copy the code below and open GitHub verification.\n2. Authorize Agent Studio, then tap Complete Sign-In.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.secondaryText
                    )
                    Surface(
                        color = tokens.primaryAccent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().clickable { onCopyCode(authState.userCode) }
                    ) {
                        Text(
                            text = authState.userCode,
                            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFamily),
                            fontWeight = FontWeight.Bold,
                            color = tokens.primaryAccent,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SwissOutlinedButton(
                            text = "Open GitHub",
                            icon = PhosphorIcons.Regular.ArrowSquareOut,
                            onClick = { onOpenVerificationUri(authState.verificationUri) },
                            modifier = Modifier.weight(1f)
                        )
                        SwissPrimaryButton(
                            text = "Complete Sign-In",
                            icon = PhosphorIcons.Regular.CheckCircle,
                            enabled = !isLoading,
                            onClick = onPollDeviceFlow,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = oauthClientId,
                        onValueChange = { oauthClientId = it },
                        label = { Text("GitHub OAuth App Client ID") },
                        singleLine = true,
                        shape = RoundedCornerShape(SwissGeometry.radiusSmall),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            if (requestWriteScope) "Scope: repo + read:user (Read & Write)" else "Scope: public_repo + read:user (Minimal)",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.secondaryText
                        )
                        Switch(checked = requestWriteScope, onCheckedChange = { requestWriteScope = it })
                    }
                    SwissOutlinedButton(
                        text = "Start Device Flow",
                        enabled = !isLoading && oauthClientId.isNotBlank(),
                        onClick = { onStartDeviceFlow(oauthClientId, requestWriteScope) },
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            }
        }
    }
}
