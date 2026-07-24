package com.mine.toolbox.feature.text.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class StructuredProcessorsTest {
    private val processor = DefaultTextProcessor()

    @Test
    fun `jwt returns structured sections and never claims verification`() {
        val token = "eyJhbGciOiJub25lIn0.eyJzdWIiOiIxMjMifQ.c2ln"
        val result = processor.processBlocking(TextRequest(TextOperation.JWT_DECODE, token)) as TextResult.Success
        val jwt = result.structured as JwtTextResult

        assertEquals("", result.output)
        assertTrue(jwt.payload.contains("\"sub\": \"123\""))
        assertTrue(jwt.signaturePresent)
        assertFalse(jwt.signatureVerified)
    }

    @Test
    fun `invalid json returns typed failure`() {
        val failure = processor.processBlocking(
            TextRequest(TextOperation.JSON_PRETTY, "{]secret-user-input"),
        ) as TextResult.Failure

        assertEquals(TextError.INVALID_JSON, failure.error)
        assertEquals(
            TextErrorDetail.JsonSyntax(
                offset = 1,
                reason = JsonSyntaxReason.UNEXPECTED_TOKEN,
            ),
            failure.detail,
        )
        assertFalse(failure.detail.toString().contains("secret-user-input"))
    }

    @Test
    fun `json pretty and minify preserve structured content`() {
        assertEquals(
            TextResult.Success("{\n  \"name\": \"Ada\",\n  \"items\": [\n    1,\n    2\n  ]\n}"),
            processor.processBlocking(TextRequest(TextOperation.JSON_PRETTY, "{\"name\":\"Ada\",\"items\":[1,2]}")),
        )
        assertEquals(
            TextResult.Success("{\"name\":\"Ada\",\"items\":[1,2]}"),
            processor.processBlocking(TextRequest(TextOperation.JSON_MINIFY, "{ \"name\" : \"Ada\", \"items\" : [1, 2] }")),
        )
    }

    @Test
    fun `json processors preserve unicode content`() {
        assertEquals(
            TextResult.Success("{\n  \"message\": \"你好😀\"\n}"),
            processor.processBlocking(TextRequest(TextOperation.JSON_PRETTY, "{\"message\":\"你好😀\"}")),
        )
        assertEquals(
            TextResult.Success("{\"message\":\"你好😀\"}"),
            processor.processBlocking(TextRequest(TextOperation.JSON_MINIFY, "{ \"message\" : \"你好😀\" }")),
        )
    }

    @Test
    fun `unicode jwt payload is decoded without signature verification`() {
        val token = "eyJhbGciOiJub25lIn0.eyJzdWIiOiLkvaDlpb0ifQ.c2ln"
        val result = processor.processBlocking(TextRequest(TextOperation.JWT_DECODE, token)) as TextResult.Success
        val jwt = result.structured as JwtTextResult

        assertTrue(jwt.payload.contains("\"sub\": \"你好\""))
        assertTrue(jwt.signaturePresent)
        assertFalse(jwt.signatureVerified)
    }

    @Test
    fun `empty structured input returns typed failures`() {
        val prettyFailure = processor.processBlocking(TextRequest(TextOperation.JSON_PRETTY, "")) as TextResult.Failure
        val minifyFailure = processor.processBlocking(TextRequest(TextOperation.JSON_MINIFY, "")) as TextResult.Failure
        assertEquals(TextError.INVALID_JSON, prettyFailure.error)
        assertTrue(prettyFailure.detail is TextErrorDetail.JsonSyntax)
        assertEquals(TextError.INVALID_JSON, minifyFailure.error)
        assertTrue(minifyFailure.detail is TextErrorDetail.JsonSyntax)
        assertEquals(
            TextResult.Failure(TextError.INVALID_JWT),
            processor.processBlocking(TextRequest(TextOperation.JWT_DECODE, "")),
        )
    }

    @Test
    fun `invalid jwt is a typed failure`() {
        listOf(
            "not.a.jwt.extra",
            "eyJhbGciOiJub25lIn0.eyJzdWIiOiIxMjMifQ.%",
            "eyJhbGciOiJub25lIn0.eyJzdWIiOiIxMjMifQ.A",
            "eyJhbGciOiJub25lIn0.eyJzdWIiOiIxMjMifQ.c2ln==",
        ).forEach { invalid ->
            assertEquals(
                TextResult.Failure(TextError.INVALID_JWT),
                processor.processBlocking(TextRequest(TextOperation.JWT_DECODE, invalid)),
            )
        }
    }

    @Test
    fun `jwt accepts an empty signature and reports it absent`() {
        val token = "eyJhbGciOiJub25lIn0.eyJzdWIiOiIxMjMifQ."
        val result = processor.processBlocking(TextRequest(TextOperation.JWT_DECODE, token)) as TextResult.Success
        val jwt = result.structured as JwtTextResult

        assertFalse(jwt.signaturePresent)
        assertFalse(jwt.signatureVerified)
    }

    @Test
    fun `jwt timestamp claims are rendered as instants`() {
        val token = "eyJhbGciOiJub25lIn0.eyJleHAiOjAsImlhdCI6MSwibmJmIjoyfQ.c2ln"
        val result = processor.processBlocking(TextRequest(TextOperation.JWT_DECODE, token)) as TextResult.Success
        val jwt = result.structured as JwtTextResult

        assertEquals("1970-01-01T00:00:00Z", jwt.timeClaims[JwtTimeClaim.EXPIRATION])
        assertEquals("1970-01-01T00:00:01Z", jwt.timeClaims[JwtTimeClaim.ISSUED_AT])
        assertEquals("1970-01-01T00:00:02Z", jwt.timeClaims[JwtTimeClaim.NOT_BEFORE])
    }

    @Test
    fun `timestamps return local utc zone and unit metadata`() {
        val shanghai = TextOptions(timezoneId = "Asia/Shanghai")

        val seconds = processor.processBlocking(
            TextRequest(TextOperation.TIMESTAMP_TO_DATE, "0000000000", shanghai),
        ) as TextResult.Success
        assertEquals(
            TimestampTextResult(
                direction = TimestampDirection.TO_DATE,
                localDateTime = "1970-01-01 08:00:00",
                utcDateTime = "1970-01-01 00:00:00",
                zoneId = "Asia/Shanghai",
                epochSeconds = 0,
                sourceUnit = TimestampUnit.SECONDS,
            ),
            seconds.structured,
        )

        val milliseconds = processor.processBlocking(
            TextRequest(TextOperation.TIMESTAMP_TO_DATE, "0000000001000", shanghai),
        ) as TextResult.Success
        assertEquals(TimestampUnit.MILLISECONDS, (milliseconds.structured as TimestampTextResult).sourceUnit)

        val reverse = processor.processBlocking(
            TextRequest(TextOperation.DATE_TO_TIMESTAMP, "1970-01-01 08:00:00", shanghai),
        ) as TextResult.Success
        assertEquals(
            TimestampTextResult(
                direction = TimestampDirection.TO_TIMESTAMP,
                localDateTime = "1970-01-01 08:00:00",
                utcDateTime = "1970-01-01 00:00:00",
                zoneId = "Asia/Shanghai",
                epochSeconds = 0,
                sourceUnit = null,
            ),
            reverse.structured,
        )
    }

    @Test
    fun `timestamp default timezone is explicit and negative values are supported`() {
        val previous = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Honolulu"))
            val result = processor.processBlocking(
                TextRequest(TextOperation.TIMESTAMP_TO_DATE, "-0000000001"),
            ) as TextResult.Success
            val timestamp = result.structured as TimestampTextResult

            assertEquals("Pacific/Honolulu", timestamp.zoneId)
            assertEquals("1969-12-31 13:59:59", timestamp.localDateTime)
            assertEquals("1969-12-31 23:59:59", timestamp.utcDateTime)
            assertEquals(-1L, timestamp.epochSeconds)
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    @Test
    fun `invalid timestamp and date are typed failures`() {
        listOf("123", "9999999999999999999").forEach { invalid ->
            assertEquals(
                TextResult.Failure(TextError.INVALID_TIMESTAMP),
                processor.processBlocking(TextRequest(TextOperation.TIMESTAMP_TO_DATE, invalid)),
            )
        }
        listOf(
            "not a date" to TextOptions(),
            "2024-03-10 02:30:00" to TextOptions(timezoneId = "America/New_York"),
            "2024-11-03 01:30:00" to TextOptions(timezoneId = "America/New_York"),
        ).forEach { (invalid, options) ->
            assertEquals(
                TextResult.Failure(TextError.INVALID_DATE),
                processor.processBlocking(TextRequest(TextOperation.DATE_TO_TIMESTAMP, invalid, options)),
            )
        }
    }
}
