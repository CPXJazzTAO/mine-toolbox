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

private suspend fun String.uniqueLines(): String {
    val uniqueLines = LinkedHashSet<String>()
    splitLinesCooperatively().forEachIndexed { index, line ->
        uniqueLines += line
        cooperativeCancellationCheckpoint(index + 1)
    }
    return uniqueLines.toList().joinLinesCooperatively()
}

private suspend fun String.sortLines(options: TextOptions): String {
    val comparator = if (options.caseSensitive) {
        compareBy<String> { it }
    } else {
        compareBy<String> { it.lowercase(Locale.ROOT) }.thenBy { it }
    }
    val orderedComparator = if (options.descending) comparator.reversed() else comparator
    val sorted = splitLinesCooperatively().sortedWithCancellation(orderedComparator)
    return sorted.joinLinesCooperatively()
}

private suspend fun String.splitLinesCooperatively(): List<String> {
    val result = ArrayList<String>()
    var lineStart = 0
    var index = 0
    var processedCharacters = 0
    while (index < length) {
        val delimiterLength = when (this[index]) {
            '\n' -> 1
            '\r' -> if (getOrNull(index + 1) == '\n') 2 else 1
            else -> 0
        }
        if (delimiterLength == 0) {
            index += 1
        } else {
            result += substring(lineStart, index)
            index += delimiterLength
            lineStart = index
        }
        processedCharacters += 1
        cooperativeCancellationCheckpoint(processedCharacters)
    }
    result += substring(lineStart)
    return result
}

private suspend fun List<String>.sortedWithCancellation(
    comparator: Comparator<String>,
): List<String> {
    val coroutineContext = currentCoroutineContext()
    var comparisons = 0
    val cancellationAwareComparator = Comparator<String> { left, right ->
        comparisons += 1
        if (comparisons % LINE_SORT_CANCELLATION_CHECK_INTERVAL == 0) {
            coroutineContext.ensureActive()
        }
        comparator.compare(left, right)
    }
    return sortedWith(cancellationAwareComparator)
}

private suspend fun List<String>.joinLinesCooperatively(): String {
    val builder = StringBuilder()
    forEachIndexed { index, line ->
        if (index > 0) builder.append('\n')
        builder.append(line)
        cooperativeCancellationCheckpoint(index + 1)
    }
    return builder.toString()
}

private suspend fun regexMatches(input: String, options: TextOptions): TextResult {
    currentCoroutineContext().ensureActive()
    if (options.regexPattern.utf8LengthExceeds(REGEX_PATTERN_BYTE_LIMIT)) {
        return invalidRegex(RegexSyntaxReason.PATTERN_TOO_LARGE)
    }
    diagnoseStructuralRegexError(options.regexPattern)?.let { return TextResult.Failure(TextError.INVALID_REGEX, it) }
    if (exceedsRegexProgramBudget(options.regexPattern, options.ignoreCase)) {
        return invalidRegex(RegexSyntaxReason.PATTERN_TOO_COMPLEX)
    }

    return try {
        var flags = 0
        if (options.ignoreCase) flags = flags or Pattern.CASE_INSENSITIVE
        if (options.multiline) flags = flags or Pattern.MULTILINE
        val pattern = Pattern.compile(options.regexPattern, flags)
        if (pattern.programSize() > REGEX_PROGRAM_SIZE_LIMIT) {
            return invalidRegex(RegexSyntaxReason.PATTERN_TOO_COMPLEX)
        }
        currentCoroutineContext().ensureActive()
        val matcher = pattern.matcher(input)
        val matches = ArrayList<RegexMatchRecord>(minOf(REGEX_MATCH_LIMIT, 32))
        var remainingOutputBytes = REGEX_OUTPUT_BYTE_LIMIT
        var truncatedByMatchLimit = false
        var truncatedByOutputLimit = false
        var truncatedGroups = false

        while (matcher.find()) {
            cooperativeCancellationCheckpoint(
                processedUnits = matches.size + 1,
                interval = REGEX_MATCH_CANCELLATION_CHECK_INTERVAL,
            )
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

private const val LINE_SORT_CANCELLATION_CHECK_INTERVAL = 256
private const val REGEX_MATCH_CANCELLATION_CHECK_INTERVAL = 16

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
            '(' -> {
                if (groupStack.size >= REGEX_GROUP_NESTING_LIMIT) {
                    return TextErrorDetail.RegexSyntax(
                        index = null,
                        reason = RegexSyntaxReason.PATTERN_TOO_COMPLEX,
                    )
                }
                groupStack.addLast(index)
            }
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

internal fun exceedsRegexProgramBudget(
    pattern: String,
    defaultCaseInsensitive: Boolean = false,
): Boolean {
    val estimate = estimateRegexProgram(pattern, defaultCaseInsensitive)
    return estimate.instructions > REGEX_PROGRAM_SIZE_LIMIT ||
        estimate.emptyPathInstructions > REGEX_EPSILON_PATH_LIMIT
}

internal fun estimateRegexProgramSize(
    pattern: String,
    defaultCaseInsensitive: Boolean = false,
): Int = estimateRegexProgram(pattern, defaultCaseInsensitive).instructions

private data class RegexProgramEstimate(
    val instructions: Int,
    val emptyPathInstructions: Int,
)

private fun estimateRegexProgram(
    pattern: String,
    defaultCaseInsensitive: Boolean,
): RegexProgramEstimate {
    val parentFrames = ArrayDeque<RegexGroupContext>()
    var frame = RegexComplexityFrame(defaultCaseInsensitive = defaultCaseInsensitive)
    var pendingUnaryQuantifier: Char? = null
    var pendingCountedRepetition: CountedRepetition? = null
    var index = 0
    while (index < pattern.length) {
        if (pendingUnaryQuantifier != null || pendingCountedRepetition != null) {
            val hasExplicitLazySuffix = pattern[index] == '?'
            val nonGreedy = frame.defaultNonGreedy xor hasExplicitLazySuffix
            pendingUnaryQuantifier?.let { frame.applyUnaryQuantifier(it, nonGreedy) }
            pendingCountedRepetition?.let { frame.repeatLastAtom(it, nonGreedy) }
            pendingUnaryQuantifier = null
            pendingCountedRepetition = null
            if (hasExplicitLazySuffix) {
                index += 1
                continue
            }
        }
        when (val character = pattern[index]) {
            '\\' -> {
                val escaped = pattern.getOrNull(index + 1)
                if (escaped == 'Q') {
                    val quotedEnd = pattern.indexOf("\\E", startIndex = index + 2)
                    val contentEnd = if (quotedEnd >= 0) quotedEnd else pattern.length
                    var quotedIndex = index + 2
                    while (quotedIndex < contentEnd) {
                        val codePoint = pattern.codePointAt(quotedIndex)
                        val codePointLength = Character.charCount(codePoint)
                        frame.addRune(
                            pattern.substring(quotedIndex, quotedIndex + codePointLength),
                        )
                        quotedIndex += Character.charCount(codePoint)
                    }
                    index = if (quotedEnd >= 0) quotedEnd + 2 else pattern.length
                } else if (
                    escaped != null &&
                    escaped in "pPx" &&
                    pattern.getOrNull(index + 2) == '{'
                ) {
                    val propertyEnd = pattern.indexOf('}', startIndex = index + 3)
                    val endExclusive = if (propertyEnd >= 0) propertyEnd + 1 else pattern.length
                    frame.addRune(pattern.substring(index, endExclusive))
                    index = endExclusive
                } else if (
                    escaped == 'x' &&
                    pattern.getOrNull(index + 2)?.isHexDigit() == true &&
                    pattern.getOrNull(index + 3)?.isHexDigit() == true
                ) {
                    frame.addRune(pattern.substring(index, index + 4))
                    index += 4
                } else if (
                    escaped == 'u' &&
                    (index + 2 until index + 6).all {
                        pattern.getOrNull(it)?.isHexDigit() == true
                    }
                ) {
                    frame.addRune(pattern.substring(index, index + 6))
                    index += 6
                } else if (escaped != null && escaped in '0'..'7') {
                    var octalEnd = index + 1
                    while (
                        octalEnd < pattern.length &&
                        octalEnd < index + 4 &&
                        pattern[octalEnd] in '0'..'7'
                    ) {
                        octalEnd += 1
                    }
                    frame.addRune(pattern.substring(index, octalEnd))
                    index = octalEnd
                } else if (
                    escaped != null &&
                    escaped in "pP" &&
                    pattern.getOrNull(index + 2)?.isLetter() == true
                ) {
                    frame.addRune(pattern.substring(index, index + 3))
                    index += 3
                } else {
                    frame.addAtom(
                        if (escaped != null && escaped in REGEX_EMPTY_WIDTH_ESCAPES) {
                            RegexAtomCost(
                                instructions = 1,
                                nullable = true,
                            )
                        } else {
                            RegexAtomCost.rune(
                                literalToken = pattern.substring(
                                    index,
                                    (index + 2).coerceAtMost(pattern.length),
                                ),
                                caseInsensitive = frame.defaultCaseInsensitive,
                            )
                        },
                    )
                    index += if (escaped == null) 1 else 2
                }
            }

            '[' -> {
                val classStart = index
                index += 1
                var escaped = false
                while (index < pattern.length) {
                    val classCharacter = pattern[index]
                    index += 1
                    if (escaped) {
                        escaped = false
                    } else if (classCharacter == '\\') {
                        escaped = true
                    } else if (classCharacter == ']') {
                        break
                    }
                }
                frame.addRune(pattern.substring(classStart, index))
            }

            '(' -> {
                val opening = parseRegexGroupOpening(pattern, index)
                if (opening.directiveEndExclusive != null) {
                    opening.ungreedySetting?.let { frame.defaultNonGreedy = it }
                    opening.caseInsensitiveSetting?.let { frame.defaultCaseInsensitive = it }
                    opening.dotAllSetting?.let { frame.defaultDotAll = it }
                    index = opening.directiveEndExclusive
                    continue
                }
                val childDefaultNonGreedy =
                    opening.ungreedySetting ?: frame.defaultNonGreedy
                val childDefaultCaseInsensitive =
                    opening.caseInsensitiveSetting ?: frame.defaultCaseInsensitive
                val childDefaultDotAll = opening.dotAllSetting ?: frame.defaultDotAll
                parentFrames.addLast(
                    RegexGroupContext(
                        parentFrame = frame,
                        captureInstructions = opening.captureInstructions,
                        preservesAtomKind = opening.preservesAtomKind,
                    ),
                )
                frame = RegexComplexityFrame(
                    defaultNonGreedy = childDefaultNonGreedy,
                    defaultCaseInsensitive = childDefaultCaseInsensitive,
                    defaultDotAll = childDefaultDotAll,
                )
                index = opening.contentStart
            }

            ')' -> {
                val group = parentFrames.removeLast()
                var groupAtom = frame.expression()
                if (group.captureInstructions > 0 || !group.preservesAtomKind) {
                    groupAtom = groupAtom.copy(
                        instructions = boundedRegexCostAdd(
                            groupAtom.instructions,
                            group.captureInstructions,
                        ),
                        emptyPathInstructions = if (groupAtom.nullable) {
                            boundedRegexCostAdd(
                                groupAtom.emptyPathInstructions,
                                group.captureInstructions,
                            )
                        } else {
                            0
                        },
                        kind = RegexAtomKind.OTHER,
                        literalTokens = null,
                        runeMergeKey = null,
                    )
                }
                frame = group.parentFrame
                frame.addAtom(groupAtom)
                index += 1
            }

            '{' -> {
                val repetition = parseCountedRepetition(pattern, index)
                if (repetition != null && frame.hasLastAtom) {
                    pendingCountedRepetition = repetition
                    index = repetition.endExclusive
                } else {
                    frame.addRune("{")
                    index += 1
                }
            }

            '*', '+', '?' -> {
                if (frame.hasLastAtom) {
                    pendingUnaryQuantifier = character
                } else {
                    frame.addRune(character.toString())
                }
                index += 1
            }

            '|' -> {
                frame.startAlternative()
                index += 1
            }

            else -> {
                if (character == '^' || character == '$') {
                    frame.addAtom(
                        RegexAtomCost(instructions = 1, nullable = true)
                    )
                    index += 1
                } else {
                    val codePoint = pattern.codePointAt(index)
                    val codePointLength = Character.charCount(codePoint)
                    frame.addRune(
                        pattern.substring(index, index + codePointLength),
                        mergeKey = if (character == '.') {
                            "dot:${if (frame.defaultDotAll) "all" else "line"}"
                        } else {
                            "literal:${if (frame.defaultCaseInsensitive) "i" else "s"}"
                        },
                    )
                    index += codePointLength
                }
            }
        }
    }
    pendingUnaryQuantifier?.let {
        frame.applyUnaryQuantifier(it, nonGreedy = frame.defaultNonGreedy)
    }
    pendingCountedRepetition?.let {
        frame.repeatLastAtom(it, nonGreedy = frame.defaultNonGreedy)
    }
    val expression = frame.expression()
    val programCost = boundedRegexCostAdd(
        expression.instructions,
        REGEX_PROGRAM_FIXED_INSTRUCTIONS,
    )
    return RegexProgramEstimate(
        instructions = programCost,
        emptyPathInstructions = boundedRegexCostAdd(
            expression.emptyPathInstructions,
            REGEX_PROGRAM_FIXED_INSTRUCTIONS,
        ),
    )
}

private data class RegexGroupContext(
    val parentFrame: RegexComplexityFrame,
    val captureInstructions: Int,
    val preservesAtomKind: Boolean,
)

private data class RegexGroupOpening(
    val captureInstructions: Int,
    val contentStart: Int,
    val directiveEndExclusive: Int? = null,
    val preservesAtomKind: Boolean = captureInstructions == 0,
    val ungreedySetting: Boolean? = null,
    val caseInsensitiveSetting: Boolean? = null,
    val dotAllSetting: Boolean? = null,
)

private fun parseRegexGroupOpening(pattern: String, startIndex: Int): RegexGroupOpening {
    if (pattern.getOrNull(startIndex + 1) != '?') {
        return RegexGroupOpening(captureInstructions = 2, contentStart = startIndex + 1)
    }
    if (pattern.getOrNull(startIndex + 2) == ':') {
        return RegexGroupOpening(captureInstructions = 0, contentStart = startIndex + 3)
    }
    if (pattern.startsWith("?P<", startIndex = startIndex + 1)) {
        val nameEnd = pattern.indexOf('>', startIndex = startIndex + 4)
        if (nameEnd >= 0) {
            return RegexGroupOpening(captureInstructions = 2, contentStart = nameEnd + 1)
        }
    }

    var flagIndex = startIndex + 2
    var sawFlag = false
    while (pattern.getOrNull(flagIndex)?.let { it in REGEX_INLINE_FLAG_CHARACTERS } == true) {
        sawFlag = true
        flagIndex += 1
    }
    val ungreedySetting = if (sawFlag) {
        parseInlineFlagSetting(
            flags = pattern.substring(startIndex + 2, flagIndex),
            target = 'U',
        )
    } else {
        null
    }
    val caseInsensitiveSetting = if (sawFlag) {
        parseInlineFlagSetting(
            flags = pattern.substring(startIndex + 2, flagIndex),
            target = 'i',
        )
    } else {
        null
    }
    val dotAllSetting = if (sawFlag) {
        parseInlineFlagSetting(
            flags = pattern.substring(startIndex + 2, flagIndex),
            target = 's',
        )
    } else {
        null
    }
    if (sawFlag && pattern.getOrNull(flagIndex) == ':') {
        return RegexGroupOpening(
            captureInstructions = 0,
            contentStart = flagIndex + 1,
            preservesAtomKind = false,
            ungreedySetting = ungreedySetting,
            caseInsensitiveSetting = caseInsensitiveSetting,
            dotAllSetting = dotAllSetting,
        )
    }
    if (sawFlag && pattern.getOrNull(flagIndex) == ')') {
        return RegexGroupOpening(
            captureInstructions = 0,
            contentStart = flagIndex + 1,
            directiveEndExclusive = flagIndex + 1,
            ungreedySetting = ungreedySetting,
            caseInsensitiveSetting = caseInsensitiveSetting,
            dotAllSetting = dotAllSetting,
        )
    }

    // Unsupported (?...) constructs are rejected by RE2/J. Keep scanning their
    // contents conservatively; they never reach counted-repeat simplification.
    return RegexGroupOpening(
        captureInstructions = 2,
        contentStart = startIndex + 1,
        preservesAtomKind = false,
    )
}

private const val REGEX_EMPTY_WIDTH_ESCAPES = "AbBzZ"
private const val REGEX_INLINE_FLAG_CHARACTERS = "imsU-"

private fun parseInlineFlagSetting(flags: String, target: Char): Boolean? {
    var clearing = false
    var setting: Boolean? = null
    flags.forEach { flag ->
        when (flag) {
            '-' -> clearing = true
            target -> setting = !clearing
        }
    }
    return setting
}

private data class CountedRepetition(
    val minimumCopies: Int,
    val maximumCopies: Int?,
    val endExclusive: Int,
)

private fun parseCountedRepetition(
    pattern: String,
    startIndex: Int,
): CountedRepetition? {
    val endIndex = pattern.indexOf('}', startIndex = startIndex + 1)
    if (endIndex < 0) return null
    val body = pattern.substring(startIndex + 1, endIndex)
    val comma = body.indexOf(',')
    val minimumText = if (comma < 0) body else body.substring(0, comma)
    val minimum = minimumText.toIntOrNull() ?: return null
    val maximum = when {
        comma < 0 -> minimum
        comma != body.lastIndex -> body.substring(comma + 1).toIntOrNull() ?: return null
        else -> null
    }
    return CountedRepetition(
        minimumCopies = minimum,
        maximumCopies = maximum,
        endExclusive = endIndex + 1,
    )
}

private enum class RegexAtomKind { EMPTY, RUNE, STAR, PLUS, QUEST, OTHER }

private data class RegexAtomCost(
    val instructions: Int,
    val nullable: Boolean,
    val emptyPathInstructions: Int = if (nullable) instructions else 0,
    val kind: RegexAtomKind = RegexAtomKind.OTHER,
    val nonGreedy: Boolean = false,
    val literalTokens: List<String>? = null,
    val runeMergeKey: String? = null,
) {
    companion object {
        fun empty() = RegexAtomCost(
            instructions = 1,
            nullable = true,
            kind = RegexAtomKind.EMPTY,
        )

        fun rune(
            literalToken: String? = null,
            caseInsensitive: Boolean = false,
            mergeKey: String = "literal:${if (caseInsensitive) "i" else "s"}",
        ) = RegexAtomCost(
            instructions = 1,
            nullable = false,
            kind = RegexAtomKind.RUNE,
            literalTokens = literalToken?.let {
                listOf("$mergeKey:$it")
            },
            runeMergeKey = mergeKey,
        )
    }
}

private class RegexComplexityFrame(
    var defaultNonGreedy: Boolean = false,
    var defaultCaseInsensitive: Boolean = false,
    var defaultDotAll: Boolean = false,
) {
    private val atoms = ArrayList<RegexAtomCost>()
    private val completedAlternatives = ArrayList<RegexAtomCost>()

    val hasLastAtom: Boolean
        get() = atoms.isNotEmpty()

    fun addAtom(atom: RegexAtomCost) {
        atoms += atom.copy(
            instructions = atom.instructions.coerceAtMost(REGEX_PROGRAM_SIZE_LIMIT + 1),
            emptyPathInstructions = atom.emptyPathInstructions.coerceAtMost(
                REGEX_PROGRAM_SIZE_LIMIT + 1,
            ),
        )
    }

    fun addRune(
        literalToken: String? = null,
        mergeKey: String = "literal:${if (defaultCaseInsensitive) "i" else "s"}",
    ) {
        addAtom(
            RegexAtomCost.rune(
                literalToken = literalToken,
                caseInsensitive = defaultCaseInsensitive,
                mergeKey = mergeKey,
            ),
        )
    }

    fun startAlternative() {
        completedAlternatives += sequence()
        atoms.clear()
    }

    fun expression(): RegexAtomCost {
        val current = sequence()
        if (completedAlternatives.isEmpty()) return current
        val branches = completedAlternatives + current
        if (
            branches.all { it.kind == RegexAtomKind.RUNE } &&
            branches.map { it.runeMergeKey }.distinct().size == 1
        ) {
            return RegexAtomCost.rune(
                mergeKey = branches.first().runeMergeKey.orEmpty(),
            )
        }
        val literalSequences = branches.map { it.literalTokens }
        val literalCost = if (literalSequences.all { it != null }) {
            val sequences = literalSequences.filterNotNull()
            val containsDuplicateMultiRuneBranch = sequences
                .filter { it.size > 1 }
                .groupingBy { it }
                .eachCount()
                .any { it.value > 1 }
            if (containsDuplicateMultiRuneBranch) null else estimateLiteralAlternationCost(sequences)
        } else {
            null
        }
        val nullableBranches = branches.filter { it.nullable }
        return RegexAtomCost(
            instructions = literalCost ?: boundedRegexCostAdd(
                branches.fold(0) { total, branch ->
                    boundedRegexCostAdd(total, branch.instructions)
                },
                branches.size - 1,
            ),
            nullable = nullableBranches.isNotEmpty(),
            emptyPathInstructions = nullableBranches.maxOfOrNull {
                boundedRegexCostAdd(it.emptyPathInstructions, branches.size - 1)
            } ?: 0,
        )
    }

    fun applyUnaryQuantifier(quantifier: Char, nonGreedy: Boolean) {
        val atom = atoms.last()
        val quantifiedKind = when (quantifier) {
            '*' -> RegexAtomKind.STAR
            '+' -> RegexAtomKind.PLUS
            else -> RegexAtomKind.QUEST
        }
        val quantified = if (
            atom.kind == RegexAtomKind.EMPTY ||
            (atom.kind == quantifiedKind && atom.nonGreedy == nonGreedy)
        ) {
            atom
        } else {
            when (quantifier) {
                '*' -> RegexAtomCost(
                    instructions = boundedRegexCostAdd(
                        atom.instructions,
                        if (atom.nullable) 2 else 1,
                    ),
                    nullable = true,
                    emptyPathInstructions = if (atom.nullable) {
                        boundedRegexCostAdd(atom.emptyPathInstructions, 2)
                    } else {
                        1
                    },
                    kind = RegexAtomKind.STAR,
                    nonGreedy = nonGreedy,
                )

                '+' -> RegexAtomCost(
                    instructions = boundedRegexCostAdd(atom.instructions, 1),
                    nullable = atom.nullable,
                    emptyPathInstructions = if (atom.nullable) {
                        boundedRegexCostAdd(atom.emptyPathInstructions, 1)
                    } else {
                        0
                    },
                    kind = RegexAtomKind.PLUS,
                    nonGreedy = nonGreedy,
                )

                else -> RegexAtomCost(
                    instructions = boundedRegexCostAdd(atom.instructions, 1),
                    nullable = true,
                    emptyPathInstructions = if (atom.nullable) {
                        boundedRegexCostAdd(atom.emptyPathInstructions, 1)
                    } else {
                        1
                    },
                    kind = RegexAtomKind.QUEST,
                    nonGreedy = nonGreedy,
                )
            }
        }
        replaceLastAtom(quantified)
    }

    fun repeatLastAtom(repetition: CountedRepetition, nonGreedy: Boolean) {
        val atom = atoms.last()
        val minimum = repetition.minimumCopies.coerceAtLeast(0)
        val maximum = repetition.maximumCopies
        val repeated = when {
            maximum == null -> repeatOpen(atom, minimum, nonGreedy)
            maximum < minimum -> RegexAtomCost.empty()
            maximum == 0 -> RegexAtomCost.empty()
            maximum == minimum -> repeatExact(atom, minimum)
            else -> {
                // x{m,n} simplifies to m exact copies followed by n-m nested
                // QUEST copies, one branch instruction per optional copy.
                RegexAtomCost(
                    instructions = boundedRegexCostAdd(
                        boundedRegexCostMultiply(atom.instructions, maximum),
                        maximum - minimum,
                    ),
                    nullable = minimum == 0 || atom.nullable,
                    emptyPathInstructions = if (minimum == 0 || atom.nullable) {
                        boundedRegexCostAdd(
                            boundedRegexCostMultiply(
                                atom.emptyPathInstructions,
                                minimum,
                            ),
                            boundedRegexCostMultiply(
                                if (atom.nullable) {
                                    boundedRegexCostAdd(atom.emptyPathInstructions, 1)
                                } else {
                                    1
                                },
                                maximum - minimum,
                            ),
                        )
                    } else {
                        0
                    },
                    kind = if (minimum == 0 && maximum == 1) {
                        RegexAtomKind.QUEST
                    } else {
                        RegexAtomKind.OTHER
                    },
                    nonGreedy = nonGreedy,
                )
            }
        }
        replaceLastAtom(repeated)
    }

    private fun repeatOpen(
        atom: RegexAtomCost,
        minimum: Int,
        nonGreedy: Boolean,
    ): RegexAtomCost {
        if (atom.kind == RegexAtomKind.EMPTY) {
            val copies = minimum.coerceAtLeast(1)
            return RegexAtomCost(
                instructions = copies.coerceAtMost(REGEX_PROGRAM_SIZE_LIMIT + 1),
                nullable = true,
                emptyPathInstructions = copies.coerceAtMost(REGEX_PROGRAM_SIZE_LIMIT + 1),
                kind = if (copies == 1) RegexAtomKind.EMPTY else RegexAtomKind.OTHER,
            )
        }
        return when (minimum) {
            0 -> quantifiedAtom(atom, RegexAtomKind.STAR, nonGreedy)
            1 -> quantifiedAtom(atom, RegexAtomKind.PLUS, nonGreedy)

            else -> RegexAtomCost(
                instructions = boundedRegexCostAdd(
                    boundedRegexCostMultiply(atom.instructions, minimum),
                    1,
                ),
                nullable = atom.nullable,
                emptyPathInstructions = if (atom.nullable) {
                    boundedRegexCostAdd(
                        boundedRegexCostMultiply(atom.emptyPathInstructions, minimum),
                        1,
                    )
                } else {
                    0
                },
                nonGreedy = nonGreedy,
            )
        }
    }

    private fun quantifiedAtom(
        atom: RegexAtomCost,
        kind: RegexAtomKind,
        nonGreedy: Boolean,
    ): RegexAtomCost {
        if (atom.kind == kind && atom.nonGreedy == nonGreedy) return atom
        val extraInstructions = when (kind) {
            RegexAtomKind.STAR -> if (atom.nullable) 2 else 1
            RegexAtomKind.PLUS, RegexAtomKind.QUEST -> 1
            else -> 0
        }
        return RegexAtomCost(
            instructions = boundedRegexCostAdd(atom.instructions, extraInstructions),
            nullable = kind != RegexAtomKind.PLUS || atom.nullable,
            emptyPathInstructions = when {
                kind == RegexAtomKind.PLUS && !atom.nullable -> 0
                atom.nullable -> boundedRegexCostAdd(
                    atom.emptyPathInstructions,
                    extraInstructions,
                )
                else -> extraInstructions
            },
            kind = kind,
            nonGreedy = nonGreedy,
        )
    }

    private fun repeatExact(atom: RegexAtomCost, copies: Int): RegexAtomCost = when (copies) {
        0 -> RegexAtomCost.empty()
        1 -> atom
        else -> RegexAtomCost(
            instructions = boundedRegexCostMultiply(atom.instructions, copies),
            nullable = atom.nullable,
            emptyPathInstructions = if (atom.nullable) {
                boundedRegexCostMultiply(atom.emptyPathInstructions, copies)
            } else {
                0
            },
        )
    }

    private fun sequence(): RegexAtomCost {
        if (atoms.isEmpty()) return RegexAtomCost.empty()
        if (atoms.size == 1) return atoms.single()
        var cost = 0
        var nullable = true
        val literalTokens = ArrayList<String>()
        var hasOnlyLiteralTokens = true
        atoms.forEach { atom ->
            cost = boundedRegexCostAdd(cost, atom.instructions)
            nullable = nullable && atom.nullable
            val atomTokens = atom.literalTokens
            if (atomTokens == null) {
                hasOnlyLiteralTokens = false
            } else if (hasOnlyLiteralTokens) {
                literalTokens += atomTokens
            }
        }
        return RegexAtomCost(
            instructions = cost,
            nullable = nullable,
            emptyPathInstructions = if (nullable) {
                atoms.fold(0) { total, atom ->
                    boundedRegexCostAdd(total, atom.emptyPathInstructions)
                }
            } else {
                0
            },
            literalTokens = literalTokens.takeIf { hasOnlyLiteralTokens },
        )
    }

    private fun replaceLastAtom(replacement: RegexAtomCost) {
        atoms[atoms.lastIndex] = replacement
    }
}

private fun estimateLiteralAlternationCost(sequences: List<List<String>>): Int {
    if (sequences.isEmpty()) return 1
    if (sequences.all { it == sequences.first() }) {
        return sequences.first().size.coerceAtLeast(1)
    }
    val commonPrefixLength = (0 until sequences.minOf { it.size })
        .takeWhile { tokenIndex ->
            sequences.all { sequence -> sequence[tokenIndex] == sequences.first()[tokenIndex] }
        }
        .count()
    if (commonPrefixLength > 0) {
        return boundedRegexCostAdd(
            commonPrefixLength,
            estimateLiteralAlternationCost(
                sequences.map { sequence -> sequence.drop(commonPrefixLength) },
            ),
        )
    }
    if (sequences.all { it.size == 1 }) return 1
    return boundedRegexCostAdd(
        sequences.fold(0) { total, sequence ->
            boundedRegexCostAdd(total, sequence.size.coerceAtLeast(1))
        },
        sequences.size - 1,
    )
}

private const val REGEX_PROGRAM_FIXED_INSTRUCTIONS = 2
private const val REGEX_GROUP_NESTING_LIMIT = 256
private const val REGEX_EPSILON_PATH_LIMIT = 8 * 1024

private fun Char.isHexDigit(): Boolean = digitToIntOrNull(radix = 16) != null

private fun boundedRegexCostAdd(left: Int, right: Int): Int =
    (left.toLong() + right.toLong())
        .coerceAtMost((REGEX_PROGRAM_SIZE_LIMIT + 1).toLong())
        .toInt()

private fun boundedRegexCostMultiply(left: Int, right: Int): Int =
    (left.toLong() * right.toLong())
        .coerceAtMost((REGEX_PROGRAM_SIZE_LIMIT + 1).toLong())
        .toInt()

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
