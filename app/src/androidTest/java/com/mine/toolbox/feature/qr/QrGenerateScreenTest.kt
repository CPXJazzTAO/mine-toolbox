package com.mine.toolbox.feature.qr

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mine.toolbox.feature.qr.domain.QrMatrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    fun compact_portrait_and_landscape_keep_actions_scrollable_with_ime() {
        var dimensions by mutableStateOf(390.dp to 844.dp)
        composeRule.setContent {
            val (width, height) = dimensions
            Box(Modifier.requiredSize(width, height)) {
                    QrToolScreen(successState(), {}, imeInsets = WindowInsets(bottom = 160.dp))
            }
        }
        listOf(390.dp to 844.dp, 844.dp to 390.dp).forEach { size ->
            composeRule.runOnIdle { dimensions = size }
            composeRule.onNodeWithTag("qr-content").performScrollToNode(hasTestTag("qr-share"))
            composeRule.onNodeWithTag("qr-share").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        }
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

    private fun successState() = QrToolUiState(
        input = "hello",
        inputCodePoints = 5,
        generationState = GenerationState.SUCCESS,
        generated = QrGeneratedResult("hello", QrMatrix.of(3, BooleanArray(9) { it % 2 == 0 })),
    )
}
