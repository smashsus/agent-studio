package com.example.github

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Native GitHub REST API v3 client.
 * Reads credentials internally from [GitHubAuthManager] without ever logging or emitting tokens.
 * All write operations are isolated into dedicated methods gated by explicit UI confirmation.
 */
class GitHubApiClient(
    private val authManager: GitHubAuthManager
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun baseRequest(url: String): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", API_VERSION)
            .header("User-Agent", USER_AGENT)
        val token = authManager.getTokenForTransport()
        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $token")
        }
        return builder
    }

    suspend fun listUserRepositories(perPage: Int = 40): Result<List<GitHubRepo>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "$API_BASE/user/repos?sort=updated&per_page=$perPage"
                executeGet(url) { body -> parseRepositoriesJson(body) }
            }
        }

    suspend fun searchRepositories(query: String, perPage: Int = 25): Result<List<GitHubRepo>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val encoded = URLEncoder.encode(query.trim(), "UTF-8")
                val url = "$API_BASE/search/repositories?q=$encoded&per_page=$perPage"
                executeGet(url) { body ->
                    val items = json.parseToJsonElement(body).jsonObject["items"]?.jsonArray ?: JsonArray(emptyList())
                    parseRepositoriesArray(items)
                }
            }
        }

    suspend fun getRepoInfo(owner: String, repo: String): Result<GitHubRepo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "$API_BASE/repos/$owner/$repo"
                executeGet(url) { body ->
                    parseRepositoriesArray(JsonArray(listOf(json.parseToJsonElement(body)))).firstOrNull()
                        ?: error("Unable to parse repository metadata.")
                }
            }
        }

    suspend fun getBranchHeadSha(owner: String, repo: String, branch: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanBranch = branch.trim().removePrefix("refs/heads/")
                val encodedBranch = cleanBranch.split('/')
                    .filter { it.isNotBlank() }
                    .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
                val url = "$API_BASE/repos/$owner/$repo/git/ref/heads/$encodedBranch"
                executeGet(url) { body ->
                    json.parseToJsonElement(body).jsonObject["object"]
                        ?.jsonObject?.get("sha")?.jsonPrimitive?.contentOrNull
                        ?: error("Branch '$cleanBranch' head SHA not found.")
                }
            }
        }

    suspend fun fetchRepoTree(
        owner: String,
        repo: String,
        branch: String
    ): Result<List<GitHubTreeEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedBranch = URLEncoder.encode(branch.trim(), "UTF-8").replace("+", "%20")
            val url = "$API_BASE/repos/$owner/$repo/git/trees/$encodedBranch?recursive=1"
            executeGet(url) { body -> parseTreeJson(body) }
        }
    }

    suspend fun listBranches(owner: String, repo: String): Result<List<GitHubBranch>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "$API_BASE/repos/$owner/$repo/branches?per_page=50"
                executeGet(url) { body ->
                    val arr = json.parseToJsonElement(body).jsonArray
                    arr.mapNotNull { el ->
                        val obj = el.jsonObject
                        val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        val sha = obj["commit"]?.jsonObject?.get("sha")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val prot = obj["protected"]?.jsonPrimitive?.booleanOrNull ?: false
                        GitHubBranch(name = name, commitSha = sha, isProtected = prot)
                    }
                }
            }
        }

    suspend fun fetchReadme(owner: String, repo: String, branch: String): Result<GitHubFileContent> =
        withContext(Dispatchers.IO) {
            runCatching {
                val refParam = URLEncoder.encode(branch, "UTF-8")
                val url = "$API_BASE/repos/$owner/$repo/readme?ref=$refParam"
                executeGet(url) { body -> parseFileContentJson(body, branch) }
            }
        }

    suspend fun listDirectory(
        owner: String,
        repo: String,
        path: String,
        branch: String
    ): Result<List<GitHubContentEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanPath = path.trim('/')
            val encodedPath = cleanPath.split('/')
                .filter { it.isNotBlank() }
                .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
            val refParam = URLEncoder.encode(branch, "UTF-8")
            val url = if (encodedPath.isEmpty()) {
                "$API_BASE/repos/$owner/$repo/contents?ref=$refParam"
            } else {
                "$API_BASE/repos/$owner/$repo/contents/$encodedPath?ref=$refParam"
            }
            executeGet(url) { body ->
                val arr = json.parseToJsonElement(body).jsonArray
                arr.mapNotNull { el ->
                    val obj = el.jsonObject
                    val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val itemPath = obj["path"]?.jsonPrimitive?.contentOrNull ?: name
                    val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: "file"
                    val size = obj["size"]?.jsonPrimitive?.longOrNull ?: 0L
                    val sha = obj["sha"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    GitHubContentEntry(name, itemPath, type, size, sha)
                }.sortedWith(compareBy<GitHubContentEntry> { !it.isDirectory }.thenBy { it.name.lowercase() })
            }
        }
    }

    suspend fun readFile(
        owner: String,
        repo: String,
        path: String,
        branch: String
    ): Result<GitHubFileContent> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedPath = path.trim('/').split('/')
                .filter { it.isNotBlank() }
                .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
            val refParam = URLEncoder.encode(branch, "UTF-8")
            val url = "$API_BASE/repos/$owner/$repo/contents/$encodedPath?ref=$refParam"
            executeGet(url) { body -> parseFileContentJson(body, branch) }
        }
    }

    suspend fun listCommits(owner: String, repo: String, branch: String): Result<List<GitHubCommit>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val refParam = URLEncoder.encode(branch, "UTF-8")
                val url = "$API_BASE/repos/$owner/$repo/commits?sha=$refParam&per_page=25"
                executeGet(url) { body ->
                    val arr = json.parseToJsonElement(body).jsonArray
                    arr.mapNotNull { el ->
                        val obj = el.jsonObject
                        val sha = obj["sha"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        val commitObj = obj["commit"]?.jsonObject
                        val message = commitObj?.get("message")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val authorObj = commitObj?.get("author")?.jsonObject
                        val authorName = authorObj?.get("name")?.jsonPrimitive?.contentOrNull ?: "Author"
                        val date = authorObj?.get("date")?.jsonPrimitive?.contentOrNull.orEmpty()
                        GitHubCommit(
                            sha = sha,
                            shortSha = sha.take(7),
                            message = message.lineSequence().firstOrNull().orEmpty(),
                            authorName = authorName,
                            date = date.take(10)
                        )
                    }
                }
            }
        }

    suspend fun listIssues(owner: String, repo: String): Result<List<GitHubIssue>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "$API_BASE/repos/$owner/$repo/issues?state=open&per_page=25"
                executeGet(url) { body ->
                    val arr = json.parseToJsonElement(body).jsonArray
                    arr.mapNotNull { el ->
                        val obj = el.jsonObject
                        // GitHub /issues includes PRs; exclude items with pull_request object
                        if (obj["pull_request"] != null) return@mapNotNull null
                        val number = obj["number"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                        val title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val state = obj["state"]?.jsonPrimitive?.contentOrNull ?: "open"
                        val author = obj["user"]?.jsonObject?.get("login")?.jsonPrimitive?.contentOrNull ?: "user"
                        val updated = obj["updated_at"]?.jsonPrimitive?.contentOrNull?.take(10).orEmpty()
                        val bodyText = obj["body"]?.jsonPrimitive?.contentOrNull.orEmpty().take(180)
                        GitHubIssue(number, title, state, author, updated, bodyText)
                    }
                }
            }
        }

    suspend fun listPullRequests(owner: String, repo: String): Result<List<GitHubPullRequest>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "$API_BASE/repos/$owner/$repo/pulls?state=open&per_page=25"
                executeGet(url) { body ->
                    val arr = json.parseToJsonElement(body).jsonArray
                    arr.mapNotNull { el ->
                        val obj = el.jsonObject
                        val number = obj["number"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                        val title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val state = obj["state"]?.jsonPrimitive?.contentOrNull ?: "open"
                        val author = obj["user"]?.jsonObject?.get("login")?.jsonPrimitive?.contentOrNull ?: "user"
                        val head = obj["head"]?.jsonObject?.get("ref")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val base = obj["base"]?.jsonObject?.get("ref")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val updated = obj["updated_at"]?.jsonPrimitive?.contentOrNull?.take(10).orEmpty()
                        GitHubPullRequest(number, title, state, author, head, base, updated)
                    }
                }
            }
        }

    suspend fun searchCodeInRepo(
        owner: String,
        repo: String,
        query: String
    ): Result<List<GitHubCodeSearchHit>> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = URLEncoder.encode("${query.trim()} repo:$owner/$repo", "UTF-8")
            val url = "$API_BASE/search/code?q=$encoded&per_page=20"
            executeGet(url) { body ->
                val items = json.parseToJsonElement(body).jsonObject["items"]?.jsonArray ?: JsonArray(emptyList())
                items.mapNotNull { el ->
                    val obj = el.jsonObject
                    val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val path = obj["path"]?.jsonPrimitive?.contentOrNull ?: name
                    val full = obj["repository"]?.jsonObject?.get("full_name")?.jsonPrimitive?.contentOrNull
                        ?: "$owner/$repo"
                    GitHubCodeSearchHit(name, path, full)
                }
            }
        }
    }

    // --- Confirmed Write Operations ---

    suspend fun commitFile(action: PendingGitHubWriteAction.CommitFile): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanPath = action.path.trim('/')
                val encodedPath = cleanPath.split('/')
                    .filter { it.isNotBlank() }
                    .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
                val resolvedSha = action.existingSha?.takeIf { it.isNotBlank() }
                    ?: runCatching {
                        readFile(action.owner, action.repo, cleanPath, action.branch).getOrNull()?.sha
                    }.getOrNull()
                val url = "$API_BASE/repos/${action.owner}/${action.repo}/contents/$encodedPath"
                val base64Content = Base64.encodeToString(
                    action.content.toByteArray(Charsets.UTF_8),
                    Base64.NO_WRAP
                )
                val payload = buildJsonObject {
                    put("message", action.commitMessage.trim().ifBlank { "Update $cleanPath" })
                    put("content", base64Content)
                    put("branch", action.branch)
                    resolvedSha?.takeIf { it.isNotBlank() }?.let { put("sha", it) }
                }
                val req = baseRequest(url)
                    .put(payload.toString().toRequestBody(JSON_MEDIA))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        error("Commit failed (HTTP ${resp.code}): ${extractGitHubMessage(body)}")
                    }
                    val commitSha = runCatching {
                        json.parseToJsonElement(body).jsonObject["commit"]?.jsonObject?.get("sha")?.jsonPrimitive?.contentOrNull
                    }.getOrNull()
                    "Committed ${action.path} to ${action.branch}${commitSha?.let { " (${it.take(7)})" } ?: ""}"
                }
            }
        }

    suspend fun createBranch(action: PendingGitHubWriteAction.CreateBranch): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "$API_BASE/repos/${action.owner}/${action.repo}/git/refs"
                val cleanRef = action.newBranchName.trim().removePrefix("refs/heads/")
                val payload = buildJsonObject {
                    put("ref", "refs/heads/$cleanRef")
                    put("sha", action.baseSha)
                }
                val req = baseRequest(url)
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        error("Create branch failed (HTTP ${resp.code}): ${extractGitHubMessage(body)}")
                    }
                    "Created branch '$cleanRef' from ${action.baseBranch}"
                }
            }
        }

    suspend fun createPullRequest(action: PendingGitHubWriteAction.CreatePullRequest): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "$API_BASE/repos/${action.owner}/${action.repo}/pulls"
                val payload = buildJsonObject {
                    put("title", action.titleText.trim())
                    put("head", action.headBranch.trim())
                    put("base", action.baseBranch.trim())
                    put("body", action.bodyText.trim())
                }
                val req = baseRequest(url)
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        error("Create PR failed (HTTP ${resp.code}): ${extractGitHubMessage(body)}")
                    }
                    val number = runCatching {
                        json.parseToJsonElement(body).jsonObject["number"]?.jsonPrimitive?.intOrNull
                    }.getOrNull()
                    "Opened Pull Request ${number?.let { "#$it" } ?: ""} (${action.headBranch} -> ${action.baseBranch})"
                }
            }
        }

    private fun <T> executeGet(url: String, mapper: (String) -> T): T {
        val req = baseRequest(url).get().build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("GitHub API HTTP ${resp.code}: ${extractGitHubMessage(body)}")
            }
            return mapper(body)
        }
    }

    companion object {
        private const val API_BASE = "https://api.github.com"
        private const val API_VERSION = "2022-11-28"
        private const val USER_AGENT = "AgentStudio-Android/1.0"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private val json = Json { ignoreUnknownKeys = true }

        internal fun parseRepositoriesJson(body: String): List<GitHubRepo> {
            val arr = json.parseToJsonElement(body).jsonArray
            return parseRepositoriesArray(arr)
        }

        internal fun parseRepositoriesArray(arr: JsonArray): List<GitHubRepo> {
            return arr.mapNotNull { el ->
                val obj = el.jsonObject
                val id = obj["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                val fullName = obj["full_name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: fullName.substringAfter('/')
                val owner = obj["owner"]?.jsonObject?.get("login")?.jsonPrimitive?.contentOrNull
                    ?: fullName.substringBefore('/')
                GitHubRepo(
                    id = id,
                    fullName = fullName,
                    owner = owner,
                    name = name,
                    description = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    defaultBranch = obj["default_branch"]?.jsonPrimitive?.contentOrNull ?: "main",
                    isPrivate = obj["private"]?.jsonPrimitive?.booleanOrNull ?: false,
                    htmlUrl = obj["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    starsCount = obj["stargazers_count"]?.jsonPrimitive?.intOrNull ?: 0,
                    openIssuesCount = obj["open_issues_count"]?.jsonPrimitive?.intOrNull ?: 0,
                    updatedAt = obj["updated_at"]?.jsonPrimitive?.contentOrNull?.take(10).orEmpty()
                )
            }
        }

        internal fun parseFileContentJson(body: String, branch: String): GitHubFileContent {
            val obj = json.parseToJsonElement(body).jsonObject
            val path = obj["path"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: path.substringAfterLast('/')
            val sha = obj["sha"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val size = obj["size"]?.jsonPrimitive?.longOrNull ?: 0L
            val encoding = obj["encoding"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val rawEncoded = obj["content"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val decoded = if (encoding.equals("base64", true) && rawEncoded.isNotBlank()) {
                val cleaned = rawEncoded.replace("\n", "").replace("\r", "")
                String(Base64.decode(cleaned, Base64.DEFAULT), Charsets.UTF_8)
            } else {
                rawEncoded
            }
            return GitHubFileContent(
                path = path,
                name = name,
                branch = branch,
                sha = sha,
                content = decoded,
                sizeBytes = size
            )
        }

        internal fun parseTreeJson(body: String): List<GitHubTreeEntry> {
            val arr = json.parseToJsonElement(body).jsonObject["tree"]?.jsonArray ?: JsonArray(emptyList())
            return arr.mapNotNull { el ->
                val obj = el.jsonObject
                val path = obj["path"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: "blob"
                val size = obj["size"]?.jsonPrimitive?.longOrNull ?: 0L
                val sha = obj["sha"]?.jsonPrimitive?.contentOrNull.orEmpty()
                GitHubTreeEntry(path = path, type = type, sizeBytes = size, sha = sha)
            }
        }

        internal fun extractGitHubMessage(body: String): String {
            return runCatching {
                json.parseToJsonElement(body).jsonObject["message"]?.jsonPrimitive?.contentOrNull
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: body.take(180)
        }
    }
}
