package com.example.context

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.settings.TokenEstimator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * SQLite FTS5 (with automatic FTS4 fallback on restricted SQLite builds) full-text indexer
 * over `/local_context/` Markdown sections. Markdown files on disk remain the single source of truth.
 */
class LocalContextSearchEngine(
    context: Context,
    private val storage: LocalContextStorage
) {
    private val dbHelper = FtsDbHelper(context.applicationContext)

    val activeEngineName: String
        get() = dbHelper.engineName

    suspend fun rebuildIndex(): Int = withContext(Dispatchers.IO) {
        val files = storage.listAllFiles()
        val sections = mutableListOf<ContextSection>()
        for (entry in files) {
            if (entry.relativePath.equals("INDEX.md", ignoreCase = true)) continue
            val raw = storage.readFile(entry.relativePath)
            sections.addAll(storage.parseMarkdownSections(entry.relativePath, raw))
        }

        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            db.execSQL("DELETE FROM context_fts")
            val stmt = db.compileStatement(
                "INSERT INTO context_fts(rel_path, title, heading, body, line_start, line_end) VALUES (?, ?, ?, ?, ?, ?)"
            )
            for (sec in sections) {
                stmt.clearBindings()
                stmt.bindString(1, sec.relativePath)
                stmt.bindString(2, sec.fileTitle)
                stmt.bindString(3, sec.heading)
                stmt.bindString(4, sec.body)
                stmt.bindLong(5, sec.lineStart.toLong())
                stmt.bindLong(6, sec.lineEnd.toLong())
                stmt.executeInsert()
            }
            stmt.close()
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        sections.size
    }

    suspend fun searchSections(
        query: String,
        limit: Int = 12
    ): List<Pair<ContextSection, Double>> = withContext(Dispatchers.IO) {
        val cleanTerms = tokenizeQuery(query)
        val db = dbHelper.readableDatabase

        // Ensure index is populated if empty
        val countCursor = db.rawQuery("SELECT count(*) FROM context_fts", null)
        val indexedCount = countCursor.use { if (it.moveToFirst()) it.getInt(0) else 0 }
        if (indexedCount == 0) {
            rebuildIndex()
        }

        if (cleanTerms.isEmpty()) {
            val rows = mutableListOf<Pair<ContextSection, Double>>()
            db.rawQuery(
                "SELECT rel_path, title, heading, body, line_start, line_end FROM context_fts LIMIT ?",
                arrayOf(limit.coerceIn(1, 50).toString())
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    rows.add(readCursorRow(cursor) to 1.0)
                }
            }
            return@withContext rows
        }

        val ftsQuery = cleanTerms.joinToString(" OR ") { term -> "\"$term\"*" }
        val scored = mutableListOf<Pair<ContextSection, Double>>()

        val sql = if (dbHelper.isFts5) {
            """
            SELECT rel_path, title, heading, body, line_start, line_end, bm25(context_fts, 1.0, 2.0, 2.5, 1.0) AS rank_score
            FROM context_fts
            WHERE context_fts MATCH ?
            ORDER BY rank_score ASC
            LIMIT ?
            """.trimIndent()
        } else {
            """
            SELECT rel_path, title, heading, body, line_start, line_end, 0.0 AS rank_score
            FROM context_fts
            WHERE context_fts MATCH ?
            LIMIT ?
            """.trimIndent()
        }

        runCatching {
            db.rawQuery(sql, arrayOf(ftsQuery, (limit * 3).coerceIn(10, 60).toString())).use { cursor ->
                while (cursor.moveToNext()) {
                    val sec = readCursorRow(cursor)
                    val bm25Raw = cursor.getDouble(6)
                    val baseScore = if (dbHelper.isFts5) {
                        (10.0 - bm25Raw).coerceAtLeast(0.5)
                    } else {
                        scoreKeywordMatch(sec, cleanTerms)
                    }
                    scored.add(sec to (baseScore + headingBonus(sec, cleanTerms)))
                }
            }
        }

        // Fallback keyword scan if FTS returned nothing (e.g. partial substring matches)
        if (scored.isEmpty()) {
            db.rawQuery(
                "SELECT rel_path, title, heading, body, line_start, line_end FROM context_fts LIMIT 250",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val sec = readCursorRow(cursor)
                    val s = scoreKeywordMatch(sec, cleanTerms)
                    if (s > 0.0) {
                        scored.add(sec to s)
                    }
                }
            }
        }

        scored.sortedByDescending { it.second }.take(limit.coerceIn(1, 30))
    }

    suspend fun retrieveRankedExcerpts(
        query: String,
        maxDocuments: Int,
        maxTokenBudget: Int,
        pinnedPaths: Set<String>
    ): List<RetrievedContextExcerpt> = withContext(Dispatchers.IO) {
        val selected = mutableListOf<RetrievedContextExcerpt>()
        val seenKeys = mutableSetOf<String>()
        var usedTokens = 0L

        // 1. Always include user-pinned context files first (subject to token budget)
        for (rel in pinnedPaths) {
            val raw = storage.readFile(rel)
            if (raw.isBlank()) continue
            val sections = storage.parseMarkdownSections(rel, raw)
            for (sec in sections) {
                if (selected.size >= maxDocuments) break
                val key = "${sec.relativePath}#${sec.heading}"
                if (!seenKeys.add(key)) continue
                val trimmedBody = fitWithinBudget(sec.body, (maxTokenBudget - usedTokens).coerceAtLeast(120L))
                val tok = TokenEstimator.estimateTextTokens(trimmedBody)
                if (usedTokens + tok > maxTokenBudget && selected.isNotEmpty()) break
                usedTokens += tok
                selected.add(
                    RetrievedContextExcerpt(
                        id = key,
                        relativePath = sec.relativePath,
                        fileTitle = sec.fileTitle,
                        sectionHeading = sec.heading,
                        content = trimmedBody,
                        originalContent = trimmedBody,
                        score = 100.0,
                        isPinned = true,
                        isIncluded = true,
                        estimatedTokens = tok
                    )
                )
            }
        }

        // 2. Dynamic FTS retrieval based on current prompt
        if (query.isNotBlank() && selected.size < maxDocuments && usedTokens < maxTokenBudget) {
            val matches = searchSections(query, limit = (maxDocuments * 2).coerceAtLeast(6))
            for ((sec, score) in matches) {
                if (selected.size >= maxDocuments) break
                val key = "${sec.relativePath}#${sec.heading}"
                if (!seenKeys.add(key)) continue
                val remainingBudget = (maxTokenBudget - usedTokens).coerceAtLeast(0L)
                if (remainingBudget < 60L) break
                val fitted = fitWithinBudget(sec.body, remainingBudget)
                val tok = TokenEstimator.estimateTextTokens(fitted)
                if (usedTokens + tok > maxTokenBudget && selected.isNotEmpty()) continue
                usedTokens += tok
                selected.add(
                    RetrievedContextExcerpt(
                        id = key,
                        relativePath = sec.relativePath,
                        fileTitle = sec.fileTitle,
                        sectionHeading = sec.heading,
                        content = fitted,
                        originalContent = fitted,
                        score = score,
                        isPinned = sec.relativePath in pinnedPaths,
                        isIncluded = true,
                        estimatedTokens = tok
                    )
                )
            }
        }

        selected
    }

    private fun readCursorRow(cursor: android.database.Cursor): ContextSection {
        val relPath = cursor.getString(0)
        val title = cursor.getString(1)
        val heading = cursor.getString(2)
        val body = cursor.getString(3)
        val lineStart = cursor.getInt(4)
        val lineEnd = cursor.getInt(5)
        return ContextSection(
            relativePath = relPath,
            fileTitle = title,
            heading = heading,
            body = body,
            lineStart = lineStart,
            lineEnd = lineEnd,
            estimatedTokens = TokenEstimator.estimateTextTokens(body)
        )
    }

    private class FtsDbHelper(context: Context) : SQLiteOpenHelper(
        context,
        DB_NAME,
        null,
        DB_VERSION
    ) {
        var isFts5: Boolean = true
            private set

        val engineName: String
            get() = if (isFts5) "SQLite FTS5" else "SQLite FTS4"

        override fun onCreate(db: SQLiteDatabase) {
            isFts5 = try {
                db.execSQL(
                    """
                    CREATE VIRTUAL TABLE IF NOT EXISTS context_fts USING fts5(
                        rel_path,
                        title,
                        heading,
                        body,
                        line_start UNINDEXED,
                        line_end UNINDEXED,
                        tokenize='unicode61'
                    )
                    """.trimIndent()
                )
                true
            } catch (_: Throwable) {
                db.execSQL(
                    """
                    CREATE VIRTUAL TABLE IF NOT EXISTS context_fts USING fts4(
                        rel_path,
                        title,
                        heading,
                        body,
                        line_start,
                        line_end
                    )
                    """.trimIndent()
                )
                false
            }
        }

        override fun onOpen(db: SQLiteDatabase) {
            super.onOpen(db)
            isFts5 = runCatching {
                db.rawQuery("SELECT bm25(context_fts) FROM context_fts LIMIT 0", null).use { true }
            }.getOrDefault(false)
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            db.execSQL("DROP TABLE IF EXISTS context_fts")
            onCreate(db)
        }

        companion object {
            private const val DB_NAME = "local_context_index.db"
            private const val DB_VERSION = 1
        }
    }

    companion object {
        private val STOP_WORDS = setOf(
            "the", "and", "for", "with", "that", "this", "from", "are", "was", "were",
            "have", "has", "had", "not", "but", "can", "could", "should", "would",
            "about", "into", "what", "when", "where", "which", "how", "why", "please",
            "help", "make", "need", "want", "you", "your", "our", "out"
        )

        internal fun tokenizeQuery(raw: String): List<String> {
            return raw.lowercase()
                .replace(Regex("[^a-z0-9_\\s]"), " ")
                .split(Regex("\\s+"))
                .map { it.trim() }
                .filter { it.length >= 2 && it !in STOP_WORDS }
                .distinct()
                .take(12)
        }

        internal fun scoreKeywordMatch(section: ContextSection, terms: List<String>): Double {
            if (terms.isEmpty()) return 0.0
            val haystackBody = section.body.lowercase()
            val haystackHeading = "${section.fileTitle} ${section.heading} ${section.relativePath}".lowercase()
            var score = 0.0
            for (t in terms) {
                if (haystackHeading.contains(t)) score += 3.0
                if (haystackBody.contains(t)) score += 1.5
            }
            return score
        }

        private fun headingBonus(section: ContextSection, terms: List<String>): Double {
            val h = "${section.titleOrPath()} ${section.heading}".lowercase()
            return terms.count { h.contains(it) } * 1.5
        }

        private fun ContextSection.titleOrPath(): String = "$fileTitle $relativePath"

        internal fun fitWithinBudget(text: String, maxTokens: Long): String {
            if (maxTokens <= 0L) return ""
            val current = TokenEstimator.estimateTextTokens(text)
            if (current <= maxTokens) return text
            val maxChars = (maxTokens * 3.5).toInt().coerceAtLeast(80)
            return if (text.length <= maxChars) text else text.take(maxChars).trimEnd() + "…"
        }
    }
}
