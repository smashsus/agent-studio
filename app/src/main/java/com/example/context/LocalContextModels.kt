package com.example.context

enum class ContextCategory(
    val label: String,
    val relativeTarget: String,
    val isFolder: Boolean
) {
    ALL("All", "", true),
    ROOT("Root", "", false),
    PROJECTS("Projects", "PROJECTS", true),
    KNOWLEDGE("Knowledge", "KNOWLEDGE", true),
    HISTORY("History", "HISTORY", true),
    SKILLS("Skills", "SKILLS", true),
    TEMP("Temp", "TEMP", true);

    companion object {
        fun fromRelativePath(relPath: String): ContextCategory {
            val top = relPath.substringBefore('/', missingDelimiterValue = "")
            return when (top.uppercase()) {
                "PROJECTS" -> PROJECTS
                "KNOWLEDGE" -> KNOWLEDGE
                "HISTORY" -> HISTORY
                "SKILLS" -> SKILLS
                "TEMP" -> TEMP
                else -> ROOT
            }
        }
    }
}

data class ContextFileEntry(
    val relativePath: String,
    val title: String,
    val category: ContextCategory,
    val sizeBytes: Long,
    val updatedAt: Long,
    val isPinned: Boolean = false,
    val previewSnippet: String = "",
    val estimatedTokens: Long = 0L
)

data class ContextSection(
    val relativePath: String,
    val fileTitle: String,
    val heading: String,
    val body: String,
    val lineStart: Int,
    val lineEnd: Int,
    val estimatedTokens: Long
)

data class RetrievedContextExcerpt(
    val id: String,
    val relativePath: String,
    val fileTitle: String,
    val sectionHeading: String,
    val content: String,
    val originalContent: String,
    val score: Double,
    val isPinned: Boolean,
    val isIncluded: Boolean,
    val estimatedTokens: Long,
    val isDirty: Boolean = false
)

data class ContextStageState(
    val autoRetrieveEnabled: Boolean = false,
    val maxDocuments: Int = 5,
    val maxTokenBudget: Int = 1200,
    val isSearching: Boolean = false,
    val lastQuery: String = "",
    val excerpts: List<RetrievedContextExcerpt> = emptyList(),
    val searchResults: List<ContextSection> = emptyList(),
    val ftsEngineLabel: String = "SQLite FTS5"
) {
    val includedExcerpts: List<RetrievedContextExcerpt>
        get() = excerpts.filter { it.isIncluded }

    val selectedTokenCount: Long
        get() = includedExcerpts.sumOf { it.estimatedTokens }
}
