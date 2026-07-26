package com.mine.toolbox.feature.text.domain

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.yield

fun interface TextProcessor {
    suspend fun process(request: TextRequest): TextResult
}

internal suspend fun cooperativeCancellationCheckpoint(
    processedUnits: Int,
    interval: Int = DEFAULT_CANCELLATION_CHECK_INTERVAL,
) {
    if (processedUnits > 0 && processedUnits % interval == 0) {
        currentCoroutineContext().ensureActive()
        yield()
    }
}

private const val DEFAULT_CANCELLATION_CHECK_INTERVAL = 4 * 1024
