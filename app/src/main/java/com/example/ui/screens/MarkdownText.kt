package com.example.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import com.example.ui.theme.PurchaseEmeraldText
import com.example.ui.theme.SaleCrimson
import com.example.ui.theme.TextMuted
import com.example.ui.theme.WarningOrange

/** Dependency-free Markdown renderer for assistant messages and downloaded reports. */
@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    val rendered = remember(markdown, color) { renderMarkdown(markdown, color) }
    Text(text = rendered, modifier = modifier, style = style)
}

private fun renderMarkdown(markdown: String, baseColor: Color) = buildAnnotatedString {
    val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    var inCodeBlock = false

    lines.forEachIndexed { _, rawLine ->
        val line = rawLine.trimEnd()
        val trimmed = line.trimStart()

        if (trimmed.startsWith("\u0060\u0060\u0060")) {
            inCodeBlock = !inCodeBlock
            return@forEachIndexed
        }
        if (line.isBlank()) {
            append("\n")
            return@forEachIndexed
        }
        if (inCodeBlock) {
            withStyle(SpanStyle(
                color = Color(0xFFB7D8C2),
                background = Color(0xFF202A24),
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp
            )) { append(line) }
            append("\n")
            return@forEachIndexed
        }

        val heading = Regex("^(#{1,4})\\s+(.+)$").find(trimmed)
        val quote = trimmed.startsWith(">")
        val bullet = Regex("^[-*+]\\s+(.+)$").find(trimmed)
        val numbered = Regex("^\\d+[.)]\\s+(.+)$").find(trimmed)
        val content = when {
            heading != null -> heading.groupValues[2]
            quote -> trimmed.removePrefix(">").trimStart()
            bullet != null -> bullet.groupValues[1]
            numbered != null -> numbered.groupValues[1]
            else -> trimmed
        }

        when {
            heading != null -> withStyle(SpanStyle(
                color = baseColor,
                fontWeight = FontWeight.Bold,
                fontSize = when (heading.groupValues[1].length) {
                    1 -> 20.sp
                    2 -> 18.sp
                    else -> 16.sp
                }
            )) { appendInline(content, baseColor) }
            quote -> withStyle(SpanStyle(color = TextMuted, fontWeight = FontWeight.Medium)) {
                append("│ ")
                appendInline(content, baseColor)
            }
            bullet != null || numbered != null -> {
                withStyle(SpanStyle(color = PurchaseEmeraldText, fontWeight = FontWeight.Bold)) { append("• ") }
                appendInline(content, baseColor)
            }
            else -> appendInline(content, baseColor)
        }
        append("\n")
    }
}

private fun androidx.compose.ui.text.AnnotatedString.Builder.appendInline(
    source: String,
    baseColor: Color
) {
    val line = Regex("""\[([^]]+)]\((https?://[^)]+)\)""").replace(source) { it.groupValues[1] }
    val tokenPattern = Regex(
        """(\*\*.+?\*\*|__.+?__|\x60[^\x60]+\x60|\*[^*]+\*|\b(?:URGENT|HIGH PRIORITY|ACTION REQUIRED|CRITICAL|WATCHLIST|WATCH)\b|\b(?:P|S|G|A|M|F|D|J)\b)""",
        RegexOption.IGNORE_CASE
    )
    var cursor = 0
    tokenPattern.findAll(line).forEach { match ->
        if (match.range.first > cursor) {
            withStyle(SpanStyle(color = baseColor)) { append(line.substring(cursor, match.range.first)) }
        }
        val token = match.value
        when {
            token.startsWith("\u0060") -> {
                val code = token.removeSurrounding("\u0060")
                val codeColor = when (code.uppercase()) {
                    "P" -> PurchaseEmeraldText
                    "S" -> SaleCrimson
                    "A", "F" -> WarningOrange
                    "G", "D" -> TextMuted
                    "M", "J" -> Color(0xFFE0B878)
                    else -> Color(0xFFFFD28A)
                }
                withStyle(SpanStyle(
                    color = codeColor,
                    background = Color(0xFF29251F),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )) { append(code) }
            }
            token.startsWith("**") || token.startsWith("__") -> {
                val emphasis = token.substring(2, token.length - 2)
                val emphasisColor = when {
                    emphasis.contains("HIGH PRIORITY", true) ||
                        emphasis.contains("ACTION REQUIRED", true) ||
                        emphasis.contains("URGENT", true) ||
                        emphasis.contains("CRITICAL", true) -> SaleCrimson
                    emphasis.contains("WATCH", true) -> WarningOrange
                    else -> baseColor
                }
                withStyle(SpanStyle(color = emphasisColor, fontWeight = FontWeight.Bold)) { append(emphasis) }
            }
            token.startsWith("*") -> withStyle(
                SpanStyle(
                    color = baseColor,
                    fontWeight = FontWeight.Medium,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                )
            ) { append(token.substring(1, token.length - 1)) }
            token.equals("P", true) -> withStyle(SpanStyle(
                color = PurchaseEmeraldText, fontWeight = FontWeight.Bold, background = Color(0xFF173126)
            )) { append(token) }
            token.equals("S", true) -> withStyle(SpanStyle(
                color = SaleCrimson, fontWeight = FontWeight.Bold, background = Color(0xFF351E23)
            )) { append(token) }
            token.equals("G", true) || token.equals("D", true) -> withStyle(SpanStyle(
                color = TextMuted, fontWeight = FontWeight.Bold, background = Color(0xFF292D31)
            )) { append(token) }
            token.equals("A", true) || token.equals("F", true) -> withStyle(SpanStyle(
                color = WarningOrange, fontWeight = FontWeight.Bold, background = Color(0xFF33291C)
            )) { append(token) }
            token.equals("M", true) || token.equals("J", true) -> withStyle(SpanStyle(
                color = Color(0xFFE0B878), fontWeight = FontWeight.Bold, background = Color(0xFF30291F)
            )) { append(token) }
            token.equals("HIGH PRIORITY", true) || token.equals("URGENT", true) ||
                token.equals("ACTION REQUIRED", true) || token.equals("CRITICAL", true) -> withStyle(
                SpanStyle(color = SaleCrimson, fontWeight = FontWeight.Bold)
            ) { append(token.uppercase()) }
            else -> withStyle(SpanStyle(color = WarningOrange, fontWeight = FontWeight.Bold)) {
                append(token.uppercase())
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < line.length) withStyle(SpanStyle(color = baseColor)) { append(line.substring(cursor)) }
}
