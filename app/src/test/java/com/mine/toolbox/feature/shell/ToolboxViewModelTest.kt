package com.mine.toolbox.feature.shell

import androidx.lifecycle.SavedStateHandle
import com.mine.toolbox.core.favorites.InMemoryFavoriteToolsRepository
import com.mine.toolbox.core.tool.ToolCategory
import com.mine.toolbox.core.tool.ToolFeature
import com.mine.toolbox.core.tool.ToolIconKey
import com.mine.toolbox.core.tool.ToolRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ToolboxViewModelTest {
    @Test
    fun `hiding selected tool returns home`() = runTest {
        val favorites = InMemoryFavoriteToolsRepository(listOf("text", "qr"))
        val viewModel = toolboxViewModel(favorites, backgroundScope)

        viewModel.select(ToolboxDestination.Tool("qr"))
        viewModel.setToolVisible("qr", false)
        advanceUntilIdle()

        assertEquals(ToolboxDestination.Home, viewModel.uiState.value.destination)
    }

    @Test
    fun `back collapses rail before navigating`() = runTest {
        val viewModel = toolboxViewModel(scope = backgroundScope)

        viewModel.select(ToolboxDestination.Tool("text"))
        viewModel.toggleRail()

        assertTrue(viewModel.handleBack())
        assertFalse(viewModel.uiState.value.railExpanded)
        assertEquals(ToolboxDestination.Tool("text"), viewModel.uiState.value.destination)
    }

    @Test
    fun `back navigates history then home then lets system handle it`() = runTest {
        val viewModel = toolboxViewModel(scope = backgroundScope)

        viewModel.select(ToolboxDestination.Tool("text"))
        viewModel.select(ToolboxDestination.Settings)

        assertTrue(viewModel.handleBack())
        assertEquals(ToolboxDestination.Tool("text"), viewModel.uiState.value.destination)
        assertTrue(viewModel.handleBack())
        assertEquals(ToolboxDestination.Home, viewModel.uiState.value.destination)
        assertFalse(viewModel.handleBack())
    }

    @Test
    fun `state restores selected destination and rail expansion`() = runTest {
        val savedStateHandle = SavedStateHandle()
        val firstViewModel = toolboxViewModel(
            savedStateHandle = savedStateHandle,
            scope = backgroundScope,
        )

        firstViewModel.select(ToolboxDestination.Tool("qr"))
        firstViewModel.toggleRail()

        val restoredViewModel = toolboxViewModel(
            savedStateHandle = savedStateHandle,
            scope = backgroundScope,
        )

        assertEquals(ToolboxDestination.Tool("qr"), restoredViewModel.uiState.value.destination)
        assertTrue(restoredViewModel.uiState.value.railExpanded)
    }

    @Test
    fun `visible tools use registered metadata in favorite order`() = runTest {
        val favorites = InMemoryFavoriteToolsRepository(listOf("qr", "missing", "text"))
        val viewModel = toolboxViewModel(favorites, backgroundScope)

        assertEquals(listOf("qr", "text"), viewModel.uiState.value.visibleTools.map(ToolFeature::id))
    }

    @Test
    fun `moving a tool updates its visible order`() = runTest {
        val favorites = InMemoryFavoriteToolsRepository(listOf("text", "qr"))
        val viewModel = toolboxViewModel(favorites, backgroundScope)

        viewModel.moveTool(0, 1)
        advanceUntilIdle()

        assertEquals(listOf("qr", "text"), viewModel.uiState.value.visibleTools.map(ToolFeature::id))
    }

    private fun toolboxViewModel(
        favorites: InMemoryFavoriteToolsRepository = InMemoryFavoriteToolsRepository(listOf("text", "qr")),
        scope: CoroutineScope,
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
    ): ToolboxViewModel = ToolboxViewModel(
        registry = ToolRegistry(listOf(feature("text"), feature("qr"))),
        favorites = favorites,
        savedStateHandle = savedStateHandle,
        scope = scope,
    )

    private fun feature(id: String) = ToolFeature(
        id = id,
        titleRes = 1,
        iconKey = ToolIconKey.TEXT,
        category = ToolCategory.GENERAL,
        defaultVisible = true,
        content = {},
    )
}
