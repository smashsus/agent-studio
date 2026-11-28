package com.example.memory

import com.example.agent.AgentController
import com.example.database.AppDatabase
import com.example.database.MessageEntity

data class ContextMateChatEntry(
    val conversationId: Long,
    val title: String,
    val modelId: String,
    val updatedAt: Long,
    val turnCount: Int,
    val digestText: String
)

data class ContextMateBundle(
    val modelId: String,
    val requestedChatLimit: Int,
    val matchedChats: List<ContextMateChatEntry>,
    val formattedContextBlock: String
)

/**
 * Context Mate: Cross-conversation same-model memory companion.
 * Automatically gathers and summarizes context from at least the last 10 conversations
 * that ran on the same active modelId so new threads inherit continuity without
 * repeating boilerplate system instructions.
 */
class ContextMateManager(private val db: AppDatabase) {
    private val conversationDao = db.conversationDao()
    private val messageDao = db.messageDao()

    suspend fun buildContextForModel(
        currentConversationId: Long,
        modelId: String,
        minChatCount: Int = DEFAULT_MIN_CHAT_COUNT
    ): ContextMateBundle {
        val cleanModel = modelId.trim()
        val effectiveLimit = minChatCount.coerceIn(DEFAULT_MIN_CHAT_COUNT, MAX_CHAT_COUNT)
        if (cleanModel.isEmpty()) {
            return ContextMateBundle(
                modelId = "",
                requestedChatLimit = effectiveLimit,
                matchedChats = emptyList(),
                formattedContextBlock = ""
            )
        }

        val normalized = cleanModel.lowercase()
        val matchedConversations = conversationDao.findRecentConversationsForModel(
            excludeConversationId = currentConversationId,
            normalizedModelId = normalized,
            modelPrefixPattern = "$normalized %",
            limit = effectiveLimit
        )

        if (matchedConversations.isEmpty()) {
            return ContextMateBundle(
                modelId = cleanModel,
                requestedChatLimit = effectiveLimit,
                matchedChats = emptyList(),
                formattedContextBlock = ""
            )
        }

        // Allocate balanced per-chat budget so all >=10 chats stay within prompt bounds cleanly
        val maxTotalChars = 6400
        val perChatBudget = (maxTotalChars / matchedConversations.size.coerceAtLeast(1)).coerceIn(220, 620)
        val entries = mutableListOf<ContextMateChatEntry>()

        for (conv in matchedConversations) {
            val rawMessages = messageDao.getMessagesOnce(conv.id)
            val cleanTurns = AgentController.stripReasoningTracesAndDeduplicate(rawMessages)
            if (cleanTurns.isEmpty()) continue

            val digest = formatConversationDigest(cleanTurns, perChatBudget)
            if (digest.isBlank()) continue

            entries += ContextMateChatEntry(
                conversationId = conv.id,
                title = conv.title.ifBlank { "Untitled Chat" },
                modelId = conv.lastModelId?.takeIf { it.isNotBlank() } ?: cleanModel,
                updatedAt = conv.updatedAt,
                turnCount = cleanTurns.size,
                digestText = digest
            )
        }

        val formatted = if (entries.isEmpty()) {
            ""
        } else {
            buildString {
                appendLine("## Context Mate — Last ${entries.size} Same-Model Chats ($cleanModel)")
                appendLine("Prior conversation context from the same model across recent threads. Reference when helpful; do not repeat verbatim:")
                entries.forEachIndexed { idx, entry ->
                    appendLine("${idx + 1}. [${entry.title}] (${entry.turnCount} msgs)")
                    appendLine(entry.digestText)
                }
            }.trimEnd().take(maxTotalChars + 300)
        }

        return ContextMateBundle(
            modelId = cleanModel,
            requestedChatLimit = effectiveLimit,
            matchedChats = entries,
            formattedContextBlock = formatted
        )
    }

    private fun formatConversationDigest(
        cleanTurns: List<com.example.model.ModelMessage>,
        budgetChars: Int
    ): String {
        // Keep the opening user intent + most recent exchange turns
        val selected = if (cleanTurns.size <= 4) {
            cleanTurns
        } else {
            (listOf(cleanTurns.first()) + cleanTurns.takeLast(3)).distinct()
        }
        val sb = StringBuilder()
        for (turn in selected) {
            val prefix = if (turn.role == "user") "   User: " else "   Model: "
            val compact = turn.content.replace(Regex("\\s+"), " ").trim()
            val maxPiece = (budgetChars / selected.size.coerceAtLeast(1)).coerceAtLeast(70)
            val clipped = if (compact.length > maxPiece) compact.take(maxPiece - 1) + "…" else compact
            val line = "$prefix$clipped"
            if (sb.length + line.length + 1 > budgetChars && sb.isNotEmpty()) break
            sb.appendLine(line)
        }
        return sb.toString().trimEnd()
    }

    companion object {
        const val DEFAULT_MIN_CHAT_COUNT = 10
        const val MAX_CHAT_COUNT = 25
    }
}
