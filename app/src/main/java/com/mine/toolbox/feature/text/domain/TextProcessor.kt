package com.mine.toolbox.feature.text.domain

fun interface TextProcessor {
    fun process(request: TextRequest): TextResult
}
