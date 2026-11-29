package com.example.github

sealed interface GitHubAuthState {
    data object SignedOut : GitHubAuthState
    data class DeviceFlowPending(
        val clientId: String,
        val deviceCode: String,
        val userCode: String,
        val verificationUri: String,
        val intervalSeconds: Int
    ) : GitHubAuthState

    data class Authenticated(
        val login: String,
        val displayName: String,
        val scopeSummary: String,
        val authMethod: String
    ) : GitHubAuthState
}

data class GitHubRepo(
    val id: Long,
    val fullName: String,
    val owner: String,
    val name: String,
    val description: String,
    val defaultBranch: String,
    val isPrivate: Boolean,
    val htmlUrl: String,
    val starsCount: Int,
    val openIssuesCount: Int,
    val updatedAt: String
)

data class GitHubBranch(
    val name: String,
    val commitSha: String,
    val isProtected: Boolean
)

data class GitHubContentEntry(
    val name: String,
    val path: String,
    val type: String, // "dir" or "file"
    val sizeBytes: Long,
    val sha: String
) {
    val isDirectory: Boolean get() = type == "dir"
}

data class GitHubFileContent(
    val path: String,
    val name: String,
    val branch: String,
    val sha: String,
    val content: String,
    val sizeBytes: Long
)

data class GitHubCommit(
    val sha: String,
    val shortSha: String,
    val message: String,
    val authorName: String,
    val date: String
)

data class GitHubIssue(
    val number: Int,
    val title: String,
    val state: String,
    val author: String,
    val updatedAt: String,
    val bodyPreview: String
)

data class GitHubPullRequest(
    val number: Int,
    val title: String,
    val state: String,
    val author: String,
    val headBranch: String,
    val baseBranch: String,
    val updatedAt: String
)

data class GitHubCodeSearchHit(
    val name: String,
    val path: String,
    val repositoryFullName: String
)

data class GitHubContextAttachment(
    val repoFullName: String,
    val branch: String,
    val path: String,
    val contentSnippet: String
)

data class GitHubTreeEntry(
    val path: String,
    val type: String, // "blob" or "tree"
    val sizeBytes: Long,
    val sha: String
) {
    val isBlob: Boolean get() = type == "blob"
}

sealed interface PendingGitHubWriteAction {
    val title: String
    val summary: String

    data class CommitFile(
        val owner: String,
        val repo: String,
        val branch: String,
        val path: String,
        val content: String,
        val existingSha: String?,
        val commitMessage: String
    ) : PendingGitHubWriteAction {
        override val title: String
            get() = if (existingSha == null) "Create & Commit File" else "Update & Push File"
        override val summary: String
            get() = "Repository: $owner/$repo\nBranch: $branch\nPath: $path\nCommit message: \"$commitMessage\"\nSize: ${content.length} chars"
    }

    data class CreateBranch(
        val owner: String,
        val repo: String,
        val baseBranch: String,
        val baseSha: String,
        val newBranchName: String
    ) : PendingGitHubWriteAction {
        override val title: String get() = "Create Remote Branch"
        override val summary: String
            get() = "Repository: $owner/$repo\nNew Branch: $newBranchName\nFrom Branch: $baseBranch (${baseSha.take(7)})"
    }

    data class CreatePullRequest(
        val owner: String,
        val repo: String,
        val titleText: String,
        val bodyText: String,
        val headBranch: String,
        val baseBranch: String
    ) : PendingGitHubWriteAction {
        override val title: String get() = "Open Pull Request"
        override val summary: String
            get() = "Repository: $owner/$repo\nMerge: $headBranch -> $baseBranch\nTitle: $titleText"
    }
}
