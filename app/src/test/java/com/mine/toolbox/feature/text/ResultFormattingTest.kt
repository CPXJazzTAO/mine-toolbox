package com.mine.toolbox.feature.text

import com.mine.toolbox.feature.text.domain.BoundedText
import com.mine.toolbox.feature.text.domain.RegexMatchRecord
import com.mine.toolbox.feature.text.domain.RegexTextResult
import com.mine.toolbox.feature.text.domain.REGEX_OUTPUT_BYTE_LIMIT
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResultFormattingTest {
    @Test
    fun `regex formatter uses caller supplied localized labels`() {
        val rendered = formatRegexResult(
            result = RegexTextResult(
                matches = listOf(
                    RegexMatchRecord(
                        start = 0,
                        endExclusive = 3,
                        value = BoundedText("abc"),
                    ),
                ),
            ),
            labels = RegexResultLabels(
                match = "匹配 %1\$d",
                range = "范围：%1\$d..<%2\$d",
                value = "内容：%1\$s",
                group = "捕获组 %1\$d：%2\$s",
                truncated = "结果已截断",
            ),
        )

        assertTrue(rendered.text.contains("匹配 1"))
        assertTrue(rendered.text.contains("范围：0..<3"))
        assertTrue(rendered.text.contains("内容：abc"))
        assertFalse(rendered.text.contains("Match"))
        assertFalse(rendered.text.contains("Range"))
        assertFalse(rendered.text.contains("Value"))
    }

    @Test
    fun `regex formatter enforces final utf8 output byte cap and marks truncation`() {
        val rendered = formatRegexResult(
            result = RegexTextResult(
                matches = listOf(
                    RegexMatchRecord(
                        start = 0,
                        endExclusive = 100_000,
                        value = BoundedText("中".repeat(100_000)),
                    ),
                ),
            ),
            labels = RegexResultLabels(
                match = "匹配 %1\$d",
                range = "范围：%1\$d..<%2\$d",
                value = "内容：%1\$s",
                group = "捕获组 %1\$d：%2\$s",
                truncated = "结果已截断",
            ),
        )

        assertTrue(rendered.text.toByteArray(Charsets.UTF_8).size <= REGEX_OUTPUT_BYTE_LIMIT)
        assertTrue(rendered.truncatedByOutputLimit)
        assertTrue(rendered.text.endsWith("结果已截断"))
    }
}
