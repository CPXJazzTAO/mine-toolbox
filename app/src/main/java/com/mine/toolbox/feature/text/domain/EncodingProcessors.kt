package com.mine.toolbox.feature.text.domain

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

class DefaultTextProcessor : TextProcessor {
    override suspend fun process(request: TextRequest): TextResult {
        return try {
            currentCoroutineContext().ensureActive()
            val result = when (request.operation) {
                TextOperation.BASE64_ENCODE -> success(Base64.getEncoder().encodeToString(request.input.utf8Bytes()))
                TextOperation.BASE64_DECODE -> success(request.input.decodeBase64())
                TextOperation.URL_ENCODE -> success(request.input.encodeUrlComponent())
                TextOperation.URL_DECODE -> success(request.input.decodeUrlComponent())
                TextOperation.HEX_ENCODE -> success(request.input.utf8Bytes().toLowercaseHex())
                TextOperation.HEX_DECODE -> success(request.input.decodeHex().decodeUtf8Strict())
                TextOperation.HTML_ESCAPE -> success(request.input.escapeHtml())
                TextOperation.HTML_UNESCAPE -> success(request.input.unescapeHtml())
                TextOperation.UNICODE_ESCAPE -> success(request.input.escapeUnicode())
                TextOperation.UNICODE_UNESCAPE -> success(request.input.unescapeUnicode())
                TextOperation.MD5 -> success(request.input.hash("MD5"))
                TextOperation.SHA1 -> success(request.input.hash("SHA-1"))
                TextOperation.SHA256 -> success(request.input.hash("SHA-256"))
                TextOperation.SHA512 -> success(request.input.hash("SHA-512"))
                TextOperation.JSON_PRETTY,
                TextOperation.JSON_MINIFY,
                TextOperation.JWT_DECODE,
                TextOperation.TIMESTAMP_TO_DATE,
                TextOperation.DATE_TO_TIMESTAMP,
                -> processStructured(request)
                TextOperation.UPPERCASE,
                TextOperation.LOWERCASE,
                TextOperation.CAPITALIZE,
                TextOperation.UNIQUE_LINES,
                TextOperation.SORT_LINES,
                TextOperation.REGEX_MATCH,
                -> processText(request)
            }
            currentCoroutineContext().ensureActive()
            result
        } catch (error: CancellationException) {
            throw error
        } catch (_: IllegalArgumentException) {
            TextResult.Failure(errorFor(request.operation))
        } catch (_: Exception) {
            TextResult.Failure(TextError.UNKNOWN)
        }
    }
}

private fun success(output: String) = TextResult.Success(output)

private fun errorFor(operation: TextOperation): TextError = if (operation == TextOperation.BASE64_DECODE) {
    TextError.INVALID_BASE64
} else if (operation == TextOperation.URL_DECODE) {
    TextError.INVALID_URL
} else if (operation == TextOperation.HEX_DECODE) {
    TextError.INVALID_HEX
} else if (operation == TextOperation.UNICODE_UNESCAPE) {
    TextError.INVALID_UNICODE
} else {
    TextError.UNKNOWN
}

internal fun String.utf8Bytes(): ByteArray = toByteArray(StandardCharsets.UTF_8)

internal fun ByteArray.decodeUtf8Strict(): String = try {
    StandardCharsets.UTF_8
        .newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(this))
        .toString()
} catch (_: CharacterCodingException) {
    throw IllegalArgumentException()
}

private fun String.decodeBase64(): String {
    require(length % 4 == 0)
    require(matches(Regex("(?:[A-Za-z0-9+/]{4})*(?:[A-Za-z0-9+/]{2}==|[A-Za-z0-9+/]{3}=)?")))
    val decoded = Base64.getDecoder().decode(this)
    require(Base64.getEncoder().encodeToString(decoded) == this)
    return decoded.decodeUtf8Strict()
}

private fun String.encodeUrlComponent(): String = buildString {
    for (byte in utf8Bytes()) {
        val value = byte.toInt() and 0xff
        if (value.isRfc3986Unreserved()) {
            append(value.toChar())
        } else {
            append('%')
            append(HEX_DIGITS[value ushr 4])
            append(HEX_DIGITS[value and 0x0f])
        }
    }
}

private fun String.decodeUrlComponent(): String {
    val encoded = utf8Bytes()
    val decoded = ByteArrayOutputStream(encoded.size)
    var index = 0
    while (index < encoded.size) {
        val value = encoded[index].toInt() and 0xff
        if (value == '%'.code) {
            require(index + 2 < encoded.size)
            val high = Character.digit(encoded[index + 1].toInt().toChar(), 16)
            val low = Character.digit(encoded[index + 2].toInt().toChar(), 16)
            require(high >= 0 && low >= 0)
            decoded.write((high shl 4) or low)
            index += 3
        } else {
            decoded.write(value)
            index += 1
        }
    }
    return decoded.toByteArray().decodeUtf8Strict()
}

private fun Int.isRfc3986Unreserved(): Boolean =
    this in 'a'.code..'z'.code ||
        this in 'A'.code..'Z'.code ||
        this in '0'.code..'9'.code ||
        this == '-'.code ||
        this == '.'.code ||
        this == '_'.code ||
        this == '~'.code

internal fun ByteArray.toLowercaseHex(): String = joinToString("") { byte ->
    "%02x".format(Locale.ROOT, byte.toInt() and 0xff)
}

private fun String.decodeHex(): ByteArray {
    require(length % 2 == 0)
    return ByteArray(length / 2) { index ->
        val high = Character.digit(this[index * 2], 16)
        val low = Character.digit(this[index * 2 + 1], 16)
        require(high >= 0 && low >= 0)
        ((high shl 4) or low).toByte()
    }
}

private fun String.escapeHtml(): String = replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")
    .replace("'", "&#39;")

private fun String.unescapeHtml(): String = replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&quot;", "\"")
    .replace("&#39;", "'")
    .replace("&amp;", "&")

private fun String.escapeUnicode(): String = buildString(length * 6) {
    this@escapeUnicode.forEach { codeUnit ->
        append("\\u%04X".format(Locale.ROOT, codeUnit.code))
    }
}

private fun String.unescapeUnicode(): String = buildString {
    var index = 0
    while (index < this@unescapeUnicode.length) {
        if (this@unescapeUnicode.startsWith("\\u", index)) {
            val codeUnit = this@unescapeUnicode.parseUnicodeCodeUnit(index)
            if (codeUnit.isHighSurrogate()) {
                val lowIndex = index + UNICODE_ESCAPE_LENGTH
                require(this@unescapeUnicode.startsWith("\\u", lowIndex))
                val lowCodeUnit = this@unescapeUnicode.parseUnicodeCodeUnit(lowIndex)
                require(lowCodeUnit.isLowSurrogate())
                append(codeUnit)
                append(lowCodeUnit)
                index += UNICODE_ESCAPE_LENGTH * 2
            } else {
                require(!codeUnit.isLowSurrogate())
                append(codeUnit)
                index += UNICODE_ESCAPE_LENGTH
            }
        } else {
            val codeUnit = this@unescapeUnicode[index]
            require(!codeUnit.isSurrogate())
            append(codeUnit)
            index += 1
        }
    }
}

private fun String.parseUnicodeCodeUnit(escapeStart: Int): Char {
    val digitsStart = escapeStart + 2
    require(digitsStart + 4 <= length)
    return substring(digitsStart, digitsStart + 4)
        .toIntOrNull(16)
        ?.toChar()
        ?: throw IllegalArgumentException()
}

private fun Char.isSurrogate(): Boolean = isHighSurrogate() || isLowSurrogate()

private fun Char.isHighSurrogate(): Boolean = code in Character.MIN_HIGH_SURROGATE.code..
    Character.MAX_HIGH_SURROGATE.code

private fun Char.isLowSurrogate(): Boolean = code in Character.MIN_LOW_SURROGATE.code..
    Character.MAX_LOW_SURROGATE.code

private const val UNICODE_ESCAPE_LENGTH = 6
private const val HEX_DIGITS = "0123456789ABCDEF"
