package com.mine.toolbox

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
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
        composeRule.onNodeWithTag("qr-tool-screen").assertIsDisplayed()

        composeRule.onNodeWithTag("toolbox-navigation-settings").performClick()
        composeRule.onNodeWithContentDescription("拖动文件快传排序")
            .performCustomAccessibilityActionWithLabel("上移")
        composeRule.onNodeWithContentDescription("在侧边栏显示二维码").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithText("个人工具箱").assertIsDisplayed()
            }.isSuccess
        }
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
    fun text_and_qr_routes_use_real_screens_while_unimplemented_tools_remain_placeholders() {
        scenario = ActivityScenario.launch(MainActivity::class.java)

        composeRule.onNodeWithTag("toolbox-navigation-text").performClick()
        composeRule.onNodeWithTag("text-tool-screen").assertIsDisplayed()

        assertPlaceholderRoute("transfer", R.string.tool_transfer)
        assertPlaceholderRoute("http", R.string.tool_http)
        composeRule.onNodeWithTag("toolbox-navigation-qr").performClick()
        composeRule.onNodeWithTag("qr-tool-screen").assertIsDisplayed()
        composeRule.onNodeWithText(
            targetContext.getString(R.string.tool_placeholder, targetContext.getString(R.string.tool_qr)),
        ).assertDoesNotExist()
        assertPlaceholderRoute("memo", R.string.tool_memo)
    }

    @Test
    fun qr_destination_and_expanded_rail_survive_recreation_but_qr_input_does_not() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        ensureQrVisible()
        composeRule.onNodeWithTag("toolbox-navigation-qr").performClick()
        composeRule.onNodeWithTag("qr-input").performTextReplacement("temporary secret")
        composeRule.onNodeWithTag("toolbox-navigation-qr").performClick()
        composeRule.onNodeWithTag("toolbox-navigation-qr").performClick()
        composeRule.onNodeWithTag("qr-input").assertTextContains("temporary secret")
        composeRule.onNodeWithTag("toolbox-navigation-qr").performClick()

        scenario?.recreate()

        composeRule.onNodeWithTag("toolbox-navigation-qr").assertIsSelected()
        composeRule.onNodeWithTag("toolbox-navigation-qr").performClick()
        composeRule.onNodeWithTag("qr-tool-screen").assertIsDisplayed()
        composeRule.onNodeWithTag("qr-input").assertTextContains("")
        composeRule.onNodeWithText("temporary secret").assertDoesNotExist()
    }

    @Test
    fun text_input_options_and_result_survive_real_activity_recreation() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.onNodeWithTag("toolbox-navigation-text").performClick()
        composeRule.onNodeWithTag("text-category-text").performClick()
        composeRule.onNodeWithTag("text-operation-sort_lines").performScrollTo().performClick()
        composeRule.onNodeWithText(targetContext.getString(R.string.text_descending)).performClick()
        composeRule.onNodeWithText(targetContext.getString(R.string.text_case_sensitive)).performClick()
        composeRule.onNodeWithTag("text-input").performScrollTo().performTextReplacement("A\nb")
        composeRule.onNodeWithTag("text-execute").performScrollTo().performClick()
        composeRule.onNodeWithTag("text-output").assertTextContains("b\nA")

        scenario?.recreate()

        composeRule.onNodeWithTag("text-operation-sort_lines").assertIsSelected()
        composeRule.onNodeWithText(targetContext.getString(R.string.text_descending)).assertIsOn()
        composeRule.onNodeWithText(targetContext.getString(R.string.text_case_sensitive)).assertIsOn()
        composeRule.onNodeWithTag("text-input").assertTextContains("A\nb")
        composeRule.onNodeWithTag("text-output").assertTextContains("b\nA")
    }

    @Test
    fun near_two_mib_input_does_not_overflow_real_activity_saved_state() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.onNodeWithTag("toolbox-navigation-text").performClick()
        val nearLimitInput = "中".repeat(699_000)

        composeRule.onNodeWithTag("text-input").performTextReplacement(nearLimitInput)
        composeRule.onNodeWithTag("text-input")
            .assertTextContains("中".repeat(64), substring = true)
        composeRule.waitForIdle()

        scenario?.recreate()

        composeRule.onNodeWithTag("text-tool-screen").assertIsDisplayed()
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

    private fun ensureQrVisible() {
        if (composeRule.onAllNodesWithContentDescription("二维码").fetchSemanticsNodes().isNotEmpty()) return
        composeRule.onNodeWithTag("toolbox-navigation-settings").performClick()
        composeRule.onNodeWithContentDescription(
            targetContext.getString(R.string.favorite_tool_visibility, targetContext.getString(R.string.tool_qr)),
        ).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("二维码").fetchSemanticsNodes().isNotEmpty()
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
