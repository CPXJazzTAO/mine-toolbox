package com.mine.toolbox.feature.qr

import android.content.Intent
import android.content.ClipboardManager
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.runtime.mutableStateOf
import androidx.test.platform.app.InstrumentationRegistry
import com.mine.toolbox.feature.qr.domain.QrMatrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayOutputStream

class QrSystemActionsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun result_only_exposes_open_for_strict_http_links() {
        val state = mutableStateOf(resultState("plain"))
        compose.setContent { QrToolScreen(state.value, {}) }
        listOf("plain", "javascript:alert(1)", "file:///tmp/a", "content://x", "https://bad.example\ntext").forEach { text ->
            compose.runOnIdle { state.value = resultState(text) }
            compose.onNodeWithTag("qr-open-link").assertDoesNotExist()
        }
        compose.runOnIdle { state.value = resultState("https://example.com/a") }
        compose.onNodeWithTag("qr-open-link").assertIsDisplayed()
    }

    @Test fun intents_are_minimal_and_read_only() {
        val share = QrSystemActions.shareIntent(Uri.parse("content://com.mine.toolbox.qr-files/qr-share/code.png"))
        assertEquals(Intent.ACTION_SEND, share.action)
        assertEquals("image/png", share.type)
        assertTrue(share.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals(0, share.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        assertEquals("https", QrSystemActions.viewIntent("https://example.com")?.data?.scheme)
        assertNull(QrSystemActions.viewIntent("javascript:alert(1)"))
        assertEquals("package", QrSystemActions.appSettingsIntent("com.mine.toolbox").data?.scheme)
    }

    @Test fun clipboard_share_png_and_stale_document_are_auditable() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        QrSystemActions.copyText(context, "private memo")
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        assertEquals("private memo", clipboard.primaryClip?.getItemAt(0)?.text?.toString())

        val matrix = QrMatrix.of(3, BooleanArray(9) { it % 2 == 0 })
        val share = QrImageExporter().createShareFile(context, matrix) as QrExportResult.Success
        assertEquals("content", share.value.scheme)
        context.contentResolver.openInputStream(share.value)!!.use { input ->
            assertTrue(BitmapFactory.decodeStream(input) != null)
        }

        val snapshot = QrGeneratedResult("old", matrix)
        val output = ByteArrayOutputStream()
        assertNull(QrSaveCoordinator.writeIfCurrent(snapshot, QrGeneratedResult("new", matrix), output, QrImageExporter()))
        assertEquals(0, output.size())
        val currentOutput = ByteArrayOutputStream()
        assertTrue(QrSaveCoordinator.writeIfCurrent(snapshot, snapshot, currentOutput, QrImageExporter()) is QrExportResult.Success)
        assertTrue(BitmapFactory.decodeByteArray(currentOutput.toByteArray(), 0, currentOutput.size()) != null)
    }

    private fun resultState(text: String) = QrToolUiState(
        selectedTab = QrTab.SCAN,
        scanState = ScanState.RESULT,
        scanResult = QrScanResult(text),
    )
}
