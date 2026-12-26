package io.github.antonldev.radiodroid3.alarm

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RetryTest {

    @Test
    fun firstNonNull_stopsAtTheFirstSuccess() = runBlocking {
        val answers = mutableListOf(null, "https://stream.example/a", null)
        var calls = 0
        var pauses = 0

        val result = firstNonNull(attempts = 20, pause = { pauses++ }) {
            calls++
            answers.removeAt(0)
        }

        assertEquals("https://stream.example/a", result)
        assertEquals(2, calls)
        assertEquals(1, pauses)
    }

    @Test
    fun firstNonNull_givesUpAfterTheLastAttempt() = runBlocking {
        var calls = 0
        var pauses = 0

        val result = firstNonNull<String>(attempts = 3, pause = { pauses++ }) {
            calls++
            null
        }

        assertNull(result)
        assertEquals(3, calls)
        assertEquals(2, pauses)
    }
}
