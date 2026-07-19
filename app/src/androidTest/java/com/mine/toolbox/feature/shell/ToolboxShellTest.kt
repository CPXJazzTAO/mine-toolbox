package com.mine.toolbox.feature.shell

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mine.toolbox.core.tool.DefaultToolRegistry
import com.mine.toolbox.ui.theme.ToolboxTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ToolboxShellTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rail_selects_tool_and_keeps_navigation_visible() {
        composeRule.setContent { TestShell() }

        composeRule.onNodeWithContentDescription("展开侧边栏").performClick()
        composeRule.onNodeWithText("文本处理").performClick()

        composeRule.onNodeWithText("文本处理功能即将开放").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("收起侧边栏").assertIsDisplayed()
    }

    @androidx.compose.runtime.Composable
    private fun TestShell() {
        val registry = remember { DefaultToolRegistry.create() }
        var state by remember {
            mutableStateOf(ToolboxUiState(visibleTools = registry.all))
        }
        ToolboxTheme {
            ToolboxShell(
                state = state,
                onAction = { action ->
                    state = when (action) {
                        ToolboxAction.ToggleRail -> state.copy(railExpanded = !state.railExpanded)
                        is ToolboxAction.SelectDestination -> state.copy(destination = action.destination)
                    }
                },
            )
        }
    }
}
