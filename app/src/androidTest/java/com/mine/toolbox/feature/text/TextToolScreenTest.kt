package com.mine.toolbox.feature.text

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mine.toolbox.feature.text.domain.TextCategory
import com.mine.toolbox.feature.text.domain.TextError
import com.mine.toolbox.feature.text.domain.TextOperation
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TextToolScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun base64_flow_keeps_input_and_exposes_result_actions() {
        composeRule.setContent { TestTextToolScreen() }

        composeRule.onNodeWithTag("text-input").performTextInput("hello")
        composeRule.onNodeWithText("执行").performClick()
        composeRule.onNodeWithText("aGVsbG8=").assertIsDisplayed()
        composeRule.onNodeWithText("作为新输入").assertIsDisplayed().performClick()

        composeRule.onNodeWithTag("text-input").assertTextContains("aGVsbG8=")
    }

    @Test
    fun route_connects_screen_actions_to_the_real_processor() {
        composeRule.setContent { TextToolRoute() }

        composeRule.onNodeWithTag("text-input").performTextInput("hello")
        composeRule.onNodeWithTag("text-execute").performClick()

        composeRule.onNodeWithText("aGVsbG8=").assertIsDisplayed()
    }

    @Test
    fun category_tabs_expose_operations_for_all_four_categories() {
        composeRule.setContent { TestTextToolScreen() }

        listOf(
            "hash" to "MD5",
            "structured" to "JSON 格式化",
            "text" to "转大写",
            "encoding" to "Base64 编码",
        ).forEach { (category, firstOperation) ->
            composeRule.onNodeWithTag("text-category-$category").performClick()
            composeRule.onNodeWithText(firstOperation).assertIsDisplayed()
        }
    }

    @Test
    fun compact_layout_remains_scrollable_at_two_hundred_percent_font_scale() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale = 2f),
            ) {
                Box(Modifier.requiredSize(320.dp, 700.dp)) {
                    TestTextToolScreen()
                }
            }
        }

        composeRule.onNodeWithTag("text-compact-layout").assertIsDisplayed()
        composeRule.onNodeWithTag("text-execute")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun landscape_uses_two_adjacent_panes_without_clipping_actions() {
        composeRule.setContent {
            Box(Modifier.requiredSize(800.dp, 420.dp)) {
                TestTextToolScreen(
                    initialState = TextToolUiState(
                        input = "hello",
                        output = "aGVsbG8=",
                        processingState = ProcessingState.SUCCESS,
                    ),
                )
            }
        }

        composeRule.onNodeWithTag("text-wide-layout").assertIsDisplayed()
        val inputPane = composeRule.onNodeWithTag("text-input-pane")
            .fetchSemanticsNode().boundsInRoot
        val resultPane = composeRule.onNodeWithTag("text-result-pane")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(inputPane.right <= resultPane.left)
        composeRule.onNodeWithContentDescription("复制结果")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun compact_screen_scrolls_actions_into_view_after_keyboard_input() {
        composeRule.setContent {
            Box(Modifier.requiredSize(360.dp, 360.dp)) {
                TestTextToolScreen()
            }
        }

        composeRule.onNodeWithTag("text-input").performTextInput("keyboard input")
        composeRule.onNodeWithTag("text-execute").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun execute_is_disabled_for_blank_input() {
        composeRule.setContent { TestTextToolScreen() }
        composeRule.onNodeWithTag("text-execute").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun execute_is_disabled_and_progress_is_visible_while_processing() {
        composeRule.setContent {
            TestTextToolScreen(
                initialState = TextToolUiState(
                    input = "hello",
                    processingState = ProcessingState.PROCESSING,
                ),
            )
        }
        composeRule.onNodeWithTag("text-execute").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("text-progress").assertIsDisplayed()
    }

    @Test
    fun invalid_json_displays_typed_inline_error() {
        composeRule.setContent { TestTextToolScreen() }

        composeRule.onNodeWithTag("text-category-structured").performClick()
        composeRule.onNodeWithTag("text-operation-json_pretty").performClick()
        composeRule.onNodeWithTag("text-input").performTextInput("{invalid")
        composeRule.onNodeWithTag("text-execute").performScrollTo().performClick()

        composeRule.onNodeWithText("JSON 格式无效").assertIsDisplayed()
    }

    @Test
    fun jwt_and_weak_hash_operations_show_safety_copy() {
        composeRule.setContent { TestTextToolScreen() }

        composeRule.onNodeWithTag("text-category-structured").performClick()
        composeRule.onNodeWithTag("text-operation-jwt_decode").performScrollTo().performClick()
        composeRule.onNodeWithText("JWT 签名未验证，请勿据此信任令牌内容。")
            .assertIsDisplayed()

        composeRule.onNodeWithTag("text-category-hash").performClick()
        composeRule.onNodeWithTag("text-operation-md5").performClick()
        composeRule.onNodeWithText("仅用于兼容旧系统，不适合密码或安全用途。")
            .assertIsDisplayed()
        composeRule.onNodeWithTag("text-operation-sha1").performScrollTo().performClick()
        composeRule.onNodeWithText("仅用于兼容旧系统，不适合密码或安全用途。")
            .assertIsDisplayed()
    }

    @Test
    fun regex_sort_and_date_operations_render_and_update_specific_controls() {
        var latestState = TextToolUiState()
        composeRule.setContent {
            TestTextToolScreen(onStateChanged = { latestState = it })
        }

        composeRule.onNodeWithTag("text-category-text").performClick()
        composeRule.onNodeWithTag("text-operation-regex_match").performScrollTo().performClick()
        composeRule.onNodeWithText("正则表达式").assertIsDisplayed()
        composeRule.onNodeWithText("忽略大小写").performClick()
        composeRule.onNodeWithText("多行模式").performClick()
        composeRule.runOnIdle {
            assertTrue(latestState.options.ignoreCase)
            assertTrue(latestState.options.multiline)
        }

        composeRule.onNodeWithTag("text-operation-sort_lines").performScrollTo().performClick()
        composeRule.onNodeWithText("降序").assertIsDisplayed()
        composeRule.onNodeWithText("区分大小写").assertIsDisplayed()

        composeRule.onNodeWithTag("text-category-structured").performClick()
        composeRule.onNodeWithTag("text-operation-timestamp_to_date")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText("时区").assertIsDisplayed()
    }

    @Test
    fun copy_action_has_accessible_semantics_and_copies_without_changing_output() {
        val clipboard = InstrumentationRegistry.getInstrumentation().targetContext
            .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        composeRule.setContent {
            TestTextToolScreen(
                initialState = TextToolUiState(
                    input = "hello",
                    output = "aGVsbG8=",
                    processingState = ProcessingState.SUCCESS,
                ),
            )
        }

        composeRule.onNodeWithContentDescription("复制结果")
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        composeRule.onNodeWithText("结果已复制").assertIsDisplayed()
        composeRule.onNodeWithTag("text-output").assertTextContains("aGVsbG8=")
        composeRule.runOnIdle {
            assertEquals("aGVsbG8=", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
        }
    }

    @Composable
    private fun TestTextToolScreen(
        initialState: TextToolUiState = TextToolUiState(),
        onStateChanged: (TextToolUiState) -> Unit = {},
    ) {
        var state by remember { mutableStateOf(initialState) }
        onStateChanged(state)
        TextToolScreen(
            state = state,
            onAction = { action ->
                state = reduceForTest(state, action)
            },
        )
    }

    private fun reduceForTest(
        state: TextToolUiState,
        action: TextToolAction,
    ): TextToolUiState = when (action) {
        is TextToolAction.SelectCategory -> state.copy(
            category = action.category,
            operation = TextOperation.entries.first { it.category == action.category },
            processingState = ProcessingState.IDLE,
            error = null,
        )
        is TextToolAction.SelectOperation -> state.copy(
            category = action.operation.category,
            operation = action.operation,
            processingState = ProcessingState.IDLE,
            error = null,
        )
        is TextToolAction.UpdateInput -> state.copy(input = action.input, error = null)
        is TextToolAction.UpdateOptions -> state.copy(options = action.options, error = null)
        TextToolAction.Execute -> when {
            state.operation == TextOperation.BASE64_ENCODE -> state.copy(
                processingState = ProcessingState.SUCCESS,
                output = Base64.getEncoder().encodeToString(state.input.toByteArray()),
                error = null,
            )
            state.operation == TextOperation.JSON_PRETTY -> state.copy(
                processingState = ProcessingState.ERROR,
                error = TextError.INVALID_JSON,
                output = "",
            )
            else -> state
        }
        TextToolAction.UseResultAsInput -> state.copy(input = state.output, error = null)
        TextToolAction.ClearInput -> state.copy(input = "", error = null)
        TextToolAction.ClearResult -> state.copy(
            output = "",
            processingState = ProcessingState.IDLE,
            error = null,
        )
    }
}
