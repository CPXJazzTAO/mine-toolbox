package com.mine.toolbox.feature.text.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextProcessorsTest {
    private val processor = DefaultTextProcessor()

    @Test
    fun `case conversion uses locale root`() {
        assertOutput(TextOperation.UPPERCASE, "i", "I")
        assertOutput(TextOperation.LOWERCASE, "I", "i")
        assertOutput(TextOperation.CAPITALIZE, "hELLO", "HELLO")
    }

    @Test
    fun `unique lines preserve first occurrence`() =
        assertOutput(TextOperation.UNIQUE_LINES, "b\na\nb", "b\na")

    @Test
    fun `sort lines supports descending and case-sensitive options`() {
        assertOutput(TextOperation.SORT_LINES, "b\nA\na", "A\na\nb")
        assertOutput(
            TextOperation.SORT_LINES,
            "b\nA\na",
            "b\na\nA",
            TextOptions(descending = true, caseSensitive = true),
        )
    }

    @Test
    fun `regex reports ranges and captures`() {
        val request = TextRequest(
            TextOperation.REGEX_MATCH,
            "abc-12 xyz-34",
            TextOptions(regexPattern = """([a-z]+)-(\d+)"""),
        )
        val result = processor.process(request) as TextResult.Success
        assertTrue(result.output.contains("0..5"))
        assertTrue(result.output.contains("0..<6"))
        assertTrue(result.output.contains("abc"))
        assertTrue(result.output.contains("12"))
    }

    @Test
    fun `regex no match succeeds with zero matches`() {
        assertEquals(
            TextResult.Success("", mapOf("matchCount" to "0")),
            processor.process(
                TextRequest(
                    TextOperation.REGEX_MATCH,
                    "abc",
                    TextOptions(regexPattern = "\\d+"),
                ),
            ),
        )
    }

    @Test
    fun `invalid regex is typed failure`() {
        assertEquals(
            TextResult.Failure(TextError.INVALID_REGEX),
            processor.process(
                TextRequest(
                    TextOperation.REGEX_MATCH,
                    "abc",
                    TextOptions(regexPattern = "["),
                ),
            ),
        )
    }

    private fun assertOutput(
        operation: TextOperation,
        input: String,
        expected: String,
        options: TextOptions = TextOptions(),
    ) {
        assertEquals(TextResult.Success(expected), processor.process(TextRequest(operation, input, options)))
    }
}
