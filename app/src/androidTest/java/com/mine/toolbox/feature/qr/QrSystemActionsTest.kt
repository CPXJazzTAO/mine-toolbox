package com.mine.toolbox.feature.qr

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.mine.toolbox.R
import com.mine.toolbox.feature.qr.domain.DefaultQrProcessor
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.CancellationException
import java.util.concurrent.Executors

class QrSystemActionsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun production_route_only_launches_strict_http_results_and_handles_failure() {
        val fake = FakeQrRouteDependencies()
        val viewModel = QrToolViewModel(DefaultQrProcessor()).also {
            it.selectTab(QrTab.SCAN); it.startScan(true); it.onCameraReady(); it.onScanResult("javascript:alert(1)")
        }
        compose.setContent { QrToolRoute(fake.dependencies(), qrViewModel = viewModel) }
        compose.onNodeWithTag("qr-open-link").assertDoesNotExist()
        compose.runOnIdle {
            viewModel.continueScanning(); viewModel.onScanResult("https://example.com/a")
            fake.launchFailure = ActivityNotFoundException("missing")
        }
        compose.onNodeWithTag("qr-open-link").assertIsDisplayed().performClick()
        compose.onNodeWithText("操作失败，请重试").assertIsDisplayed()
        compose.onNodeWithTag("qr-scanned-text").assertIsDisplayed()
        assertTrue(fake.launched.isEmpty())
    }

    @Test fun share_and_settings_launch_failures_are_typed_and_preserve_state() {
        val fake = FakeQrRouteDependencies().apply { launchFailure = SecurityException("blocked") }
        val viewModel = QrToolViewModel(DefaultQrProcessor())
        compose.setContent { QrToolRoute(fake.dependencies(), qrViewModel = viewModel) }
        compose.runOnIdle { viewModel.updateInput("memo"); viewModel.generate() }
        compose.waitUntil(5_000) { viewModel.uiState.value.generated != null }
        compose.onNodeWithTag("qr-share").performScrollTo().performClick()
        compose.waitUntil(5_000) { fake.launchAttempts == 1 }
        compose.onNodeWithText("操作失败，请重试").assertIsDisplayed()
        assertEquals("memo", viewModel.uiState.value.generated?.text)

        compose.runOnIdle {
            fake.launchFailure = IllegalStateException("resolver failed")
            viewModel.selectTab(QrTab.SCAN); viewModel.startScan(false); viewModel.onPermissionResult(false, true)
        }
        compose.onNodeWithTag("qr-open-settings").performClick()
        compose.onNodeWithText("操作失败，请重试").assertIsDisplayed()
        assertEquals(ScanState.PERMISSION_BLOCKED, viewModel.uiState.value.scanState)
    }

    @Test fun document_cancel_current_and_open_time_stale_paths_use_production_route() {
        val fake = FakeQrRouteDependencies()
        val viewModel = QrToolViewModel(DefaultQrProcessor())
        compose.setContent { QrToolRoute(fake.dependencies(), qrViewModel = viewModel) }
        compose.runOnIdle { viewModel.updateInput("old"); viewModel.generate() }
        compose.waitUntil(5_000) { viewModel.uiState.value.generated != null }

        compose.onNodeWithTag("qr-save").performScrollTo().performClick()
        compose.runOnIdle { fake.documentRequests.removeFirst()(null) }
        compose.onNodeWithText("操作失败，请重试").assertDoesNotExist()

        val current = CloseCountingOutputStream()
        fake.outputFactory = { current }
        compose.onNodeWithTag("qr-save").performClick()
        compose.runOnIdle { fake.documentRequests.removeFirst()(Uri.parse("content://test/current.png")) }
        compose.waitUntil(5_000) { current.closeCount == 1 }
        assertEquals(1, current.closeCount)
        assertTrue(BitmapFactory.decodeByteArray(current.bytes(), 0, current.bytes().size) != null)

        compose.onNodeWithTag("qr-save").performClick()
        val stale = CloseCountingOutputStream()
        fake.outputFactory = {
            viewModel.updateInput("new")
            stale
        }
        compose.runOnIdle { fake.documentRequests.removeFirst()(Uri.parse("content://test/stale.png")) }
        compose.waitUntil(5_000) { stale.closeCount == 1 }
        assertEquals(1, stale.closeCount)
        assertEquals(0, stale.bytes().size)
        compose.onNodeWithText("操作失败，请重试").assertDoesNotExist()
    }

    @Test fun intent_builders_remain_minimal_and_read_only() {
        val share = QrSystemActions.shareIntent(Uri.parse("content://com.mine.toolbox.qr-files/qr-share/code.png"))
        assertEquals(Intent.ACTION_SEND, share.action)
        assertEquals("image/png", share.type)
        assertTrue(share.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals(0, share.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        assertEquals("https", QrSystemActions.viewIntent("https://example.com")?.data?.scheme)
        assertNull(QrSystemActions.viewIntent("javascript:alert(1)"))
        assertEquals("package", QrSystemActions.appSettingsIntent("com.mine.toolbox").data?.scheme)
    }

    @Test fun document_write_failure_closes_once_and_preserves_result() {
        val fake = FakeQrRouteDependencies()
        val viewModel = QrToolViewModel(DefaultQrProcessor())
        compose.setContent { QrToolRoute(fake.dependencies(), qrViewModel = viewModel) }
        compose.runOnIdle { viewModel.updateInput("keep me"); viewModel.generate() }
        compose.waitUntil(5_000) { viewModel.uiState.value.generated != null }
        val failing = ThrowingCloseCountingOutputStream()
        fake.outputFactory = { failing }
        compose.onNodeWithTag("qr-save").performScrollTo().performClick()
        compose.runOnIdle { fake.documentRequests.removeFirst()(Uri.parse("content://test/failure.png")) }
        compose.waitUntil(5_000) { failing.closeCount == 1 }
        compose.onNodeWithText("操作失败，请重试").assertIsDisplayed()
        assertEquals(1, failing.closeCount)
        assertEquals("keep me", viewModel.uiState.value.generated?.text)
    }

    @Test fun slow_png_save_runs_off_main_thread_and_does_not_block_compose() {
        val fake = FakeQrRouteDependencies()
        val viewModel = QrToolViewModel(DefaultQrProcessor())
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        var writerThread = ""
        fake.outputFactory = { BlockingOutputStream(entered, release) { writerThread = Thread.currentThread().name } }
        val executor = Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "qr-save-io") }
        val dispatcher = executor.asCoroutineDispatcher()
        try {
            compose.setContent { QrToolRoute(fake.dependencies(), qrViewModel = viewModel, ioDispatcher = dispatcher) }
            compose.runOnIdle { viewModel.updateInput("slow"); viewModel.generate() }
            compose.waitUntil(5_000) { viewModel.uiState.value.generated != null }
            compose.onNodeWithTag("qr-save").performScrollTo().performClick()
            compose.runOnIdle { fake.documentRequests.removeFirst()(Uri.parse("content://test/slow.png")) }
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            compose.runOnIdle { assertTrue(true) }
            assertTrue(writerThread.contains("qr-save-io"))
        } finally {
            release.countDown()
            dispatcher.close()
            executor.shutdownNow()
        }
    }

    @Test fun queued_share_cancelled_on_leave_never_launches_or_reports_error() {
        val fake = FakeQrRouteDependencies()
        val viewModel = QrToolViewModel(DefaultQrProcessor())
        val release = CountDownLatch(1)
        val executor = Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "qr-share-io") }
        val dispatcher = executor.asCoroutineDispatcher()
        executor.submit { release.await(5, TimeUnit.SECONDS) }
        val shown = androidx.compose.runtime.mutableStateOf(true)
        try {
            compose.setContent {
                if (shown.value) QrToolRoute(fake.dependencies(), qrViewModel = viewModel, ioDispatcher = dispatcher)
            }
            compose.runOnIdle { viewModel.updateInput("cancelled share"); viewModel.generate() }
            compose.waitUntil(5_000) { viewModel.uiState.value.generated != null }
            compose.onNodeWithTag("qr-share").performScrollTo().performClick()
            compose.runOnIdle { shown.value = false }
            compose.waitUntil(5_000) { compose.onAllNodesWithTag("qr-tool-screen").fetchSemanticsNodes().isEmpty() }
            release.countDown()
            Thread.sleep(500)
            compose.runOnIdle {
                assertEquals(0, fake.launchAttempts)
            }
        } finally {
            release.countDown()
            dispatcher.close()
            executor.shutdownNow()
        }
    }

    @Test fun open_output_cancellation_propagates_without_error_write_or_launch() {
        val fake = FakeQrRouteDependencies()
        val viewModel = QrToolViewModel(DefaultQrProcessor())
        var invoked = false
        fake.outputFactory = {
            invoked = true
            throw CancellationException("cancel open")
        }
        compose.setContent { QrToolRoute(fake.dependencies(), qrViewModel = viewModel) }
        compose.runOnIdle { viewModel.updateInput("cancel open"); viewModel.generate() }
        compose.waitUntil(5_000) { viewModel.uiState.value.generated != null }
        compose.onNodeWithTag("qr-save").performScrollTo().performClick()
        compose.runOnIdle { fake.documentRequests.removeFirst()(Uri.parse("content://test/cancel.png")) }
        compose.waitUntil(5_000) { invoked }
        val message = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.qr_action_failed)
        compose.onNodeWithText(message).assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(0, fake.launchAttempts)
        }
    }
}

private class BlockingOutputStream(
    private val entered: CountDownLatch,
    private val release: CountDownLatch,
    private val onWrite: () -> Unit,
) : OutputStream() {
    private var first = true
    override fun write(value: Int) {
        if (first) {
            first = false
            onWrite()
            entered.countDown()
            release.await(5, TimeUnit.SECONDS)
        }
    }
}

private class CloseCountingOutputStream : OutputStream() {
    private val delegate = ByteArrayOutputStream()
    var closeCount = 0
        private set
    override fun write(value: Int) = delegate.write(value)
    override fun write(bytes: ByteArray, offset: Int, length: Int) = delegate.write(bytes, offset, length)
    override fun close() { closeCount++ }
    fun bytes(): ByteArray = delegate.toByteArray()
}

private class ThrowingCloseCountingOutputStream : OutputStream() {
    var closeCount = 0
        private set
    override fun write(value: Int) { throw java.io.IOException("write failed") }
    override fun close() { closeCount++ }
}
