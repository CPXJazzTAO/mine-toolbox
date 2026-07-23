package com.mine.toolbox.feature.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mine.toolbox.core.tool.DefaultToolRegistry
import com.mine.toolbox.ui.theme.ToolboxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ToolboxShellTest {
    private val motionDurationScale = TestMotionDurationScale()

    @get:Rule
    val composeRule = createComposeRule(effectContext = motionDurationScale)

    @Test
    fun rail_selects_tool_and_keeps_navigation_visible() {
        composeRule.setContent { TestShell(width = 480.dp) }

        composeRule.onNodeWithContentDescription("展开侧边栏").performClick()
        composeRule.onNodeWithTag("toolbox-navigation-text").performClick()

        composeRule.onNodeWithTag("toolbox-navigation-text").assertIsSelected()
        composeRule.onNodeWithText("文本处理功能即将开放").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("展开侧边栏").assertIsDisplayed()

        composeRule.onNodeWithTag("toolbox-navigation-text").performClick()
        composeRule.onNodeWithContentDescription("收起侧边栏").assertIsDisplayed()
        composeRule.onNodeWithTag("toolbox-navigation-text").performClick()
        composeRule.onNodeWithTag("text-tool-screen").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("展开侧边栏").assertIsDisplayed()
    }

    @Test
    fun clicking_current_entry_animates_compact_rail_over_220_milliseconds() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { TestShell(width = 480.dp) }

        composeRule.onNodeWithTag("toolbox-navigation-home").performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(110)

        assertRailWidthBetween(64.dp, 240.dp)

        composeRule.mainClock.advanceTimeBy(110)
        composeRule.onNodeWithTag("toolbox-rail").assertWidthIsEqualTo(240.dp)
    }

    @Test
    fun switching_destination_changes_content_immediately_while_rail_collapses() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { TestShell(width = 480.dp) }
        composeRule.onNodeWithTag("toolbox-navigation-home").performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(220)

        composeRule.onNodeWithTag("toolbox-navigation-text").performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(110)

        composeRule.onNodeWithTag("text-tool-screen").assertIsDisplayed()
        composeRule.onNodeWithTag("toolbox-navigation-text").assertIsSelected()
        assertRailWidthBetween(64.dp, 240.dp)

        composeRule.mainClock.advanceTimeBy(110)
        composeRule.onNodeWithTag("toolbox-rail").assertWidthIsEqualTo(64.dp)
    }

    @Test
    fun rapid_current_entry_clicks_finish_at_the_latest_target() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { TestShell(width = 480.dp) }

        composeRule.onNodeWithTag("toolbox-navigation-home").performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(55)
        composeRule.onNodeWithTag("toolbox-navigation-home").performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(55)
        composeRule.onNodeWithTag("toolbox-navigation-home").performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(220)

        composeRule.onNodeWithTag("toolbox-rail").assertWidthIsEqualTo(240.dp)
        composeRule.onNodeWithContentDescription("收起侧边栏").assertIsDisplayed()
    }

    @Test
    fun compact_scrim_fades_out_over_180_milliseconds() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { TestShell(width = 480.dp) }
        composeRule.onNodeWithTag("toolbox-navigation-home").performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(220)

        composeRule.onNodeWithTag("toolbox-scrim").performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(90)
        composeRule.onNodeWithTag("toolbox-scrim").assertExists()

        composeRule.mainClock.advanceTimeBy(90)
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithTag("toolbox-scrim").assertDoesNotExist()
    }

    @Test
    fun zero_motion_duration_scale_applies_the_final_width_on_the_next_frame() {
        motionDurationScale.scaleFactor = 0f
        try {
            composeRule.mainClock.autoAdvance = false
            composeRule.setContent { TestShell(width = 480.dp) }

            composeRule.onNodeWithTag("toolbox-navigation-home").performClick()
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.mainClock.advanceTimeByFrame()

            composeRule.onNodeWithTag("toolbox-rail").assertWidthIsEqualTo(240.dp)
        } finally {
            motionDurationScale.scaleFactor = 1f
        }
    }

    @Test
    fun compact_rail_uses_required_widths_and_scrim_closes_overlay() {
        composeRule.setContent { TestShell(width = 480.dp) }

        composeRule.onNodeWithTag("toolbox-rail").assertWidthIsEqualTo(64.dp)
        composeRule.onNodeWithTag("toolbox-navigation-text").assertHeightIsAtLeast(48.dp)

        composeRule.onNodeWithContentDescription("展开侧边栏").performClick()

        composeRule.onNodeWithTag("toolbox-rail").assertWidthIsEqualTo(240.dp)
        composeRule.onNodeWithText("个人工具箱").assertDoesNotExist()
        composeRule.onNodeWithTag("toolbox-scrim")
            .assertContentDescriptionEquals("点击遮罩收起侧边栏")
            .performClick()
        composeRule.onNodeWithTag("toolbox-rail").assertWidthIsEqualTo(64.dp)
        composeRule.onNodeWithTag("toolbox-scrim").assertDoesNotExist()
        composeRule.onNodeWithText("个人工具箱").assertIsDisplayed()
    }

    @Test
    fun wide_rail_expands_side_by_side_without_hiding_main_content() {
        composeRule.setContent { TestShell(width = 700.dp) }

        composeRule.onNodeWithTag("toolbox-rail").assertWidthIsEqualTo(64.dp)
        composeRule.onNodeWithContentDescription("展开侧边栏").performClick()

        composeRule.onNodeWithTag("toolbox-rail").assertWidthIsEqualTo(240.dp)
        composeRule.onNodeWithTag("toolbox-scrim").assertDoesNotExist()
        assertRailAndMainAreAdjacent()
        composeRule.onNodeWithContentDescription("备忘录内容").assertIsDisplayed()
    }

    @Test
    fun full_registry_renders_a_selected_tool_hidden_from_the_rail() {
        composeRule.setContent {
            val registry = remember { DefaultToolRegistry.create() }
            ToolboxTheme {
                ToolboxShell(
                    registry = registry,
                    state = ToolboxUiState(
                        destination = ToolboxDestination.Tool("qr"),
                        visibleTools = registry.all.filter { it.id == "text" },
                    ),
                    onAction = {},
                )
            }
        }

        composeRule.onNodeWithText("二维码功能即将开放").assertIsDisplayed()
        composeRule.onNodeWithTag("toolbox-navigation-qr").assertDoesNotExist()
    }

    @Test
    fun favorite_save_failure_displays_non_blocking_message() {
        composeRule.setContent {
            val registry = remember { DefaultToolRegistry.create() }
            ToolboxTheme {
                ToolboxShell(
                    registry = registry,
                    state = ToolboxUiState(
                        visibleTools = registry.all,
                        favoriteSaveFailureCount = 1,
                    ),
                    onAction = {},
                )
            }
        }

        composeRule.onNodeWithText("无法保存常用工具设置，请重试").assertIsDisplayed()
        composeRule.onNodeWithTag("toolbox-navigation-text").assertIsDisplayed()
    }

    @androidx.compose.runtime.Composable
    private fun TestShell(width: Dp) {
        val registry = remember { DefaultToolRegistry.create() }
        var state by remember {
            mutableStateOf(
                ToolboxUiState(
                    visibleTools = registry.all,
                ),
            )
        }
        Box(Modifier.requiredSize(width, 700.dp)) {
            ToolboxTheme {
                ToolboxShell(
                    registry = registry,
                    state = state,
                    onAction = { action ->
                        state = when (action) {
                            ToolboxAction.ToggleRail -> state.copy(railExpanded = !state.railExpanded)
                            is ToolboxAction.SelectDestination -> {
                                if (state.destination == action.destination) {
                                    state.copy(railExpanded = !state.railExpanded)
                                } else {
                                    state.copy(
                                        destination = action.destination,
                                        railExpanded = false,
                                    )
                                }
                            }
                            is ToolboxAction.SetToolVisible -> state.copy(
                                visibleTools = state.visibleTools.filterNot { tool ->
                                    !action.visible && tool.id == action.id
                                },
                            )
                            is ToolboxAction.MoveTool -> state.copy(
                                visibleTools = state.visibleTools.toMutableList().apply {
                                    add(action.toIndex, removeAt(action.fromIndex))
                                },
                            )
                        }
                    },
                )
            }
        }
    }

    private fun assertRailWidthBetween(min: Dp, max: Dp) {
        val railWidth = composeRule.onNodeWithTag("toolbox-rail")
            .fetchSemanticsNode().boundsInRoot.width
        val minPx = with(composeRule.density) { min.toPx() }
        val maxPx = with(composeRule.density) { max.toPx() }
        assertTrue(
            "Expected rail width in ($min, $max), but was ${railWidth}px",
            railWidth > minPx && railWidth < maxPx,
        )
    }

    private fun assertRailAndMainAreAdjacent() {
        val railRight = composeRule.onNodeWithTag("toolbox-rail")
            .fetchSemanticsNode().boundsInRoot.right
        val mainLeft = composeRule.onNodeWithTag("toolbox-main-content")
            .fetchSemanticsNode().boundsInRoot.left
        assertEquals(railRight, mainLeft, 0.5f)
    }

    private class TestMotionDurationScale(
        override var scaleFactor: Float = 1f,
    ) : MotionDurationScale
}
