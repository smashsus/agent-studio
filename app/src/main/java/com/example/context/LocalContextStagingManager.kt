package com.example.context

import android.content.Context
import com.example.settings.TokenEstimator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Manages the Local Context Window staging state:
 * - Auto-retrieval (only when enabled) + pinned/manual excerpts
 * - Inspecting, editing, pinning, removing before API submission
 * - Saving modified excerpts directly back to the source Markdown file
 */
class LocalContextStagingManager(
    context: Context,
    val storage: LocalContextStorage,
    val searchEngine: LocalContextSearchEngine
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _pinnedPaths = MutableStateFlow(loadPinnedPaths())
    val pinnedPaths: StateFlow<Set<String>> = _pinnedPaths.asStateFlow()

    private val _files = MutableStateFlow<List<ContextFileEntry>>(emptyList())
    val files: StateFlow<List<ContextFileEntry>> = _files.asStateFlow()

    private val _stageState = MutableStateFlow(
        ContextStageState(ftsEngineLabel = searchEngine.activeEngineName)
    )
    val stageState: StateFlow<ContextStageState> = _stageState.asStateFlow()

    init {
        scope.launch {
            refreshFilesAndIndex()
        }
    }

    private fun loadPinnedPaths(): Set<String> =
        prefs.getStringSet(KEY_PINNED_PATHS, emptySet())?.toSet() ?: emptySet()

    suspend fun refreshFilesAndIndex() {
        searchEngine.rebuildIndex()
        _files.value = storage.listAllFiles(_pinnedPaths.value)
        _stageState.update { it.copy(ftsEngineLabel = searchEngine.activeEngineName) }
    }

    fun configureLimits(autoRetrieve: Boolean, maxDocuments: Int, maxTokenBudget: Int) {
        _stageState.update {
            it.copy(
                autoRetrieveEnabled = autoRetrieve,
                maxDocuments = maxDocuments.coerceIn(1, 15),
                maxTokenBudget = maxTokenBudget.coerceIn(200, 8000)
            )
        }
    }

    suspend fun prepareContextForPrompt(
        promptQuery: String,
        autoRetrieveEnabled: Boolean,
        maxDocuments: Int,
        maxTokenBudget: Int
    ): List<RetrievedContextExcerpt> {
        val current = _stageState.value
        val manuallyPrepared = current.excerpts.filter { it.isDirty || it.isPinned || !autoRetrieveEnabled }

        if (!autoRetrieveEnabled) {
            // In non-auto mode, preserve only explicitly staged/pinned excerpts
            val pinnedOnly = if (manuallyPrepared.isNotEmpty()) {
                manuallyPrepared
            } else {
                searchEngine.retrieveRankedExcerpts(
                    query = "",
                    maxDocuments = maxDocuments,
                    maxTokenBudget = maxTokenBudget,
                    pinnedPaths = _pinnedPaths.value
                )
            }
            _stageState.update {
                it.copy(
                    autoRetrieveEnabled = false,
                    maxDocuments = maxDocuments,
                    maxTokenBudget = maxTokenBudget,
                    lastQuery = promptQuery,
                    excerpts = pinnedOnly
                )
            }
            return pinnedOnly
        }

        _stageState.update { it.copy(isSearching = true, lastQuery = promptQuery) }
        val retrieved = searchEngine.retrieveRankedExcerpts(
            query = promptQuery,
            maxDocuments = maxDocuments,
            maxTokenBudget = maxTokenBudget,
            pinnedPaths = _pinnedPaths.value
        )
        // Preserve any user-edited/unsaved or manually added excerpts
        val merged = buildList {
            val seen = mutableSetOf<String>()
            manuallyPrepared.filter { it.isDirty || it.id.startsWith("manual:") }.forEach { ex ->
                if (seen.add(ex.id)) add(ex)
            }
            retrieved.forEach { ex ->
                if (seen.add(ex.id)) add(ex)
            }
        }.take(maxDocuments.coerceIn(1, 15))

        _stageState.update {
            it.copy(
                autoRetrieveEnabled = true,
                maxDocuments = maxDocuments,
                maxTokenBudget = maxTokenBudget,
                isSearching = false,
                excerpts = merged
            )
        }
        return merged
    }

    suspend fun searchAvailableSections(query: String) {
        _stageState.update { it.copy(isSearching = true, lastQuery = query) }
        val matches = searchEngine.searchSections(query, limit = 15)
        _stageState.update {
            it.copy(
                isSearching = false,
                searchResults = matches.map { pair -> pair.first }
            )
        }
    }

    suspend fun addFileToStage(relativePath: String) {
        val raw = storage.readFile(relativePath)
        if (raw.isBlank()) return
        val sections = storage.parseMarkdownSections(relativePath, raw)
        val state = _stageState.value
        val budget = state.maxTokenBudget
        var currentTokens = state.selectedTokenCount
        val additions = mutableListOf<RetrievedContextExcerpt>()

        for (sec in sections) {
            val id = "${sec.relativePath}#${sec.heading}"
            if (state.excerpts.any { it.id == id }) continue
            val remaining = (budget - currentTokens).coerceAtLeast(150L)
            val body = LocalContextSearchEngine.fitWithinBudget(sec.body, remaining)
            val tok = TokenEstimator.estimateTextTokens(body)
            currentTokens += tok
            additions.add(
                RetrievedContextExcerpt(
                    id = id,
                    relativePath = sec.relativePath,
                    fileTitle = sec.fileTitle,
                    sectionHeading = sec.heading,
                    content = body,
                    originalContent = body,
                    score = 50.0,
                    isPinned = sec.relativePath in _pinnedPaths.value,
                    isIncluded = true,
                    estimatedTokens = tok
                )
            )
            if (currentTokens >= budget) break
        }
        if (additions.isNotEmpty()) {
            _stageState.update { it.copy(excerpts = it.excerpts + additions) }
        }
    }

    fun addSectionToStage(section: ContextSection) {
        val id = "${section.relativePath}#${section.heading}"
        _stageState.update { state ->
            if (state.excerpts.any { it.id == id }) return@update state
            val excerpt = RetrievedContextExcerpt(
                id = id,
                relativePath = section.relativePath,
                fileTitle = section.fileTitle,
                sectionHeading = section.heading,
                content = section.body,
                originalContent = section.body,
                score = 50.0,
                isPinned = section.relativePath in _pinnedPaths.value,
                isIncluded = true,
                estimatedTokens = section.estimatedTokens
            )
            state.copy(excerpts = state.excerpts + excerpt)
        }
    }

    fun editExcerptContent(excerptId: String, newContent: String) {
        _stageState.update { state ->
            val updated = state.excerpts.map { ex ->
                if (ex.id == excerptId) {
                    ex.copy(
                        content = newContent,
                        estimatedTokens = TokenEstimator.estimateTextTokens(newContent),
                        isDirty = newContent != ex.originalContent
                    )
                } else ex
            }
            state.copy(excerpts = updated)
        }
    }

    suspend fun saveExcerptBackToMarkdown(excerptId: String): Boolean {
        val target = _stageState.value.excerpts.firstOrNull { it.id == excerptId } ?: return false
        val saved = storage.updateSectionInFile(
            relativePath = target.relativePath,
            sectionHeading = target.sectionHeading,
            newSectionBody = target.content
        )
        if (saved) {
            refreshFilesAndIndex()
            _stageState.update { state ->
                state.copy(
                    excerpts = state.excerpts.map { ex ->
                        if (ex.id == excerptId) ex.copy(originalContent = ex.content, isDirty = false)
                        else ex
                    }
                )
            }
        }
        return saved
    }

    fun toggleIncludeExcerpt(excerptId: String) {
        _stageState.update { state ->
            state.copy(
                excerpts = state.excerpts.map { ex ->
                    if (ex.id == excerptId) ex.copy(isIncluded = !ex.isIncluded) else ex
                }
            )
        }
    }

    fun removeExcerpt(excerptId: String) {
        _stageState.update { state ->
            state.copy(excerpts = state.excerpts.filterNot { it.id == excerptId })
        }
    }

    fun clearStagedExcerpts() {
        _stageState.update { it.copy(excerpts = emptyList()) }
    }

    suspend fun togglePinFile(relativePath: String) {
        val next = _pinnedPaths.value.toMutableSet()
        if (relativePath in next) next.remove(relativePath) else next.add(relativePath)
        _pinnedPaths.value = next
        prefs.edit().putStringSet(KEY_PINNED_PATHS, next).apply()
        _files.value = storage.listAllFiles(next)
        _stageState.update { state ->
            state.copy(
                excerpts = state.excerpts.map { ex ->
                    if (ex.relativePath == relativePath) ex.copy(isPinned = relativePath in next) else ex
                }
            )
        }
    }

    fun buildPromptInjectionBlock(): String {
        val state = _stageState.value
        val active = state.includedExcerpts
        if (active.isEmpty()) return ""

        var remaining = state.maxTokenBudget.toLong()
        val chosen = mutableListOf<RetrievedContextExcerpt>()
        for (ex in active) {
            if (remaining <= 0L && chosen.isNotEmpty()) break
            val fitted = LocalContextSearchEngine.fitWithinBudget(ex.content, remaining.coerceAtLeast(100L))
            val tok = TokenEstimator.estimateTextTokens(fitted)
            remaining -= tok
            chosen.add(ex.copy(content = fitted))
        }

        return buildString {
            appendLine("### Local Context Excerpts (User-Inspected)")
            chosen.forEach { ex ->
                appendLine("#### ${ex.relativePath} — ${ex.sectionHeading}")
                appendLine(ex.content.trim())
                appendLine()
            }
        }.trimEnd()
    }

    companion object {
        private const val PREFS_NAME = "agent_studio_local_context_prefs"
        private const val KEY_PINNED_PATHS = "pinned_context_paths"
    }
}
