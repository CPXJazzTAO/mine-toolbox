package com.mine.toolbox.feature.text.domain

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.Locale

class DefaultTextProcessor : TextProcessor {
    override fun process(request: TextRequest): TextResult = try {
        when (request.operation) {
            TextOperation.BASE64_ENCODE -> success(Base64.getEncoder().encodeToString(request.input.utf8Bytes()))
            TextOperation.BASE64_DECODE -> success(Base64.getDecoder().decode(request.input).utf8String())
            TextOperation.URL_ENCODE -> success(URLEncoder.encode(request.input, Charsets.UTF_8.name()))
            TextOperation.URL_DECODE -> success(URLDecoder.decode(request.input, Charsets.UTF_8.name()))
            TextOperation.HEX_ENCODE -> success(request.input.utf8Bytes().toLowercaseHex())
            TextOperation.HEX_DECODE -> success(request.input.decodeHex().utf8String())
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
    } catch (_: IllegalArgumentException) {
        TextResult.Failure(errorFor(request.operation))
    } catch (_: Exception) {
        TextResult.Failure(TextError.UNKNOWN)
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

private fun ByteArray.utf8String(): String = toString(StandardCharsets.UTF_8)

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

private fun String.escapeUnicode(): String = buildString {
    this@escapeUnicode.codePoints().forEach { codePoint ->
        if (codePoint <= 0xffff) {
            append("\\u%04X".format(Locale.ROOT, codePoint))
        } else {
            append("\\u{%X}".format(Locale.ROOT, codePoint))
        }
    }
}

private fun String.unescapeUnicode(): String = buildString {
    var index = 0
    while (index < this@unescapeUnicode.length) {
        if (this@unescapeUnicode.startsWith("\\u", index)) {
            val start = index + 2
            if (start < this@unescapeUnicode.length && this@unescapeUnicode[start] == '{') {
                val end = this@unescapeUnicode.indexOf('}', start + 1)
                require(end > start + 1)
                appendCodePoint(this@unescapeUnicode.substring(start + 1, end).parseCodePoint())
                index = end + 1
            } else {
                require(start + 4 <= this@unescapeUnicode.length)
                appendCodePoint(this@unescapeUnicode.substring(start, start + 4).parseCodePoint())
                index = start + 4
            }
        } else {
            append(this@unescapeUnicode[index])
            index += 1
        }
    }
}

private fun String.parseCodePoint(): Int {
    val codePoint = toIntOrNull(16) ?: throw IllegalArgumentException()
    require(codePoint in Character.MIN_CODE_POINT..Character.MAX_CODE_POINT)
    require(codePoint !in Character.MIN_SURROGATE.code..Character.MAX_SURROGATE.code)
    return codePoint
}
