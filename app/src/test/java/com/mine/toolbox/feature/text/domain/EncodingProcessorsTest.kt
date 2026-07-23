package com.mine.toolbox.feature.text.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class EncodingProcessorsTest {
    private val processor = DefaultTextProcessor()

    @Test
    fun `base64 round trips unicode`() {
        val encoded = processor.process(TextRequest(TextOperation.BASE64_ENCODE, "你好"))
        assertEquals(TextResult.Success("5L2g5aW9"), encoded)
        assertEquals(
            TextResult.Success("你好"),
            processor.process(TextRequest(TextOperation.BASE64_DECODE, "5L2g5aW9")),
        )
    }

    @Test
    fun `invalid base64 is typed failure`() {
        assertEquals(
            TextResult.Failure(TextError.INVALID_BASE64),
            processor.process(TextRequest(TextOperation.BASE64_DECODE, "not base64!")),
        )
    }

    @Test
    fun `url encodes and decodes utf8`() {
        assertEquals(
            TextResult.Success("hello+%E4%BD%A0%E5%A5%BD"),
            processor.process(TextRequest(TextOperation.URL_ENCODE, "hello 你好")),
        )
        assertEquals(
            TextResult.Success("hello 你好"),
            processor.process(TextRequest(TextOperation.URL_DECODE, "hello+%E4%BD%A0%E5%A5%BD")),
        )
    }

    @Test
    fun `invalid url is typed failure`() {
        assertEquals(
            TextResult.Failure(TextError.INVALID_URL),
            processor.process(TextRequest(TextOperation.URL_DECODE, "%ZZ")),
        )
    }

    @Test
    fun `hex encodes utf8 bytes and decodes case insensitively`() {
        assertEquals(
            TextResult.Success("e4bda0e5a5bd"),
            processor.process(TextRequest(TextOperation.HEX_ENCODE, "你好")),
        )
        assertEquals(
            TextResult.Success("你好"),
            processor.process(TextRequest(TextOperation.HEX_DECODE, "E4BDA0E5A5BD")),
        )
    }

    @Test
    fun `invalid hex is typed failure`() {
        assertEquals(
            TextResult.Failure(TextError.INVALID_HEX),
            processor.process(TextRequest(TextOperation.HEX_DECODE, "ABC")),
        )
    }

    @Test
    fun `html escaping preserves entity ordering`() {
        assertEquals(
            TextResult.Success("&lt;&amp;&quot;&#39;&gt;"),
            processor.process(TextRequest(TextOperation.HTML_ESCAPE, "<&\"'>")),
        )
        assertEquals(
            TextResult.Success("&lt;"),
            processor.process(TextRequest(TextOperation.HTML_UNESCAPE, "&amp;lt;")),
        )
    }

    @Test
    fun `unicode escaping round trips supplementary code points`() {
        val escaped = processor.process(TextRequest(TextOperation.UNICODE_ESCAPE, "A你好😀"))
        assertEquals(TextResult.Success("\\u0041\\u4F60\\u597D\\u{1F600}"), escaped)
        assertEquals(
            TextResult.Success("A你好😀"),
            processor.process(TextRequest(TextOperation.UNICODE_UNESCAPE, "\\u0041\\u4F60\\u597D\\u{1F600}")),
        )
    }

    @Test
    fun `invalid unicode escape is typed failure`() {
        assertEquals(
            TextResult.Failure(TextError.INVALID_UNICODE),
            processor.process(TextRequest(TextOperation.UNICODE_UNESCAPE, "\\u{110000}")),
        )
    }
}
