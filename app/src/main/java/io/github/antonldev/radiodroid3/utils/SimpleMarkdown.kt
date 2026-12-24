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

    private const val HEADING_SCALE_LARGE = 1.15f
    private const val HEADING_SCALE_SMALL = 1.05f
    private const val GROUP_LINK_TEXT = 1
    private const val GROUP_LINK_URL = 2
    private const val GROUP_CODE = 3
    private const val GROUP_BOLD_ITALIC_STAR = 4
    private const val GROUP_BOLD_ITALIC_UNDER = 5
    private const val GROUP_BOLD_STAR = 6
    private const val GROUP_BOLD_UNDER = 7
    private const val GROUP_ITALIC_STAR = 8
    private const val GROUP_ITALIC_UNDER = 9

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
        val scale = if (heading.level <= 2) HEADING_SCALE_LARGE else HEADING_SCALE_SMALL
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
                g[GROUP_LINK_TEXT].isNotEmpty() -> InlineToken(g[GROUP_LINK_TEXT], SpanKind.LINK, g[GROUP_LINK_URL])
                g[GROUP_CODE].isNotEmpty() -> InlineToken(g[GROUP_CODE], SpanKind.CODE)
                g[GROUP_BOLD_ITALIC_STAR].isNotEmpty() -> InlineToken(g[GROUP_BOLD_ITALIC_STAR], SpanKind.BOLD_ITALIC)
                g[GROUP_BOLD_ITALIC_UNDER].isNotEmpty() -> InlineToken(g[GROUP_BOLD_ITALIC_UNDER], SpanKind.BOLD_ITALIC)
                g[GROUP_BOLD_STAR].isNotEmpty() -> InlineToken(g[GROUP_BOLD_STAR], SpanKind.BOLD)
                g[GROUP_BOLD_UNDER].isNotEmpty() -> InlineToken(g[GROUP_BOLD_UNDER], SpanKind.BOLD)
                g[GROUP_ITALIC_STAR].isNotEmpty() -> InlineToken(g[GROUP_ITALIC_STAR], SpanKind.ITALIC)
                g[GROUP_ITALIC_UNDER].isNotEmpty() -> InlineToken(g[GROUP_ITALIC_UNDER], SpanKind.ITALIC)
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
