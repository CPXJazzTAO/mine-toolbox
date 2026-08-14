package com.mine.toolbox.feature.qr

import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import com.mine.toolbox.feature.qr.domain.DefaultQrProcessor
import com.mine.toolbox.feature.qr.domain.QrDecoded
import com.mine.toolbox.feature.qr.domain.QrGenerateRequest
import com.mine.toolbox.feature.qr.domain.QrLuminanceFrame
import com.mine.toolbox.feature.qr.domain.QrMatrix
import com.mine.toolbox.feature.qr.domain.QrProcessor
import com.mine.toolbox.feature.qr.domain.QrResult
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.URI
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class QrPermissionFlowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun production_route_requests_only_after_start_and_classifies_denials() {
        val fake = FakeQrRouteDependencies()
        val viewModel = QrToolViewModel(DefaultQrProcessor()).also { it.selectTab(QrTab.SCAN) }
        compose.setContent { QrToolRoute(fake.dependencies(), qrViewModel = viewModel) }
        compose.runOnIdle { assertEquals(0, fake.permissionRequests.size) }
        compose.onNodeWithTag("qr-start-scan").performClick()
        compose.runOnIdle { assertEquals(1, fake.permissionRequests.size) }

        fake.rationale = true
        compose.runOnIdle { fake.permissionRequests.removeFirst()(false) }
        compose.onNodeWithTag("qr-retry-permission").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, fake.permissionRequests.size) }
        fake.rationale = false
        compose.runOnIdle { fake.permissionRequests.removeFirst()(false) }
        compose.onNodeWithTag("qr-open-settings").assertIsDisplayed()
    }

    @Test fun grant_starts_one_scanner_session_and_settings_resume_reconciles() {
        val fake = FakeQrRouteDependencies()
        val viewModel = QrToolViewModel(DefaultQrProcessor()).also { it.selectTab(QrTab.SCAN) }
        var starts = 0
        compose.setContent {
            QrToolRoute(fake.dependencies(), qrViewModel = viewModel, scanner = { active, ready, _, _ ->
                LaunchedEffect(active) { if (active) { starts++; ready() } }
            })
        }
        compose.onNodeWithTag("qr-start-scan").performClick()
        compose.runOnIdle { fake.permissionRequests.removeFirst()(true) }
        compose.waitUntil(5_000) { starts == 1 && viewModel.uiState.value.scanState == ScanState.SCANNING }
        compose.runOnIdle { assertEquals(1, starts) }

        compose.runOnIdle {
            viewModel.cancelWork()
            viewModel.selectTab(QrTab.SCAN)
            viewModel.startScan(false)
            viewModel.onPermissionResult(false, true)
        }
        compose.onNodeWithTag("qr-open-settings").assertIsDisplayed()
        compose.runOnIdle { fake.permissionGranted = true }
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitUntil(5_000) { starts == 2 }
        compose.runOnIdle { assertEquals(2, starts) }
    }

    @Test fun disposing_route_cancels_work_and_stops_scanner_probe() {
        val cancelled = AtomicBoolean(false)
        val started = AtomicBoolean(false)
        val processor = object : QrProcessor {
            override suspend fun generate(request: QrGenerateRequest): QrResult<QrMatrix> = try {
                started.set(true); awaitCancellation()
            } finally { cancelled.set(true) }
            override suspend fun decode(frame: QrLuminanceFrame): QrResult<QrDecoded> = awaitCancellation()
            override fun safeHttpUri(value: String): URI? = null
        }
        val fake = FakeQrRouteDependencies().apply { permissionGranted = true }
        val viewModel = QrToolViewModel(processor).also { it.selectTab(QrTab.SCAN); it.startScan(true) }
        val shown = mutableStateOf(true)
        var scannerDisposed = false
        compose.setContent {
            if (shown.value) QrToolRoute(fake.dependencies(), qrViewModel = viewModel, scanner = { active, _, _, _ ->
                if (active) DisposableEffect(Unit) { onDispose { scannerDisposed = true } }
            })
        }
        compose.runOnIdle { viewModel.selectTab(QrTab.GENERATE); viewModel.updateInput("pending"); viewModel.generate() }
        compose.waitUntil(5_000) { started.get() }
        compose.runOnIdle { shown.value = false }
        compose.waitUntil(5_000) { cancelled.get() && scannerDisposed }
        assertEquals(1, fake.stopCalls)
        assertEquals(GenerationState.IDLE, viewModel.uiState.value.generationState)
    }
}

internal class FakeQrRouteDependencies {
    var permissionGranted = false
    var rationale = false
    var stopCalls = 0
    var launchFailure: RuntimeException? = null
    val permissionRequests = ArrayDeque<(Boolean) -> Unit>()
    val documentRequests = ArrayDeque<(Uri?) -> Unit>()
    val launched = mutableListOf<Intent>()
    var launchAttempts = 0
    val copied = mutableListOf<String>()
    var outputFactory: (Uri) -> OutputStream? = { ByteArrayOutputStream() }
    var openCalls = 0

    fun dependencies() = QrRouteDependencies(
        hasCameraPermission = { permissionGranted },
        shouldShowPermissionRationale = { rationale },
        requestCameraPermission = { permissionRequests.addLast(it) },
        createDocument = { _, callback -> documentRequests.addLast(callback) },
        openOutputStream = { openCalls++; outputFactory(it) },
        copyText = copied::add,
        launchIntent = { launchAttempts++; launchFailure?.let { failure -> throw failure }; launched += it },
        stopScanner = { stopCalls++ },
    )
}
