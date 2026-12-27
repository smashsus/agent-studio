package com.example.tools

import com.example.github.GitHubApiClient
import com.example.github.GitHubAuthManager
import com.example.github.PendingGitHubWriteAction
import com.example.permissions.ToolRiskLevel
import com.example.settings.AgentSettings
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

private fun parseOwnerAndRepo(args: JsonObject): Pair<String, String>? {
    val full = args["repository"]?.jsonPrimitive?.contentOrNull?.trim()
    if (!full.isNullOrBlank() && '/' in full) {
        val owner = full.substringBefore('/').trim()
        val repo = full.substringAfter('/').trim().removeSuffix(".git")
        if (owner.isNotEmpty() && repo.isNotEmpty()) return owner to repo
    }
    val owner = args["owner"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    val repo = args["repo"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().removeSuffix(".git")
    return if (owner.isNotEmpty() && repo.isNotEmpty()) owner to repo else null
}

private fun requireGitHubAuthError(authManager: GitHubAuthManager): ToolResult? {
    return if (authManager.getTokenForTransport().isNullOrBlank()) {
        ToolResult(
            success = false,
            output = "",
            error = "GitHub is not connected. Sign in with a token or OAuth Device Flow in the GitHub panel first."
        )
    } else null
}

private suspend fun resolveTargetBranch(
    apiClient: GitHubApiClient,
    owner: String,
    repo: String,
    requestedBranch: String?
): String {
    val clean = requestedBranch?.trim()?.takeIf { it.isNotBlank() }
    if (clean != null) return clean
    return apiClient.getRepoInfo(owner, repo).getOrNull()?.defaultBranch?.takeIf { it.isNotBlank() } ?: "main"
}

class GitHubListReposTool(
    private val authManager: GitHubAuthManager,
    private val apiClient: GitHubApiClient
) : AgentTool {
    override val definition = ToolDefinition(
        name = "github_list_repos",
        category = "GitHub",
        description = "Lists the signed-in user's GitHub repositories or searches repositories by keyword.",
        riskLevel = ToolRiskLevel.SAFE,
        parameters = listOf(
            ToolParameter("query", "string", "Optional repository search query.", required = false),
            ToolParameter("limit", "integer", "Max results (default 20).", required = false)
        )
    )

    override suspend fun execute(args: JsonObject, settings: AgentSettings): ToolResult {
        val query = args["query"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val limit = (args["limit"]?.jsonPrimitive?.intOrNull ?: 20).coerceIn(1, 40)
        if (query.isBlank()) {
            requireGitHubAuthError(authManager)?.let { return it }
        }
        val res = if (query.isBlank()) {
            apiClient.listUserRepositories(perPage = limit)
        } else {
            apiClient.searchRepositories(query = query, perPage = limit)
        }
        return res.fold(
            onSuccess = { repos ->
                if (repos.isEmpty()) {
                    ToolResult(true, "No matching GitHub repositories found.")
                } else {
                    val lines = repos.joinToString("\n") { r ->
                        "- ${r.fullName} [${if (r.isPrivate) "private" else "public"}] (default: ${r.defaultBranch}, ★${r.starsCount}) — ${r.description.take(90)}"
                    }
                    ToolResult(true, "GitHub Repositories (${repos.size}):\n$lines")
                }
            },
            onFailure = { ToolResult(false, "", error = it.message ?: "Failed to list repositories.") }
        )
    }
}

class GitHubListFilesTool(
    private val authManager: GitHubAuthManager,
    private val apiClient: GitHubApiClient
) : AgentTool {
    override val definition = ToolDefinition(
        name = "github_list_files",
        category = "GitHub",
        description = "Lists files and folders inside a GitHub repository directory (or recursive tree).",
        riskLevel = ToolRiskLevel.SAFE,
        parameters = listOf(
            ToolParameter("repository", "string", "Full repo slug 'owner/repo' (e.g. octocat/hello-world)."),
            ToolParameter("path", "string", "Directory path inside repo (empty for root).", required = false),
            ToolParameter("branch", "string", "Branch name (defaults to repo default branch).", required = false)
        )
    )

    override suspend fun execute(args: JsonObject, settings: AgentSettings): ToolResult {
        val (owner, repo) = parseOwnerAndRepo(args)
            ?: return ToolResult(false, "", error = "Provide repository as 'owner/repo'.")
        val path = args["path"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val branch = resolveTargetBranch(
            apiClient, owner, repo, args["branch"]?.jsonPrimitive?.contentOrNull
        )
        return apiClient.listDirectory(owner, repo, path, branch).fold(
            onSuccess = { entries ->
                if (entries.isEmpty()) {
                    ToolResult(true, "Directory '/$path' in $owner/$repo ($branch) is empty.")
                } else {
                    val listing = entries.joinToString("\n") { entry ->
                        val kind = if (entry.isDirectory) "dir " else "file"
                        "- [$kind] ${entry.path} (${entry.sizeBytes} B)"
                    }
                    ToolResult(true, "GitHub $owner/$repo @ $branch (/${path.trim('/')}):\n$listing")
                }
            },
            onFailure = { ToolResult(false, "", error = it.message ?: "Failed to list GitHub directory.") }
        )
    }
}

class GitHubReadFileTool(
    private val apiClient: GitHubApiClient
) : AgentTool {
    override val definition = ToolDefinition(
        name = "github_read_file",
        category = "GitHub",
        description = "Reads the content and SHA of a file directly from a GitHub repository.",
        riskLevel = ToolRiskLevel.SAFE,
        parameters = listOf(
            ToolParameter("repository", "string", "Full repo slug 'owner/repo'."),
            ToolParameter("path", "string", "File path inside the repository."),
            ToolParameter("branch", "string", "Branch name (defaults to repo default branch).", required = false)
        )
    )

    override suspend fun execute(args: JsonObject, settings: AgentSettings): ToolResult {
        val (owner, repo) = parseOwnerAndRepo(args)
            ?: return ToolResult(false, "", error = "Provide repository as 'owner/repo'.")
        val path = args["path"]?.jsonPrimitive?.contentOrNull?.trim()?.trim('/')
            ?: return ToolResult(false, "", error = "Missing file path.")
        val branch = resolveTargetBranch(
            apiClient, owner, repo, args["branch"]?.jsonPrimitive?.contentOrNull
        )
        return apiClient.readFile(owner, repo, path, branch).fold(
            onSuccess = { file ->
                ToolResult(
                    true,
                    "GitHub File: $owner/$repo @ $branch : ${file.path} (sha: ${file.sha}, ${file.sizeBytes} B)\n\n${file.content.take(14_000)}"
                )
            },
            onFailure = { ToolResult(false, "", error = it.message ?: "Failed to read GitHub file.") }
        )
    }
}

class GitHubPullRepoTool(
    private val apiClient: GitHubApiClient,
    private val fileManager: WorkspaceFileManager
) : AgentTool {
    override val definition = ToolDefinition(
        name = "github_pull_repo",
        category = "GitHub",
        description = "Pulls repository source/text files from GitHub directly into Agent Studio/github/<owner>_<repo>/ for local inspection, shell, and editing.",
        riskLevel = ToolRiskLevel.SENSITIVE,
        parameters = listOf(
            ToolParameter("repository", "string", "Full repo slug 'owner/repo'."),
            ToolParameter("branch", "string", "Branch name (defaults to repo default branch).", required = false),
            ToolParameter("subpath", "string", "Optional subfolder filter (e.g. 'src/main').", required = false),
            ToolParameter("max_files", "integer", "Max files to pull in one pass (default 25, max 1000).", required = false)
        )
    )

    override suspend fun execute(args: JsonObject, settings: AgentSettings): ToolResult {
        val (owner, repo) = parseOwnerAndRepo(args)
            ?: return ToolResult(false, "", error = "Provide repository as 'owner/repo'.")
        val branch = resolveTargetBranch(
            apiClient, owner, repo, args["branch"]?.jsonPrimitive?.contentOrNull
        )
        val subpath = args["subpath"]?.jsonPrimitive?.contentOrNull?.trim()?.trim('/').orEmpty()
        val maxFiles = (args["max_files"]?.jsonPrimitive?.intOrNull ?: 25).coerceIn(1, 1000)

        val tree = apiClient.fetchRepoTree(owner, repo, branch).getOrElse { err ->
            return ToolResult(false, "", error = err.message ?: "Failed to fetch repository tree.")
        }

        val candidates = tree.filter { entry ->
            entry.isBlob &&
                entry.sizeBytes <= MAX_PULL_FILE_BYTES &&
                (subpath.isEmpty() || entry.path.startsWith(subpath, ignoreCase = true)) &&
                !isBinaryExtension(entry.path)
        }.take(maxFiles)

        if (candidates.isEmpty()) {
            return ToolResult(
                true,
                "No pullable text/code files matched in $owner/$repo ($branch${if (subpath.isNotBlank()) " / $subpath" else ""})."
            )
        }

        val safeRepoDir = "${owner}_${repo}".replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val pulledPaths = mutableListOf<String>()
        val failedPaths = mutableListOf<String>()

        for (blob in candidates) {
            val fileRes = apiClient.readFile(owner, repo, blob.path, branch)
            fileRes.onSuccess { content ->
                val dest = fileManager.resolveSafeRelativePath("github/$safeRepoDir/${blob.path}")
                dest.parentFile?.mkdirs()
                dest.writeText(content.content, Charsets.UTF_8)
                pulledPaths += fileManager.relativePathOf(dest)
            }.onFailure {
                failedPaths += blob.path
            }
        }

        val summary = buildString {
            appendLine("Pulled ${pulledPaths.size} files from $owner/$repo ($branch) into Agent Studio/github/$safeRepoDir/:")
            pulledPaths.take(25).forEach { appendLine("- $it") }
            if (pulledPaths.size > 25) {
                appendLine("...and ${pulledPaths.size - 25} more files.")
            }
            if (failedPaths.isNotEmpty()) {
                appendLine("Skipped ${failedPaths.size} files: ${failedPaths.take(5).joinToString(", ")}")
            }
        }.trimEnd()

        return ToolResult(true, summary)
    }

    companion object {
        private const val MAX_PULL_FILE_BYTES = 2_000_000L
        private val BINARY_EXTENSIONS = setOf(
            "png", "jpg", "jpeg", "gif", "webp", "ico", "bmp", "svgz",
            "jar", "dex", "so", "aar", "apk", "aab", "zip", "tar", "gz",
            "pdf", "ttf", "otf", "woff", "woff2", "mp3", "mp4", "wav", "bin"
        )

        private fun isBinaryExtension(path: String): Boolean {
            val ext = path.substringAfterLast('.', "").lowercase()
            return ext.isNotEmpty() && ext in BINARY_EXTENSIONS
        }
    }
}

class GitHubPushCommitTool(
    private val authManager: GitHubAuthManager,
    private val apiClient: GitHubApiClient,
    private val fileManager: WorkspaceFileManager
) : AgentTool {
    override val definition = ToolDefinition(
        name = "github_push_commit",
        category = "GitHub",
        description = "Directly creates or updates a file in a GitHub repository with a commit (supports inline content or a local Agent Studio file via local_path).",
        riskLevel = ToolRiskLevel.SENSITIVE,
        parameters = listOf(
            ToolParameter("repository", "string", "Full repo slug 'owner/repo'."),
            ToolParameter("path", "string", "Target file path in the GitHub repository (e.g. 'README.md' or 'src/Main.kt')."),
            ToolParameter("commit_message", "string", "Git commit message."),
            ToolParameter("content", "string", "Full file content to commit (optional if local_path is provided).", required = false),
            ToolParameter("local_path", "string", "Optional relative path inside Agent Studio to push directly.", required = false),
            ToolParameter("branch", "string", "Target branch (defaults to repo default branch).", required = false)
        )
    )

    override suspend fun execute(args: JsonObject, settings: AgentSettings): ToolResult {
        requireGitHubAuthError(authManager)?.let { return it }
        val (owner, repo) = parseOwnerAndRepo(args)
            ?: return ToolResult(false, "", error = "Provide repository as 'owner/repo'.")
        val remotePath = args["path"]?.jsonPrimitive?.contentOrNull?.trim()?.trim('/')
            ?: return ToolResult(false, "", error = "Missing target repository path.")
        val commitMessage = args["commit_message"]?.jsonPrimitive?.contentOrNull?.trim()
            ?.takeIf { it.isNotBlank() } ?: "Update $remotePath via Agent Studio"

        val inlineContent = args["content"]?.jsonPrimitive?.contentOrNull
        val localPath = args["local_path"]?.jsonPrimitive?.contentOrNull?.trim()
        val resolvedContent = when {
            inlineContent != null -> inlineContent
            !localPath.isNullOrBlank() -> {
                val localFile = runCatching { fileManager.resolveExistingWorkspaceFile(localPath) }.getOrNull()
                if (localFile == null || !localFile.exists() || !localFile.isFile) {
                    return ToolResult(false, "", error = "Local Agent Studio file not found: '$localPath'.")
                }
                localFile.readText(Charsets.UTF_8)
            }
            else -> return ToolResult(false, "", error = "Provide either 'content' or 'local_path'.")
        }

        val branch = resolveTargetBranch(
            apiClient, owner, repo, args["branch"]?.jsonPrimitive?.contentOrNull
        )

        return apiClient.commitFile(
            PendingGitHubWriteAction.CommitFile(
                owner = owner,
                repo = repo,
                branch = branch,
                path = remotePath,
                content = resolvedContent,
                existingSha = null, // GitHubApiClient auto-resolves current SHA if file exists
                commitMessage = commitMessage
            )
        ).fold(
            onSuccess = { summary -> ToolResult(true, summary) },
            onFailure = { ToolResult(false, "", error = it.message ?: "Push failed.") }
        )
    }
}

class GitHubCreateBranchTool(
    private val authManager: GitHubAuthManager,
    private val apiClient: GitHubApiClient
) : AgentTool {
    override val definition = ToolDefinition(
        name = "github_create_branch",
        category = "GitHub",
        description = "Creates a new branch in a GitHub repository directly from a base branch.",
        riskLevel = ToolRiskLevel.SENSITIVE,
        parameters = listOf(
            ToolParameter("repository", "string", "Full repo slug 'owner/repo'."),
            ToolParameter("new_branch", "string", "Name of the new branch to create."),
            ToolParameter("base_branch", "string", "Source branch (defaults to repo default branch).", required = false)
        )
    )

    override suspend fun execute(args: JsonObject, settings: AgentSettings): ToolResult {
        requireGitHubAuthError(authManager)?.let { return it }
        val (owner, repo) = parseOwnerAndRepo(args)
            ?: return ToolResult(false, "", error = "Provide repository as 'owner/repo'.")
        val newBranch = args["new_branch"]?.jsonPrimitive?.contentOrNull?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: return ToolResult(false, "", error = "Missing new_branch.")
        val baseBranch = resolveTargetBranch(
            apiClient, owner, repo, args["base_branch"]?.jsonPrimitive?.contentOrNull
        )
        val baseSha = apiClient.getBranchHeadSha(owner, repo, baseBranch).getOrElse { err ->
            return ToolResult(false, "", error = err.message ?: "Could not resolve base branch SHA.")
        }
        return apiClient.createBranch(
            PendingGitHubWriteAction.CreateBranch(
                owner = owner,
                repo = repo,
                baseBranch = baseBranch,
                baseSha = baseSha,
                newBranchName = newBranch
            )
        ).fold(
            onSuccess = { ToolResult(true, it) },
            onFailure = { ToolResult(false, "", error = it.message ?: "Branch creation failed.") }
        )
    }
}

class GitHubCreatePullRequestTool(
    private val authManager: GitHubAuthManager,
    private val apiClient: GitHubApiClient
) : AgentTool {
    override val definition = ToolDefinition(
        name = "github_create_pull_request",
        category = "GitHub",
        description = "Opens a Pull Request on GitHub from head_branch into base_branch.",
        riskLevel = ToolRiskLevel.SENSITIVE,
        parameters = listOf(
            ToolParameter("repository", "string", "Full repo slug 'owner/repo'."),
            ToolParameter("title", "string", "Pull Request title."),
            ToolParameter("head_branch", "string", "Source branch containing changes."),
            ToolParameter("base_branch", "string", "Target branch (defaults to repo default branch).", required = false),
            ToolParameter("body", "string", "Optional Pull Request description.", required = false)
        )
    )

    override suspend fun execute(args: JsonObject, settings: AgentSettings): ToolResult {
        requireGitHubAuthError(authManager)?.let { return it }
        val (owner, repo) = parseOwnerAndRepo(args)
            ?: return ToolResult(false, "", error = "Provide repository as 'owner/repo'.")
        val title = args["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
            ?: return ToolResult(false, "", error = "Missing PR title.")
        val head = args["head_branch"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
            ?: return ToolResult(false, "", error = "Missing head_branch.")
        val base = resolveTargetBranch(
            apiClient, owner, repo, args["base_branch"]?.jsonPrimitive?.contentOrNull
        )
        val body = args["body"]?.jsonPrimitive?.contentOrNull.orEmpty()

        return apiClient.createPullRequest(
            PendingGitHubWriteAction.CreatePullRequest(
                owner = owner,
                repo = repo,
                titleText = title,
                bodyText = body,
                headBranch = head,
                baseBranch = base
            )
        ).fold(
            onSuccess = { ToolResult(true, it) },
            onFailure = { ToolResult(false, "", error = it.message ?: "Failed to create PR.") }
        )
    }
}

class GitHubRepoActivityTool(
    private val apiClient: GitHubApiClient
) : AgentTool {
    override val definition = ToolDefinition(
        name = "github_repo_activity",
        category = "GitHub",
        description = "Inspects recent commits, open pull requests, and open issues for a GitHub repository.",
        riskLevel = ToolRiskLevel.SAFE,
        parameters = listOf(
            ToolParameter("repository", "string", "Full repo slug 'owner/repo'."),
            ToolParameter("branch", "string", "Branch for commits (defaults to repo default branch).", required = false)
        )
    )

    override suspend fun execute(args: JsonObject, settings: AgentSettings): ToolResult {
        val (owner, repo) = parseOwnerAndRepo(args)
            ?: return ToolResult(false, "", error = "Provide repository as 'owner/repo'.")
        val branch = resolveTargetBranch(
            apiClient, owner, repo, args["branch"]?.jsonPrimitive?.contentOrNull
        )
        val commits = apiClient.listCommits(owner, repo, branch).getOrDefault(emptyList()).take(8)
        val prs = apiClient.listPullRequests(owner, repo).getOrDefault(emptyList()).take(8)
        val issues = apiClient.listIssues(owner, repo).getOrDefault(emptyList()).take(8)

        val out = buildString {
            appendLine("## $owner/$repo ($branch)")
            appendLine("### Recent Commits (${commits.size})")
            if (commits.isEmpty()) appendLine("- None") else commits.forEach {
                appendLine("- `${it.shortSha}` ${it.message} (${it.authorName}, ${it.date})")
            }
            appendLine("### Open Pull Requests (${prs.size})")
            if (prs.isEmpty()) appendLine("- None") else prs.forEach {
                appendLine("- #${it.number} ${it.title} (${it.headBranch} -> ${it.baseBranch}) @${it.author}")
            }
            appendLine("### Open Issues (${issues.size})")
            if (issues.isEmpty()) appendLine("- None") else issues.forEach {
                appendLine("- #${it.number} ${it.title} @${it.author}")
            }
        }.trimEnd()
        return ToolResult(true, out)
    }
}
