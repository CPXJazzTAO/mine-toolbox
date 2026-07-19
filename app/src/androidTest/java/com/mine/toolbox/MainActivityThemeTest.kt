package com.mine.toolbox

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityThemeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun usesWindowWithoutPlatformActionBar() {
        assertNull(composeRule.activity.actionBar)
    }

    @Test
    fun activity_observes_application_owned_registry_and_repository() {
        val application = composeRule.activity.application as ToolboxApplication

        composeRule.onAllNodesWithTag("toolbox-rail").assertCountEquals(1)
        application.toolRegistry.all.forEach { feature ->
            composeRule.onNodeWithTag("toolbox-navigation-${feature.id}").assertExists()
        }

        try {
            kotlinx.coroutines.runBlocking {
                application.favoriteToolsRepository.setVisible("qr", false)
            }
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithTag("toolbox-navigation-qr")
                    .fetchSemanticsNodes().isEmpty()
            }
        } finally {
            kotlinx.coroutines.runBlocking {
                application.favoriteToolsRepository.setVisible("qr", true)
            }
        }
    }

    @Test
    fun railControlsStayOutsideSystemBars() {
        val systemBars = composeRule.activity.window.decorView.rootWindowInsets
            .getInsets(android.view.WindowInsets.Type.systemBars())
        val screenHeight = composeRule.activity.window.decorView.height
        val toggleBounds = composeRule.onNodeWithTag("toolbox-navigation-toggle")
            .fetchSemanticsNode().boundsInRoot
        val settingsBounds = composeRule.onNodeWithTag("toolbox-navigation-settings")
            .fetchSemanticsNode().boundsInRoot

        assertTrue(toggleBounds.top >= systemBars.top)
        assertTrue(settingsBounds.bottom <= screenHeight - systemBars.bottom)
    }

    @Test
    fun railControlsStayOutsideReverseLandscapeSafeDrawingEdges() {
        composeRule.activity.requestedOrientation =
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.activity.window.decorView.width >
                composeRule.activity.window.decorView.height
        }
        val decorView = composeRule.activity.window.decorView
        val safeDrawing = decorView.rootWindowInsets.getInsets(
            android.view.WindowInsets.Type.systemBars() or
                android.view.WindowInsets.Type.displayCutout(),
        )
        val toggleBounds = composeRule.onNodeWithTag("toolbox-navigation-toggle")
            .fetchSemanticsNode().boundsInRoot

        assertTrue("Expected a left safe-drawing inset", safeDrawing.left > 0)
        assertTrue(
            "Expected toggle left ${toggleBounds.left} >= safe inset ${safeDrawing.left}",
            toggleBounds.left >= safeDrawing.left,
        )
    }

    @Test
    fun settingsRowsStayOutsideSystemBars() {
        val statusBarTop = composeRule.activity.window.decorView.rootWindowInsets
            .getInsets(android.view.WindowInsets.Type.systemBars())
            .top

        composeRule.onNodeWithTag("toolbox-navigation-settings").performClick()
        val firstRowTop = composeRule.onNodeWithTag("favorite-tool-row-text")
            .fetchSemanticsNode().boundsInRoot.top

        assertTrue(firstRowTop >= statusBarTop)
    }

    @Test
    fun settingsRowsStayOutsideLandscapeSystemBars() {
        composeRule.activity.requestedOrientation =
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.activity.window.decorView.width >
                composeRule.activity.window.decorView.height
        }
        val decorView = composeRule.activity.window.decorView
        val rightSystemBar = decorView.rootWindowInsets
            .getInsets(android.view.WindowInsets.Type.systemBars())
            .right

        composeRule.onNodeWithTag("toolbox-navigation-settings").performClick()
        val firstRowRight = composeRule.onNodeWithTag("favorite-tool-row-text")
            .fetchSemanticsNode().boundsInRoot.right

        assertTrue(firstRowRight <= decorView.width - rightSystemBar)
    }
}
