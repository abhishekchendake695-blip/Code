package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCodePocketColors

private sealed interface PreviewBlock {
    data class Heading(val level: Int, val text: String) : PreviewBlock
    data class Paragraph(val text: String) : PreviewBlock
    data class CodeBlock(val language: String, val code: String) : PreviewBlock
    data class Quote(val text: String) : PreviewBlock
    data class Bullet(val marker: String, val text: String) : PreviewBlock
    data object Divider : PreviewBlock
}

@Composable
fun MarkdownHtmlPreview(
    filePath: String,
    content: String,
    modifier: Modifier = Modifier
) {
    val extras = LocalCodePocketColors.current
    val lower = filePath.lowercase()
    val isHtml = lower.endsWith(".html") || lower.endsWith(".htm") || lower.endsWith(".xhtml")

    val blocks = remember(content, isHtml) {
        if (isHtml) parseSanitizedHtmlBlocks(content) else parseMarkdownBlocks(content)
    }

    val scrollState = rememberScrollState()
    Surface(
        modifier = modifier.fillMaxSize(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extras.borderSubtle)
    ) {
        SelectionContainer {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = if (isHtml) "Sanitized HTML Preview (scripts stripped)" else "Live Markdown Preview",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.accentCyan,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                if (blocks.isEmpty()) {
                    Text(
                        text = "(Empty document)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    blocks.forEach { block ->
                        when (block) {
                            is PreviewBlock.Heading -> {
                                val style = when (block.level) {
                                    1 -> MaterialTheme.typography.headlineSmall
                                    2 -> MaterialTheme.typography.titleLarge
                                    else -> MaterialTheme.typography.titleMedium
                                }
                                Text(
                                    text = formatInlineMarkdown(block.text, extras.accentCyan, extras.codeBackground),
                                    style = style,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            is PreviewBlock.Paragraph -> {
                                Text(
                                    text = formatInlineMarkdown(block.text, extras.accentCyan, extras.codeBackground),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            is PreviewBlock.Bullet -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(start = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = block.marker,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = extras.accentCyan
                                    )
                                    Text(
                                        text = formatInlineMarkdown(block.text, extras.accentCyan, extras.codeBackground),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            is PreviewBlock.Quote -> {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, extras.borderSubtle),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(modifier = Modifier.padding(10.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .width(3.dp)
                                                .padding(vertical = 2.dp)
                                        )
                                        Text(
                                            text = formatInlineMarkdown(block.text, extras.accentCyan, extras.codeBackground),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontStyle = FontStyle.Italic,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            is PreviewBlock.CodeBlock -> {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = extras.codeBackground,
                                    border = BorderStroke(1.dp, extras.borderSubtle),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        if (block.language.isNotBlank()) {
                                            Text(
                                                text = block.language.uppercase(),
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = extras.accentCyan,
                                                modifier = Modifier.padding(bottom = 4.dp)
                                            )
                                        }
                                        Text(
                                            text = block.code,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = extras.codeOnBackground,
                                            modifier = Modifier.horizontalScroll(rememberScrollState())
                                        )
                                    }
                                }
                            }

                            PreviewBlock.Divider -> {
                                HorizontalDivider(color = extras.borderSubtle)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun parseSanitizedHtmlBlocks(rawHtml: String): List<PreviewBlock> {
    val sanitized = rawHtml
        .replace(Regex("(?is)<script[^>]*>.*?</script>"), "")
        .replace(Regex("(?is)<style[^>]*>.*?</style>"), "")
        .replace(Regex("(?is)<noscript[^>]*>.*?</noscript>"), "")

    val titleMatch = Regex("(?is)<title[^>]*>(.*?)</title>").find(sanitized)
    val pageTitle = titleMatch?.groupValues?.getOrNull(1)
        ?.let { HtmlCompat.fromHtml(it, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim() }
        .orEmpty()

    val blocks = mutableListOf<PreviewBlock>()
    if (pageTitle.isNotBlank()) {
        blocks.add(PreviewBlock.Heading(1, pageTitle))
        blocks.add(PreviewBlock.Divider)
    }

    val plain = HtmlCompat.fromHtml(sanitized, HtmlCompat.FROM_HTML_MODE_COMPACT)
        .toString()
        .replace("\uFFFC", "")
        .trim()

    plain.split(Regex("\\n\\s*\\n")).forEach { para ->
        val clean = para.trim()
        if (clean.isNotEmpty()) {
            blocks.add(PreviewBlock.Paragraph(clean))
        }
    }
    return blocks
}

private fun parseMarkdownBlocks(raw: String): List<PreviewBlock> {
    val lines = raw.lines()
    val blocks = mutableListOf<PreviewBlock>()
    var i = 0
    val paraBuf = StringBuilder()

    fun flushPara() {
        val text = paraBuf.toString().trim()
        if (text.isNotEmpty()) {
            blocks.add(PreviewBlock.Paragraph(text))
        }
        paraBuf.clear()
    }

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.startsWith("```")) {
            flushPara()
            val lang = trimmed.removePrefix("```").trim()
            val codeBuf = StringBuilder()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                if (codeBuf.isNotEmpty()) codeBuf.append('\n')
                codeBuf.append(lines[i])
                i++
            }
            blocks.add(PreviewBlock.CodeBlock(lang, codeBuf.toString()))
            i++
            continue
        }

        when {
            trimmed.isEmpty() -> flushPara()
            trimmed == "---" || trimmed == "***" -> {
                flushPara()
                blocks.add(PreviewBlock.Divider)
            }
            trimmed.startsWith("### ") -> {
                flushPara()
                blocks.add(PreviewBlock.Heading(3, trimmed.removePrefix("### ").trim()))
            }
            trimmed.startsWith("## ") -> {
                flushPara()
                blocks.add(PreviewBlock.Heading(2, trimmed.removePrefix("## ").trim()))
            }
            trimmed.startsWith("# ") -> {
                flushPara()
                blocks.add(PreviewBlock.Heading(1, trimmed.removePrefix("# ").trim()))
            }
            trimmed.startsWith("> ") -> {
                flushPara()
                blocks.add(PreviewBlock.Quote(trimmed.removePrefix("> ").trim()))
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                flushPara()
                blocks.add(PreviewBlock.Bullet("•", trimmed.drop(2).trim()))
            }
            trimmed.matches(Regex("^\\d+\\.\\s+.*")) -> {
                flushPara()
                val dotIdx = trimmed.indexOf('.')
                val marker = trimmed.substring(0, dotIdx + 1)
                val body = trimmed.substring(dotIdx + 1).trim()
                blocks.add(PreviewBlock.Bullet(marker, body))
            }
            else -> {
                if (paraBuf.isNotEmpty()) paraBuf.append(' ')
                paraBuf.append(trimmed)
            }
        }
        i++
    }
    flushPara()
    return blocks
}

private fun formatInlineMarkdown(
    text: String,
    accentColor: androidx.compose.ui.graphics.Color,
    codeBg: androidx.compose.ui.graphics.Color
): AnnotatedString = buildAnnotatedString {
    var idx = 0
    while (idx < text.length) {
        when {
            text.startsWith("**", idx) -> {
                val end = text.indexOf("**", idx + 2)
                if (end != -1) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(text.substring(idx + 2, end))
                    }
                    idx = end + 2
                } else {
                    append(text[idx++])
                }
            }
            text[idx] == '`' -> {
                val end = text.indexOf('`', idx + 1)
                if (end != -1) {
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            color = accentColor,
                            background = codeBg.copy(alpha = 0.45f)
                        )
                    ) {
                        append(text.substring(idx + 1, end))
                    }
                    idx = end + 1
                } else {
                    append(text[idx++])
                }
            }
            text[idx] == '*' -> {
                val end = text.indexOf('*', idx + 1)
                if (end != -1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(text.substring(idx + 1, end))
                    }
                    idx = end + 1
                } else {
                    append(text[idx++])
                }
            }
            else -> append(text[idx++])
        }
    }
}
