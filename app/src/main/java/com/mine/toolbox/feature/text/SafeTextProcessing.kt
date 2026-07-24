package com.mine.toolbox.feature.text

import com.mine.toolbox.feature.text.domain.TextError
import com.mine.toolbox.feature.text.domain.TextProcessor
import com.mine.toolbox.feature.text.domain.TextRequest
import com.mine.toolbox.feature.text.domain.TextResult
import kotlinx.coroutines.CancellationException

internal suspend fun processTextSafely(
    processor: TextProcessor,
    request: TextRequest,
): TextResult = try {
    processor.process(request)
} catch (error: CancellationException) {
    throw error
} catch (_: Exception) {
    TextResult.Failure(TextError.UNKNOWN)
}
