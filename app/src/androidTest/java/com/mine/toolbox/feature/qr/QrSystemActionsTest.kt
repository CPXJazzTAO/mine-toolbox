package com.mine.toolbox.feature.qr

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.mine.toolbox.feature.qr.domain.DefaultQrProcessor
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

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
        assertEquals(1, current.closeCount)
        assertTrue(BitmapFactory.decodeByteArray(current.bytes(), 0, current.bytes().size) != null)

        compose.onNodeWithTag("qr-save").performClick()
        val stale = CloseCountingOutputStream()
        fake.outputFactory = {
            viewModel.updateInput("new")
            stale
        }
        compose.runOnIdle { fake.documentRequests.removeFirst()(Uri.parse("content://test/stale.png")) }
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
        compose.onNodeWithText("操作失败，请重试").assertIsDisplayed()
        assertEquals(1, failing.closeCount)
        assertEquals("keep me", viewModel.uiState.value.generated?.text)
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
