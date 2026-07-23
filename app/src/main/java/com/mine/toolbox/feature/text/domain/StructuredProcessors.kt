package com.mine.toolbox.feature.text.domain

import java.time.Instant
import java.time.ZoneId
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
} catch (_: SerializationException) {
    TextResult.Failure(TextError.INVALID_JSON)
}

private fun decodeJwt(input: String): TextResult = try {
    val segments = input.split('.', limit = 4)
    require(segments.size == 3)
    val header = prettyJson.parseToJsonElement(decodeBase64Url(segments[0]))
    val payload = prettyJson.parseToJsonElement(decodeBase64Url(segments[1]))
    val metadata = linkedMapOf("signatureVerified" to "false")
    payload.jwtTimeMetadata().forEach { (key, value) -> metadata[key] = value }
    TextResult.Success(
        output = "Header:\n${prettyJson.encodeToString(JsonElement.serializer(), header)}\n\n" +
            "Payload:\n${prettyJson.encodeToString(JsonElement.serializer(), payload)}",
        metadata = metadata,
    )
} catch (_: Exception) {
    TextResult.Failure(TextError.INVALID_JWT)
}

private fun decodeBase64Url(segment: String): String = Base64.getUrlDecoder()
    .decode(segment)
    .toString(Charsets.UTF_8)

private fun JsonElement.jwtTimeMetadata(): Map<String, String> {
    val payload = this as? JsonObject ?: return emptyMap()
    return listOf("exp", "iat", "nbf").mapNotNull { claim ->
        val value = payload[claim]?.jsonPrimitive ?: return@mapNotNull null
        val seconds = if (value.isString) null else value.longOrNull
        seconds?.let { claim to Instant.ofEpochSecond(it).toString() }
    }.toMap()
}

private fun timestampToDate(input: String, options: TextOptions): TextResult = try {
    require(input.matches(Regex("-?\\d{10}|-?\\d{13}")))
    val instant = if (input.removePrefix("-").length == 10) {
        Instant.ofEpochSecond(input.toLong())
    } else {
        Instant.ofEpochMilli(input.toLong())
    }
    TextResult.Success(dateFormatter.format(instant.atZone(options.zoneId())))
} catch (_: Exception) {
    TextResult.Failure(TextError.INVALID_TIMESTAMP)
}

private fun dateToTimestamp(input: String, options: TextOptions): TextResult = try {
    val localDateTime = java.time.LocalDateTime.parse(input, dateFormatter)
    TextResult.Success(localDateTime.atZone(options.zoneId()).toEpochSecond().toString())
} catch (_: Exception) {
    TextResult.Failure(TextError.INVALID_DATE)
}

private fun TextOptions.zoneId(): ZoneId = timezoneId?.let(ZoneId::of) ?: ZoneId.systemDefault()
