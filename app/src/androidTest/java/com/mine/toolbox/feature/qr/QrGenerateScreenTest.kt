package com.mine.toolbox.feature.qr

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelectable
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mine.toolbox.feature.qr.domain.QrMatrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QrGenerateScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun generation_actions_emit_typed_actions_and_stale_result_disables_exports() {
        val actions = mutableListOf<QrToolAction>()
        var state by mutableStateOf(successState())
        composeRule.setContent { QrToolScreen(state, actions::add) }
        composeRule.onNodeWithText("保存图片").performScrollTo().assertIsEnabled().performClick()
        composeRule.onNodeWithText("分享").performScrollTo().assertIsEnabled().performClick()
        composeRule.runOnIdle {
            assertTrue(actions.contains(QrToolAction.SaveImage))
            assertTrue(actions.contains(QrToolAction.ShareImage))
            state = state.copy(input = "changed")
        }

        composeRule.onNodeWithText("复制原文").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithText("保存图片").assertIsNotEnabled()
        composeRule.onNodeWithText("分享").assertIsNotEnabled()
        composeRule.onNodeWithText("内容已修改，请重新生成").assertIsDisplayed()
    }

    @Test
    fun tabs_counter_error_and_touch_targets_have_accessible_semantics() {
        composeRule.setContent {
            QrToolScreen(
                successState().copy(inputCodePoints = 2001, error = QrUiError.INPUT_TOO_LONG),
                {},
            )
        }
        composeRule.onNodeWithTag("qr-tabs").assertIsDisplayed()
        composeRule.onNodeWithTag("qr-tab-generate").assertIsSelectable().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("qr-tab-scan").assertIsSelectable().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("qr-counter").assertTextContains("2001 / 2000")
        composeRule.onNodeWithTag("qr-error").assertIsDisplayed()
        composeRule.onNodeWithTag("qr-generate").performScrollTo().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun narrow_portrait_stacks_actions_in_order_and_keeps_them_reachable() {
        composeRule.setContent {
            Box(Modifier.requiredSize(390.dp, 844.dp)) {
                    QrToolScreen(successState(), {}, imeInsets = WindowInsets(bottom = 160.dp))
            }
        }
        composeRule.onNodeWithTag("qr-content").performScrollToNode(hasTestTag("qr-share"))
        val copyBounds = composeRule.onNodeWithTag("qr-copy").fetchSemanticsNode().boundsInRoot
        val saveBounds = composeRule.onNodeWithTag("qr-save").fetchSemanticsNode().boundsInRoot
        val shareBounds = composeRule.onNodeWithTag("qr-share").fetchSemanticsNode().boundsInRoot
        assertTrue("Expected copy above save: copy=$copyBounds save=$saveBounds", copyBounds.center.y < saveBounds.center.y)
        assertTrue("Expected save above share: save=$saveBounds share=$shareBounds", saveBounds.center.y < shareBounds.center.y)
        assertActionsReachable()
    }

    @Test
    fun wide_landscape_places_all_actions_on_the_same_row_and_keeps_them_reachable() {
        composeRule.setContent {
            Box(Modifier.requiredSize(844.dp, 390.dp)) {
                QrToolScreen(successState(), {}, imeInsets = WindowInsets(bottom = 40.dp))
            }
        }
        composeRule.onNodeWithTag("qr-content").performScrollToNode(hasTestTag("qr-share"))
        val copyBounds = composeRule.onNodeWithTag("qr-copy").fetchSemanticsNode().boundsInRoot
        val saveBounds = composeRule.onNodeWithTag("qr-save").fetchSemanticsNode().boundsInRoot
        val shareBounds = composeRule.onNodeWithTag("qr-share").fetchSemanticsNode().boundsInRoot
        assertTrue(kotlin.math.abs(copyBounds.center.y - saveBounds.center.y) <= 1f)
        assertTrue(kotlin.math.abs(saveBounds.center.y - shareBounds.center.y) <= 1f)
        assertActionsReachable()
    }

    @Test
    fun system_action_intents_have_strict_mime_uri_and_grants() {
        val create = QrSystemActions.createDocumentIntent("qr-code.png")
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, create.action)
        assertEquals("image/png", create.type)
        assertEquals("qr-code.png", create.getStringExtra(Intent.EXTRA_TITLE))

        val contentUri = Uri.parse("content://com.mine.toolbox.qr-files/qr-share/qr-code.png")
        val share = QrSystemActions.shareIntent(contentUri)
        assertEquals(Intent.ACTION_SEND, share.action)
        assertEquals("image/png", share.type)
        assertEquals(contentUri, share.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
        assertTrue(share.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertThrows(IllegalArgumentException::class.java) {
            QrSystemActions.shareIntent(Uri.parse("file:///tmp/qr-code.png"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            QrSystemActions.shareIntent(Uri.parse("https://example.com/qr.png"))
        }

        assertEquals("https", QrSystemActions.viewIntent("https://example.com/a")?.data?.scheme)
        assertNull(QrSystemActions.viewIntent("javascript:alert(1)"))
        assertNull(QrSystemActions.viewIntent("https://example.com\nextra"))
        assertFalse(QrSystemActions.viewIntent("https://example.com")!!.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun actions_remain_scrollable_at_two_hundred_percent_font_scale() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                Box(Modifier.requiredSize(390.dp, 844.dp)) {
                    QrToolScreen(successState(), {})
                }
            }
        }
        composeRule.onNodeWithTag("qr-content").performScrollToNode(hasTestTag("qr-share"))
        composeRule.onNodeWithTag("qr-share").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun generated_result_has_accessible_heading_focus_and_android_argb_bitmap() {
        var state by mutableStateOf(QrToolUiState(input = "hello", inputCodePoints = 5))
        composeRule.setContent { QrToolScreen(state, {}) }
        composeRule.runOnIdle { state = successState() }
        composeRule.onNodeWithTag("qr-result-title").assertIsDisplayed().assertIsFocused()
        composeRule.onNodeWithText("二维码已生成，可保存或分享").assertIsDisplayed()

        val bytes = java.io.ByteArrayOutputStream().also { output ->
            QrImageExporter().writePng(successState().generated!!.matrix, output)
        }.toByteArray()
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertEquals(Bitmap.Config.ARGB_8888, bitmap.config)
    }

    @Test
    fun real_ime_keeps_result_actions_reachable() {
        val originalSetting = runShell("settings get secure show_ime_with_hard_keyboard").trim()
        var hideKeyboardRequest by mutableStateOf(0)
        runBodyWithGuaranteedCleanup(
            body = {
                runShell("settings put secure show_ime_with_hard_keyboard 1")
                composeRule.setContent {
                    val hostView = LocalView.current
                    val focusManager = LocalFocusManager.current
                    LaunchedEffect(hideKeyboardRequest) {
                        if (hideKeyboardRequest > 0) {
                            focusManager.clearFocus(force = true)
                            hostView.windowInsetsController?.hide(android.view.WindowInsets.Type.ime())
                        }
                    }
                    Box(Modifier.requiredSize(390.dp, 844.dp)) {
                        QrToolScreen(successState(), {})
                    }
                }
                composeRule.runOnIdle { hideKeyboardRequest++ }
                composeRule.waitForIdle()
                if (isImeShown()) runShell("input keyevent KEYCODE_BACK")
                assertTrue("Unable to establish an initially hidden IME", waitForImeShown(false))

                composeRule.onNodeWithTag("qr-input").performClick().assertIsFocused()
                assertTrue("IME did not become visible for the focused QR input", waitForImeShown(true))

                val packageName = InstrumentationRegistry.getInstrumentation().targetContext.packageName
                val imeTargetExpectedPackage = packageName
                assertTrue(
                    "Focused window must belong to the app under test",
                    Regex("mCurrentFocus=.*${Regex.escape(packageName)}")
                        .containsMatchIn(runShell("dumpsys window")),
                )
                assertEquals(
                    "Current IME target must belong to the app under test",
                    imeTargetExpectedPackage,
                    currentImeTargetPackage(inputMethodDump()),
                )

                composeRule.onNodeWithTag("qr-content").performScrollToNode(hasTestTag("qr-share"))
                composeRule.onNodeWithTag("qr-share").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            },
            cleanup = {
                cleanupImeAndSetting(originalSetting) {
                    composeRule.runOnIdle { hideKeyboardRequest++ }
                    composeRule.waitForIdle()
                }
            },
        )
    }

    @Test
    fun guaranteed_cleanup_restores_setting_and_hidden_ime_when_body_throws() {
        val originalSetting = runShell("settings get secure show_ime_with_hard_keyboard").trim()
        val expected = assertThrows(IllegalStateException::class.java) {
            runBodyWithGuaranteedCleanup(
                body = {
                    runShell("settings put secure show_ime_with_hard_keyboard ${if (originalSetting == "1") 0 else 1}")
                    throw IllegalStateException("intentional body failure")
                },
                cleanup = { cleanupImeAndSetting(originalSetting) },
            )
        }
        assertEquals("intentional body failure", expected.message)
        assertEquals(originalSetting, runShell("settings get secure show_ime_with_hard_keyboard").trim())
        assertFalse("IME must be hidden after failing-body cleanup", isImeShown())
    }

    @Test
    fun guaranteed_cleanup_keeps_body_failure_and_suppresses_cleanup_failure() {
        val thrown = assertThrows(IllegalStateException::class.java) {
            runBodyWithGuaranteedCleanup(
                body = { throw IllegalStateException("body") },
                cleanup = { throw IllegalArgumentException("cleanup") },
            )
        }
        assertEquals("body", thrown.message)
        assertEquals(1, thrown.suppressed.size)
        assertEquals("cleanup", thrown.suppressed.single().message)
    }

    @Test
    fun injected_safe_area_is_applied_to_content() {
        composeRule.setContent {
            Box(Modifier.requiredSize(390.dp, 844.dp)) {
                QrToolScreen(
                    successState(),
                    {},
                    safeInsets = WindowInsets(left = 12.dp, top = 24.dp, right = 12.dp, bottom = 32.dp),
                )
            }
        }
        val screen = composeRule.onNodeWithTag("qr-tool-screen").fetchSemanticsNode().boundsInRoot
        val content = composeRule.onNodeWithTag("qr-content").fetchSemanticsNode().boundsInRoot
        assertTrue(content.left > screen.left)
        assertTrue(content.top > screen.top)
        assertTrue(content.right < screen.right)
        assertTrue(content.bottom < screen.bottom)
    }

    private fun successState() = QrToolUiState(
        input = "hello",
        inputCodePoints = 5,
        generationState = GenerationState.SUCCESS,
        generated = QrGeneratedResult("hello", QrMatrix.of(3, BooleanArray(9) { it % 2 == 0 })),
    )

    private fun inputMethodDump(): String {
        return runShell("dumpsys input_method")
    }

    private fun currentImeTargetPackage(dump: String): String? {
        val currentWindow = Regex("^\\s*mCurFocusedWindow=(\\S+)", RegexOption.MULTILINE)
            .find(dump)?.groupValues?.get(1) ?: return null
        return Regex(
            "^\\s*targetWin=${Regex.escape(currentWindow)} \\[([^]]+)]",
            RegexOption.MULTILINE,
        ).findAll(dump).lastOrNull()?.groupValues?.get(1)
    }

    private fun runShell(command: String): String {
        val descriptor = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(descriptor).bufferedReader().use { it.readText() }
    }

    private fun isImeShown(): Boolean = Regex("^\\s*mInputShown=true", RegexOption.MULTILINE)
        .containsMatchIn(inputMethodDump())

    private fun waitForImeShown(expected: Boolean, timeoutMillis: Long = 10_000): Boolean {
        val deadline = android.os.SystemClock.uptimeMillis() + timeoutMillis
        while (android.os.SystemClock.uptimeMillis() < deadline) {
            if (isImeShown() == expected) return true
            android.os.SystemClock.sleep(100)
        }
        return isImeShown() == expected
    }

    private fun cleanupImeAndSetting(originalSetting: String, beforeHide: () -> Unit = {}) {
        var failure: Throwable? = null
        fun attempt(block: () -> Unit) {
            try {
                block()
            } catch (throwable: Throwable) {
                if (failure == null) failure = throwable else failure!!.addSuppressed(throwable)
            }
        }
        attempt { beforeHide() }
        attempt {
            if (isImeShown()) runShell("input keyevent KEYCODE_BACK")
            check(waitForImeShown(false)) { "IME cleanup did not reach mInputShown=false" }
        }
        attempt {
            if (originalSetting == "null" || originalSetting.isEmpty()) {
                runShell("settings delete secure show_ime_with_hard_keyboard")
            } else {
                require(originalSetting.matches(Regex("[0-9]+")))
                runShell("settings put secure show_ime_with_hard_keyboard $originalSetting")
            }
        }
        attempt {
            assertEquals(originalSetting, runShell("settings get secure show_ime_with_hard_keyboard").trim())
        }
        failure?.let { throw it }
    }

    private fun runBodyWithGuaranteedCleanup(body: () -> Unit, cleanup: () -> Unit) {
        var bodyFailure: Throwable? = null
        try {
            body()
        } catch (throwable: Throwable) {
            bodyFailure = throwable
        }
        var cleanupFailure: Throwable? = null
        try {
            cleanup()
        } catch (throwable: Throwable) {
            cleanupFailure = throwable
        }
        bodyFailure?.let { primary ->
            cleanupFailure?.let(primary::addSuppressed)
            throw primary
        }
        cleanupFailure?.let { throw it }
    }

    private fun assertActionsReachable() {
        listOf("qr-copy", "qr-save", "qr-share").forEach { tag ->
            composeRule.onNodeWithTag("qr-content").performScrollToNode(hasTestTag(tag))
            composeRule.onNodeWithTag(tag).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        }
    }
}
