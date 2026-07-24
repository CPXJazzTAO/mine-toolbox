package com.mine.toolbox.feature.text.domain

import kotlinx.coroutines.runBlocking

internal fun TextProcessor.processBlocking(request: TextRequest): TextResult =
    runBlocking { process(request) }
