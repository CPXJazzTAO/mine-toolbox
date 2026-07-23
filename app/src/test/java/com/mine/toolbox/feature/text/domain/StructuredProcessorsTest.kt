package com.mine.toolbox.feature.text.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StructuredProcessorsTest {
    private val processor = DefaultTextProcessor()

    @Test
    fun `jwt exposes payload but never claims verification`() {
        val token = "eyJhbGciOiJub25lIn0.eyJzdWIiOiIxMjMifQ.signature"
        val result = processor.process(TextRequest(TextOperation.JWT_DECODE, token)) as TextResult.Success

        assertTrue(result.output.contains("\"sub\": \"123\""))
        assertEquals("false", result.metadata["signatureVerified"])
    }

    @Test
    fun `invalid json returns typed failure`() {
        assertEquals(
            TextError.INVALID_JSON,
            (processor.process(TextRequest(TextOperation.JSON_PRETTY, "{]")) as TextResult.Failure).error,
        )
    }

    @Test
    fun `json pretty and minify preserve structured content`() {
        assertEquals(
            TextResult.Success("{\n  \"name\": \"Ada\",\n  \"items\": [\n    1,\n    2\n  ]\n}"),
            processor.process(TextRequest(TextOperation.JSON_PRETTY, "{\"name\":\"Ada\",\"items\":[1,2]}")),
        )
        assertEquals(
            TextResult.Success("{\"name\":\"Ada\",\"items\":[1,2]}"),
            processor.process(TextRequest(TextOperation.JSON_MINIFY, "{ \"name\" : \"Ada\", \"items\" : [1, 2] }")),
        )
    }

    @Test
    fun `json processors preserve unicode content`() {
        assertEquals(
            TextResult.Success("{\n  \"message\": \"你好😀\"\n}"),
            processor.process(TextRequest(TextOperation.JSON_PRETTY, "{\"message\":\"你好😀\"}")),
        )
        assertEquals(
            TextResult.Success("{\"message\":\"你好😀\"}"),
            processor.process(TextRequest(TextOperation.JSON_MINIFY, "{ \"message\" : \"你好😀\" }")),
        )
    }

    @Test
    fun `unicode jwt payload is decoded without signature verification`() {
        val token = "eyJhbGciOiJub25lIn0.eyJzdWIiOiLkvaDlpb0ifQ.signature"
        val result = processor.process(TextRequest(TextOperation.JWT_DECODE, token)) as TextResult.Success

        assertTrue(result.output.contains("\"sub\": \"你好\""))
        assertEquals("false", result.metadata["signatureVerified"])
    }

    @Test
    fun `empty structured input returns typed failures`() {
        assertEquals(
            TextResult.Failure(TextError.INVALID_JSON),
            processor.process(TextRequest(TextOperation.JSON_PRETTY, "")),
        )
        assertEquals(
            TextResult.Failure(TextError.INVALID_JSON),
            processor.process(TextRequest(TextOperation.JSON_MINIFY, "")),
        )
        assertEquals(
            TextResult.Failure(TextError.INVALID_JWT),
            processor.process(TextRequest(TextOperation.JWT_DECODE, "")),
        )
    }

    @Test
    fun `invalid jwt is a typed failure`() {
        assertEquals(
            TextResult.Failure(TextError.INVALID_JWT),
            processor.process(TextRequest(TextOperation.JWT_DECODE, "not.a.jwt.extra")),
        )
    }

    @Test
    fun `jwt timestamp claims are rendered as instants`() {
        val token = "eyJhbGciOiJub25lIn0.eyJleHAiOjAsImlhdCI6MSwibmJmIjoyfQ.signature"
        val result = processor.process(TextRequest(TextOperation.JWT_DECODE, token)) as TextResult.Success

        assertEquals("1970-01-01T00:00:00Z", result.metadata["exp"])
        assertEquals("1970-01-01T00:00:01Z", result.metadata["iat"])
        assertEquals("1970-01-01T00:00:02Z", result.metadata["nbf"])
    }

    @Test
    fun `timestamps support seconds and milliseconds in configured timezone`() {
        val utc = TextOptions(timezoneId = "UTC")
        assertEquals(
            TextResult.Success("1970-01-01 00:00:00"),
            processor.process(TextRequest(TextOperation.TIMESTAMP_TO_DATE, "0000000000", utc)),
        )
        assertEquals(
            TextResult.Success("1970-01-01 00:00:01"),
            processor.process(TextRequest(TextOperation.TIMESTAMP_TO_DATE, "0000000001000", utc)),
        )
        assertEquals(
            TextResult.Success("1969-12-31 23:59:59"),
            processor.process(TextRequest(TextOperation.TIMESTAMP_TO_DATE, "-0000000001", utc)),
        )
        assertEquals(
            TextResult.Success("0"),
            processor.process(TextRequest(TextOperation.DATE_TO_TIMESTAMP, "1970-01-01 00:00:00", utc)),
        )
    }

    @Test
    fun `invalid timestamp and date are typed failures`() {
        assertEquals(
            TextResult.Failure(TextError.INVALID_TIMESTAMP),
            processor.process(TextRequest(TextOperation.TIMESTAMP_TO_DATE, "123")),
        )
        assertEquals(
            TextResult.Failure(TextError.INVALID_DATE),
            processor.process(TextRequest(TextOperation.DATE_TO_TIMESTAMP, "not a date")),
        )
    }
}
