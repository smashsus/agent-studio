package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.CheckSquare
import com.adamglin.phosphoricons.regular.Copy
import com.adamglin.phosphoricons.regular.Square
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalSwissTokens
import com.example.ui.theme.SwissGeometry

internal enum class TableAlignment { LEFT, CENTER, RIGHT }

internal sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class BulletItem(val text: String, val indentLevel: Int = 0) : MarkdownBlock
    data class OrderedItem(val number: Int, val text: String, val indentLevel: Int = 0) : MarkdownBlock
    data class TaskItem(val checked: Boolean, val text: String, val indentLevel: Int = 0) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data class Table(
        val headers: List<String>,
        val alignments: List<TableAlignment>,
        val rows: List<List<String>>
    ) : MarkdownBlock
    data object HorizontalRule : MarkdownBlock
}

@Composable
fun MarkdownMessageContent(
    markdown: String,
    onCopyCode: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSwissTokens.current
    val haptics = LocalHapticFeedback.current
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }

    SelectionContainer {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            blocks.forEachIndexed { index, block ->
                when (block) {
                    is MarkdownBlock.Heading -> {
                        MarkdownHeadingBlock(
                            block = block,
                            hasPrecedingBlock = index > 0
                        )
                    }

                    is MarkdownBlock.Paragraph -> {
                        Text(
                            text = formatInlineMarkdown(
                                text = block.text,
                                accentColor = tokens.primaryAccent,
                                codeBg = tokens.surface2,
                                strikethroughColor = tokens.mutedText
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = tokens.primaryText
                        )
                    }

                    is MarkdownBlock.BulletItem -> {
                        val indentStart = (4 + block.indentLevel * 16).dp
                        val bulletChar = when (block.indentLevel) {
                            0 -> "•"
                            1 -> "◦"
                            else -> "▪"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = indentStart),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = bulletChar,
                                style = MaterialTheme.typography.bodyLarge,
                                color = tokens.primaryAccent
                            )
                            Text(
                                text = formatInlineMarkdown(
                                    text = block.text,
                                    accentColor = tokens.primaryAccent,
                                    codeBg = tokens.surface2,
                                    strikethroughColor = tokens.mutedText
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = tokens.primaryText,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is MarkdownBlock.OrderedItem -> {
                        val indentStart = (4 + block.indentLevel * 16).dp
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = indentStart),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${block.number}.",
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = tokens.primaryAccent
                            )
                            Text(
                                text = formatInlineMarkdown(
                                    text = block.text,
                                    accentColor = tokens.primaryAccent,
                                    codeBg = tokens.surface2,
                                    strikethroughColor = tokens.mutedText
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = tokens.primaryText,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is MarkdownBlock.TaskItem -> {
                        val indentStart = (4 + block.indentLevel * 16).dp
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = indentStart),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (block.checked) {
                                    PhosphorIcons.Regular.CheckSquare
                                } else {
                                    PhosphorIcons.Regular.Square
                                },
                                contentDescription = if (block.checked) "Completed task" else "Incomplete task",
                                tint = if (block.checked) tokens.success else tokens.mutedText,
                                modifier = Modifier
                                    .padding(top = 3.dp)
                                    .size(17.dp)
                            )
                            Text(
                                text = formatInlineMarkdown(
                                    text = block.text,
                                    accentColor = tokens.primaryAccent,
                                    codeBg = tokens.surface2,
                                    strikethroughColor = tokens.mutedText
                                ),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    textDecoration = if (block.checked) TextDecoration.LineThrough else null
                                ),
                                color = if (block.checked) tokens.mutedText else tokens.primaryText,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is MarkdownBlock.Quote -> {
                        Surface(
                            color = tokens.surface2.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(SwissGeometry.radiusSmall),
                            border = BorderStroke(0.5.dp, tokens.border.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .drawBehind {
                                        drawRect(
                                            color = tokens.primaryAccent.copy(alpha = 0.78f),
                                            topLeft = Offset.Zero,
                                            size = Size(3.5.dp.toPx(), size.height)
                                        )
                                    }
                                    .padding(start = 13.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)
                            ) {
                                Text(
                                    text = formatInlineMarkdown(
                                        text = block.text,
                                        accentColor = tokens.primaryAccent,
                                        codeBg = tokens.surface1,
                                        strikethroughColor = tokens.mutedText
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.secondaryText
                                )
                            }
                        }
                    }

                    is MarkdownBlock.CodeBlock -> {
                        Surface(
                            color = tokens.surface1,
                            shape = RoundedCornerShape(SwissGeometry.radiusStandard),
                            border = BorderStroke(0.75.dp, tokens.border.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(tokens.surface2.copy(alpha = 0.45f))
                                        .padding(horizontal = 12.dp, vertical = 5.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = block.language.ifBlank { "code" },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = tokens.secondaryText
                                    )
                                    IconButton(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onCopyCode(block.code)
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = PhosphorIcons.Regular.Copy,
                                            contentDescription = "Copy code",
                                            tint = tokens.secondaryText,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                SwissDivider()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        text = block.code,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            lineHeight = 19.sp
                                        ),
                                        color = tokens.primaryText
                                    )
                                }
                            }
                        }
                    }

                    is MarkdownBlock.Table -> {
                        MarkdownTableCard(table = block)
                    }

                    MarkdownBlock.HorizontalRule -> {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 6.dp),
                            thickness = 0.75.dp,
                            color = tokens.border.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownHeadingBlock(
    block: MarkdownBlock.Heading,
    hasPrecedingBlock: Boolean
) {
    val tokens = LocalSwissTokens.current
    val topGap = when {
        !hasPrecedingBlock -> 0.dp
        block.level == 1 -> 14.dp
        block.level == 2 -> 10.dp
        block.level == 3 -> 6.dp
        else -> 4.dp
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topGap, bottom = if (block.level <= 2) 3.dp else 1.dp)
    ) {
        when (block.level) {
            1 -> {
                Text(
                    text = formatInlineMarkdown(
                        text = block.text,
                        accentColor = tokens.primaryAccent,
                        codeBg = tokens.surface2,
                        strikethroughColor = tokens.mutedText
                    ),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = tokens.primaryText
                )
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(
                    thickness = 1.dp,
                    color = tokens.border.copy(alpha = 0.85f)
                )
            }

            2 -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(18.dp)
                            .clip(CircleShape)
                            .background(tokens.primaryAccent)
                    )
                    Text(
                        text = formatInlineMarkdown(
                            text = block.text,
                            accentColor = tokens.primaryAccent,
                            codeBg = tokens.surface2,
                            strikethroughColor = tokens.mutedText
                        ),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = tokens.primaryText,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(5.dp))
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = tokens.border.copy(alpha = 0.55f)
                )
            }

            3 -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(tokens.primaryAccent.copy(alpha = 0.8f))
                    )
                    Text(
                        text = formatInlineMarkdown(
                            text = block.text,
                            accentColor = tokens.primaryAccent,
                            codeBg = tokens.surface2,
                            strikethroughColor = tokens.mutedText
                        ),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.primaryText
                    )
                }
            }

            else -> {
                Text(
                    text = formatInlineMarkdown(
                        text = block.text,
                        accentColor = tokens.primaryAccent,
                        codeBg = tokens.surface2,
                        strikethroughColor = tokens.mutedText
                    ),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.secondaryText
                )
            }
        }
    }
}

private class TableGridMetrics {
    var colWidths: IntArray = IntArray(0)
    var rowHeights: IntArray = IntArray(0)
}

@Composable
private fun MarkdownTableCard(table: MarkdownBlock.Table) {
    val tokens = LocalSwissTokens.current
    val density = LocalDensity.current
    val columnCount = table.headers.size.coerceAtLeast(1)
    val totalRows = 1 + table.rows.size
    val minColPx = with(density) { 74.dp.roundToPx() }
    val maxColPx = with(density) { 250.dp.roundToPx() }
    val borderStrokePx = with(density) { 0.75.dp.toPx() }
    val headerBg = tokens.surface2
    val zebraBg = tokens.surface2.copy(alpha = 0.38f)
    val gridColor = tokens.border.copy(alpha = 0.65f)

    Surface(
        color = tokens.surface1,
        shape = RoundedCornerShape(SwissGeometry.radiusStandard),
        border = BorderStroke(0.75.dp, tokens.border.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("markdown_table")
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val minTableWidthPx = constraints.maxWidth
            val metrics = remember(table, minTableWidthPx) { TableGridMetrics() }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                Layout(
                    modifier = Modifier.drawBehind {
                        val cols = metrics.colWidths
                        val rows = metrics.rowHeights
                        if (cols.isEmpty() || rows.isEmpty()) return@drawBehind

                        var y = 0f
                        for (r in rows.indices) {
                            val rowH = rows[r].toFloat()
                            if (r == 0) {
                                drawRect(
                                    color = headerBg,
                                    topLeft = Offset(0f, y),
                                    size = Size(size.width, rowH)
                                )
                            } else if (r % 2 == 0) {
                                drawRect(
                                    color = zebraBg,
                                    topLeft = Offset(0f, y),
                                    size = Size(size.width, rowH)
                                )
                            }
                            if (r > 0) {
                                drawLine(
                                    color = gridColor,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = if (r == 1) borderStrokePx * 1.35f else borderStrokePx
                                )
                            }
                            y += rowH
                        }

                        var x = 0f
                        for (c in 0 until cols.lastIndex) {
                            x += cols[c].toFloat()
                            drawLine(
                                color = gridColor.copy(alpha = 0.45f),
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = borderStrokePx
                            )
                        }
                    },
                    content = {
                        // Header row cells
                        table.headers.forEachIndexed { colIndex, headerText ->
                            val alignment = table.alignments.getOrElse(colIndex) { TableAlignment.LEFT }
                            MarkdownTableCell(
                                text = headerText,
                                alignment = alignment,
                                isHeader = true
                            )
                        }
                        // Body rows
                        table.rows.forEach { row ->
                            for (colIndex in 0 until columnCount) {
                                val cellText = row.getOrElse(colIndex) { "" }
                                val alignment = table.alignments.getOrElse(colIndex) { TableAlignment.LEFT }
                                MarkdownTableCell(
                                    text = cellText,
                                    alignment = alignment,
                                    isHeader = false
                                )
                            }
                        }
                    }
                ) { measurables, _ ->
                    val colWidths = IntArray(columnCount) { minColPx }
                    for (c in 0 until columnCount) {
                        var widest = minColPx
                        for (r in 0 until totalRows) {
                            val idx = r * columnCount + c
                            if (idx < measurables.size) {
                                val intrinsic = measurables[idx].maxIntrinsicWidth(Constraints.Infinity)
                                if (intrinsic > widest) widest = intrinsic
                            }
                        }
                        colWidths[c] = widest.coerceIn(minColPx, maxColPx)
                    }

                    val currentSum = colWidths.sum()
                    if (minTableWidthPx in 1..Int.MAX_VALUE && currentSum < minTableWidthPx) {
                        val extra = minTableWidthPx - currentSum
                        val perCol = extra / columnCount
                        var rem = extra % columnCount
                        for (c in 0 until columnCount) {
                            colWidths[c] += perCol + if (rem > 0) {
                                rem--
                                1
                            } else 0
                        }
                    }

                    val placeables = measurables.mapIndexed { idx, measurable ->
                        val c = idx % columnCount
                        measurable.measure(
                            Constraints(
                                minWidth = colWidths[c],
                                maxWidth = colWidths[c]
                            )
                        )
                    }

                    val rowHeights = IntArray(totalRows)
                    for (r in 0 until totalRows) {
                        var tallest = 0
                        for (c in 0 until columnCount) {
                            val idx = r * columnCount + c
                            if (idx < placeables.size) {
                                tallest = maxOf(tallest, placeables[idx].height)
                            }
                        }
                        rowHeights[r] = tallest
                    }

                    metrics.colWidths = colWidths
                    metrics.rowHeights = rowHeights

                    val totalWidth = colWidths.sum()
                    val totalHeight = rowHeights.sum()

                    layout(totalWidth, totalHeight) {
                        var y = 0
                        for (r in 0 until totalRows) {
                            var x = 0
                            for (c in 0 until columnCount) {
                                val idx = r * columnCount + c
                                if (idx < placeables.size) {
                                    placeables[idx].placeRelative(x, y)
                                }
                                x += colWidths[c]
                            }
                            y += rowHeights[r]
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownTableCell(
    text: String,
    alignment: TableAlignment,
    isHeader: Boolean
) {
    val tokens = LocalSwissTokens.current
    val boxAlignment = when (alignment) {
        TableAlignment.LEFT -> Alignment.CenterStart
        TableAlignment.CENTER -> Alignment.Center
        TableAlignment.RIGHT -> Alignment.CenterEnd
    }
    val textAlign = when (alignment) {
        TableAlignment.LEFT -> TextAlign.Start
        TableAlignment.CENTER -> TextAlign.Center
        TableAlignment.RIGHT -> TextAlign.End
    }

    Box(
        contentAlignment = boxAlignment,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Text(
            text = formatInlineMarkdown(
                text = text,
                accentColor = tokens.primaryAccent,
                codeBg = if (isHeader) tokens.surface1 else tokens.surface2,
                strikethroughColor = tokens.mutedText
            ),
            style = if (isHeader) {
                MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
            } else {
                MaterialTheme.typography.bodyMedium
            },
            color = tokens.primaryText,
            textAlign = textAlign,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private val orderedItemRegex = Regex("""^(\d{1,3})\.\s+(.*)$""")
private val taskItemRegex = Regex("""^[-*+]\s+\[([ xX])]\s+(.*)$""")
private val bulletItemRegex = Regex("""^[-*+]\s+(.*)$""")
private val horizontalRuleRegex = Regex("""^([-*_])(?:\s*\1){2,}\s*$""")
private val setextH1Regex = Regex("""^=+\s*$""")
private val setextH2Regex = Regex("""^-+\s*$""")
private val tableSeparatorCellRegex = Regex("""^:?-{1,}:?$""")

internal fun parseMarkdownBlocks(input: String): List<MarkdownBlock> {
    val lines = input.replace("\r\n", "\n").lines()
    val blocks = mutableListOf<MarkdownBlock>()
    val paragraphBuf = mutableListOf<String>()
    var inCode = false
    var codeLang = ""
    val codeBuf = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraphBuf.isNotEmpty()) {
            blocks.add(MarkdownBlock.Paragraph(paragraphBuf.joinToString("\n")))
            paragraphBuf.clear()
        }
    }

    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
            val fencePrefix = if (trimmed.startsWith("~~~")) "~~~" else "```"
            if (!inCode) {
                flushParagraph()
                inCode = true
                codeLang = trimmed.removePrefix(fencePrefix).trim()
                codeBuf.clear()
            } else {
                inCode = false
                blocks.add(MarkdownBlock.CodeBlock(codeLang, codeBuf.joinToString("\n")))
                codeLang = ""
                codeBuf.clear()
            }
            i++
            continue
        }

        if (inCode) {
            codeBuf.add(line)
            i++
            continue
        }

        // Setext heading detection when single line is buffered
        if (paragraphBuf.size == 1 &&
            (setextH1Regex.matches(trimmed) || (setextH2Regex.matches(trimmed) && trimmed.length >= 2))
        ) {
            val headingText = paragraphBuf.removeAt(0).trim()
            val level = if (trimmed.startsWith("=")) 1 else 2
            if (headingText.isNotEmpty()) {
                blocks.add(MarkdownBlock.Heading(level, headingText))
                i++
                continue
            }
        }

        // GFM Table detection: current line has pipes + next line is a valid separator row
        if (i + 1 < lines.size && containsUnescapedPipe(line)) {
            val alignments = parseTableSeparatorRow(lines[i + 1])
            if (alignments != null) {
                flushParagraph()
                val rawHeaders = splitTableRow(line)
                val rows = mutableListOf<List<String>>()
                var j = i + 2
                while (j < lines.size) {
                    val rowLine = lines[j]
                    val rowTrimmed = rowLine.trim()
                    if (rowTrimmed.isEmpty() ||
                        rowTrimmed.startsWith("```") ||
                        rowTrimmed.startsWith("~~~") ||
                        parseHeadingLine(rowTrimmed) != null ||
                        horizontalRuleRegex.matches(rowTrimmed) ||
                        !containsUnescapedPipe(rowLine)
                    ) {
                        break
                    }
                    rows.add(splitTableRow(rowLine))
                    j++
                }
                val colCount = maxOf(
                    rawHeaders.size,
                    alignments.size,
                    rows.maxOfOrNull { it.size } ?: 0
                ).coerceAtLeast(1)

                val normalizedHeaders = List(colCount) { idx -> rawHeaders.getOrElse(idx) { "" } }
                val normalizedAlignments = List(colCount) { idx ->
                    alignments.getOrElse(idx) { TableAlignment.LEFT }
                }
                val normalizedRows = rows.map { row ->
                    List(colCount) { idx -> row.getOrElse(idx) { "" } }
                }
                blocks.add(
                    MarkdownBlock.Table(
                        headers = normalizedHeaders,
                        alignments = normalizedAlignments,
                        rows = normalizedRows
                    )
                )
                i = j
                continue
            }
        }

        // Multi-line blockquote grouping
        if (trimmed.startsWith(">")) {
            flushParagraph()
            val quoteLines = mutableListOf<String>()
            var j = i
            while (j < lines.size) {
                val qTrimmed = lines[j].trim()
                if (!qTrimmed.startsWith(">")) break
                val stripped = qTrimmed.removePrefix(">").let {
                    if (it.startsWith(" ")) it.substring(1) else it
                }
                quoteLines.add(stripped)
                j++
            }
            val quoteText = quoteLines.joinToString("\n").trim()
            if (quoteText.isNotEmpty()) {
                blocks.add(MarkdownBlock.Quote(quoteText))
            }
            i = j
            continue
        }

        val heading = parseHeadingLine(trimmed)
        if (heading != null) {
            flushParagraph()
            blocks.add(heading)
            i++
            continue
        }

        if (trimmed.isEmpty()) {
            flushParagraph()
            i++
            continue
        }

        if (horizontalRuleRegex.matches(trimmed)) {
            flushParagraph()
            blocks.add(MarkdownBlock.HorizontalRule)
            i++
            continue
        }

        val indentSpaces = line.takeWhile { it == ' ' || it == '\t' }
            .sumOf { if (it == '\t') 2 else 1 }
        val indentLevel = (indentSpaces / 2).coerceIn(0, 3)

        val taskMatch = taskItemRegex.matchEntire(trimmed)
        if (taskMatch != null) {
            flushParagraph()
            val checked = taskMatch.groupValues[1].equals("x", ignoreCase = true)
            blocks.add(
                MarkdownBlock.TaskItem(
                    checked = checked,
                    text = taskMatch.groupValues[2].trim(),
                    indentLevel = indentLevel
                )
            )
            i++
            continue
        }

        val bulletMatch = bulletItemRegex.matchEntire(trimmed)
        if (bulletMatch != null) {
            flushParagraph()
            blocks.add(
                MarkdownBlock.BulletItem(
                    text = bulletMatch.groupValues[1].trim(),
                    indentLevel = indentLevel
                )
            )
            i++
            continue
        }

        val orderedMatch = orderedItemRegex.matchEntire(trimmed)
        if (orderedMatch != null) {
            flushParagraph()
            val num = orderedMatch.groupValues[1].toIntOrNull() ?: 1
            blocks.add(
                MarkdownBlock.OrderedItem(
                    number = num,
                    text = orderedMatch.groupValues[2].trim(),
                    indentLevel = indentLevel
                )
            )
            i++
            continue
        }

        paragraphBuf.add(line)
        i++
    }

    if (inCode && codeBuf.isNotEmpty()) {
        blocks.add(MarkdownBlock.CodeBlock(codeLang, codeBuf.joinToString("\n")))
    }
    flushParagraph()
    return blocks
}

private fun parseHeadingLine(trimmed: String): MarkdownBlock.Heading? {
    var hashes = 0
    while (hashes < trimmed.length && hashes < 6 && trimmed[hashes] == '#') {
        hashes++
    }
    if (hashes == 0 || hashes >= trimmed.length || trimmed[hashes] != ' ') {
        return null
    }
    val rawTitle = trimmed.substring(hashes + 1).trim()
    val cleanTitle = rawTitle.trimEnd('#').trimEnd().ifEmpty { rawTitle }
    if (cleanTitle.isBlank()) return null
    return MarkdownBlock.Heading(level = hashes.coerceAtMost(4), text = cleanTitle)
}

private fun containsUnescapedPipe(line: String): Boolean {
    var inCode = false
    var i = 0
    while (i < line.length) {
        val ch = line[i]
        if (ch == '\\' && i + 1 < line.length) {
            i += 2
            continue
        }
        if (ch == '`') {
            inCode = !inCode
        } else if (ch == '|' && !inCode) {
            return true
        }
        i++
    }
    return false
}

internal fun splitTableRow(line: String): List<String> {
    var s = line.trim()
    if (s.startsWith("|")) s = s.substring(1)
    if (s.endsWith("|") && !(s.length >= 2 && s[s.length - 2] == '\\')) {
        s = s.substring(0, s.length - 1)
    }

    val cells = mutableListOf<String>()
    val current = StringBuilder()
    var inCode = false
    var i = 0
    while (i < s.length) {
        val ch = s[i]
        if (ch == '\\' && i + 1 < s.length) {
            val next = s[i + 1]
            if (next == '|') {
                current.append('|')
                i += 2
                continue
            }
        }
        if (ch == '`') {
            inCode = !inCode
            current.append(ch)
        } else if (ch == '|' && !inCode) {
            cells.add(current.toString().trim())
            current.clear()
        } else {
            current.append(ch)
        }
        i++
    }
    cells.add(current.toString().trim())
    return cells
}

internal fun parseTableSeparatorRow(line: String): List<TableAlignment>? {
    val trimmed = line.trim()
    if (trimmed.isEmpty() || !trimmed.contains('-')) return null
    val hasOuterOrInnerPipe = trimmed.contains('|')
    if (!hasOuterOrInnerPipe) return null

    val cells = splitTableRow(trimmed)
    if (cells.isEmpty()) return null
    if (cells.size == 1 && !trimmed.startsWith("|") && !trimmed.endsWith("|")) return null

    val alignments = mutableListOf<TableAlignment>()
    var hasMultiDashCell = false
    for (cell in cells) {
        val token = cell.trim()
        if (!tableSeparatorCellRegex.matches(token)) return null
        if (token.count { it == '-' } >= 2 || cells.size >= 2) {
            if (token.count { it == '-' } >= 2) hasMultiDashCell = true
        }
        val align = when {
            token.startsWith(":") && token.endsWith(":") -> TableAlignment.CENTER
            token.endsWith(":") -> TableAlignment.RIGHT
            else -> TableAlignment.LEFT
        }
        alignments.add(align)
    }
    if (!hasMultiDashCell && !trimmed.startsWith("|")) return null
    return alignments
}

internal fun formatInlineMarkdown(
    text: String,
    accentColor: Color,
    codeBg: Color,
    strikethroughColor: Color
): AnnotatedString {
    return buildAnnotatedString {
        appendInlineFormatted(
            text = text,
            accentColor = accentColor,
            codeBg = codeBg,
            strikethroughColor = strikethroughColor
        )
    }
}

private fun AnnotatedString.Builder.appendInlineFormatted(
    text: String,
    accentColor: Color,
    codeBg: Color,
    strikethroughColor: Color
) {
    var i = 0
    while (i < text.length) {
        // Escaped markdown characters
        if (text[i] == '\\' && i + 1 < text.length && text[i + 1] in "\\`*_{}[]()#+-.!|~") {
            append(text[i + 1])
            i += 2
            continue
        }

        // Inline code: `code`
        if (text[i] == '`') {
            val end = text.indexOf('`', i + 1)
            if (end > i + 1) {
                pushStyle(
                    SpanStyle(
                        fontFamily = JetBrainsMonoFamily,
                        background = codeBg,
                        color = accentColor
                    )
                )
                append(" ${text.substring(i + 1, end)} ")
                pop()
                i = end + 1
                continue
            }
        }

        // Markdown link: [label](url)
        if (text[i] == '[') {
            val closeBracket = findClosingBracket(text, i + 1)
            if (closeBracket > i + 1 && closeBracket + 1 < text.length && text[closeBracket + 1] == '(') {
                val closeParen = text.indexOf(')', closeBracket + 2)
                if (closeParen > closeBracket + 2) {
                    val label = text.substring(i + 1, closeBracket)
                    val url = text.substring(closeBracket + 2, closeParen).trim()
                    if (isSafeExternalUrl(url)) {
                        withLink(
                            LinkAnnotation.Url(
                                url = url,
                                styles = TextLinkStyles(
                                    style = SpanStyle(
                                        color = accentColor,
                                        textDecoration = TextDecoration.Underline,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                            )
                        ) {
                            appendInlineFormatted(label, accentColor, codeBg, strikethroughColor)
                        }
                        i = closeParen + 1
                        continue
                    }
                }
            }
        }

        // Bold + Italic: ***text*** or ___text___
        if (text.startsWith("***", i) || text.startsWith("___", i)) {
            val marker = text.substring(i, i + 3)
            val end = text.indexOf(marker, i + 3)
            if (end > i + 3) {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic))
                appendInlineFormatted(text.substring(i + 3, end), accentColor, codeBg, strikethroughColor)
                pop()
                i = end + 3
                continue
            }
        }

        // Bold: **text** or __text__ (avoid splitting snake_case__)
        if (text.startsWith("**", i)) {
            val end = text.indexOf("**", i + 2)
            if (end > i + 2) {
                pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
                appendInlineFormatted(text.substring(i + 2, end), accentColor, codeBg, strikethroughColor)
                pop()
                i = end + 2
                continue
            }
        }
        if (text.startsWith("__", i) && (i == 0 || !text[i - 1].isLetterOrDigit())) {
            val end = findWordBoundaryClosingDelimiter(text, "__", i + 2)
            if (end > i + 2) {
                pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
                appendInlineFormatted(text.substring(i + 2, end), accentColor, codeBg, strikethroughColor)
                pop()
                i = end + 2
                continue
            }
        }

        // Strikethrough: ~~text~~
        if (text.startsWith("~~", i)) {
            val end = text.indexOf("~~", i + 2)
            if (end > i + 2) {
                pushStyle(SpanStyle(color = strikethroughColor, textDecoration = TextDecoration.LineThrough))
                appendInlineFormatted(text.substring(i + 2, end), accentColor, codeBg, strikethroughColor)
                pop()
                i = end + 2
                continue
            }
        }

        // Italic: *text* or _text_ (without breaking snake_case_identifiers)
        if (text[i] == '*' && i + 1 < text.length && text[i + 1] != ' ') {
            val end = text.indexOf('*', i + 1)
            if (end > i + 1 && text[end - 1] != ' ') {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                appendInlineFormatted(text.substring(i + 1, end), accentColor, codeBg, strikethroughColor)
                pop()
                i = end + 1
                continue
            }
        }
        if (text[i] == '_' &&
            i + 1 < text.length &&
            text[i + 1] != ' ' &&
            (i == 0 || !text[i - 1].isLetterOrDigit())
        ) {
            val end = findWordBoundaryClosingDelimiter(text, "_", i + 1)
            if (end > i + 1 && text[end - 1] != ' ') {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                appendInlineFormatted(text.substring(i + 1, end), accentColor, codeBg, strikethroughColor)
                pop()
                i = end + 1
                continue
            }
        }

        append(text[i])
        i++
    }
}

private fun findClosingBracket(text: String, start: Int): Int {
    var i = start
    while (i < text.length) {
        if (text[i] == '\\' && i + 1 < text.length) {
            i += 2
            continue
        }
        if (text[i] == ']') return i
        if (text[i] == '\n') return -1
        i++
    }
    return -1
}

private fun findWordBoundaryClosingDelimiter(text: String, delimiter: String, start: Int): Int {
    var idx = text.indexOf(delimiter, start)
    while (idx >= 0) {
        val after = idx + delimiter.length
        if (after >= text.length || !text[after].isLetterOrDigit()) {
            return idx
        }
        idx = text.indexOf(delimiter, idx + 1)
    }
    return -1
}

private fun isSafeExternalUrl(url: String): Boolean {
    val lower = url.lowercase()
    return lower.startsWith("https://") || lower.startsWith("http://") || lower.startsWith("mailto:")
}
