package com.mine.toolbox.feature.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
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
        composeRule.onNodeWithTag("tool-memo").assertIsDisplayed()
    }

    @Test
    fun memoInputHasAccessibleFocusHeight() {
        composeRule.setContent { TestHomeScreen() }

        composeRule.onNodeWithContentDescription("备忘录内容")
            .assertHeightIsAtLeast(48.dp)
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
        val selectedTools = mutableListOf<String>()
        var settingsClicked = false
        composeRule.setContent {
            TestHomeScreen(
                onToolClick = { selectedTools += it },
                onSettingsClick = { settingsClicked = true },
            )
        }

        listOf("text", "transfer", "http", "qr", "memo").forEach { toolId ->
            composeRule.onNodeWithTag("tool-$toolId").performClick()
        }
        composeRule.onNodeWithContentDescription("设置").performClick()

        composeRule.runOnIdle {
            assertEquals(listOf("text", "transfer", "http", "qr", "memo"), selectedTools)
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
