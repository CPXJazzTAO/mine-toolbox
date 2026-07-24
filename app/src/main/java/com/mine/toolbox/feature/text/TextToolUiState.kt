package com.mine.toolbox.feature.text

import com.mine.toolbox.feature.text.domain.TextCategory
import com.mine.toolbox.feature.text.domain.TextError
import com.mine.toolbox.feature.text.domain.TextErrorDetail
import com.mine.toolbox.feature.text.domain.TextOperation
import com.mine.toolbox.feature.text.domain.TextOptions
import com.mine.toolbox.feature.text.domain.StructuredTextResult

enum class ProcessingState { IDLE, PROCESSING, SUCCESS, ERROR }

data class TextToolUiState(
    val category: TextCategory = TextCategory.ENCODING,
    val operation: TextOperation = TextOperation.BASE64_ENCODE,
    val input: String = "",
    val options: TextOptions = TextOptions(),
    val processingState: ProcessingState = ProcessingState.IDLE,
    val output: String = "",
    val metadata: Map<String, String> = emptyMap(),
    val structuredResult: StructuredTextResult? = null,
    val hasResult: Boolean = false,
    val error: TextError? = null,
    val errorDetail: TextErrorDetail? = null,
)
