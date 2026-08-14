package com.mine.toolbox.feature.qr

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.runtime.mutableStateOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import com.mine.toolbox.feature.qr.domain.QrDecoded
import com.mine.toolbox.feature.qr.domain.QrGenerateRequest
import com.mine.toolbox.feature.qr.domain.QrLuminanceFrame
import com.mine.toolbox.feature.qr.domain.QrMatrix
import com.mine.toolbox.feature.qr.domain.QrProcessor
import com.mine.toolbox.feature.qr.domain.QrResult
import java.net.URI
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.awaitCancellation

class QrPermissionFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun scan_tab_does_not_request_until_start() {
        val actions = mutableListOf<QrToolAction>()
        compose.setContent { QrToolScreen(QrToolUiState(selectedTab = QrTab.SCAN), actions::add) }
        assertEquals(emptyList<QrToolAction>(), actions)
        compose.onNodeWithTag("qr-start-scan").performClick()
        assertEquals(listOf(QrToolAction.StartScan), actions)
    }

    @Test fun denial_and_blocked_states_offer_the_correct_recovery() {
        val state = mutableStateOf(QrToolUiState(selectedTab = QrTab.SCAN, scanState = ScanState.PERMISSION_DENIED))
        compose.setContent { QrToolScreen(state.value, {}) }
        compose.onNodeWithTag("qr-retry-permission").assertIsDisplayed()
        compose.onNodeWithTag("qr-open-settings").assertDoesNotExist()
        compose.runOnIdle { state.value = state.value.copy(scanState = ScanState.PERMISSION_BLOCKED) }
        compose.onNodeWithTag("qr-open-settings").assertIsDisplayed()
    }

    @Test fun denial_classifier_requires_a_prior_request_and_no_rationale() {
        assertEquals(false, QrPermissionClassifier.isPermanentDenial(requestedBefore = false, shouldShowRationale = false))
        assertEquals(false, QrPermissionClassifier.isPermanentDenial(requestedBefore = true, shouldShowRationale = true))
        assertEquals(true, QrPermissionClassifier.isPermanentDenial(requestedBefore = true, shouldShowRationale = false))
    }

    @Test fun disposing_route_cancels_in_flight_work() {
        val cancelled = AtomicBoolean(false)
        val started = AtomicBoolean(false)
        val processor = object : QrProcessor {
            override suspend fun generate(request: QrGenerateRequest): QrResult<QrMatrix> = try {
                started.set(true)
                awaitCancellation()
            } finally {
                cancelled.set(true)
            }
            override suspend fun decode(frame: QrLuminanceFrame): QrResult<QrDecoded> = awaitCancellation()
            override fun safeHttpUri(value: String): URI? = null
        }
        val viewModel = QrToolViewModel(processor)
        val shown = mutableStateOf(true)
        compose.setContent { if (shown.value) QrToolRoute(qrViewModel = viewModel) }
        compose.runOnIdle { viewModel.updateInput("pending"); viewModel.generate() }
        compose.waitUntil(5_000) { started.get() }
        compose.runOnIdle { shown.value = false }
        compose.waitUntil(5_000) { cancelled.get() }
        assertEquals(GenerationState.IDLE, viewModel.uiState.value.generationState)
    }
}
