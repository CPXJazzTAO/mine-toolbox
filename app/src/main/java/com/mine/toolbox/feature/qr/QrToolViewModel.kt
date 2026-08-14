package com.mine.toolbox.feature.qr

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mine.toolbox.feature.qr.domain.QrError
import com.mine.toolbox.feature.qr.domain.QrGenerateRequest
import com.mine.toolbox.feature.qr.domain.QrProcessor
import com.mine.toolbox.feature.qr.domain.QrResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class QrToolViewModel(
    private val processor: QrProcessor,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(QrToolUiState())
    val uiState: StateFlow<QrToolUiState> = mutableUiState.asStateFlow()

    private var generationJob: Job? = null
    private var generationToken = 0L

    fun selectTab(tab: QrTab) {
        val current = mutableUiState.value
        mutableUiState.value = if (tab == QrTab.GENERATE) {
            current.copy(
                selectedTab = tab,
                scanState = ScanState.NOT_STARTED,
                scanResult = null,
                cameraRequested = false,
            )
        } else {
            current.copy(selectedTab = tab)
        }
    }

    fun updateInput(input: String) {
        invalidateGeneration()
        mutableUiState.value = mutableUiState.value.copy(
            input = input,
            inputCodePoints = input.codePointCount(0, input.length),
            generationState = GenerationState.IDLE,
            generated = null,
            error = null,
        )
    }

    fun generate() {
        val input = mutableUiState.value.input
        val codePoints = input.codePointCount(0, input.length)
        if (codePoints > MAX_CODE_POINTS) {
            invalidateGeneration()
            mutableUiState.value = mutableUiState.value.copy(
                generationState = GenerationState.ERROR,
                generated = null,
                error = QrUiError.INPUT_TOO_LONG,
            )
            return
        }

        generationJob?.cancel()
        val token = ++generationToken
        mutableUiState.value = mutableUiState.value.copy(
            generationState = GenerationState.GENERATING,
            generated = null,
            error = null,
        )
        generationJob = viewModelScope.launch(workDispatcher) {
            val result = try {
                processor.generate(QrGenerateRequest(input))
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                if (token == generationToken) publishError(QrUiError.UNKNOWN)
                return@launch
            }
            if (token != generationToken) return@launch
            when (result) {
                is QrResult.Success -> mutableUiState.value = mutableUiState.value.copy(
                    generationState = GenerationState.SUCCESS,
                    generated = QrGeneratedResult(input, result.value),
                    error = null,
                )
                is QrResult.Failure -> publishError(result.error.toUiError())
            }
        }
    }

    fun startScan(hasPermission: Boolean) {
        mutableUiState.value = mutableUiState.value.copy(
            scanState = if (hasPermission) ScanState.STARTING_CAMERA else ScanState.REQUESTING_PERMISSION,
            scanResult = null,
            cameraRequested = hasPermission,
        )
    }

    fun onPermissionResult(granted: Boolean, permanentlyDenied: Boolean) {
        mutableUiState.value = mutableUiState.value.copy(
            scanState = when {
                granted -> ScanState.STARTING_CAMERA
                permanentlyDenied -> ScanState.PERMISSION_BLOCKED
                else -> ScanState.PERMISSION_DENIED
            },
            cameraRequested = granted,
        )
    }

    fun onCameraReady() {
        if (mutableUiState.value.scanState != ScanState.STARTING_CAMERA) return
        mutableUiState.value = mutableUiState.value.copy(scanState = ScanState.SCANNING)
    }

    fun onScanResult(text: String) {
        if (mutableUiState.value.scanState != ScanState.SCANNING) return
        mutableUiState.value = mutableUiState.value.copy(
            scanState = ScanState.RESULT,
            scanResult = QrScanResult(text),
            cameraRequested = false,
        )
    }

    fun continueScanning() {
        if (mutableUiState.value.scanState != ScanState.RESULT) return
        mutableUiState.value = mutableUiState.value.copy(
            scanState = ScanState.SCANNING,
            scanResult = null,
            cameraRequested = true,
        )
    }

    fun onCameraError() {
        if (mutableUiState.value.selectedTab != QrTab.SCAN) return
        mutableUiState.value = mutableUiState.value.copy(
            scanState = ScanState.CAMERA_ERROR,
            cameraRequested = false,
        )
    }

    fun cancelWork() {
        invalidateGeneration()
        mutableUiState.value = mutableUiState.value.copy(
            generationState = GenerationState.IDLE,
            cameraRequested = false,
        )
    }

    private fun invalidateGeneration() {
        generationToken++
        generationJob?.cancel()
        generationJob = null
    }

    private fun publishError(error: QrUiError) {
        mutableUiState.value = mutableUiState.value.copy(
            generationState = GenerationState.ERROR,
            generated = null,
            error = error,
        )
    }

    private fun QrError.toUiError(): QrUiError = when (this) {
        QrError.INPUT_TOO_LONG -> QrUiError.INPUT_TOO_LONG
        QrError.ENCODING_FAILED, QrError.DECODING_FAILED -> QrUiError.ENCODING_FAILED
    }

    private companion object {
        const val MAX_CODE_POINTS = 2_000
    }
}
