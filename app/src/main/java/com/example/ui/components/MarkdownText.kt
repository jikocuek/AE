package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAetherColors

private sealed interface MarkdownBlock {
    data class Paragraph(val text: String) : MarkdownBlock
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class ListItem(val marker: String, val depth: Int, val text: String) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
    data class Table(val rows: List<List<String>>) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data object Divider : MarkdownBlock
}

@Composable
fun MarkdownText(markdown: String, modifier: Modifier = Modifier) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val chip = MaterialTheme.colorScheme.surfaceVariant
    val line = LocalAetherColors.current.hairline
    val body = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp)
    fun inline(t: String) = buildInlineAnnotatedString(t, ink, chip)

    Column(modifier = modifier.fillMaxWidth()) {
        blocks.forEachIndexed { index, block ->
            val previous = blocks.getOrNull(index - 1)
            val gap = when {
                previous == null -> 0.dp
                block is MarkdownBlock.ListItem && previous is MarkdownBlock.ListItem -> 6.dp
                block is MarkdownBlock.Heading -> 20.dp
                else -> 12.dp
            }
            if (gap > 0.dp) Spacer(modifier = Modifier.height(gap))

            when (block) {
                is MarkdownBlock.Heading -> Text(
                    text = inline(block.text),
                    style = if (block.level == 1) MaterialTheme.typography.titleLarge
                    else MaterialTheme.typography.titleMedium,
                    color = ink
                )
                is MarkdownBlock.Paragraph -> Text(inline(block.text), style = body, color = ink)
                is MarkdownBlock.ListItem -> Row(
                    modifier = Modifier.padding(start = (block.depth * 18).dp)
                ) {
                    Text(block.marker, style = body, color = muted, modifier = Modifier.widthIn(min = 24.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(inline(block.text), style = body, color = ink, modifier = Modifier.weight(1f))
                }
                is MarkdownBlock.Quote -> Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = chip,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(inline(block.text), style = body, color = muted, modifier = Modifier.padding(12.dp))
                }
                is MarkdownBlock.Table -> TableCard(block.rows, line) { inline(it) }
                is MarkdownBlock.CodeBlock -> CodeSnippetCard(block.language, block.code)
                MarkdownBlock.Divider -> HorizontalDivider(color = line)
            }
        }
    }
}

@Composable
private fun TableCard(rows: List<List<String>>, line: Color, inline: (String) -> AnnotatedString) {
    val columns = rows.maxOf { it.size }
    val wide = columns > 3
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, line),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = if (wide) Modifier.horizontalScroll(rememberScrollState()) else Modifier) {
            rows.forEachIndexed { r, row ->
                if (r > 0) HorizontalDivider(
                    color = line,
                    modifier = if (wide) Modifier.width((columns * 140).dp) else Modifier
                )
                Row {
                    repeat(columns) { c ->
                        Text(
                            text = inline(row.getOrElse(c) { "" }),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (r == 0) FontWeight.SemiBold else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = (if (wide) Modifier.width(140.dp) else Modifier.weight(1f))
                                .padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeSnippetCard(language: String, code: String) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val aetherColors = LocalAetherColors.current

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = aetherColors.codeBackground,
        border = BorderStroke(1.dp, aetherColors.hairline.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = language.ifBlank { "code" }.lowercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(code))
                        copied = true
                    },
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("copy_code_button")
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                        contentDescription = "Salin kode",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = code,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
            )
        }
    }
}

private val HEADING = Regex("^(#{1,6})\\s+(.*)$")
private val BULLET = Regex("^[-*+•]\\s+(.*)$")
private val NUMBERED = Regex("^(\\d{1,3}[.)])\\s+(.*)$")
private val RULE = Regex("^(-{3,}|\\*{3,}|_{3,})$")
private val TABLE_SEPARATOR = Regex("^[|:\\-\\s]+$")

private fun parseMarkdownBlocks(input: String): List<MarkdownBlock> {
    val blocks = mutableListOf<MarkdownBlock>()
    val paragraph = mutableListOf<String>()
    val lines = input.lines()

    fun flush() {
        if (paragraph.isNotEmpty()) {
            blocks.add(MarkdownBlock.Paragraph(paragraph.joinToString("\n")))
            paragraph.clear()
        }
    }

    var i = 0
    while (i < lines.size) {
        val raw = lines[i]
        val line = raw.trim()
        val indent = raw.length - raw.trimStart().length
        val heading = HEADING.find(line)
        val bullet = BULLET.find(line)
        val numbered = NUMBERED.find(line)

        when {
            line.startsWith("```") -> {
                flush()
                val code = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    val current = lines[i]
                    val strip = minOf(indent, current.length - current.trimStart().length)
                    code.add(current.drop(strip))
                    i++
                }
                blocks.add(MarkdownBlock.CodeBlock(line.removePrefix("```").trim(), code.joinToString("\n").trimEnd()))
            }
            line.isEmpty() -> flush()
            RULE.matches(line) -> { flush(); blocks.add(MarkdownBlock.Divider) }
            line.startsWith("|") -> {
                flush()
                val rows = mutableListOf<List<String>>()
                while (i < lines.size && lines[i].trim().startsWith("|")) {
                    val row = lines[i].trim()
                    if (!(TABLE_SEPARATOR.matches(row) && row.contains('-'))) {
                        rows.add(row.removePrefix("|").removeSuffix("|").split("|").map { it.trim() })
                    }
                    i++
                }
                if (rows.isNotEmpty()) blocks.add(MarkdownBlock.Table(rows))
                continue
            }
            heading != null -> {
                flush()
                blocks.add(MarkdownBlock.Heading(heading.groupValues[1].length, heading.groupValues[2]))
            }
            bullet != null -> {
                flush()
                blocks.add(MarkdownBlock.ListItem("•", minOf(indent / 2, 3), bullet.groupValues[1]))
            }
            numbered != null -> {
                flush()
                blocks.add(MarkdownBlock.ListItem(numbered.groupValues[1], minOf(indent / 2, 3), numbered.groupValues[2]))
            }
            line.startsWith(">") -> {
                flush()
                val text = line.removePrefix(">").trim()
                val last = blocks.lastOrNull()
                if (last is MarkdownBlock.Quote && lines[i - 1].trim().startsWith(">")) {
                    blocks[blocks.lastIndex] = MarkdownBlock.Quote(last.text + "\n" + text)
                } else {
                    blocks.add(MarkdownBlock.Quote(text))
                }
            }
            else -> paragraph.add(line)
        }
        i++
    }
    flush()
    return blocks
}

private val INLINE = Regex("`([^`]+)`|\\*\\*(.+?)\\*\\*|\\*(?!\\s)([^*]+?)(?<!\\s)\\*|\\[([^\\]]+)\\]\\((https?://[^)\\s]+)\\)")

private fun buildInlineAnnotatedString(text: String, codeColor: Color, codeBg: Color): AnnotatedString =
    buildAnnotatedString {
        var last = 0
        INLINE.findAll(text).forEach { m ->
            append(text.substring(last, m.range.first))
            val (code, bold, italic, label, url) = m.destructured
            when {
                code.isNotEmpty() -> withStyle(
                    SpanStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.5.sp, color = codeColor, background = codeBg)
                ) { append(code) }
                bold.isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(buildInlineAnnotatedString(bold, codeColor, codeBg))
                }
                italic.isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(italic) }
                else -> append("$label ($url)")
            }
            last = m.range.last + 1
        }
        append(text.substring(last))
    }
