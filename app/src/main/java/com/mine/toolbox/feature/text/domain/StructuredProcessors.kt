package com.mine.toolbox.feature.text.domain

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Base64
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

@OptIn(ExperimentalSerializationApi::class)
private val prettyJson = Json {
    prettyPrint = true
    prettyPrintIndent = "  "
}

private val compactJson = Json

private val dateFormatter = DateTimeFormatter
    .ofPattern("uuuu-MM-dd HH:mm:ss")
    .withResolverStyle(ResolverStyle.STRICT)

private val jsonOffsetPattern = Regex("""\boffset\s+(\d+)\b""", RegexOption.IGNORE_CASE)
private val base64UrlPattern = Regex("[A-Za-z0-9_-]+")

internal fun processStructured(request: TextRequest): TextResult = when (request.operation) {
    TextOperation.JSON_PRETTY -> formatJson(request.input, prettyJson)
    TextOperation.JSON_MINIFY -> formatJson(request.input, compactJson)
    TextOperation.JWT_DECODE -> decodeJwt(request.input)
    TextOperation.TIMESTAMP_TO_DATE -> timestampToDate(request.input, request.options)
    TextOperation.DATE_TO_TIMESTAMP -> dateToTimestamp(request.input, request.options)
    else -> TextResult.Failure(TextError.UNKNOWN)
}

private fun formatJson(input: String, json: Json): TextResult = try {
    val element = json.parseToJsonElement(input)
    TextResult.Success(json.encodeToString(JsonElement.serializer(), element))
} catch (error: SerializationException) {
    TextResult.Failure(
        error = TextError.INVALID_JSON,
        detail = error.safeJsonDetail(),
    )
}

private fun SerializationException.safeJsonDetail(): TextErrorDetail.JsonSyntax {
    val diagnostic = message.orEmpty()
    val offset = jsonOffsetPattern.find(diagnostic)?.groupValues?.get(1)?.toIntOrNull()
    val reason = when {
        diagnostic.contains("end of input", ignoreCase = true) ||
            diagnostic.contains("eof", ignoreCase = true) -> JsonSyntaxReason.UNEXPECTED_END
        diagnostic.contains("escape", ignoreCase = true) -> JsonSyntaxReason.INVALID_ESCAPE
        diagnostic.contains("trailing", ignoreCase = true) ||
            diagnostic.contains("expected eof", ignoreCase = true) -> JsonSyntaxReason.TRAILING_CONTENT
        diagnostic.isBlank() -> JsonSyntaxReason.MALFORMED
        else -> JsonSyntaxReason.UNEXPECTED_TOKEN
    }
    return TextErrorDetail.JsonSyntax(offset = offset, reason = reason)
}

private fun decodeJwt(input: String): TextResult = try {
    val segments = input.split('.', limit = 4)
    require(segments.size == 3)
    val header = prettyJson.parseToJsonElement(decodeBase64UrlText(segments[0]))
    val payload = prettyJson.parseToJsonElement(decodeBase64UrlText(segments[1]))
    val signaturePresent = segments[2].isNotEmpty()
    if (signaturePresent) decodeBase64UrlBytes(segments[2])

    TextResult.Success(
        output = "",
        structured = JwtTextResult(
            header = prettyJson.encodeToString(JsonElement.serializer(), header),
            payload = prettyJson.encodeToString(JsonElement.serializer(), payload),
            signaturePresent = signaturePresent,
            signatureVerified = false,
            timeClaims = payload.jwtTimeMetadata(),
        ),
    )
} catch (_: Exception) {
    TextResult.Failure(TextError.INVALID_JWT)
}

private fun decodeBase64UrlText(segment: String): String =
    decodeBase64UrlBytes(segment).decodeUtf8Strict()

private fun decodeBase64UrlBytes(segment: String): ByteArray {
    require(segment.isNotEmpty())
    require(segment.matches(base64UrlPattern))
    require(segment.length % 4 != 1)
    val padded = segment + "=".repeat((4 - segment.length % 4) % 4)
    val decoded = Base64.getUrlDecoder().decode(padded)
    require(Base64.getUrlEncoder().withoutPadding().encodeToString(decoded) == segment)
    return decoded
}

private fun JsonElement.jwtTimeMetadata(): Map<JwtTimeClaim, String> {
    val payload = this as? JsonObject ?: return emptyMap()
    return listOf(
        "exp" to JwtTimeClaim.EXPIRATION,
        "iat" to JwtTimeClaim.ISSUED_AT,
        "nbf" to JwtTimeClaim.NOT_BEFORE,
    ).mapNotNull { (claimName, claim) ->
        val value = payload[claimName]?.jsonPrimitive ?: return@mapNotNull null
        val seconds = if (value.isString) null else value.longOrNull
        seconds?.let { claim to Instant.ofEpochSecond(it).toString() }
    }.toMap()
}

private fun timestampToDate(input: String, options: TextOptions): TextResult = try {
    val unsignedLength = input.removePrefix("-").length
    require(unsignedLength == 10 || unsignedLength == 13)
    require(input.removePrefix("-").all(Char::isDigit))
    val raw = input.toLong()
    val sourceUnit: TimestampUnit
    val instant: Instant
    if (unsignedLength == 10) {
        sourceUnit = TimestampUnit.SECONDS
        instant = Instant.ofEpochSecond(raw)
    } else {
        sourceUnit = TimestampUnit.MILLISECONDS
        instant = Instant.ofEpochMilli(raw)
    }
    val zoneId = options.zoneId()
    TextResult.Success(
        output = "",
        structured = TimestampTextResult(
            direction = TimestampDirection.TO_DATE,
            localDateTime = dateFormatter.format(instant.atZone(zoneId)),
            utcDateTime = dateFormatter.format(instant.atZone(ZoneOffset.UTC)),
            zoneId = zoneId.id,
            epochSeconds = instant.epochSecond,
            sourceUnit = sourceUnit,
        ),
    )
} catch (_: Exception) {
    TextResult.Failure(TextError.INVALID_TIMESTAMP)
}

private fun dateToTimestamp(input: String, options: TextOptions): TextResult = try {
    val localDateTime = LocalDateTime.parse(input, dateFormatter)
    val zoneId = options.zoneId()
    val validOffsets = zoneId.rules.getValidOffsets(localDateTime)
    require(validOffsets.size == 1)
    val zonedDateTime = ZonedDateTime.ofStrict(localDateTime, validOffsets.single(), zoneId)
    val instant = zonedDateTime.toInstant()
    TextResult.Success(
        output = "",
        structured = TimestampTextResult(
            direction = TimestampDirection.TO_TIMESTAMP,
            localDateTime = dateFormatter.format(zonedDateTime),
            utcDateTime = dateFormatter.format(instant.atZone(ZoneOffset.UTC)),
            zoneId = zoneId.id,
            epochSeconds = instant.epochSecond,
            sourceUnit = null,
        ),
    )
} catch (_: Exception) {
    TextResult.Failure(TextError.INVALID_DATE)
}

private fun TextOptions.zoneId(): ZoneId = timezoneId?.let(ZoneId::of) ?: ZoneId.systemDefault()
