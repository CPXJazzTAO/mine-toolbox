package com.mine.toolbox.feature.text

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mine.toolbox.feature.text.domain.TextCategory
import com.mine.toolbox.feature.text.domain.TextError
import com.mine.toolbox.feature.text.domain.TextOperation
import com.mine.toolbox.feature.text.domain.TextOptions
import com.mine.toolbox.feature.text.domain.TextProcessor
import com.mine.toolbox.feature.text.domain.TextRequest
import com.mine.toolbox.feature.text.domain.TextResult
import com.mine.toolbox.feature.text.domain.utf8LengthExceeds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TextToolViewModel(
    private val processor: TextProcessor,
    private val savedStateHandle: SavedStateHandle,
    private val processingDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(restoredState())
    val uiState: StateFlow<TextToolUiState> = mutableUiState.asStateFlow()

    private var processingJob: Job? = null
    private var activeRequestToken = 0L

    fun selectCategory(category: TextCategory) {
        val operation = TextOperation.entries.first { it.category == category }
        selectOperation(operation)
    }

    fun selectOperation(operation: TextOperation) {
        if (mutableUiState.value.operation == operation) return
        invalidateActiveRequest()
        updateState { state ->
            state.copy(
                category = operation.category,
                operation = operation,
                processingState = ProcessingState.IDLE,
                error = null,
                errorDetail = null,
            )
        }
    }

    fun updateInput(input: String) {
        invalidateActiveRequest()
        updateState { state ->
            state.copy(input = input, error = null, errorDetail = null)
        }
    }

    fun updateOptions(options: TextOptions) {
        invalidateActiveRequest()
        updateState { state ->
            state.copy(options = options, error = null, errorDetail = null)
        }
    }

    fun execute() {
        invalidateActiveRequest()
        val state = mutableUiState.value
        if (state.input.utf8LengthExceeds(MAX_INPUT_BYTES)) {
            updateState {
                it.copy(
                    processingState = ProcessingState.ERROR,
                    error = TextError.INPUT_TOO_LARGE,
                    errorDetail = null,
                )
            }
            return
        }

        val request = TextRequest(state.operation, state.input, state.options)
        val requestToken = activeRequestToken
        updateState {
            it.copy(
                processingState = ProcessingState.PROCESSING,
                error = null,
                errorDetail = null,
            )
        }
        processingJob = viewModelScope.launch {
            val result = try {
                withContext(processingDispatcher) { processTextSafely(processor, request) }
            } catch (error: CancellationException) {
                return@launch
            }

            if (requestToken != activeRequestToken) return@launch
            processingJob = null
            when (result) {
                is TextResult.Success -> updateState {
                    it.copy(
                        processingState = ProcessingState.SUCCESS,
                        output = result.output,
                        metadata = result.metadata,
                        structuredResult = result.structured,
                        hasResult = true,
                        error = null,
                        errorDetail = null,
                    )
                }

                is TextResult.Failure -> updateState {
                    it.copy(
                        processingState = ProcessingState.ERROR,
                        error = result.error,
                        errorDetail = result.detail,
                    )
                }
            }
        }
    }

    fun cancelProcessing() {
        invalidateActiveRequest()
    }

    fun useResultAsInput(renderedOutput: String = mutableUiState.value.output) {
        invalidateActiveRequest()
        updateState { it.copy(input = renderedOutput, error = null, errorDetail = null) }
    }

    fun clearInput() {
        invalidateActiveRequest()
        updateState { it.copy(input = "", error = null, errorDetail = null) }
    }

    fun clearResult() {
        invalidateActiveRequest()
        updateState {
            it.copy(
                processingState = ProcessingState.IDLE,
                output = "",
                metadata = emptyMap(),
                structuredResult = null,
                hasResult = false,
                error = null,
                errorDetail = null,
            )
        }
    }

    private fun invalidateActiveRequest() {
        activeRequestToken += 1
        processingJob?.cancel()
        processingJob = null
        if (mutableUiState.value.processingState == ProcessingState.PROCESSING) {
            updateState { state ->
                state.copy(
                    processingState = if (state.hasResult) {
                        ProcessingState.SUCCESS
                    } else {
                        ProcessingState.IDLE
                    },
                    error = null,
                    errorDetail = null,
                )
            }
        }
    }

    private fun restoredState(): TextToolUiState {
        val snapshot = savedStateHandle.get<Array<String>>(SNAPSHOT_KEY) ?: return TextToolUiState()
        if (snapshot.size != SNAPSHOT_FIELD_COUNT || snapshot[0] != SNAPSHOT_VERSION) {
            return TextToolUiState()
        }
        val operation = TextOperation.entries.firstOrNull { it.id == snapshot[1] }
            ?: return TextToolUiState()
        val ignoreCase = snapshot[3].toBooleanStrictOrNull() ?: return TextToolUiState()
        val multiline = snapshot[4].toBooleanStrictOrNull() ?: return TextToolUiState()
        val descending = snapshot[5].toBooleanStrictOrNull() ?: return TextToolUiState()
        val caseSensitive = snapshot[6].toBooleanStrictOrNull() ?: return TextToolUiState()
        return TextToolUiState(
            category = operation.category,
            operation = operation,
            input = snapshot[2],
            options = TextOptions(
                ignoreCase = ignoreCase,
                multiline = multiline,
                descending = descending,
                caseSensitive = caseSensitive,
                timezoneId = snapshot[7].ifEmpty { null },
                regexPattern = snapshot[8],
            ),
        )
    }

    private fun updateState(transform: (TextToolUiState) -> TextToolUiState) {
        mutableUiState.value = transform(mutableUiState.value).also(::persistState)
    }

    private fun persistState(state: TextToolUiState) {
        val persistedInput = state.input.takeUnless {
            it.utf8LengthExceeds(MAX_SAVED_INPUT_BYTES)
        }.orEmpty()
        val persistedTimezone = state.options.timezoneId
            ?.takeUnless { it.utf8LengthExceeds(MAX_SAVED_TIMEZONE_BYTES) }
            .orEmpty()
        val persistedPattern = state.options.regexPattern.takeUnless {
            it.utf8LengthExceeds(MAX_SAVED_PATTERN_BYTES)
        }.orEmpty()
        savedStateHandle[SNAPSHOT_KEY] = arrayOf(
            SNAPSHOT_VERSION,
            state.operation.id,
            persistedInput,
            state.options.ignoreCase.toString(),
            state.options.multiline.toString(),
            state.options.descending.toString(),
            state.options.caseSensitive.toString(),
            persistedTimezone,
            persistedPattern,
        )
        LEGACY_KEYS.forEach { key -> savedStateHandle.remove<Any?>(key) }
    }

    private companion object {
        const val MAX_INPUT_BYTES = 2 * 1024 * 1024
        const val MAX_SAVED_INPUT_BYTES = 32 * 1024
        const val MAX_SAVED_PATTERN_BYTES = 16 * 1024
        const val MAX_SAVED_TIMEZONE_BYTES = 256
        const val SNAPSHOT_KEY = "text_tool.snapshot.v1"
        const val SNAPSHOT_VERSION = "1"
        const val SNAPSHOT_FIELD_COUNT = 9
        val LEGACY_KEYS = listOf(
            "text_tool.category",
            "text_tool.operation",
            "text_tool.input",
            "text_tool.output",
        )
    }
}
