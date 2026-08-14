package com.mine.toolbox.feature.qr

import com.mine.toolbox.feature.qr.domain.QrMatrix

enum class QrTab {
    GENERATE,
    SCAN,
}

enum class GenerationState {
    IDLE,
    GENERATING,
    SUCCESS,
    ERROR,
}

enum class ScanState {
    NOT_STARTED,
    REQUESTING_PERMISSION,
    PERMISSION_DENIED,
    PERMISSION_BLOCKED,
    STARTING_CAMERA,
    SCANNING,
    RESULT,
    CAMERA_ERROR,
}

enum class QrUiError {
    INPUT_TOO_LONG,
    ENCODING_FAILED,
    UNKNOWN,
}

data class QrGeneratedResult(
    val text: String,
    val matrix: QrMatrix,
)

data class QrScanResult(
    val text: String,
)

data class QrToolUiState(
    val selectedTab: QrTab = QrTab.GENERATE,
    val input: String = "",
    val inputCodePoints: Int = 0,
    val generationState: GenerationState = GenerationState.IDLE,
    val generated: QrGeneratedResult? = null,
    val error: QrUiError? = null,
    val scanState: ScanState = ScanState.NOT_STARTED,
    val scanResult: QrScanResult? = null,
    val cameraRequested: Boolean = false,
) {
    val showSettingsAction: Boolean
        get() = scanState == ScanState.PERMISSION_BLOCKED
}
