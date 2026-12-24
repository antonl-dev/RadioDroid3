package io.github.antonldev.radiodroid3.utils

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SimpleMarkdownTest {

    @Test
    fun parseInline_handlesBoldItalicCodeAndLinks() {
        val tokens = SimpleMarkdown.parseInline(
            "Use **bold**, ***both***, *italic*, `code`, and [link](https://example.com)"
        )
        val styled = tokens.filter { it.kind != null }
        assertEquals(5, styled.size)
        assertEquals(SimpleMarkdown.InlineToken("bold", SimpleMarkdown.SpanKind.BOLD), styled[0])
        assertEquals(SimpleMarkdown.InlineToken("both", SimpleMarkdown.SpanKind.BOLD_ITALIC), styled[1])
        assertEquals(SimpleMarkdown.InlineToken("italic", SimpleMarkdown.SpanKind.ITALIC), styled[2])
        assertEquals(SimpleMarkdown.InlineToken("code", SimpleMarkdown.SpanKind.CODE), styled[3])
        assertEquals(
            SimpleMarkdown.InlineToken("link", SimpleMarkdown.SpanKind.LINK, "https://example.com"),
            styled[4]
        )
    }

    @Test
    fun parseInline_preservesSnakeCaseUnderscores() {
        val tokens = SimpleMarkdown.parseInline("fix some_flag_name and _note_")
        assertEquals(
            listOf(
                SimpleMarkdown.InlineToken("fix some_flag_name and "),
                SimpleMarkdown.InlineToken("note", SimpleMarkdown.SpanKind.ITALIC)
            ),
            tokens
        )
    }

    @Test
    fun parseBlocks_handlesHeadingsBulletsAndRules() {
        val blocks = SimpleMarkdown.parseBlocks(
            """
            ## What's New
            - **Smaller** APK
            ***
            - Faster startup
            """.trimIndent()
        )
        assertTrue(blocks[0] is SimpleMarkdown.BlockLine.Heading)
        assertTrue(blocks[1] is SimpleMarkdown.BlockLine.Bullet)
        assertTrue(blocks[2] is SimpleMarkdown.BlockLine.Blank)
        assertTrue(blocks[3] is SimpleMarkdown.BlockLine.Bullet)
    }
}
