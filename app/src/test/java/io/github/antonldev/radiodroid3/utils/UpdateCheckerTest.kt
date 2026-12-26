package io.github.antonldev.radiodroid3.utils

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UpdateCheckerTest {

    @Test
    fun isNewerVersion_comparesSemanticVersionsCorrectly() {
        assertTrue(UpdateChecker.isNewerVersion("v1.0.5", "1.0.4"))
        assertTrue(UpdateChecker.isNewerVersion("v1.1.0", "1.0.9-5db4940"))
        assertTrue(UpdateChecker.isNewerVersion("2.0", "1.9.9"))

        assertFalse(UpdateChecker.isNewerVersion("v1.0.4", "1.0.4"))
        assertFalse(UpdateChecker.isNewerVersion("v1.0.4", "1.0.4-5db4940"))
        assertFalse(UpdateChecker.isNewerVersion("v1.0.3", "1.0.4"))
        assertFalse(UpdateChecker.isNewerVersion("", "1.0.4"))
    }

    @Test
    fun parseLatestRelease_parsesValidReleaseAndSkipsDrafts() {
        val validJson = """
            {
              "tag_name": "v1.0.5",
              "html_url": "https://github.com/antonl-dev/RadioDroid3/releases/tag/v1.0.5",
              "body": "- Bug fixes",
              "draft": false,
              "prerelease": false
            }
        """.trimIndent()
        val parsed = UpdateChecker.parseLatestRelease(validJson)
        assertEquals("v1.0.5", parsed?.tagName)
        assertEquals("https://github.com/antonl-dev/RadioDroid3/releases/tag/v1.0.5", parsed?.htmlUrl)
        assertEquals("- Bug fixes", parsed?.notes)

        val draftJson = """
            {
              "tag_name": "v1.0.6",
              "html_url": "https://github.com/antonl-dev/RadioDroid3/releases/tag/v1.0.6",
              "draft": true
            }
        """.trimIndent()
        assertNull(UpdateChecker.parseLatestRelease(draftJson))
        assertNull(UpdateChecker.parseLatestRelease("not json"))
    }

    @Test
    fun shouldAutoCheck_respectsEnabledFlagAnd24HourCooldown() {
        val dayMs = 24L * 60L * 60L * 1000L
        assertFalse(UpdateChecker.shouldAutoCheck(autoCheckEnabled = false, lastCheckMs = 0L, nowMs = dayMs))
        assertTrue(UpdateChecker.shouldAutoCheck(autoCheckEnabled = true, lastCheckMs = 0L, nowMs = dayMs))
        assertFalse(
            UpdateChecker.shouldAutoCheck(
                autoCheckEnabled = true,
                lastCheckMs = dayMs,
                nowMs = dayMs + dayMs - 1L
            )
        )
        assertTrue(
            UpdateChecker.shouldAutoCheck(
                autoCheckEnabled = true,
                lastCheckMs = dayMs,
                nowMs = dayMs + dayMs
            )
        )
    }
}
