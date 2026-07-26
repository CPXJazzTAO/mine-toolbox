package com.mine.toolbox.feature.text

import android.os.ParcelFileDescriptor
import android.view.WindowInsets
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mine.toolbox.MainActivity
import com.mine.toolbox.ToolboxApplication
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TextToolImeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun execute_action_remains_visible_with_the_real_software_keyboard() {
        val previousSetting = shell("settings get secure show_ime_with_hard_keyboard")
        shell("settings put secure show_ime_with_hard_keyboard 1")
        try {
            val application = composeRule.activity.application as ToolboxApplication
            runBlocking {
                application.favoriteToolsRepository.setVisible("text", true)
            }
            composeRule.onNodeWithTag("toolbox-navigation-text").performClick()
            val input = composeRule.onNodeWithTag("text-input")
            input.performScrollTo()
            input.performClick()
            input.performTextInput("keyboard")
            input.assertIsFocused()

            val decorView = composeRule.activity.window.decorView
            composeRule.waitUntil(timeoutMillis = 5_000) {
                decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true
            }

            val execute = composeRule.onNodeWithTag("text-execute")
                .performScrollTo()
                .assertIsDisplayed()
            val inputMethodState = shell("dumpsys input_method")
            assertTrue(
                "Expected the system input method to be shown",
                inputMethodState.contains("mInputShown=true"),
            )
            assertTrue(
                "Expected Compose to hold a real input-method connection",
                inputMethodState
                    .lineSequence()
                    .firstOrNull { it.trimStart().startsWith("mServedInputConnection=") }
                    ?.endsWith("=null") == false,
            )
        } finally {
            closeSoftKeyboard()
            if (previousSetting == "null" || previousSetting.isBlank()) {
                shell("settings delete secure show_ime_with_hard_keyboard")
            } else {
                shell("settings put secure show_ime_with_hard_keyboard $previousSetting")
            }
        }
    }

    private fun shell(command: String): String {
        val descriptor = InstrumentationRegistry.getInstrumentation()
            .uiAutomation
            .executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(descriptor)
            .bufferedReader()
            .use { reader -> reader.readText().trim() }
    }
}
