package com.example.context

import android.content.Context
import com.example.settings.TokenEstimator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class LocalContextStorage(private val context: Context) {
    val rootDir: File by lazy {
        File(context.filesDir, CONTEXT_DIR_NAME).apply {
            ensureStructure(this)
        }
    }

    private fun ensureStructure(root: File) {
        if (!root.exists()) root.mkdirs()
        SUBDIRECTORIES.forEach { dirName ->
            File(root, dirName).apply { if (!exists()) mkdirs() }
        }
        val indexFile = File(root, "INDEX.md")
        val profileFile = File(root, "PROFILE.md")
        val prefsFile = File(root, "PREFERENCES.md")

        if (!profileFile.exists()) {
            profileFile.writeText(
                """
                # User Profile

                ## Identity & Focus
                - Role: Developer / Builder
                - Primary Environment: Android & Kotlin

                ## Notes
                Edit this Markdown file in the Context tab to store personal context you want available when Local Context retrieval is enabled.
                """.trimIndent(),
                Charsets.UTF_8
            )
        }
        if (!prefsFile.exists()) {
            prefsFile.writeText(
                """
                # Working Preferences

                ## Communication Style
                - Concise, direct technical explanations.
                - Prefer working, verifiable solutions over abstract theory.

                ## Formatting
                - Use clean Markdown code blocks with language tags.
                """.trimIndent(),
                Charsets.UTF_8
            )
        }
        if (!indexFile.exists()) {
            rebuildIndexMarkdown(root)
        }
    }

    fun resolveSafePath(relativePath: String): File {
        val normalized = relativePath
            .trim()
            .replace('\\', '/')
            .removePrefix("./")
            .removePrefix("/")
        if (normalized.isBlank()) {
            throw IllegalArgumentException("Context path cannot be empty.")
        }
        val parts = normalized.split('/').filter { it.isNotBlank() && it != "." }
        if (parts.any { it == ".." }) {
            throw SecurityException("Path traversal outside $CONTEXT_DIR_NAME is prohibited.")
        }
        val target = File(rootDir, parts.joinToString(File.separator))
        val canonicalRoot = rootDir.canonicalPath
        val canonicalTarget = target.canonicalPath
        if (canonicalTarget != canonicalRoot && !canonicalTarget.startsWith("$canonicalRoot${File.separator}")) {
            throw SecurityException("Path escapes $CONTEXT_DIR_NAME directory.")
        }
        return target
    }

    suspend fun listAllFiles(pinnedPaths: Set<String> = emptySet()): List<ContextFileEntry> =
        withContext(Dispatchers.IO) {
            val entries = mutableListOf<ContextFileEntry>()
            rootDir.walkTopDown().maxDepth(5)
                .filter { it.isFile && (it.extension.equals("md", true) || it.extension.equals("txt", true)) }
                .forEach { file ->
                    val rel = file.relativeTo(rootDir).path.replace(File.separatorChar, '/')
                    val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
                    val title = extractDocumentTitle(rel, raw)
                    val snippet = raw.lineSequence()
                        .map { it.trim() }
                        .filter { it.isNotBlank() && !it.startsWith("#") }
                        .take(2)
                        .joinToString(" ")
                        .take(160)
                    entries.add(
                        ContextFileEntry(
                            relativePath = rel,
                            title = title,
                            category = ContextCategory.fromRelativePath(rel),
                            sizeBytes = file.length(),
                            updatedAt = file.lastModified(),
                            isPinned = rel in pinnedPaths,
                            previewSnippet = snippet,
                            estimatedTokens = TokenEstimator.estimateTextTokens(raw)
                        )
                    )
                }
            entries.sortedWith(
                compareByDescending<ContextFileEntry> { it.isPinned }
                    .thenBy { it.relativePath == "INDEX.md" }
                    .thenByDescending { it.updatedAt }
            )
        }

    suspend fun readFile(relativePath: String): String = withContext(Dispatchers.IO) {
        val file = resolveSafePath(relativePath)
        if (!file.exists()) "" else file.readText(Charsets.UTF_8)
    }

    suspend fun saveFile(relativePath: String, content: String): ContextFileEntry =
        withContext(Dispatchers.IO) {
            val safePath = if (relativePath.endsWith(".md", true) || relativePath.endsWith(".txt", true)) {
                relativePath
            } else {
                "$relativePath.md"
            }
            val file = resolveSafePath(safePath)
            file.parentFile?.mkdirs()
            file.writeText(content, Charsets.UTF_8)
            if (!file.name.equals("INDEX.md", ignoreCase = true)) {
                rebuildIndexMarkdown(rootDir)
            }
            val rel = file.relativeTo(rootDir).path.replace(File.separatorChar, '/')
            ContextFileEntry(
                relativePath = rel,
                title = extractDocumentTitle(rel, content),
                category = ContextCategory.fromRelativePath(rel),
                sizeBytes = file.length(),
                updatedAt = file.lastModified(),
                previewSnippet = content.lineSequence().firstOrNull { it.isNotBlank() }?.take(140).orEmpty(),
                estimatedTokens = TokenEstimator.estimateTextTokens(content)
            )
        }

    suspend fun createMarkdownFile(
        category: ContextCategory,
        fileName: String,
        initialContent: String
    ): ContextFileEntry = withContext(Dispatchers.IO) {
        val cleanLeaf = fileName.trim()
            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
            .replace(' ', '_')
            .trim('.')
            .ifBlank { "note_${System.currentTimeMillis()}" }
        val finalLeaf = if (cleanLeaf.endsWith(".md", true)) cleanLeaf else "$cleanLeaf.md"
        val relPath = if (category.relativeTarget.isBlank()) finalLeaf else "${category.relativeTarget}/$finalLeaf"
        val body = initialContent.ifBlank {
            val heading = finalLeaf.removeSuffix(".md").replace('_', ' ')
            "# $heading\n\n## Summary\nAdd notes here.\n"
        }
        saveFile(relPath, body)
    }

    suspend fun deleteFile(relativePath: String): Boolean = withContext(Dispatchers.IO) {
        val file = resolveSafePath(relativePath)
        if (file.name.equals("INDEX.md", ignoreCase = true)) return@withContext false
        val deleted = file.exists() && file.delete()
        if (deleted) rebuildIndexMarkdown(rootDir)
        deleted
    }

    suspend fun updateSectionInFile(
        relativePath: String,
        sectionHeading: String,
        newSectionBody: String
    ): Boolean = withContext(Dispatchers.IO) {
        val file = resolveSafePath(relativePath)
        if (!file.exists()) return@withContext false
        val raw = file.readText(Charsets.UTF_8)
        val lines = raw.replace("\r\n", "\n").lines()
        val sections = parseMarkdownSections(relativePath, raw)
        val match = sections.firstOrNull { it.heading.equals(sectionHeading, ignoreCase = true) }
        if (match == null) {
            val appended = buildString {
                append(raw.trimEnd())
                append("\n\n## ")
                append(sectionHeading.ifBlank { "Updated Note" })
                append("\n")
                append(newSectionBody.trim())
                append("\n")
            }
            file.writeText(appended, Charsets.UTF_8)
            rebuildIndexMarkdown(rootDir)
            return@withContext true
        }

        val updatedLines = buildList {
            addAll(lines.subList(0, match.lineStart.coerceIn(0, lines.size)))
            if (match.heading.isNotBlank() && match.lineStart < lines.size && lines[match.lineStart].trimStart().startsWith("#")) {
                add(lines[match.lineStart])
            }
            addAll(newSectionBody.replace("\r\n", "\n").lines())
            if (match.lineEnd + 1 < lines.size) {
                addAll(lines.subList(match.lineEnd + 1, lines.size))
            }
        }
        file.writeText(updatedLines.joinToString("\n").trimEnd() + "\n", Charsets.UTF_8)
        rebuildIndexMarkdown(rootDir)
        true
    }

    fun parseMarkdownSections(relativePath: String, rawContent: String): List<ContextSection> {
        val normalized = rawContent.replace("\r\n", "\n")
        val lines = normalized.lines()
        val docTitle = extractDocumentTitle(relativePath, normalized)
        if (lines.isEmpty()) return emptyList()

        val headerIndices = mutableListOf<Pair<Int, String>>()
        lines.forEachIndexed { idx, line ->
            val trimmed = line.trimStart()
            if (trimmed.startsWith("# ") || trimmed.startsWith("## ") || trimmed.startsWith("### ")) {
                val headingText = trimmed.trimStart('#').trim()
                if (headingText.isNotEmpty()) {
                    headerIndices.add(idx to headingText)
                }
            }
        }

        if (headerIndices.isEmpty()) {
            val body = normalized.trim()
            if (body.isBlank()) return emptyList()
            return listOf(
                ContextSection(
                    relativePath = relativePath,
                    fileTitle = docTitle,
                    heading = docTitle,
                    body = body,
                    lineStart = 0,
                    lineEnd = (lines.size - 1).coerceAtLeast(0),
                    estimatedTokens = TokenEstimator.estimateTextTokens(body)
                )
            )
        }

        val result = mutableListOf<ContextSection>()
        // Capture any preamble before first heading
        val firstHeadingLine = headerIndices.first().first
        if (firstHeadingLine > 0) {
            val preamble = lines.subList(0, firstHeadingLine).joinToString("\n").trim()
            if (preamble.isNotBlank()) {
                result.add(
                    ContextSection(
                        relativePath = relativePath,
                        fileTitle = docTitle,
                        heading = docTitle,
                        body = preamble,
                        lineStart = 0,
                        lineEnd = firstHeadingLine - 1,
                        estimatedTokens = TokenEstimator.estimateTextTokens(preamble)
                    )
                )
            }
        }

        for (i in headerIndices.indices) {
            val (startLine, heading) = headerIndices[i]
            val endLine = if (i + 1 < headerIndices.size) headerIndices[i + 1].first - 1 else lines.lastIndex
            val bodyLines = if (startLine + 1 <= endLine) lines.subList(startLine + 1, endLine + 1) else emptyList()
            val body = bodyLines.joinToString("\n").trim()
            if (body.isBlank() && i + 1 < headerIndices.size) continue
            val contentText = body.ifBlank { heading }
            result.add(
                ContextSection(
                    relativePath = relativePath,
                    fileTitle = docTitle,
                    heading = heading,
                    body = contentText,
                    lineStart = startLine,
                    lineEnd = endLine,
                    estimatedTokens = TokenEstimator.estimateTextTokens(contentText)
                )
            )
        }
        return result
    }

    private fun rebuildIndexMarkdown(root: File) {
        val mdFiles = root.walkTopDown().maxDepth(5)
            .filter { it.isFile && !it.name.equals("INDEX.md", true) && (it.extension.equals("md", true) || it.extension.equals("txt", true)) }
            .sortedBy { it.relativeTo(root).path }
            .toList()

        val indexText = buildString {
            appendLine("# Local Context Index")
            appendLine()
            appendLine("Markdown files in `/local_context/` act as the local source of truth. Only relevant excerpts are retrieved on demand.")
            appendLine()
            SUBDIRECTORIES.forEach { folder ->
                val filesInFolder = mdFiles.filter {
                    it.relativeTo(root).path.replace(File.separatorChar, '/').startsWith("$folder/")
                }
                appendLine("## $folder/")
                if (filesInFolder.isEmpty()) {
                    appendLine("- *(empty)*")
                } else {
                    filesInFolder.forEach { f ->
                        val rel = f.relativeTo(root).path.replace(File.separatorChar, '/')
                        val title = extractDocumentTitle(rel, runCatching { f.readText() }.getOrDefault(""))
                        appendLine("- `$rel` — $title (${f.length()} bytes)")
                    }
                }
                appendLine()
            }
            val rootFiles = mdFiles.filter { !it.relativeTo(root).path.contains(File.separatorChar) }
            appendLine("## Root Files")
            rootFiles.forEach { f ->
                val rel = f.name
                val title = extractDocumentTitle(rel, runCatching { f.readText() }.getOrDefault(""))
                appendLine("- `$rel` — $title (${f.length()} bytes)")
            }
        }
        File(root, "INDEX.md").writeText(indexText, Charsets.UTF_8)
    }

    companion object {
        const val CONTEXT_DIR_NAME = "local_context"
        val SUBDIRECTORIES = listOf("PROJECTS", "KNOWLEDGE", "HISTORY", "SKILLS", "TEMP")

        internal fun extractDocumentTitle(relativePath: String, content: String): String {
            val h1 = content.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.startsWith("# ") }
                ?.removePrefix("# ")
                ?.trim()
            if (!h1.isNullOrBlank()) return h1
            return relativePath.substringAfterLast('/').substringBeforeLast('.')
        }
    }
}
