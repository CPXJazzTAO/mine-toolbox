package com.mine.toolbox.feature.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mine.toolbox.core.model.RunMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val state = HomeUiState(
        mode = RunMode.LOCAL,
        tools = listOf(
            ToolEntry("text", "文本处理"),
            ToolEntry("transfer", "文件快传"),
            ToolEntry("http", "HTTP 测试"),
            ToolEntry("qr", "二维码"),
            ToolEntry("memo", "AI 备忘录"),
        ),
    )

    @Test
    fun showsLocalModeAndEveryTool() {
        composeRule.setContent { TestHomeScreen() }

        composeRule.onNodeWithText("本地模式").assertIsDisplayed()
        composeRule.onNodeWithText("文本处理").assertIsDisplayed()
        composeRule.onNodeWithText("文件快传").assertIsDisplayed()
        composeRule.onNodeWithText("HTTP 测试").assertIsDisplayed()
        composeRule.onNodeWithText("二维码").assertIsDisplayed()
        composeRule.onAllNodesWithText("AI 备忘录").assertCountEquals(2)
    }

    @Test
    fun memoInputEnablesSubmitAndInvokesCallbacks() {
        var changedText = ""
        var submitted = false
        composeRule.setContent {
            var memoText by remember { mutableStateOf("") }
            TestHomeScreen(
                memoText = memoText,
                onMemoTextChange = {
                    changedText = it
                    memoText = it
                },
                onMemoSubmit = { submitted = true },
            )
        }

        composeRule.onNodeWithContentDescription("提交备忘录").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("备忘录内容").performTextInput("明天买牛奶")
        composeRule.onNodeWithContentDescription("提交备忘录").assertIsEnabled().performClick()

        composeRule.runOnIdle {
            assertEquals("明天买牛奶", changedText)
            assertTrue(submitted)
        }
    }

    @Test
    fun toolAndSettingsClicksInvokeCallbacks() {
        var selectedTool: String? = null
        var settingsClicked = false
        composeRule.setContent {
            TestHomeScreen(
                onToolClick = { selectedTool = it },
                onSettingsClick = { settingsClicked = true },
            )
        }

        composeRule.onNodeWithText("文本处理").performClick()
        composeRule.onNodeWithContentDescription("设置").performClick()

        composeRule.runOnIdle {
            assertEquals("text", selectedTool)
            assertTrue(settingsClicked)
        }
    }

    @androidx.compose.runtime.Composable
    private fun TestHomeScreen(
        memoText: String = "",
        onMemoTextChange: (String) -> Unit = {},
        onMemoSubmit: () -> Unit = {},
        onToolClick: (String) -> Unit = {},
        onSettingsClick: () -> Unit = {},
    ) {
        HomeScreen(
            state = state,
            memoText = memoText,
            onMemoTextChange = onMemoTextChange,
            onMemoSubmit = onMemoSubmit,
            onToolClick = onToolClick,
            onSettingsClick = onSettingsClick,
        )
    }
}
