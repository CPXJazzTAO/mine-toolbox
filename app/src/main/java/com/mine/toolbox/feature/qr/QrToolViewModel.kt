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
    internal var afterGenerationValidationForTest: () -> Unit = {}

    @Synchronized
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

    @Synchronized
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

    @Synchronized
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
                publishErrorIfCurrent(token, input, QrUiError.UNKNOWN)
                return@launch
            }
            when (result) {
                is QrResult.Success -> publishSuccessIfCurrent(token, input, result.value)
                is QrResult.Failure -> publishErrorIfCurrent(token, input, result.error.toUiError())
            }
        }
    }

    @Synchronized
    fun startScan(hasPermission: Boolean) {
        mutableUiState.value = mutableUiState.value.copy(
            scanState = if (hasPermission) ScanState.STARTING_CAMERA else ScanState.REQUESTING_PERMISSION,
            scanResult = null,
            cameraRequested = hasPermission,
        )
    }

    @Synchronized
    fun onPermissionResult(granted: Boolean, permanentlyDenied: Boolean) {
        if (
            mutableUiState.value.selectedTab != QrTab.SCAN ||
            mutableUiState.value.scanState != ScanState.REQUESTING_PERMISSION
        ) return
        mutableUiState.value = mutableUiState.value.copy(
            scanState = when {
                granted -> ScanState.STARTING_CAMERA
                permanentlyDenied -> ScanState.PERMISSION_BLOCKED
                else -> ScanState.PERMISSION_DENIED
            },
            cameraRequested = granted,
        )
    }

    @Synchronized
    fun onCameraReady() {
        if (mutableUiState.value.scanState != ScanState.STARTING_CAMERA) return
        mutableUiState.value = mutableUiState.value.copy(scanState = ScanState.SCANNING)
    }

    @Synchronized
    fun onScanResult(text: String) {
        if (mutableUiState.value.scanState != ScanState.SCANNING) return
        mutableUiState.value = mutableUiState.value.copy(
            scanState = ScanState.RESULT,
            scanResult = QrScanResult(text),
            cameraRequested = false,
        )
    }

    @Synchronized
    fun continueScanning() {
        if (mutableUiState.value.scanState != ScanState.RESULT) return
        mutableUiState.value = mutableUiState.value.copy(
            scanState = ScanState.SCANNING,
            scanResult = null,
            cameraRequested = true,
        )
    }

    @Synchronized
    fun onCameraError() {
        if (mutableUiState.value.selectedTab != QrTab.SCAN) return
        mutableUiState.value = mutableUiState.value.copy(
            scanState = ScanState.CAMERA_ERROR,
            cameraRequested = false,
        )
    }

    @Synchronized
    fun cancelWork() {
        invalidateGeneration()
        mutableUiState.value = mutableUiState.value.copy(
            generationState = GenerationState.IDLE,
            generated = null,
            error = null,
            scanState = ScanState.NOT_STARTED,
            scanResult = null,
            cameraRequested = false,
        )
    }

    private fun invalidateGeneration() {
        generationToken++
        generationJob?.cancel()
        generationJob = null
    }

    @Synchronized
    private fun publishSuccessIfCurrent(
        token: Long,
        input: String,
        matrix: com.mine.toolbox.feature.qr.domain.QrMatrix,
    ) {
        if (token != generationToken || mutableUiState.value.input != input) return
        afterGenerationValidationForTest()
        mutableUiState.value = mutableUiState.value.copy(
            generationState = GenerationState.SUCCESS,
            generated = QrGeneratedResult(input, matrix),
            error = null,
        )
    }

    @Synchronized
    private fun publishErrorIfCurrent(token: Long, input: String, error: QrUiError) {
        if (token != generationToken || mutableUiState.value.input != input) return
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
