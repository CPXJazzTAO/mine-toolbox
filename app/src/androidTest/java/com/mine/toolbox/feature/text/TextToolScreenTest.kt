package com.mine.toolbox.feature.text

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.platform.app.InstrumentationRegistry
import com.mine.toolbox.R
import com.mine.toolbox.feature.text.domain.TextCategory
import com.mine.toolbox.feature.text.domain.TextError
import com.mine.toolbox.feature.text.domain.TextErrorDetail
import com.mine.toolbox.feature.text.domain.TextOperation
import com.mine.toolbox.feature.text.domain.RegexSyntaxReason
import java.util.Base64
import java.util.Locale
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

        composeRule.onNodeWithTag("text-tool-screen").assertIsDisplayed()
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
    fun category_tabs_expose_one_selectable_group_and_locale_stable_tags() {
        val previousLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            composeRule.setContent { TestTextToolScreen() }

            val groupConfig = composeRule.onNodeWithTag("text-category-group")
                .fetchSemanticsNode().config
            assertTrue(groupConfig.contains(SemanticsProperties.SelectableGroup))

            TextCategory.entries.forEach { category ->
                val tag = "text-category-${category.name.lowercase(Locale.ROOT)}"
                val config = composeRule.onNodeWithTag(tag).fetchSemanticsNode().config
                assertEquals(Role.Tab, config[SemanticsProperties.Role])
                assertEquals(
                    category == TextCategory.ENCODING,
                    config[SemanticsProperties.Selected],
                )
            }
        } finally {
            Locale.setDefault(previousLocale)
        }
    }

    @Test
    fun compact_sidebar_width_keeps_category_labels_on_one_line() {
        composeRule.setContent {
            Box(Modifier.requiredSize(326.dp, 700.dp)) {
                TestTextToolScreen()
            }
        }

        val maximumSingleLineHeight = with(composeRule.density) { 24.dp.toPx() }
        listOf("编解码", "哈希", "结构化", "文本").forEach { label ->
            val labelHeight = composeRule.onNodeWithText(label, useUnmergedTree = true)
                .fetchSemanticsNode()
                .boundsInRoot
                .height
            assertTrue(
                "$label wrapped: height=$labelHeight, maximum=$maximumSingleLineHeight",
                labelHeight <= maximumSingleLineHeight,
            )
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
                    TestTextToolScreen(
                        initialState = TextToolUiState(
                            category = TextCategory.TEXT,
                            operation = TextOperation.REGEX_MATCH,
                            input = "foo",
                            options = com.mine.toolbox.feature.text.domain.TextOptions(
                                regexPattern = "foo",
                            ),
                            output = "Match 1\nValue: foo",
                            processingState = ProcessingState.SUCCESS,
                        ),
                    )
                }
            }
        }

        val viewport = composeRule.onNodeWithTag("text-compact-layout").assertIsDisplayed()
        viewport.performScrollToNode(hasTestTag("text-regex-pattern"))
        assertFullyVisibleWithin(
            composeRule.onNodeWithTag("text-regex-pattern"),
            viewport,
        )
        viewport.performScrollToNode(hasTestTag("text-execute"))
        assertFullyVisibleWithin(
            composeRule.onNodeWithTag("text-execute").assertHeightIsAtLeast(48.dp),
            viewport,
        )
        viewport.performScrollToNode(hasTestTag("text-output"))
        listOf("text-copy-result", "text-use-result", "text-clear-result").forEach { tag ->
            assertFullyVisibleWithin(
                composeRule.onNodeWithTag(tag).performScrollTo(),
                viewport,
            )
        }
    }

    @Test
    fun landscape_uses_two_adjacent_panes_without_clipping_actions() {
        composeRule.setContent {
            Box(Modifier.requiredSize(800.dp, 420.dp)) {
                TestTextToolScreen(
                    initialState = TextToolUiState(
                        category = TextCategory.TEXT,
                        operation = TextOperation.REGEX_MATCH,
                        input = "hello",
                        options = com.mine.toolbox.feature.text.domain.TextOptions(
                            regexPattern = "hello",
                        ),
                        output = "aGVsbG8=",
                        processingState = ProcessingState.SUCCESS,
                    ),
                )
            }
        }

        composeRule.onNodeWithTag("text-wide-layout").assertIsDisplayed()
        val inputPane = composeRule.onNodeWithTag("text-input-pane")
        val resultPane = composeRule.onNodeWithTag("text-result-pane")
        assertTrue(
            inputPane.fetchSemanticsNode().boundsInRoot.right <=
                resultPane.fetchSemanticsNode().boundsInRoot.left,
        )
        inputPane.performScrollToNode(hasTestTag("text-regex-pattern"))
        assertFullyVisibleWithin(composeRule.onNodeWithTag("text-regex-pattern"), inputPane)
        inputPane.performScrollToNode(hasTestTag("text-execute"))
        assertFullyVisibleWithin(
            composeRule.onNodeWithTag("text-execute").assertHeightIsAtLeast(48.dp),
            inputPane,
        )
        listOf("text-copy-result", "text-use-result", "text-clear-result").forEach { tag ->
            assertFullyVisibleWithin(
                composeRule.onNodeWithTag(tag).performScrollTo(),
                resultPane,
            )
        }
    }

    @Test
    fun compact_screen_scrolls_actions_into_view_after_keyboard_input() {
        composeRule.setContent {
            val controlledImeInsets = WindowInsets(bottom = 240.dp)
            Box(Modifier.requiredSize(360.dp, 700.dp)) {
                TestTextToolScreen(imeInsets = controlledImeInsets)
            }
        }

        val viewport = composeRule.onNodeWithTag("text-compact-layout")
        val input = composeRule.onNodeWithTag("text-input")
        input.performClick()
        input.assertIsFocused()
        input.performTextInput("keyboard input")
        assertFullyVisibleWithin(input, viewport)

        viewport.performScrollToNode(hasTestTag("text-execute"))
        val execute = composeRule.onNodeWithTag("text-execute")
        assertFullyVisibleWithin(execute, viewport)
        val screenBottom = composeRule.onNodeWithTag("text-tool-screen")
            .fetchSemanticsNode()
            .boundsInRoot
            .bottom
        val imeTop = screenBottom - with(composeRule.density) { 240.dp.toPx() }
        val viewportBottom = viewport.fetchSemanticsNode().boundsInRoot.bottom
        assertTrue(
            "Expected IME-safe viewport bottom $viewportBottom <= $imeTop",
            viewportBottom <= imeTop,
        )
    }

    @Test
    fun large_multiline_fields_stay_bounded_and_actions_reachable_in_compact_layout() {
        val largeText = (1..300).joinToString("\n") { line -> "line $line" }
        composeRule.setContent {
            Box(Modifier.requiredSize(360.dp, 700.dp)) {
                TestTextToolScreen(
                    initialState = TextToolUiState(
                        input = largeText,
                        output = largeText,
                        processingState = ProcessingState.SUCCESS,
                    ),
                )
            }
        }

        val viewport = composeRule.onNodeWithTag("text-compact-layout")
        viewport.performScrollToNode(hasTestTag("text-input"))
        assertFullyVisibleWithin(
            composeRule.onNodeWithTag("text-input").assertHeightIsEqualTo(168.dp),
            viewport,
        )
        viewport.performScrollToNode(hasTestTag("text-execute"))
        assertFullyVisibleWithin(composeRule.onNodeWithTag("text-execute"), viewport)
        viewport.performScrollToNode(hasTestTag("text-output"))
        assertFullyVisibleWithin(
            composeRule.onNodeWithTag("text-output").assertHeightIsEqualTo(168.dp),
            viewport,
        )
        assertFullyVisibleWithin(
            composeRule.onNodeWithTag("text-use-result").performScrollTo(),
            viewport,
        )
    }

    @Test
    fun large_multiline_fields_stay_bounded_and_actions_reachable_in_wide_layout() {
        val largeText = (1..300).joinToString("\n") { line -> "line $line" }
        composeRule.setContent {
            Box(Modifier.requiredSize(800.dp, 420.dp)) {
                TestTextToolScreen(
                    initialState = TextToolUiState(
                        input = largeText,
                        output = largeText,
                        processingState = ProcessingState.SUCCESS,
                    ),
                )
            }
        }

        val inputPane = composeRule.onNodeWithTag("text-input-pane")
        val resultPane = composeRule.onNodeWithTag("text-result-pane")
        inputPane.performScrollToNode(hasTestTag("text-input"))
        assertFullyVisibleWithin(
            composeRule.onNodeWithTag("text-input").assertHeightIsEqualTo(168.dp),
            inputPane,
        )
        inputPane.performScrollToNode(hasTestTag("text-execute"))
        assertFullyVisibleWithin(composeRule.onNodeWithTag("text-execute"), inputPane)
        resultPane.performScrollToNode(hasTestTag("text-output"))
        assertFullyVisibleWithin(
            composeRule.onNodeWithTag("text-output").assertHeightIsEqualTo(168.dp),
            resultPane,
        )
        assertFullyVisibleWithin(
            composeRule.onNodeWithTag("text-clear-result").performScrollTo(),
            resultPane,
        )
    }

    @Test
    fun execute_is_disabled_for_blank_input() {
        composeRule.setContent { TestTextToolScreen() }
        composeRule.onNodeWithTag("text-execute").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun all_hash_operations_allow_empty_input_but_encoding_still_requires_input() {
        composeRule.setContent { TestTextToolScreen() }

        composeRule.onNodeWithTag("text-category-hash").performClick()
        listOf("md5", "sha1", "sha256", "sha512").forEach { operation ->
            composeRule.onNodeWithTag("text-operation-$operation")
                .performScrollTo()
                .performClick()
            composeRule.onNodeWithTag("text-execute").performScrollTo().assertIsEnabled()
        }

        composeRule.onNodeWithTag("text-category-encoding").performClick()
        composeRule.onNodeWithTag("text-execute").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun real_route_hashes_the_empty_string() {
        composeRule.setContent { TextToolRoute() }

        composeRule.onNodeWithTag("text-category-hash").performClick()
        composeRule.onNodeWithTag("text-operation-md5").performClick()
        composeRule.onNodeWithTag("text-execute").performScrollTo().assertIsEnabled().performClick()

        composeRule.onNodeWithTag("text-output")
            .assertTextContains("d41d8cd98f00b204e9800998ecf8427e")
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
    fun metadata_uses_localized_labels_and_error_detail_uses_resource_formatting() {
        composeRule.setContent {
            TestTextToolScreen(
                initialState = TextToolUiState(
                    input = "token",
                    output = "decoded",
                    processingState = ProcessingState.SUCCESS,
                    metadata = linkedMapOf(
                        "matchCount" to "2",
                        "signatureVerified" to "false",
                        "exp" to "2030-01-01T00:00:00Z",
                        "iat" to "2029-01-01T00:00:00Z",
                        "nbf" to "2029-01-02T00:00:00Z",
                    ),
                ),
            )
        }

        composeRule.onNodeWithText("匹配数量：2").assertIsDisplayed()
        composeRule.onNodeWithText("签名已验证：false").assertIsDisplayed()
        composeRule.onNodeWithText("过期时间：2030-01-01T00:00:00Z").assertIsDisplayed()
        composeRule.onNodeWithText("签发时间：2029-01-01T00:00:00Z").assertIsDisplayed()
        composeRule.onNodeWithText("生效时间：2029-01-02T00:00:00Z").assertIsDisplayed()
        listOf("matchCount", "signatureVerified", "exp", "iat", "nbf").forEach { rawKey ->
            composeRule.onNodeWithText(rawKey, substring = true).assertDoesNotExist()
        }
    }

    @Test
    fun typed_error_detail_is_formatted_inline() {
        composeRule.setContent {
            TestTextToolScreen(
                initialState = TextToolUiState(
                    category = TextCategory.TEXT,
                    operation = TextOperation.REGEX_MATCH,
                    input = "text",
                    processingState = ProcessingState.ERROR,
                    error = TextError.INVALID_REGEX,
                    errorDetail = TextErrorDetail.RegexSyntax(
                        index = 0,
                        reason = RegexSyntaxReason.UNCLOSED_CHARACTER_CLASS,
                    ),
                ),
            )
        }

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val detail = context.getString(
            R.string.text_error_detail_position,
            0,
            context.getString(R.string.text_error_reason_unclosed_character_class),
        )
        val expected = context.getString(
            R.string.text_error_with_detail,
            context.getString(R.string.text_error_invalid_regex),
            detail,
        )
        composeRule.onNodeWithText(expected).assertIsDisplayed()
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
        composeRule.onNodeWithTag("text-regex-pattern").performTextInput("^foo$")
        closeSoftKeyboard()
        composeRule.onNodeWithText("忽略大小写").performClick()
        composeRule.onNodeWithText("多行模式").performClick()
        composeRule.runOnIdle {
            assertEquals("^foo$", latestState.options.regexPattern)
            assertTrue(latestState.options.ignoreCase)
            assertTrue(latestState.options.multiline)
        }

        composeRule.onNodeWithTag("text-operation-sort_lines").performScrollTo().performClick()
        composeRule.onNodeWithText("降序").performClick()
        composeRule.onNodeWithText("区分大小写").performClick()
        composeRule.runOnIdle {
            assertTrue(latestState.options.descending)
            assertTrue(latestState.options.caseSensitive)
        }

        composeRule.onNodeWithTag("text-category-structured").performClick()
        composeRule.onNodeWithTag("text-operation-timestamp_to_date")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("text-timezone").performTextInput("Pacific/Honolulu")
        composeRule.runOnIdle {
            assertEquals("Pacific/Honolulu", latestState.options.timezoneId)
        }
    }

    @Test
    fun real_route_regex_output_depends_on_pattern_ignore_case_and_multiline() {
        composeRule.setContent { TextToolRoute() }

        composeRule.onNodeWithTag("text-category-text").performClick()
        composeRule.onNodeWithTag("text-operation-regex_match").performScrollTo().performClick()
        composeRule.onNodeWithTag("text-regex-pattern").performScrollTo().performTextInput("^foo$")
        closeSoftKeyboard()
        composeRule.onNodeWithText("忽略大小写").performClick()
        composeRule.onNodeWithText("多行模式").performClick()
        composeRule.onNodeWithTag("text-input")
            .performScrollTo()
            .performTextInput("FOO\nbar\nfoo")
        closeSoftKeyboard()
        composeRule.onNodeWithTag("text-execute").performScrollTo().performClick()

        composeRule.onNodeWithTag("text-output")
            .assertTextContains(
                InstrumentationRegistry.getInstrumentation().targetContext.getString(
                    R.string.text_result_regex_match,
                    2,
                ),
                substring = true,
            )
            .assertTextContains(
                InstrumentationRegistry.getInstrumentation().targetContext.getString(
                    R.string.text_result_regex_value,
                    "FOO",
                ),
                substring = true,
            )
            .assertTextContains(
                InstrumentationRegistry.getInstrumentation().targetContext.getString(
                    R.string.text_result_regex_value,
                    "foo",
                ),
                substring = true,
            )
    }

    @Test
    fun real_route_timestamp_output_depends_on_timezone() {
        composeRule.setContent { TextToolRoute() }

        composeRule.onNodeWithTag("text-category-structured").performClick()
        composeRule.onNodeWithTag("text-operation-timestamp_to_date")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("text-timezone")
            .performScrollTo()
            .performTextInput("Pacific/Honolulu")
        closeSoftKeyboard()
        composeRule.onNodeWithTag("text-input")
            .performScrollTo()
            .performTextInput("0000000000")
        closeSoftKeyboard()
        composeRule.onNodeWithTag("text-execute").performScrollTo().performClick()

        composeRule.onNodeWithTag("text-output")
            .assertTextContains("1969-12-31 14:00:00", substring = true)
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
        imeInsets: WindowInsets = WindowInsets.ime,
    ) {
        var state by remember { mutableStateOf(initialState) }
        onStateChanged(state)
        TextToolScreen(
            state = state,
            imeInsets = imeInsets,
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
        is TextToolAction.UseResultAsInput -> state.copy(input = action.renderedOutput, error = null)
        TextToolAction.ClearInput -> state.copy(input = "", error = null)
        TextToolAction.ClearResult -> state.copy(
            output = "",
            processingState = ProcessingState.IDLE,
            error = null,
        )
    }

    private fun assertFullyVisibleWithin(
        node: SemanticsNodeInteraction,
        viewport: SemanticsNodeInteraction,
    ) {
        node.assertIsDisplayed()
        val nodeBounds = node.fetchSemanticsNode().boundsInRoot
        val viewportBounds = viewport.fetchSemanticsNode().boundsInRoot
        assertTrue(nodeBounds.left >= viewportBounds.left - 0.5f)
        assertTrue(nodeBounds.top >= viewportBounds.top - 0.5f)
        assertTrue(nodeBounds.right <= viewportBounds.right + 0.5f)
        assertTrue(nodeBounds.bottom <= viewportBounds.bottom + 0.5f)
    }
}
