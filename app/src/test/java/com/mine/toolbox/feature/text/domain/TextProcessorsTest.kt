package com.mine.toolbox.feature.text.domain

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        val regex = processor.processBlocking(
            TextRequest(TextOperation.REGEX_MATCH, "", TextOptions(regexPattern = ".")),
        ) as TextResult.Success
        assertEquals(RegexTextResult(emptyList()), regex.structured)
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
        val result = processor.processBlocking(request) as TextResult.Success
        val regex = result.structured as RegexTextResult
        assertEquals("", result.output)
        assertEquals(2, regex.matches.size)
        assertEquals(
            RegexMatchRecord(
                start = 0,
                endExclusive = 6,
                value = BoundedText("abc-12"),
                groups = listOf(
                    RegexGroupRecord(1, 0, 3, BoundedText("abc")),
                    RegexGroupRecord(2, 4, 6, BoundedText("12")),
                ),
            ),
            regex.matches.first(),
        )
        assertEquals(7, regex.matches.last().start)
        assertEquals(13, regex.matches.last().endExclusive)
        assertEquals("xyz-34", regex.matches.last().value.value)
        assertFalse(regex.truncatedByMatchLimit)
        assertFalse(regex.truncatedByOutputLimit)
    }

    @Test
    fun `regex ignore case option matches original casing`() {
        val result = processor.processBlocking(
            TextRequest(
                TextOperation.REGEX_MATCH,
                "AbC",
                TextOptions(regexPattern = "abc", ignoreCase = true),
            ),
        ) as TextResult.Success
        val regex = result.structured as RegexTextResult

        assertEquals(1, regex.matches.size)
        assertEquals("AbC", regex.matches.single().value.value)
        assertEquals(0, regex.matches.single().start)
        assertEquals(3, regex.matches.single().endExclusive)
    }

    @Test
    fun `regex multiline option matches anchors on a middle line`() {
        val result = processor.processBlocking(
            TextRequest(
                TextOperation.REGEX_MATCH,
                "zero\nabc\nlast",
                TextOptions(regexPattern = "^abc$", multiline = true),
            ),
        ) as TextResult.Success
        val regex = result.structured as RegexTextResult

        assertEquals(1, regex.matches.size)
        assertEquals("abc", regex.matches.single().value.value)
        assertEquals(5, regex.matches.single().start)
        assertEquals(8, regex.matches.single().endExclusive)
    }

    @Test
    fun `regex no match succeeds with zero matches`() {
        val result = processor.processBlocking(
            TextRequest(
                TextOperation.REGEX_MATCH,
                "abc",
                TextOptions(regexPattern = "\\d+"),
            ),
        ) as TextResult.Success
        assertEquals(RegexTextResult(emptyList()), result.structured)
    }

    @Test
    fun `invalid regex is typed failure`() {
        assertEquals(
            TextResult.Failure(
                TextError.INVALID_REGEX,
                TextErrorDetail.RegexSyntax(
                    index = 0,
                    reason = RegexSyntaxReason.UNCLOSED_CHARACTER_CLASS,
                ),
            ),
            processor.processBlocking(
                TextRequest(
                    TextOperation.REGEX_MATCH,
                    "abc",
                    TextOptions(regexPattern = "["),
                ),
            ),
        )
    }

    @Test
    fun `regex caps high and zero width match counts with truncation metadata`() {
        listOf("a" to "a".repeat(10_000), "" to "a".repeat(10_000)).forEach { (pattern, input) ->
            val result = processor.processBlocking(
                TextRequest(
                    TextOperation.REGEX_MATCH,
                    input,
                    TextOptions(regexPattern = pattern),
                ),
            ) as TextResult.Success
            val regex = result.structured as RegexTextResult

            assertEquals(REGEX_MATCH_LIMIT, regex.matches.size)
            assertTrue(regex.truncatedByMatchLimit)
            assertEquals(REGEX_MATCH_LIMIT, regex.matchLimit)
        }
    }

    @Test(timeout = 1_500)
    fun `regex engine terminates adversarial nested repetition in linear time`() {
        val result = processor.processBlocking(
            TextRequest(
                TextOperation.REGEX_MATCH,
                "a".repeat(100_000) + "!",
                TextOptions(regexPattern = "(a+)+$"),
            ),
        ) as TextResult.Success

        assertTrue((result.structured as RegexTextResult).matches.isEmpty())
    }

    @Test(timeout = 1_500)
    fun `regex rejects nested counted repetition before re2j expands its program`() {
        assertEquals(
            TextResult.Failure(
                TextError.INVALID_REGEX,
                TextErrorDetail.RegexSyntax(
                    index = null,
                    reason = RegexSyntaxReason.PATTERN_TOO_COMPLEX,
                ),
            ),
            processor.processBlocking(
                TextRequest(
                    TextOperation.REGEX_MATCH,
                    "a",
                    TextOptions(regexPattern = "(a{1000}){1000}"),
                ),
            ),
        )
    }

    @Test
    fun `regex caps retained capture bytes and exposes output truncation`() {
        val result = processor.processBlocking(
            TextRequest(
                TextOperation.REGEX_MATCH,
                "a".repeat(200_000),
                TextOptions(regexPattern = "(.*)"),
            ),
        ) as TextResult.Success
        val regex = result.structured as RegexTextResult
        val retainedBytes = regex.matches.sumOf { match ->
            match.value.value.toByteArray().size +
                match.groups.sumOf { group -> group.value?.value?.toByteArray()?.size ?: 0 }
        }

        assertTrue(retainedBytes <= REGEX_OUTPUT_BYTE_LIMIT)
        assertTrue(regex.truncatedByOutputLimit)
        assertEquals(REGEX_OUTPUT_BYTE_LIMIT, regex.outputByteLimit)
    }

    @Test
    fun `cancelled coroutine stops before regex work and is not mapped to unknown`() = runTest {
        val cancelled = Job().apply { cancel() }
        var thrown: Throwable? = null
        try {
            withContext(cancelled) {
                processor.process(
                    TextRequest(
                        TextOperation.REGEX_MATCH,
                        "a".repeat(100_000),
                        TextOptions(regexPattern = "(a+)+$"),
                    ),
                )
            }
        } catch (error: Throwable) {
            thrown = error
        }

        assertTrue(thrown is CancellationException)
    }

    private fun assertOutput(
        operation: TextOperation,
        input: String,
        expected: String,
        options: TextOptions = TextOptions(),
    ) {
        assertEquals(TextResult.Success(expected), processor.processBlocking(TextRequest(operation, input, options)))
    }
}
