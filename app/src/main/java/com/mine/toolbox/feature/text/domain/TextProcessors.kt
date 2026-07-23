package com.mine.toolbox.feature.text.domain

import java.util.LinkedHashSet
import java.util.Locale
import java.util.regex.PatternSyntaxException

internal fun processText(request: TextRequest): TextResult = when (request.operation) {
    TextOperation.UPPERCASE -> TextResult.Success(request.input.uppercase(Locale.ROOT))
    TextOperation.LOWERCASE -> TextResult.Success(request.input.lowercase(Locale.ROOT))
    TextOperation.CAPITALIZE -> TextResult.Success(request.input.capitalizeFirstCharacter())
    TextOperation.UNIQUE_LINES -> TextResult.Success(request.input.uniqueLines())
    TextOperation.SORT_LINES -> TextResult.Success(request.input.sortLines(request.options))
    TextOperation.REGEX_MATCH -> regexMatches(request.input, request.options)
    else -> TextResult.Failure(TextError.UNKNOWN)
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

private fun regexMatches(input: String, options: TextOptions): TextResult = try {
    val regexOptions = buildSet {
        if (options.ignoreCase) add(RegexOption.IGNORE_CASE)
        if (options.multiline) add(RegexOption.MULTILINE)
    }
    val matches = Regex(options.regexPattern, regexOptions).findAll(input).toList()
    TextResult.Success(
        output = matches.joinToString("\n\n") { match ->
            buildString {
                append("Match ${matches.indexOf(match) + 1}\n")
                append("Range: ${match.range} (${match.range.first}..<${match.range.last + 1})\n")
                append("Value: ${match.value}")
                match.groupValues.drop(1).forEachIndexed { index, group ->
                    append("\nGroup ${index + 1}: $group")
                }
            }
        },
        metadata = mapOf("matchCount" to matches.size.toString()),
    )
} catch (_: PatternSyntaxException) {
    TextResult.Failure(TextError.INVALID_REGEX)
}
