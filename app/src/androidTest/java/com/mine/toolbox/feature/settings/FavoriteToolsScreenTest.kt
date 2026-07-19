package com.mine.toolbox.feature.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mine.toolbox.core.tool.DefaultToolRegistry
import com.mine.toolbox.ui.theme.TextPrimary
import com.mine.toolbox.ui.theme.ToolboxTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class FavoriteToolsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val testTools = DefaultToolRegistry.create().all

    @Test
    fun hiding_currently_visible_tool_updates_callback() {
        var changed: Pair<String, Boolean>? = null
        composeRule.setContent {
            ToolboxTheme {
                FavoriteToolsScreen(
                    tools = testTools,
                    visibleIds = listOf("text", "qr"),
                    onVisibilityChange = { id, visible -> changed = id to visible },
                    onMove = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithContentDescription("在侧边栏显示二维码").performClick()

        assertEquals("qr" to false, changed)
    }

    @Test
    fun last_visible_tool_cannot_be_hidden() {
        composeRule.setContent {
            ToolboxTheme {
                FavoriteToolsScreen(
                    tools = testTools,
                    visibleIds = listOf("text"),
                    onVisibilityChange = { _, _ -> },
                    onMove = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithContentDescription("在侧边栏显示文本处理")
            .assertIsNotEnabled()
        composeRule.onNodeWithText("至少保留一个常用功能").assertIsDisplayed()
    }

    @Test
    fun move_up_action_reorders_visible_tools() {
        var moved: Pair<Int, Int>? = null
        composeRule.setContent {
            var visibleIds by remember { mutableStateOf(listOf("text", "qr")) }
            ToolboxTheme {
                FavoriteToolsScreen(
                    tools = testTools,
                    visibleIds = visibleIds,
                    onVisibilityChange = { _, _ -> },
                    onMove = { from, to ->
                        moved = from to to
                        visibleIds = visibleIds.toMutableList().apply {
                            add(to, removeAt(from))
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithContentDescription("拖动二维码排序")
            .performCustomAccessibilityActionWithLabel("上移")

        assertEquals(1 to 0, moved)
        val qrTop = composeRule.onNodeWithText("二维码").fetchSemanticsNode().boundsInRoot.top
        val textTop = composeRule.onNodeWithText("文本处理").fetchSemanticsNode().boundsInRoot.top
        check(qrTop < textTop)
    }

    @Test
    fun drag_handle_exposes_move_up_and_move_down_actions() {
        composeRule.setContent {
            ToolboxTheme {
                FavoriteToolsScreen(
                    tools = testTools,
                    visibleIds = listOf("text", "qr"),
                    onVisibilityChange = { _, _ -> },
                    onMove = { _, _ -> },
                )
            }
        }

        val labels = composeRule.onNodeWithContentDescription("拖动文本处理排序")
            .fetchSemanticsNode().config[SemanticsActions.CustomActions]
            .map { it.label }

        assertEquals(listOf("上移", "下移"), labels)
    }

    @Test
    fun hidden_tool_handle_has_no_executable_sort_actions() {
        composeRule.setContent {
            ToolboxTheme {
                FavoriteToolsScreen(
                    tools = testTools,
                    visibleIds = listOf("text", "qr"),
                    onVisibilityChange = { _, _ -> },
                    onMove = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithContentDescription("拖动文件快传排序")
            .assertIsNotEnabled()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.CustomActions))
    }

    @Test
    fun long_press_drag_past_half_a_row_moves_once() {
        val moves = mutableListOf<Pair<Int, Int>>()
        composeRule.setContent {
            ToolboxTheme {
                FavoriteToolsScreen(
                    tools = testTools,
                    visibleIds = listOf("text", "qr"),
                    onVisibilityChange = { _, _ -> },
                    onMove = { from, to -> moves += from to to },
                )
            }
        }

        val handle = composeRule.onNodeWithContentDescription("拖动二维码排序")
        val rowHeight = composeRule.onNodeWithTag("favorite-tool-row-qr")
            .fetchSemanticsNode().boundsInRoot.height
        val dragDistance = rowHeight / 2f + 1f
        handle.performTouchInput {
            down(center)
            advanceEventTime(600L)
            moveBy(Offset(0f, -dragDistance))
            up()
        }

        composeRule.runOnIdle { assertEquals(listOf(1 to 0), moves) }
    }

    @Test
    fun visibility_switch_has_a_48_dp_touch_target() {
        composeRule.setContent {
            ToolboxTheme {
                FavoriteToolsScreen(
                    tools = testTools,
                    visibleIds = listOf("text", "qr"),
                    onVisibilityChange = { _, _ -> },
                    onMove = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithContentDescription("在侧边栏显示文本处理")
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun tool_name_uses_explicit_theme_text_color() {
        composeRule.setContent {
            ToolboxTheme {
                FavoriteToolsScreen(
                    tools = testTools,
                    visibleIds = listOf("text", "qr"),
                    onVisibilityChange = { _, _ -> },
                    onMove = { _, _ -> },
                )
            }
        }

        val textLayouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        composeRule.onNodeWithText("文本处理")
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
                action(textLayouts)
            }

        assertEquals(TextPrimary, textLayouts.single().layoutInput.style.color)
    }
}
