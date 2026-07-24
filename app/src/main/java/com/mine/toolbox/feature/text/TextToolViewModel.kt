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
        updateState { state ->
            state.copy(input = input, error = null, errorDetail = null)
        }
    }

    fun updateOptions(options: TextOptions) {
        mutableUiState.value = mutableUiState.value.copy(
            options = options,
            error = null,
            errorDetail = null,
        )
    }

    fun execute() {
        invalidateActiveRequest()
        val state = mutableUiState.value
        if (state.input.toByteArray(Charsets.UTF_8).size > MAX_INPUT_BYTES) {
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
                metadata = emptyMap(),
                error = null,
                errorDetail = null,
            )
        }
        processingJob = viewModelScope.launch {
            val result = try {
                withContext(processingDispatcher) { processor.process(request) }
            } catch (error: CancellationException) {
                return@launch
            } catch (_: Exception) {
                TextResult.Failure(TextError.UNKNOWN)
            }

            if (requestToken != activeRequestToken) return@launch
            when (result) {
                is TextResult.Success -> updateState {
                    it.copy(
                        processingState = ProcessingState.SUCCESS,
                        output = result.output,
                        metadata = result.metadata,
                        structuredResult = result.structured,
                        error = null,
                        errorDetail = null,
                    )
                }

                is TextResult.Failure -> updateState {
                    it.copy(
                        processingState = ProcessingState.ERROR,
                        metadata = emptyMap(),
                        error = result.error,
                        errorDetail = result.detail,
                    )
                }
            }
        }
    }

    fun useResultAsInput(renderedOutput: String = mutableUiState.value.output) {
        updateState { it.copy(input = renderedOutput, error = null, errorDetail = null) }
    }

    fun clearInput() {
        updateState { it.copy(input = "", error = null, errorDetail = null) }
    }

    fun clearResult() {
        updateState {
            it.copy(
                processingState = ProcessingState.IDLE,
                output = "",
                metadata = emptyMap(),
                structuredResult = null,
                error = null,
                errorDetail = null,
            )
        }
    }

    private fun invalidateActiveRequest() {
        activeRequestToken += 1
        processingJob?.cancel()
        processingJob = null
    }

    private fun restoredState(): TextToolUiState {
        val savedOperation = savedStateHandle.get<String>(OPERATION_KEY)
            ?.let { name -> runCatching { TextOperation.valueOf(name) }.getOrNull() }
            ?: TextOperation.BASE64_ENCODE
        val savedCategory = savedStateHandle.get<String>(CATEGORY_KEY)
            ?.let { name -> runCatching { TextCategory.valueOf(name) }.getOrNull() }
            ?.takeIf { it == savedOperation.category }
            ?: savedOperation.category
        return TextToolUiState(
            category = savedCategory,
            operation = savedOperation,
            input = savedStateHandle[INPUT_KEY] ?: "",
            output = savedStateHandle[OUTPUT_KEY] ?: "",
        )
    }

    private fun updateState(transform: (TextToolUiState) -> TextToolUiState) {
        mutableUiState.value = transform(mutableUiState.value).also(::persistState)
    }

    private fun persistState(state: TextToolUiState) {
        savedStateHandle[CATEGORY_KEY] = state.category.name
        savedStateHandle[OPERATION_KEY] = state.operation.name
        savedStateHandle[INPUT_KEY] = state.input
        if (state.output.toByteArray(Charsets.UTF_8).size <= MAX_SAVED_OUTPUT_BYTES) {
            savedStateHandle[OUTPUT_KEY] = state.output
        } else {
            savedStateHandle.remove<String>(OUTPUT_KEY)
        }
    }

    private companion object {
        const val MAX_INPUT_BYTES = 2 * 1024 * 1024
        const val MAX_SAVED_OUTPUT_BYTES = 64 * 1024
        const val CATEGORY_KEY = "text_tool.category"
        const val OPERATION_KEY = "text_tool.operation"
        const val INPUT_KEY = "text_tool.input"
        const val OUTPUT_KEY = "text_tool.output"
    }
}
