package com.mine.toolbox.feature.text

import com.mine.toolbox.feature.text.domain.REGEX_OUTPUT_BYTE_LIMIT
import com.mine.toolbox.feature.text.domain.RegexTextResult
import java.util.Locale

internal data class RegexResultLabels(
    val match: String,
    val range: String,
    val value: String,
    val group: String,
    val truncated: String,
)

internal data class RenderedText(
    val text: String,
    val truncatedByOutputLimit: Boolean = false,
)

internal fun formatRegexResult(
    result: RegexTextResult,
    labels: RegexResultLabels,
): RenderedText {
    val noticeBytes = labels.truncated.toByteArray(Charsets.UTF_8).size
    val separatorBytes = 2
    val contentLimit = (REGEX_OUTPUT_BYTE_LIMIT - noticeBytes - separatorBytes).coerceAtLeast(0)
    val builder = Utf8LimitedBuilder(contentLimit)

    result.matches.forEachIndexed { matchIndex, match ->
        if (matchIndex > 0 && !builder.append("\n\n")) return@forEachIndexed
        if (!builder.append(String.format(Locale.ROOT, labels.match, matchIndex + 1))) {
            return@forEachIndexed
        }
        if (!builder.append("\n")) return@forEachIndexed
        if (!builder.append(String.format(Locale.ROOT, labels.range, match.start, match.endExclusive))) {
            return@forEachIndexed
        }
        if (!builder.append("\n")) return@forEachIndexed
        if (!builder.append(String.format(Locale.ROOT, labels.value, match.value.value))) {
            return@forEachIndexed
        }
        match.groups.forEach { group ->
            if (!builder.append("\n")) return@forEach
            val value = group.value?.value.orEmpty()
            if (!builder.append(String.format(Locale.ROOT, labels.group, group.index, value))) {
                return@forEach
            }
        }
    }

    val truncated = builder.truncated ||
        result.truncatedByMatchLimit ||
        result.truncatedByOutputLimit ||
        result.truncatedGroups
    val text = if (truncated) {
        buildString {
            append(builder.value())
            if (isNotEmpty()) append("\n\n")
            append(labels.truncated)
        }
    } else {
        builder.value()
    }
    return RenderedText(
        text = text,
        truncatedByOutputLimit = builder.truncated || result.truncatedByOutputLimit,
    )
}

private class Utf8LimitedBuilder(
    private val maxBytes: Int,
) {
    private val builder = StringBuilder()
    private var usedBytes = 0
    var truncated: Boolean = false
        private set

    fun append(value: String): Boolean {
        if (truncated) return false
        var index = 0
        while (index < value.length) {
            val codePoint = value.codePointAt(index)
            val byteCount = codePoint.utf8ByteCount()
            if (usedBytes + byteCount > maxBytes) {
                truncated = true
                return false
            }
            builder.appendCodePoint(codePoint)
            usedBytes += byteCount
            index += Character.charCount(codePoint)
        }
        return true
    }

    fun value(): String = builder.toString()
}

private fun Int.utf8ByteCount(): Int = when {
    this <= 0x7f -> 1
    this <= 0x7ff -> 2
    this <= 0xffff -> 3
    else -> 4
}
