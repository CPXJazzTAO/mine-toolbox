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
    data class Success(val output: String, val metadata: Map<String, String> = emptyMap()) : TextResult
    data class Failure(val error: TextError, val detail: String? = null) : TextResult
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
