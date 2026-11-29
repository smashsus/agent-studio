package com.example.skills

import android.content.Context
import android.net.Uri
import com.example.settings.TokenEstimator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Modular SKILL.md manager backed by `filesDir/skills/`.
 * Keeps descriptive skill instructions strictly separate from runtime tool permissions.
 */
class SkillManager(private val context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val rootDir: File by lazy {
        File(context.filesDir, SKILLS_DIR_NAME).apply {
            ensureStarterSkills(this)
        }
    }

    private val _skills = MutableStateFlow<List<SkillDefinition>>(emptyList())
    val skills: StateFlow<List<SkillDefinition>> = _skills.asStateFlow()

    private val _manuallyArmedSkillIds = MutableStateFlow<Set<String>>(emptySet())
    val manuallyArmedSkillIds: StateFlow<Set<String>> = _manuallyArmedSkillIds.asStateFlow()

    private val _lastActivatedSkills = MutableStateFlow<List<ActivatedSkillInfo>>(emptyList())
    val lastActivatedSkills: StateFlow<List<ActivatedSkillInfo>> = _lastActivatedSkills.asStateFlow()

    init {
        scope.launch {
            refreshIndex()
        }
    }

    private fun ensureStarterSkills(root: File) {
        if (!root.exists()) root.mkdirs()
        File(root, "custom").mkdirs()

        val starters = mapOf(
            "coding" to """
                ---
                name: Coding & Architecture
                description: Clean code structure, edge-case analysis, refactoring, and Android/Kotlin/TypeScript engineering guidance.
                triggers: [code, kotlin, compose, bug, refactor, debug, function, api, test, architecture, gradle, build]
                ---
                # Coding Skill
                - Inspect requirements and edge cases before proposing changes.
                - Prefer concise, modular, idiomatic code with explicit error handling.
                - Highlight assumptions, breaking changes, and verification steps clearly.
            """.trimIndent(),
            "research" to """
                ---
                name: Deep Research & Synthesis
                description: Structured comparative analysis, source verification, and concise executive summaries.
                triggers: [research, compare, summarize, summary, analyze, paper, report, benchmark, pros, cons]
                ---
                # Research Skill
                - Separate verified facts from inferences or open questions.
                - Structure comparisons using clear criteria, trade-offs, and actionable conclusions.
                - Keep citations and assumptions explicit without padding.
            """.trimIndent(),
            "github" to """
                ---
                name: GitHub Repository Assistant
                description: Workflows for inspecting repositories, pulling files into Agent Studio, pushing commits, creating branches, and opening PRs.
                triggers: [github, repo, repository, branch, commit, pull, push, pull request, pr, issue, diff, readme]
                ---
                # GitHub Skill
                - Use `github_list_repos`, `github_list_files`, `github_read_file`, and `github_repo_activity` to inspect repositories accurately.
                - Use `github_pull_repo` to pull files directly into `Agent Studio/github/<owner>_<repo>/` when working on multi-file edits.
                - Use `github_push_commit`, `github_create_branch`, and `github_create_pull_request` to push commits and open PRs directly with descriptive commit messages.
            """.trimIndent()
        )

        starters.forEach { (folder, content) ->
            val dir = File(root, folder).apply { mkdirs() }
            val skillFile = File(dir, "SKILL.md")
            val shouldUpgradeLegacyGitHub = folder == "github" && skillFile.exists() &&
                skillFile.readText(Charsets.UTF_8).contains("Treat repository writes, branches, and pull requests as explicit user-confirmed actions.")
            if (!skillFile.exists() || shouldUpgradeLegacyGitHub) {
                skillFile.writeText(content + "\n", Charsets.UTF_8)
            }
        }
        rebuildIndexMarkdown(root)
    }

    suspend fun refreshIndex(): List<SkillDefinition> = withContext(Dispatchers.IO) {
        val disabledIds = prefs.getStringSet(KEY_DISABLED_SKILLS, emptySet()) ?: emptySet()
        val found = mutableListOf<SkillDefinition>()

        rootDir.walkTopDown().maxDepth(4)
            .filter { it.isFile && it.name.equals("SKILL.md", ignoreCase = true) }
            .forEach { file ->
                val relFolder = file.parentFile?.relativeToOrSelf(rootDir)?.path
                    ?.replace(File.separatorChar, '/')
                    ?.ifBlank { file.parentFile?.name.orEmpty() }
                    ?: return@forEach
                val id = relFolder.lowercase()
                val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
                if (raw.isBlank()) return@forEach
                val parsed = parseSkillMarkdown(
                    id = id,
                    folderPath = relFolder,
                    rawMarkdown = raw,
                    enabled = id !in disabledIds,
                    isBuiltIn = !relFolder.startsWith("custom/", ignoreCase = true),
                    updatedAt = file.lastModified()
                )
                found.add(parsed)
            }

        val sorted = found.sortedWith(
            compareByDescending<SkillDefinition> { it.enabled }
                .thenBy { !it.isBuiltIn }
                .thenBy { it.name.lowercase() }
        )
        _skills.value = sorted
        rebuildIndexMarkdown(rootDir)
        sorted
    }

    suspend fun setSkillEnabled(skillId: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        val disabled = (prefs.getStringSet(KEY_DISABLED_SKILLS, emptySet()) ?: emptySet()).toMutableSet()
        if (enabled) disabled.remove(skillId) else disabled.add(skillId)
        prefs.edit().putStringSet(KEY_DISABLED_SKILLS, disabled).apply()
        if (!enabled) {
            _manuallyArmedSkillIds.value = _manuallyArmedSkillIds.value - skillId
        }
        refreshIndex()
    }

    fun toggleManuallyArmedSkill(skillId: String) {
        val current = _manuallyArmedSkillIds.value
        _manuallyArmedSkillIds.value = if (skillId in current) current - skillId else current + skillId
    }

    fun clearManuallyArmedSkills() {
        _manuallyArmedSkillIds.value = emptySet()
    }

    suspend fun saveSkillMarkdown(skillIdOrFolder: String, markdownContent: String): SkillDefinition =
        withContext(Dispatchers.IO) {
            val safeFolder = sanitizeRelativeFolder(skillIdOrFolder)
            val targetDir = File(rootDir, safeFolder).apply { mkdirs() }
            assertInsideRoot(targetDir)
            val file = File(targetDir, "SKILL.md")
            file.writeText(markdownContent.trimEnd() + "\n", Charsets.UTF_8)
            val refreshed = refreshIndex()
            refreshed.first { it.folderPath.equals(safeFolder, ignoreCase = true) }
        }

    suspend fun createCustomSkill(
        slug: String,
        name: String,
        description: String,
        triggersCsv: String,
        instructions: String
    ): SkillDefinition = withContext(Dispatchers.IO) {
        val cleanSlug = slug.trim()
            .ifBlank { name.trim() }
            .lowercase()
            .replace(Regex("[^a-z0-9_-]+"), "-")
            .trim('-')
            .ifBlank { "skill-${System.currentTimeMillis()}" }
        val triggers = triggersCsv.split(',')
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
        val md = buildString {
            appendLine("---")
            appendLine("name: ${name.trim().ifBlank { cleanSlug }}")
            appendLine("description: ${description.trim().ifBlank { "Custom user skill" }}")
            appendLine("triggers: [${triggers.joinToString(", ")}]")
            appendLine("---")
            appendLine("# ${name.trim().ifBlank { cleanSlug }}")
            appendLine(instructions.trim().ifBlank { "- Follow user guidance cleanly." })
        }
        saveSkillMarkdown("custom/$cleanSlug", md)
    }

    suspend fun deleteCustomSkill(skillId: String): Boolean = withContext(Dispatchers.IO) {
        val target = _skills.value.firstOrNull { it.id == skillId } ?: return@withContext false
        if (target.isBuiltIn) return@withContext false
        val dir = File(rootDir, target.folderPath)
        assertInsideRoot(dir)
        val ok = dir.deleteRecursively()
        if (ok) {
            _manuallyArmedSkillIds.value = _manuallyArmedSkillIds.value - skillId
            refreshIndex()
        }
        ok
    }

    suspend fun importSkillFromUri(uri: Uri): Result<SkillDefinition> = withContext(Dispatchers.IO) {
        runCatching {
            val content = context.contentResolver.openInputStream(uri)?.use {
                it.readBytes().take(200_000).toByteArray().toString(Charsets.UTF_8)
            } ?: error("Cannot read selected skill file.")
            val parsedPreview = parseSkillMarkdown("custom/imported", "custom/imported", content, true, false, 0L)
            val slug = parsedPreview.name.lowercase()
                .replace(Regex("[^a-z0-9_-]+"), "-")
                .trim('-')
                .ifBlank { "imported-${System.currentTimeMillis()}" }
            saveSkillMarkdown("custom/$slug", content)
        }
    }

    suspend fun exportSkillToUri(skillId: String, destUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val skill = _skills.value.firstOrNull { it.id == skillId } ?: error("Skill not found.")
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                out.write(skill.markdownContent.toByteArray(Charsets.UTF_8))
            } ?: error("Cannot write to destination.")
            Unit
        }
    }

    /**
     * Selects ONLY relevant enabled skills (never injects all skills into every request).
     * Returns pair of (formattedPromptBlock, activatedSkillInfoList).
     */
    fun selectSkillsForRequest(
        prompt: String,
        autoMatchEnabled: Boolean,
        hasGitHubAttachment: Boolean = false,
        maxSkills: Int = 2
    ): Pair<String, List<ActivatedSkillInfo>> {
        val allEnabled = _skills.value.filter { it.enabled }
        if (allEnabled.isEmpty()) {
            _lastActivatedSkills.value = emptyList()
            return "" to emptyList()
        }

        val armed = _manuallyArmedSkillIds.value
        val lowerPrompt = prompt.lowercase()
        val scored = mutableListOf<Triple<SkillDefinition, Int, String>>()

        for (skill in allEnabled) {
            if (skill.id in armed) {
                scored.add(Triple(skill, 1000, "Manually armed"))
                continue
            }
            if (!autoMatchEnabled) continue

            val matchedTriggers = skill.triggers.filter { trig ->
                trig.length >= 2 && Regex("\\b${Regex.escape(trig)}\\b").containsMatchIn(lowerPrompt)
            }
            val githubBoost = if (skill.id == "github" && hasGitHubAttachment) 3 else 0
            val score = matchedTriggers.size * 10 + githubBoost
            if (score > 0) {
                val reason = if (matchedTriggers.isNotEmpty()) {
                    "Matched: ${matchedTriggers.take(3).joinToString(", ")}"
                } else {
                    "GitHub repository context active"
                }
                scored.add(Triple(skill, score, reason))
            }
        }

        val chosen = scored.sortedByDescending { it.second }.take(maxSkills.coerceIn(1, 4))
        if (chosen.isEmpty()) {
            _lastActivatedSkills.value = emptyList()
            return "" to emptyList()
        }

        val infoList = chosen.map { (skill, _, reason) ->
            ActivatedSkillInfo(
                skillId = skill.id,
                name = skill.name,
                reason = reason,
                estimatedTokens = TokenEstimator.estimateTextTokens(skill.bodyInstructions)
            )
        }
        _lastActivatedSkills.value = infoList

        val block = buildString {
            appendLine("### Active Skills")
            chosen.forEach { (skill, _, _) ->
                appendLine("#### ${skill.name}")
                appendLine(skill.bodyInstructions.trim())
                appendLine()
            }
        }.trimEnd()

        return block to infoList
    }

    fun recordActivatedSkills(infos: List<ActivatedSkillInfo>) {
        _lastActivatedSkills.value = infos
    }

    private fun sanitizeRelativeFolder(raw: String): String {
        val cleaned = raw.trim().replace('\\', '/').trim('/')
        val parts = cleaned.split('/').filter { it.isNotBlank() && it != "." }
        if (parts.isEmpty() || parts.any { it == ".." }) {
            throw SecurityException("Invalid skill directory path.")
        }
        return parts.joinToString("/")
    }

    private fun assertInsideRoot(target: File) {
        val canonicalRoot = rootDir.canonicalPath
        val canonicalTarget = target.canonicalPath
        if (canonicalTarget != canonicalRoot && !canonicalTarget.startsWith("$canonicalRoot${File.separator}")) {
            throw SecurityException("Path escapes skills directory.")
        }
    }

    private fun rebuildIndexMarkdown(root: File) {
        val entries = root.walkTopDown().maxDepth(4)
            .filter { it.isFile && it.name.equals("SKILL.md", ignoreCase = true) }
            .sortedBy { it.relativeTo(root).path }
            .toList()
        val text = buildString {
            appendLine("# Skills Index")
            appendLine()
            appendLine("Each folder contains a `SKILL.md` file with descriptive guidance. Execution permissions remain controlled independently by Agent Studio settings.")
            appendLine()
            entries.forEach { f ->
                val rel = f.relativeTo(root).path.replace(File.separatorChar, '/')
                val parsed = parseSkillMarkdown(rel.lowercase(), rel, f.readText(), true, !rel.startsWith("custom/"), f.lastModified())
                appendLine("- `$rel` — **${parsed.name}**: ${parsed.description}")
            }
        }
        File(root, "INDEX.md").writeText(text, Charsets.UTF_8)
    }

    companion object {
        private const val SKILLS_DIR_NAME = "skills"
        private const val PREFS_NAME = "agent_studio_skills_prefs"
        private const val KEY_DISABLED_SKILLS = "disabled_skill_ids"

        internal fun parseSkillMarkdown(
            id: String,
            folderPath: String,
            rawMarkdown: String,
            enabled: Boolean,
            isBuiltIn: Boolean,
            updatedAt: Long
        ): SkillDefinition {
            val normalized = rawMarkdown.replace("\r\n", "\n").trim()
            var name = folderPath.substringAfterLast('/').replaceFirstChar { it.uppercase() }
            var description = "Modular SKILL.md instruction set."
            var triggers = emptyList<String>()
            var body = normalized

            if (normalized.startsWith("---")) {
                val endIdx = normalized.indexOf("\n---", startIndex = 3)
                if (endIdx > 0) {
                    val frontmatter = normalized.substring(3, endIdx).trim()
                    body = normalized.substring(endIdx + 4).trim()
                    frontmatter.lines().forEach { line ->
                        val idx = line.indexOf(':')
                        if (idx > 0) {
                            val key = line.substring(0, idx).trim().lowercase()
                            val valText = line.substring(idx + 1).trim()
                            when (key) {
                                "name" -> if (valText.isNotBlank()) name = valText.trim('"', '\'')
                                "description" -> if (valText.isNotBlank()) description = valText.trim('"', '\'')
                                "triggers", "tags" -> {
                                    triggers = valText.removePrefix("[").removeSuffix("]")
                                        .split(',')
                                        .map { it.trim().trim('"', '\'').lowercase() }
                                        .filter { it.isNotBlank() }
                                }
                            }
                        }
                    }
                }
            }

            if (triggers.isEmpty()) {
                triggers = name.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length >= 3 }
            }

            return SkillDefinition(
                id = id,
                folderPath = folderPath,
                name = name,
                description = description,
                triggers = triggers,
                markdownContent = rawMarkdown,
                bodyInstructions = body,
                enabled = enabled,
                isBuiltIn = isBuiltIn,
                updatedAt = updatedAt,
                estimatedTokens = TokenEstimator.estimateTextTokens(body)
            )
        }
    }
}
