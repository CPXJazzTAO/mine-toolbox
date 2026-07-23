package com.mine.toolbox

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class ToolboxNavigationTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun clearSavedFavorites() {
        targetContext.getSharedPreferences("favorite_tools", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @After
    fun closeActivity() {
        scenario?.close()
    }

    @Test
    fun hidden_tool_persists_after_recreation_and_back_collapses_expanded_rail() {
        scenario = ActivityScenario.launch(MainActivity::class.java)

        composeRule.onNodeWithContentDescription("展开侧边栏").performClick()
        composeRule.onNodeWithTag("toolbox-navigation-qr").performClick()

        scenario?.recreate()

        composeRule.onNodeWithContentDescription("展开侧边栏").assertIsDisplayed()
        composeRule.onNodeWithTag("toolbox-navigation-qr").assertIsSelected()
        composeRule.onNodeWithTag("toolbox-navigation-qr").performClick()
        composeRule.onNodeWithContentDescription("收起侧边栏").assertIsDisplayed()
        pressSystemBack()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("展开侧边栏")
                .fetchSemanticsNodes().size == 1
        }
        composeRule.onNodeWithText("二维码功能即将开放").assertIsDisplayed()

        composeRule.onNodeWithTag("toolbox-navigation-settings").performClick()
        composeRule.onNodeWithContentDescription("拖动文件快传排序")
            .performCustomAccessibilityActionWithLabel("上移")
        composeRule.onNodeWithContentDescription("在侧边栏显示二维码").performClick()

        composeRule.onNodeWithText("个人工具箱").assertIsDisplayed()
        composeRule.onNodeWithTag("toolbox-navigation-qr").assertDoesNotExist()
        assertTransferPrecedesText()

        scenario?.recreate()

        composeRule.onNodeWithTag("toolbox-navigation-qr").assertDoesNotExist()
        assertTransferPrecedesText()
        composeRule.onNodeWithContentDescription("展开侧边栏").performClick()
        pressBack()
        composeRule.onNodeWithContentDescription("展开侧边栏").assertIsDisplayed()
        composeRule.onNodeWithTag("toolbox-navigation-qr").assertDoesNotExist()
    }

    @Test
    fun text_route_uses_the_real_screen_while_other_tools_remain_placeholders() {
        scenario = ActivityScenario.launch(MainActivity::class.java)

        composeRule.onNodeWithTag("toolbox-navigation-text").performClick()
        composeRule.onNodeWithTag("text-tool-screen").assertIsDisplayed()

        assertPlaceholderRoute("transfer", R.string.tool_transfer)
        assertPlaceholderRoute("http", R.string.tool_http)
        assertPlaceholderRoute("qr", R.string.tool_qr)
        assertPlaceholderRoute("memo", R.string.tool_memo)
    }

    private fun assertTransferPrecedesText() {
        val transferTop = composeRule.onNodeWithTag("toolbox-navigation-transfer")
            .fetchSemanticsNode().boundsInRoot.top
        val textTop = composeRule.onNodeWithTag("toolbox-navigation-text")
            .fetchSemanticsNode().boundsInRoot.top
        check(transferTop < textTop) {
            "Expected file transfer before text processing, but $transferTop >= $textTop"
        }
    }

    private fun assertPlaceholderRoute(id: String, titleRes: Int) {
        composeRule.onNodeWithTag("toolbox-navigation-$id").performClick()
        composeRule.onNodeWithText(
            targetContext.getString(
                R.string.tool_placeholder,
                targetContext.getString(titleRes),
            ),
        ).assertIsDisplayed()
    }

    private fun pressSystemBack() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("input keyevent KEYCODE_BACK")
            .close()
    }
}
