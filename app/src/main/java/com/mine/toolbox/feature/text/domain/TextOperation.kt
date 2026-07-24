package com.mine.toolbox.feature.text.domain

enum class TextCategory { ENCODING, HASH, STRUCTURED, TEXT }

enum class TextOperation(val id: String, val category: TextCategory) {
    BASE64_ENCODE("base64_encode", TextCategory.ENCODING),
    BASE64_DECODE("base64_decode", TextCategory.ENCODING),
    URL_ENCODE("url_encode", TextCategory.ENCODING),
    URL_DECODE("url_decode", TextCategory.ENCODING),
    HEX_ENCODE("hex_encode", TextCategory.ENCODING),
    HEX_DECODE("hex_decode", TextCategory.ENCODING),
    HTML_ESCAPE("html_escape", TextCategory.ENCODING),
    HTML_UNESCAPE("html_unescape", TextCategory.ENCODING),
    UNICODE_ESCAPE("unicode_escape", TextCategory.ENCODING),
    UNICODE_UNESCAPE("unicode_unescape", TextCategory.ENCODING),
    MD5("md5", TextCategory.HASH),
    SHA1("sha1", TextCategory.HASH),
    SHA256("sha256", TextCategory.HASH),
    SHA512("sha512", TextCategory.HASH),
    JSON_PRETTY("json_pretty", TextCategory.STRUCTURED),
    JSON_MINIFY("json_minify", TextCategory.STRUCTURED),
    JWT_DECODE("jwt_decode", TextCategory.STRUCTURED),
    TIMESTAMP_TO_DATE("timestamp_to_date", TextCategory.STRUCTURED),
    DATE_TO_TIMESTAMP("date_to_timestamp", TextCategory.STRUCTURED),
    UPPERCASE("uppercase", TextCategory.TEXT),
    LOWERCASE("lowercase", TextCategory.TEXT),
    CAPITALIZE("capitalize", TextCategory.TEXT),
    UNIQUE_LINES("unique_lines", TextCategory.TEXT),
    SORT_LINES("sort_lines", TextCategory.TEXT),
    REGEX_MATCH("regex_match", TextCategory.TEXT),
}

data class TextOptions(
    val ignoreCase: Boolean = false,
    val multiline: Boolean = false,
    val descending: Boolean = false,
    val caseSensitive: Boolean = false,
    val timezoneId: String? = null,
    val regexPattern: String = "",
)

data class TextRequest(
    val operation: TextOperation,
    val input: String,
    val options: TextOptions = TextOptions(),
)

sealed interface TextResult {
    data class Success(
        val output: String,
        val metadata: Map<String, String> = emptyMap(),
        val structured: StructuredTextResult? = null,
    ) : TextResult

    data class Failure(
        val error: TextError,
        val detail: TextErrorDetail? = null,
    ) : TextResult
}

sealed interface StructuredTextResult

enum class JwtTimeClaim { EXPIRATION, ISSUED_AT, NOT_BEFORE }

data class JwtTextResult(
    val header: String,
    val payload: String,
    val signaturePresent: Boolean,
    val signatureVerified: Boolean = false,
    val timeClaims: Map<JwtTimeClaim, String> = emptyMap(),
) : StructuredTextResult

enum class TimestampDirection { TO_DATE, TO_TIMESTAMP }

enum class TimestampUnit { SECONDS, MILLISECONDS }

data class TimestampTextResult(
    val direction: TimestampDirection,
    val localDateTime: String,
    val utcDateTime: String,
    val zoneId: String,
    val epochSeconds: Long,
    val sourceUnit: TimestampUnit?,
) : StructuredTextResult

data class BoundedText(
    val value: String,
    val truncated: Boolean = false,
)

data class RegexGroupRecord(
    val index: Int,
    val start: Int?,
    val endExclusive: Int?,
    val value: BoundedText?,
)

data class RegexMatchRecord(
    val start: Int,
    val endExclusive: Int,
    val value: BoundedText,
    val groups: List<RegexGroupRecord> = emptyList(),
)

data class RegexTextResult(
    val matches: List<RegexMatchRecord>,
    val truncatedByMatchLimit: Boolean = false,
    val truncatedByOutputLimit: Boolean = false,
    val truncatedGroups: Boolean = false,
    val matchLimit: Int = REGEX_MATCH_LIMIT,
    val outputByteLimit: Int = REGEX_OUTPUT_BYTE_LIMIT,
) : StructuredTextResult

sealed interface TextErrorDetail {
    data class JsonSyntax(
        val offset: Int?,
        val reason: JsonSyntaxReason,
    ) : TextErrorDetail

    data class RegexSyntax(
        val index: Int?,
        val reason: RegexSyntaxReason,
    ) : TextErrorDetail
}

enum class JsonSyntaxReason {
    UNEXPECTED_TOKEN,
    UNEXPECTED_END,
    INVALID_ESCAPE,
    TRAILING_CONTENT,
    MALFORMED,
}

enum class RegexSyntaxReason {
    UNCLOSED_CHARACTER_CLASS,
    UNCLOSED_GROUP,
    UNEXPECTED_CLOSING_DELIMITER,
    TRAILING_ESCAPE,
    INVALID_ESCAPE,
    INVALID_CHARACTER_CLASS,
    INVALID_REPETITION,
    UNSUPPORTED_FEATURE,
    PATTERN_TOO_LARGE,
    PATTERN_TOO_COMPLEX,
    MALFORMED,
}

enum class TextError {
    INVALID_BASE64,
    INVALID_URL,
    INVALID_HEX,
    INVALID_UNICODE,
    INVALID_JSON,
    INVALID_JWT,
    INVALID_TIMESTAMP,
    INVALID_DATE,
    INVALID_REGEX,
    INPUT_TOO_LARGE,
    UNKNOWN,
}

internal const val REGEX_PATTERN_BYTE_LIMIT = 16 * 1024
internal const val REGEX_MATCH_LIMIT = 256
internal const val REGEX_CAPTURE_GROUP_LIMIT = 64
internal const val REGEX_OUTPUT_BYTE_LIMIT = 64 * 1024
internal const val REGEX_PROGRAM_SIZE_LIMIT = 64 * 1024
