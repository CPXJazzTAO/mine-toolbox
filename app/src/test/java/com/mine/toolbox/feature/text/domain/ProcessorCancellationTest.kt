package com.mine.toolbox.feature.text.domain

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

class ProcessorCancellationTest {
    private val processor = DefaultTextProcessor()

    @Test
    fun `encoding and unicode loops stop when cancelled during processing`() = runTest {
        val requests = listOf(
            TextRequest(TextOperation.URL_ENCODE, "\u4F60".repeat(8_192)),
            TextRequest(TextOperation.URL_DECODE, "%E4%BD%A0".repeat(8_192)),
            TextRequest(TextOperation.HEX_ENCODE, "\u4F60".repeat(8_192)),
            TextRequest(TextOperation.HEX_DECODE, "e4bda0".repeat(8_192)),
            TextRequest(TextOperation.HTML_ESCAPE, "<&\">".repeat(8_192)),
            TextRequest(TextOperation.HTML_UNESCAPE, "&lt;&amp;&quot;&gt;".repeat(8_192)),
            TextRequest(TextOperation.UNICODE_ESCAPE, "A".repeat(8_192)),
            TextRequest(TextOperation.UNICODE_UNESCAPE, "\\u0041".repeat(8_192)),
        )

        requests.forEach { request ->
            assertStopsAfterCancellation(request)
        }
    }

    @Test
    fun `line transforms stop when cancelled during processing`() = runTest {
        val input = List(8_192) { index -> "line-${8_192 - index}" }.joinToString("\n")

        listOf(TextOperation.UNIQUE_LINES, TextOperation.SORT_LINES).forEach { operation ->
            assertStopsAfterCancellation(TextRequest(operation, input))
        }
    }

    @Test
    fun `regex matching stops when cancelled after matching begins`() = runTest {
        assertStopsAfterCancellation(
            TextRequest(
                operation = TextOperation.REGEX_MATCH,
                input = "a ".repeat(8_192),
                options = TextOptions(regexPattern = "a"),
            ),
        )
    }

    private suspend fun CoroutineScope.assertStopsAfterCancellation(request: TextRequest) {
        val processing = async(start = CoroutineStart.UNDISPATCHED) {
            processor.process(request)
        }

        assertTrue(
            "${request.operation} completed without exposing a cooperative cancellation checkpoint",
            processing.isActive,
        )
        processing.cancel()

        val failure = runCatching { processing.await() }.exceptionOrNull()
        assertTrue(
            "${request.operation} did not terminate with cancellation",
            failure is CancellationException,
        )
        assertTrue(
            "${request.operation} remained active after cancellation",
            processing.isCancelled,
        )
    }
}
