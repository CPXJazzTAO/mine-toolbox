package com.mine.toolbox

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mine.toolbox.core.favorites.FavoriteToolsRepository
import com.mine.toolbox.feature.shell.ToolboxShell
import com.mine.toolbox.feature.shell.ToolboxUiState
import com.mine.toolbox.ui.theme.ToolboxTheme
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
        val repository = application.favoriteToolsRepository
        val originalSnapshot = repository.visibleIds.value.toList()
        val deterministicSnapshot = application.toolRegistry.all.map { it.id }

        try {
            kotlinx.coroutines.runBlocking {
                repository.restoreSnapshot(deterministicSnapshot)
            }
            deterministicSnapshot.forEach { id ->
                composeRule.onNodeWithTag("toolbox-navigation-$id").assertExists()
            }
            composeRule.onAllNodesWithTag("toolbox-rail").assertCountEquals(1)

            kotlinx.coroutines.runBlocking {
                repository.setVisible("qr", false)
            }
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithTag("toolbox-navigation-qr")
                    .fetchSemanticsNodes().isEmpty()
            }
        } finally {
            kotlinx.coroutines.runBlocking {
                repository.restoreSnapshot(originalSnapshot)
            }
        }
    }

    @Test
    fun favoriteSaveSnackbarStaysAboveSystemNavigationArea() {
        val application = composeRule.activity.application as ToolboxApplication
        composeRule.runOnUiThread {
            composeRule.activity.setContent {
                ToolboxTheme {
                    ToolboxShell(
                        registry = application.toolRegistry,
                        state = ToolboxUiState(
                            visibleTools = application.toolRegistry.all,
                            favoriteSaveFailureCount = 1,
                        ),
                        onAction = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("无法保存常用工具设置，请重试").assertIsDisplayed()
        val decorView = composeRule.activity.window.decorView
        val safeDrawingBottom = decorView.rootWindowInsets.getInsets(
            android.view.WindowInsets.Type.systemBars() or
                android.view.WindowInsets.Type.displayCutout(),
        ).bottom
        val snackbarBottom = composeRule.onNodeWithTag("toolbox-save-error-snackbar")
            .fetchSemanticsNode().boundsInRoot.bottom

        assertTrue("Expected a bottom safe-drawing inset", safeDrawingBottom > 0)
        assertTrue(
            "Expected snackbar bottom $snackbarBottom <= safe bottom " +
                "${decorView.height - safeDrawingBottom}",
            snackbarBottom <= decorView.height - safeDrawingBottom,
        )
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

    private suspend fun FavoriteToolsRepository.restoreSnapshot(snapshot: List<String>) {
        val allIds = (visibleIds.value + snapshot).distinct()
        allIds.forEach { id -> setVisible(id, true) }
        snapshot.forEachIndexed { targetIndex, id ->
            val currentIndex = visibleIds.value.indexOf(id)
            if (currentIndex >= 0 && currentIndex != targetIndex) {
                move(currentIndex, targetIndex)
            }
        }
        visibleIds.value.filterNot(snapshot::contains).forEach { id ->
            setVisible(id, false)
        }
    }
}
