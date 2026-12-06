package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Duotone
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.duotone.Code
import com.adamglin.phosphoricons.regular.ArrowSquareOut
import com.adamglin.phosphoricons.regular.ArrowsClockwise
import com.adamglin.phosphoricons.regular.CheckCircle
import com.adamglin.phosphoricons.regular.Key
import com.adamglin.phosphoricons.regular.PlugsConnected
import com.adamglin.phosphoricons.regular.ShieldCheck
import com.adamglin.phosphoricons.regular.SignOut
import com.example.github.GitHubAuthState
import com.example.github.PendingGitHubWriteAction
import com.example.ui.MainViewModel
import com.example.ui.components.GitHubRepositoryBrowser
import com.example.ui.components.SwissOutlinedButton
import com.example.ui.components.SwissPrimaryButton
import com.example.ui.components.SwissSurfaceCard
import com.example.ui.components.SwissTopBar
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalSwissTokens
import com.example.ui.theme.SwissGeometry
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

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
    val contextAttachments by viewModel.gitHubContextAttachments.collectAsStateWithLifecycle()
    val pendingWrite by viewModel.pendingGitHubWrite.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val hazeState = remember { HazeState() }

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
                is GitHubAuthState.Authenticated -> "@${auth.login} (${auth.authMethod})"
                is GitHubAuthState.DeviceFlowPending -> "OAuth Device Flow pending"
                GitHubAuthState.SignedOut -> "Connect with Keystore-encrypted token or OAuth"
            },
            hazeState = hazeState,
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
                    onCopyCode = { code -> viewModel.copyToClipboard("GitHub Device Code", code) },
                    modifier = Modifier.hazeSource(state = hazeState)
                )
            }

            is GitHubAuthState.Authenticated -> {
                GitHubRepositoryBrowser(
                    auth = auth,
                    repos = repos,
                    selectedRepo = selectedRepo,
                    branches = branches,
                    selectedBranch = selectedBranch,
                    entries = entries,
                    currentPath = currentPath,
                    fileContent = fileContent,
                    readme = readme,
                    commits = commits,
                    issues = issues,
                    pullRequests = pullRequests,
                    codeHits = codeHits,
                    contextAttachments = contextAttachments,
                    directAgentAccess = settings.githubDirectAgentAccess,
                    isLoading = isLoading,
                    onToggleDirectAgentAccess = { viewModel.setGitHubDirectAgentAccess(it) },
                    onSearchRepos = { viewModel.searchGitHubRepos(it) },
                    onSelectRepo = { viewModel.selectGitHubRepo(it) },
                    onClearSelectedRepo = { viewModel.clearSelectedGitHubRepo() },
                    onSelectBranch = { viewModel.selectGitHubBranch(it) },
                    onNavigatePath = { viewModel.navigateGitHubPath(it) },
                    onNavigateUp = { viewModel.navigateGitHubUp() },
                    onOpenFile = { viewModel.openGitHubFile(it) },
                    onCloseFile = { viewModel.closeGitHubFile() },
                    onSearchCode = { viewModel.searchGitHubCode(it) },
                    onToggleFileContext = { viewModel.toggleGitHubFileInContext(it) },
                    onAttachOpenedFileToContext = { viewModel.attachGitHubFileToChat(it) },
                    onRemoveContextFile = { repoFull, path -> viewModel.removeGitHubContextFile(repoFull, path) },
                    onClearAllContextFiles = { viewModel.clearGitHubAttachment() },
                    onUseContextInChat = { viewModel.openChatWithGitHubContext() },
                    onPullRepoToWorkspace = { viewModel.pullSelectedGitHubRepoToWorkspace() },
                    onOpenCreateFileDialog = { showCreateFileDialog = true },
                    onOpenEditFileDialog = { opened ->
                        remoteEditContent = opened.content
                        remoteCommitMessage = "Update ${opened.name}"
                        editingRemoteFile = true
                    },
                    onOpenCreateBranchDialog = { showCreateBranchDialog = true },
                    onOpenCreatePrDialog = { showCreatePrDialog = true },
                    modifier = Modifier.hazeSource(state = hazeState)
                )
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
                        color = tokens.surface2,
                        shape = RoundedCornerShape(SwissGeometry.radiusSmall),
                        border = BorderStroke(SwissGeometry.borderWidth, tokens.border),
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
    onCopyCode: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSwissTokens.current
    var tokenInput by remember { mutableStateOf("") }
    var oauthClientId by remember { mutableStateOf("") }
    var requestWriteScope by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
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
                        "Encrypted Credential Storage",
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
                        "1. Copy the code below and open GitHub verification.\n2. Authorize Agent Studio, then choose Complete Sign-In.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.secondaryText
                    )
                    Surface(
                        color = tokens.primaryAccent.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(SwissGeometry.radiusStandard),
                        modifier = Modifier.fillMaxWidth().clickable { onCopyCode(authState.userCode) }
                    ) {
                        Text(
                            text = authState.userCode,
                            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFamily),
                            fontWeight = FontWeight.SemiBold,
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
