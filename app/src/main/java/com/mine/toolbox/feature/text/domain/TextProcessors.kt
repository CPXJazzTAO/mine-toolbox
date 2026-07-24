package com.mine.toolbox.feature.text.domain

import com.google.re2j.Pattern
import com.google.re2j.PatternSyntaxException
import java.util.LinkedHashSet
import java.util.Locale
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal suspend fun processText(request: TextRequest): TextResult {
    currentCoroutineContext().ensureActive()
    val result = when (request.operation) {
        TextOperation.UPPERCASE -> TextResult.Success(request.input.uppercase(Locale.ROOT))
        TextOperation.LOWERCASE -> TextResult.Success(request.input.lowercase(Locale.ROOT))
        TextOperation.CAPITALIZE -> TextResult.Success(request.input.capitalizeFirstCharacter())
        TextOperation.UNIQUE_LINES -> TextResult.Success(request.input.uniqueLines())
        TextOperation.SORT_LINES -> TextResult.Success(request.input.sortLines(request.options))
        TextOperation.REGEX_MATCH -> regexMatches(request.input, request.options)
        else -> TextResult.Failure(TextError.UNKNOWN)
    }
    currentCoroutineContext().ensureActive()
    return result
}

private fun String.capitalizeFirstCharacter(): String = replaceFirstChar { character ->
    character.titlecase(Locale.ROOT)
}

private fun String.uniqueLines(): String = LinkedHashSet(lines()).joinToString("\n")

private fun String.sortLines(options: TextOptions): String {
    val comparator = if (options.caseSensitive) {
        compareBy<String> { it }
    } else {
        compareBy<String> { it.lowercase(Locale.ROOT) }.thenBy { it }
    }
    val sorted = lines().sortedWith(if (options.descending) comparator.reversed() else comparator)
    return sorted.joinToString("\n")
}

private suspend fun regexMatches(input: String, options: TextOptions): TextResult {
    currentCoroutineContext().ensureActive()
    if (options.regexPattern.utf8LengthExceeds(REGEX_PATTERN_BYTE_LIMIT)) {
        return invalidRegex(RegexSyntaxReason.PATTERN_TOO_LARGE)
    }
    diagnoseStructuralRegexError(options.regexPattern)?.let { return TextResult.Failure(TextError.INVALID_REGEX, it) }

    return try {
        var flags = 0
        if (options.ignoreCase) flags = flags or Pattern.CASE_INSENSITIVE
        if (options.multiline) flags = flags or Pattern.MULTILINE
        val pattern = Pattern.compile(options.regexPattern, flags)
        currentCoroutineContext().ensureActive()
        val matcher = pattern.matcher(input)
        val matches = ArrayList<RegexMatchRecord>(minOf(REGEX_MATCH_LIMIT, 32))
        var remainingOutputBytes = REGEX_OUTPUT_BYTE_LIMIT
        var truncatedByMatchLimit = false
        var truncatedByOutputLimit = false
        var truncatedGroups = false

        while (matcher.find()) {
            currentCoroutineContext().ensureActive()
            if (matches.size >= REGEX_MATCH_LIMIT) {
                truncatedByMatchLimit = true
                break
            }

            val fullValue = matcher.group().boundedUtf8(remainingOutputBytes)
            remainingOutputBytes -= fullValue.value.toByteArray(Charsets.UTF_8).size
            val groups = ArrayList<RegexGroupRecord>()
            val groupCount = matcher.groupCount()
            if (groupCount > REGEX_CAPTURE_GROUP_LIMIT) truncatedGroups = true
            val returnedGroupCount = minOf(groupCount, REGEX_CAPTURE_GROUP_LIMIT)
            for (groupIndex in 1..returnedGroupCount) {
                currentCoroutineContext().ensureActive()
                val groupValue = matcher.group(groupIndex)
                if (groupValue == null) {
                    groups += RegexGroupRecord(
                        index = groupIndex,
                        start = null,
                        endExclusive = null,
                        value = null,
                    )
                    continue
                }
                val boundedGroup = groupValue.boundedUtf8(remainingOutputBytes)
                remainingOutputBytes -= boundedGroup.value.toByteArray(Charsets.UTF_8).size
                groups += RegexGroupRecord(
                    index = groupIndex,
                    start = matcher.start(groupIndex),
                    endExclusive = matcher.end(groupIndex),
                    value = boundedGroup,
                )
                if (boundedGroup.truncated) {
                    truncatedByOutputLimit = true
                    break
                }
            }

            matches += RegexMatchRecord(
                start = matcher.start(),
                endExclusive = matcher.end(),
                value = fullValue,
                groups = groups,
            )
            if (fullValue.truncated || truncatedByOutputLimit || remainingOutputBytes == 0) {
                truncatedByOutputLimit = true
                break
            }
        }
        currentCoroutineContext().ensureActive()

        TextResult.Success(
            output = "",
            structured = RegexTextResult(
                matches = matches,
                truncatedByMatchLimit = truncatedByMatchLimit,
                truncatedByOutputLimit = truncatedByOutputLimit,
                truncatedGroups = truncatedGroups,
            ),
        )
    } catch (error: PatternSyntaxException) {
        val reason = error.safeReason()
        TextResult.Failure(
            error = TextError.INVALID_REGEX,
            detail = TextErrorDetail.RegexSyntax(
                index = locateRegexError(options.regexPattern, reason),
                reason = reason,
            ),
        )
    }
}

private fun invalidRegex(reason: RegexSyntaxReason, index: Int? = null) = TextResult.Failure(
    error = TextError.INVALID_REGEX,
    detail = TextErrorDetail.RegexSyntax(index = index, reason = reason),
)

private fun PatternSyntaxException.safeReason(): RegexSyntaxReason {
    val diagnostic = description.lowercase(Locale.ROOT)
    return when {
        diagnostic.contains("missing ]") -> RegexSyntaxReason.UNCLOSED_CHARACTER_CLASS
        diagnostic.contains("missing )") -> RegexSyntaxReason.UNCLOSED_GROUP
        diagnostic.contains("character class") -> RegexSyntaxReason.INVALID_CHARACTER_CLASS
        diagnostic.contains("escape") -> RegexSyntaxReason.INVALID_ESCAPE
        diagnostic.contains("repeat") -> RegexSyntaxReason.INVALID_REPETITION
        diagnostic.contains("invalid or unsupported perl syntax") ||
            diagnostic.contains("unsupported") -> RegexSyntaxReason.UNSUPPORTED_FEATURE
        else -> RegexSyntaxReason.MALFORMED
    }
}

private fun diagnoseStructuralRegexError(pattern: String): TextErrorDetail.RegexSyntax? {
    val groupStack = ArrayDeque<Int>()
    var classStart: Int? = null
    var quoted = false
    var index = 0
    while (index < pattern.length) {
        val character = pattern[index]
        if (quoted) {
            if (character == '\\' && pattern.getOrNull(index + 1) == 'E') {
                quoted = false
                index += 2
            } else {
                index += 1
            }
            continue
        }
        if (character == '\\') {
            val escaped = pattern.getOrNull(index + 1)
                ?: return TextErrorDetail.RegexSyntax(index, RegexSyntaxReason.TRAILING_ESCAPE)
            if (escaped == 'Q') quoted = true
            index += 2
            continue
        }
        if (classStart != null) {
            if (character == ']') classStart = null
            index += 1
            continue
        }
        when (character) {
            '[' -> classStart = index
            '(' -> groupStack.addLast(index)
            ')' -> if (groupStack.isEmpty()) {
                return TextErrorDetail.RegexSyntax(
                    index = index,
                    reason = RegexSyntaxReason.UNEXPECTED_CLOSING_DELIMITER,
                )
            } else {
                groupStack.removeLast()
            }
        }
        index += 1
    }
    return when {
        classStart != null -> TextErrorDetail.RegexSyntax(
            index = classStart,
            reason = RegexSyntaxReason.UNCLOSED_CHARACTER_CLASS,
        )
        groupStack.isNotEmpty() -> TextErrorDetail.RegexSyntax(
            index = groupStack.last(),
            reason = RegexSyntaxReason.UNCLOSED_GROUP,
        )
        else -> null
    }
}

private fun locateRegexError(pattern: String, reason: RegexSyntaxReason): Int? = when (reason) {
    RegexSyntaxReason.TRAILING_ESCAPE -> pattern.lastIndex.takeIf { it >= 0 }
    else -> null
}

private fun String.boundedUtf8(maxBytes: Int): BoundedText {
    if (maxBytes <= 0) return BoundedText("", truncated = isNotEmpty())
    if (!utf8LengthExceeds(maxBytes)) return BoundedText(this)
    val prefix = buildString {
        var usedBytes = 0
        var index = 0
        while (index < this@boundedUtf8.length) {
            val codePoint = this@boundedUtf8.codePointAt(index)
            val codePointBytes = codePoint.utf8ByteCount()
            if (usedBytes + codePointBytes > maxBytes) break
            appendCodePoint(codePoint)
            usedBytes += codePointBytes
            index += Character.charCount(codePoint)
        }
    }
    return BoundedText(prefix, truncated = true)
}

internal fun String.utf8LengthExceeds(limit: Int): Boolean {
    var bytes = 0
    var index = 0
    while (index < length) {
        val codePoint = codePointAt(index)
        bytes += codePoint.utf8ByteCount()
        if (bytes > limit) return true
        index += Character.charCount(codePoint)
    }
    return false
}

private fun Int.utf8ByteCount(): Int = when {
    this <= 0x7f -> 1
    this <= 0x7ff -> 2
    this <= 0xffff -> 3
    else -> 4
}
