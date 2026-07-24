package com.mine.toolbox.feature.text.domain

fun interface TextProcessor {
    suspend fun process(request: TextRequest): TextResult
}
