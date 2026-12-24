package io.github.antonldev.radiodroid3.utils

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.URLSpan

/**
 * Lightweight Markdown-to-Spanned formatter for release notes in dialogs.
 */
object SimpleMarkdown {

    internal enum class SpanKind {
        BOLD,
        ITALIC,
        BOLD_ITALIC,
        CODE,
        LINK
    }

    internal data class InlineToken(
        val text: String,
        val kind: SpanKind? = null,
        val url: String? = null
    )

    internal sealed class BlockLine {
        data class Heading(val level: Int, val tokens: List<InlineToken>) : BlockLine()
        data class Bullet(val indent: String, val tokens: List<InlineToken>) : BlockLine()
        data class Paragraph(val tokens: List<InlineToken>) : BlockLine()
        data object Blank : BlockLine()
    }

    private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.+)$")
    private val BULLET_REGEX = Regex("^(\\s*)[-*+]\\s+(.+)$")
    private val RULE_REGEX = Regex("^\\s*(?:[-*_]\\s*){3,}$")

    // Order matters: links, code, bold+italic (*** / ___), bold (** / __), italic (* / _).
    private val INLINE_REGEX = Regex(
        "\\[([^\\]\\n]+)\\]\\((https?://[^)\\s]+)\\)" +
            "|`([^`\\n]+)`" +
            "|\\*\\*\\*(.+?)\\*\\*\\*" +
            "|___(.+?)___" +
            "|\\*\\*(.+?)\\*\\*" +
            "|__(.+?)__" +
            "|\\*(?!\\s)(.+?)(?<!\\s)\\*" +
            "|(?<!\\w)_(?!\\s)(.+?)(?<!\\s)_(?!\\w)"
    )

    fun toSpanned(markdown: String): CharSequence {
        val builder = SpannableStringBuilder()
        val blocks = parseBlocks(markdown)
        for ((index, block) in blocks.withIndex()) {
            if (index > 0) builder.append('\n')
            when (block) {
                is BlockLine.Blank -> Unit
                is BlockLine.Heading -> appendHeading(builder, block)
                is BlockLine.Bullet -> {
                    builder.append(block.indent)
                    builder.append("• ")
                    appendTokens(builder, block.tokens)
                }
                is BlockLine.Paragraph -> appendTokens(builder, block.tokens)
            }
        }
        return builder
    }

    private fun appendHeading(builder: SpannableStringBuilder, heading: BlockLine.Heading) {
        val start = builder.length
        appendTokens(builder, heading.tokens)
        val end = builder.length
        if (end <= start) return
        builder.setSpan(StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val scale = if (heading.level <= 2) 1.15f else 1.05f
        builder.setSpan(RelativeSizeSpan(scale), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    internal fun parseBlocks(markdown: String): List<BlockLine> {
        val lines = markdown.replace("\r\n", "\n").split('\n')
        val out = ArrayList<BlockLine>(lines.size)
        var previousBlank = true
        for (rawLine in lines) {
            if (rawLine.isBlank() || RULE_REGEX.matches(rawLine)) {
                if (!previousBlank) {
                    out.add(BlockLine.Blank)
                    previousBlank = true
                }
            } else {
                previousBlank = false
                out.add(parseNonBlankLine(rawLine))
            }
        }
        while (out.lastOrNull() is BlockLine.Blank) {
            out.removeAt(out.lastIndex)
        }
        return out
    }

    private fun parseNonBlankLine(rawLine: String): BlockLine {
        val heading = HEADING_REGEX.matchEntire(rawLine)
        val bullet = if (heading == null) BULLET_REGEX.matchEntire(rawLine) else null
        return when {
            heading != null ->
                BlockLine.Heading(heading.groupValues[1].length, parseInline(heading.groupValues[2].trim()))
            bullet != null -> {
                val indent = if (bullet.groupValues[1].length >= 2) "  " else ""
                BlockLine.Bullet(indent, parseInline(bullet.groupValues[2]))
            }
            else -> BlockLine.Paragraph(parseInline(rawLine))
        }
    }

    internal fun parseInline(text: String): List<InlineToken> {
        val tokens = ArrayList<InlineToken>()
        var cursor = 0
        for (match in INLINE_REGEX.findAll(text)) {
            if (match.range.first > cursor) {
                tokens.add(InlineToken(text.substring(cursor, match.range.first)))
            }
            val g = match.groupValues
            val token = when {
                g[1].isNotEmpty() -> InlineToken(g[1], SpanKind.LINK, g[2])
                g[3].isNotEmpty() -> InlineToken(g[3], SpanKind.CODE)
                g[4].isNotEmpty() -> InlineToken(g[4], SpanKind.BOLD_ITALIC)
                g[5].isNotEmpty() -> InlineToken(g[5], SpanKind.BOLD_ITALIC)
                g[6].isNotEmpty() -> InlineToken(g[6], SpanKind.BOLD)
                g[7].isNotEmpty() -> InlineToken(g[7], SpanKind.BOLD)
                g[8].isNotEmpty() -> InlineToken(g[8], SpanKind.ITALIC)
                g[9].isNotEmpty() -> InlineToken(g[9], SpanKind.ITALIC)
                else -> InlineToken(match.value)
            }
            tokens.add(token)
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            tokens.add(InlineToken(text.substring(cursor)))
        }
        return tokens
    }

    private fun appendTokens(builder: SpannableStringBuilder, tokens: List<InlineToken>) {
        for (token in tokens) {
            val start = builder.length
            builder.append(token.text)
            val end = builder.length
            if (end <= start) continue
            when (token.kind) {
                SpanKind.BOLD -> builder.setSpan(StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                SpanKind.ITALIC ->
                    builder.setSpan(StyleSpan(Typeface.ITALIC), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                SpanKind.BOLD_ITALIC ->
                    builder.setSpan(StyleSpan(Typeface.BOLD_ITALIC), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                SpanKind.CODE ->
                    builder.setSpan(TypefaceSpan("monospace"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                SpanKind.LINK -> token.url?.let {
                    builder.setSpan(URLSpan(it), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                null -> Unit
            }
        }
    }
}
