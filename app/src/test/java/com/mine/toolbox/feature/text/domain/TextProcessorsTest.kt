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
    fun `text transformations preserve unicode`() {
        assertOutput(TextOperation.UPPERCASE, "héllo 你好", "HÉLLO 你好")
        assertOutput(TextOperation.LOWERCASE, "HÉLLO 你好", "héllo 你好")
        assertOutput(TextOperation.CAPITALIZE, "éLAN 你好", "ÉLAN 你好")
        assertOutput(TextOperation.UNIQUE_LINES, "你好\n😀\n你好", "你好\n😀")
    }

    @Test
    fun `empty text input succeeds with an empty output`() {
        assertOutput(TextOperation.UPPERCASE, "", "")
        assertOutput(TextOperation.LOWERCASE, "", "")
        assertOutput(TextOperation.CAPITALIZE, "", "")
        assertOutput(TextOperation.UNIQUE_LINES, "", "")
        assertOutput(TextOperation.SORT_LINES, "", "")
        assertEquals(
            TextResult.Success("", mapOf("matchCount" to "0")),
            processor.process(
                TextRequest(TextOperation.REGEX_MATCH, "", TextOptions(regexPattern = ".")),
            ),
        )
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
        assertEquals("2", result.metadata["matchCount"])
        assertTrue(result.output.contains("Match 1"))
        assertTrue(result.output.contains("Match 2"))
        assertTrue(result.output.contains("0..5"))
        assertTrue(result.output.contains("0..<6"))
        assertTrue(result.output.contains("abc"))
        assertTrue(result.output.contains("12"))
        assertTrue(result.output.contains("7..12"))
        assertTrue(result.output.contains("7..<13"))
        assertTrue(result.output.contains("xyz-34"))
        assertTrue(result.output.contains("34"))
    }

    @Test
    fun `regex ignore case option matches original casing`() {
        val result = processor.process(
            TextRequest(
                TextOperation.REGEX_MATCH,
                "AbC",
                TextOptions(regexPattern = "abc", ignoreCase = true),
            ),
        ) as TextResult.Success

        assertEquals("1", result.metadata["matchCount"])
        assertTrue(result.output.contains("Value: AbC"))
        assertTrue(result.output.contains("0..<3"))
    }

    @Test
    fun `regex multiline option matches anchors on a middle line`() {
        val result = processor.process(
            TextRequest(
                TextOperation.REGEX_MATCH,
                "zero\nabc\nlast",
                TextOptions(regexPattern = "^abc$", multiline = true),
            ),
        ) as TextResult.Success

        assertEquals("1", result.metadata["matchCount"])
        assertTrue(result.output.contains("Value: abc"))
        assertTrue(result.output.contains("5..7"))
        assertTrue(result.output.contains("5..<8"))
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
