package com.mine.toolbox.feature.text.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class EncodingProcessorsTest {
    private val processor = DefaultTextProcessor()

    @Test
    fun `base64 round trips unicode`() {
        val encoded = processor.processBlocking(TextRequest(TextOperation.BASE64_ENCODE, "你好"))
        assertEquals(TextResult.Success("5L2g5aW9"), encoded)
        assertEquals(
            TextResult.Success("你好"),
            processor.processBlocking(TextRequest(TextOperation.BASE64_DECODE, "5L2g5aW9")),
        )
    }

    @Test
    fun `base64 decoding requires canonical padding and valid utf8`() {
        assertEquals(
            TextResult.Success(""),
            processor.processBlocking(TextRequest(TextOperation.BASE64_DECODE, "")),
        )
        listOf(
            "YQ",
            "YQ=",
            "YQ===",
            "YQ==\n",
            "/w==",
        ).forEach { invalid ->
            assertEquals(
                "Expected strict rejection for $invalid",
                TextResult.Failure(TextError.INVALID_BASE64),
                processor.processBlocking(TextRequest(TextOperation.BASE64_DECODE, invalid)),
            )
        }
    }

    @Test
    fun `invalid base64 is typed failure`() {
        assertEquals(
            TextResult.Failure(TextError.INVALID_BASE64),
            processor.processBlocking(TextRequest(TextOperation.BASE64_DECODE, "not base64!")),
        )
    }

    @Test
    fun `url uses rfc 3986 component semantics`() {
        assertEquals(
            TextResult.Success("hello%20%E4%BD%A0%E5%A5%BD%2B~"),
            processor.processBlocking(TextRequest(TextOperation.URL_ENCODE, "hello 你好+~")),
        )
        assertEquals(
            TextResult.Success("hello 你好+~"),
            processor.processBlocking(
                TextRequest(
                    TextOperation.URL_DECODE,
                    "hello%20%E4%BD%A0%E5%A5%BD%2B~",
                ),
            ),
        )
        assertEquals(
            TextResult.Success("a+b"),
            processor.processBlocking(TextRequest(TextOperation.URL_DECODE, "a+b")),
        )
    }

    @Test
    fun `invalid url is typed failure`() {
        assertEquals(
            TextResult.Failure(TextError.INVALID_URL),
            processor.processBlocking(TextRequest(TextOperation.URL_DECODE, "%ZZ")),
        )
    }

    @Test
    fun `hex encodes utf8 bytes and decodes case insensitively`() {
        assertEquals(
            TextResult.Success("e4bda0e5a5bd"),
            processor.processBlocking(TextRequest(TextOperation.HEX_ENCODE, "你好")),
        )
        assertEquals(
            TextResult.Success("你好"),
            processor.processBlocking(TextRequest(TextOperation.HEX_DECODE, "E4BDA0E5A5BD")),
        )
    }

    @Test
    fun `hex decoding rejects malformed utf8 bytes`() {
        assertEquals(
            TextResult.Failure(TextError.INVALID_HEX),
            processor.processBlocking(TextRequest(TextOperation.HEX_DECODE, "ff")),
        )
    }

    @Test
    fun `invalid hex is typed failure`() {
        assertEquals(
            TextResult.Failure(TextError.INVALID_HEX),
            processor.processBlocking(TextRequest(TextOperation.HEX_DECODE, "ABC")),
        )
    }

    @Test
    fun `html escaping preserves entity ordering`() {
        assertEquals(
            TextResult.Success("&lt;&amp;&quot;&#39;&gt;"),
            processor.processBlocking(TextRequest(TextOperation.HTML_ESCAPE, "<&\"'>")),
        )
        assertEquals(
            TextResult.Success("&lt;"),
            processor.processBlocking(TextRequest(TextOperation.HTML_UNESCAPE, "&amp;lt;")),
        )
    }

    @Test
    fun `unicode escaping round trips supplementary code points`() {
        val escaped = processor.processBlocking(TextRequest(TextOperation.UNICODE_ESCAPE, "A你好😀"))
        assertEquals(TextResult.Success("\\u0041\\u4F60\\u597D\\uD83D\\uDE00"), escaped)
        assertEquals(
            TextResult.Success("A你好😀"),
            processor.processBlocking(
                TextRequest(
                    TextOperation.UNICODE_UNESCAPE,
                    "\\u0041\\u4F60\\u597D\\uD83D\\uDE00",
                ),
            ),
        )
    }

    @Test
    fun `unicode decoding rejects nonstandard and unpaired surrogate escapes`() {
        listOf(
            "\\u{1F600}",
            "\\uD83D",
            "\\uDE00",
            "\\uDE00\\uD83D",
            "\\uD83D\\u0041",
        ).forEach { invalid ->
            assertEquals(
                "Expected invalid Unicode failure for $invalid",
                TextResult.Failure(TextError.INVALID_UNICODE),
                processor.processBlocking(TextRequest(TextOperation.UNICODE_UNESCAPE, invalid)),
            )
        }
    }
}
