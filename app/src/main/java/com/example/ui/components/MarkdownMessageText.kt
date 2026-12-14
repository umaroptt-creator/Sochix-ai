package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CodeBlockBackground
import com.example.ui.theme.CodeBlockBorder
import com.example.ui.theme.JetBrainsMonoFontFamily

private sealed interface MarkdownSegment {
    data class TextBlock(val lines: List<String>) : MarkdownSegment
    data class CodeBlock(val language: String, val code: String) : MarkdownSegment
}

private val ORDERED_LIST_REGEX = Regex("^(\\d+\\.)\\s+(.*)$")
private val HORIZONTAL_RULE_REGEX = Regex("^([-*_])\\1{2,}$")

@Composable
fun MarkdownMessageText(
    markdown: String,
    textColor: Color,
    onCodeCopied: () -> Unit,
    markdownEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (!markdownEnabled) {
        SelectionContainer(modifier = modifier) {
            Text(
                text = markdown,
                style = MaterialTheme.typography.bodyLarge,
                color = textColor
            )
        }
        return
    }

    val segments = remember(markdown) { parseMarkdownSegments(markdown) }

    SelectionContainer(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            segments.forEach { segment ->
                when (segment) {
                    is MarkdownSegment.CodeBlock -> {
                        CodeBlockCard(
                            language = segment.language,
                            code = segment.code,
                            onCodeCopied = onCodeCopied
                        )
                    }
                    is MarkdownSegment.TextBlock -> {
                        MarkdownParagraphs(
                            lines = segment.lines,
                            textColor = textColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String,
    onCodeCopied: () -> Unit
) {
    val clipboard = LocalClipboardManager.current

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CodeBlockBackground,
        border = BorderStroke(1.dp, CodeBlockBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = language.ifBlank { "code" }.lowercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily
                    ),
                    color = Color(0xFF8FA3BA)
                )
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(code))
                        onCodeCopied()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = stringResource(R.string.copy_code),
                        tint = Color(0xFF9EB4CC),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = code,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp
                ),
                color = Color(0xFFE3ECF5),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
            )
        }
    }
}

@Composable
private fun MarkdownParagraphs(
    lines: List<String>,
    textColor: Color
) {
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val accentColor = MaterialTheme.colorScheme.primary
    val quoteBg = MaterialTheme.colorScheme.surfaceContainer

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        lines.forEach { rawLine ->
            val trimmed = rawLine.trimEnd()
            val strippedIndent = trimmed.trimStart()
            val orderedMatch = ORDERED_LIST_REGEX.matchEntire(strippedIndent)

            when {
                trimmed.isBlank() -> {
                    Spacer(modifier = Modifier.height(2.dp))
                }
                HORIZONTAL_RULE_REGEX.matches(strippedIndent) -> {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                strippedIndent.startsWith("### ") -> {
                    RichInlineText(
                        text = strippedIndent.removePrefix("### "),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = textColor
                        ),
                        inlineCodeBg = codeBg,
                        accentColor = accentColor
                    )
                }
                strippedIndent.startsWith("## ") -> {
                    RichInlineText(
                        text = strippedIndent.removePrefix("## "),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = textColor
                        ),
                        inlineCodeBg = codeBg,
                        accentColor = accentColor
                    )
                }
                strippedIndent.startsWith("# ") -> {
                    RichInlineText(
                        text = strippedIndent.removePrefix("# "),
                        style = MaterialTheme.typography.titleLarge.copy(color = textColor),
                        inlineCodeBg = codeBg,
                        accentColor = accentColor
                    )
                }
                strippedIndent.startsWith("> ") || strippedIndent == ">" -> {
                    val quoteContent = if (strippedIndent.length > 2) {
                        strippedIndent.removePrefix("> ")
                    } else {
                        ""
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = quoteBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .background(accentColor)
                            )
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .weight(1f)
                            ) {
                                RichInlineText(
                                    text = quoteContent,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontStyle = FontStyle.Italic,
                                        color = textColor.copy(alpha = 0.9f)
                                    ),
                                    inlineCodeBg = codeBg,
                                    accentColor = accentColor
                                )
                            }
                        }
                    }
                }
                strippedIndent.startsWith("- ") || strippedIndent.startsWith("* ") -> {
                    val indentLevel = (trimmed.length - strippedIndent.length) / 2
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(start = (4 + indentLevel * 12).dp)
                    ) {
                        Text(
                            text = if (indentLevel > 0) "◦" else "•",
                            style = MaterialTheme.typography.bodyLarge,
                            color = accentColor
                        )
                        RichInlineText(
                            text = strippedIndent.drop(2),
                            style = MaterialTheme.typography.bodyLarge.copy(color = textColor),
                            inlineCodeBg = codeBg,
                            accentColor = accentColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                orderedMatch != null -> {
                    val indentLevel = (trimmed.length - strippedIndent.length) / 2
                    val numberPrefix = orderedMatch.groupValues[1]
                    val itemBody = orderedMatch.groupValues[2]
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(start = (4 + indentLevel * 12).dp)
                    ) {
                        Text(
                            text = numberPrefix,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = accentColor
                        )
                        RichInlineText(
                            text = itemBody,
                            style = MaterialTheme.typography.bodyLarge.copy(color = textColor),
                            inlineCodeBg = codeBg,
                            accentColor = accentColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                else -> {
                    RichInlineText(
                        text = trimmed,
                        style = MaterialTheme.typography.bodyLarge.copy(color = textColor),
                        inlineCodeBg = codeBg,
                        accentColor = accentColor
                    )
                }
            }
        }
    }
}

@Composable
private fun RichInlineText(
    text: String,
    style: TextStyle,
    inlineCodeBg: Color,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val annotated = remember(text, inlineCodeBg, accentColor) {
        parseInlineMarkdown(text, inlineCodeBg, accentColor)
    }

    Text(
        text = annotated,
        style = style,
        modifier = modifier
    )
}

private fun parseMarkdownSegments(markdown: String): List<MarkdownSegment> {
    val segments = mutableListOf<MarkdownSegment>()
    val lines = markdown.lines()
    val currentTextLines = mutableListOf<String>()
    var inCodeBlock = false
    var currentLang = ""
    val currentCodeLines = mutableListOf<String>()

    for (line in lines) {
        val trimmed = line.trimStart()
        if (trimmed.startsWith("```")) {
            if (!inCodeBlock) {
                if (currentTextLines.isNotEmpty()) {
                    segments += MarkdownSegment.TextBlock(currentTextLines.toList())
                    currentTextLines.clear()
                }
                inCodeBlock = true
                currentLang = trimmed.removePrefix("```").trim()
                currentCodeLines.clear()
            } else {
                segments += MarkdownSegment.CodeBlock(
                    language = currentLang,
                    code = currentCodeLines.joinToString("\n")
                )
                inCodeBlock = false
                currentLang = ""
                currentCodeLines.clear()
            }
        } else if (inCodeBlock) {
            currentCodeLines += line
        } else {
            currentTextLines += line
        }
    }

    if (inCodeBlock && currentCodeLines.isNotEmpty()) {
        segments += MarkdownSegment.CodeBlock(
            language = currentLang,
            code = currentCodeLines.joinToString("\n")
        )
    } else if (currentTextLines.isNotEmpty()) {
        segments += MarkdownSegment.TextBlock(currentTextLines.toList())
    }

    return segments
}

private fun parseInlineMarkdown(
    text: String,
    inlineCodeBg: Color,
    accentColor: Color
): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("***", i) -> {
                val end = text.indexOf("***", i + 3)
                if (end != -1) {
                    withStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Italic
                        )
                    ) {
                        append(text.substring(i + 3, end))
                    }
                    i = end + 3
                } else {
                    append(text[i])
                    i++
                }
            }
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end != -1) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append(text[i])
                    i++
                }
            }
            text.startsWith("~~", i) -> {
                val end = text.indexOf("~~", i + 2)
                if (end != -1) {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append(text[i])
                    i++
                }
            }
            text[i] == '[' -> {
                val closeBracket = text.indexOf(']', i + 1)
                if (closeBracket != -1 && closeBracket + 1 < text.length && text[closeBracket + 1] == '(') {
                    val closeParen = text.indexOf(')', closeBracket + 2)
                    if (closeParen != -1) {
                        val label = text.substring(i + 1, closeBracket)
                        val url = text.substring(closeBracket + 2, closeParen).trim()
                        if (url.startsWith("http://") || url.startsWith("https://")) {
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
                                append(label)
                            }
                            i = closeParen + 1
                            continue
                        }
                    }
                }
                append(text[i])
                i++
            }
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end != -1) {
                    withStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.5.sp,
                            background = inlineCodeBg,
                            color = accentColor
                        )
                    ) {
                        append(" ${text.substring(i + 1, end)} ")
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            text[i] == '*' || text[i] == '_' -> {
                val delimiter = text[i]
                val end = text.indexOf(delimiter, i + 1)
                if (end != -1 && end > i + 1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            else -> {
                append(text[i])
                i++
            }
        }
    }
}
