package com.mine.toolbox.feature.shell

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import com.mine.toolbox.core.favorites.FavoriteToolsRepository
import com.mine.toolbox.core.favorites.InMemoryFavoriteToolsRepository
import com.mine.toolbox.core.tool.ToolCategory
import com.mine.toolbox.core.tool.ToolFeature
import com.mine.toolbox.core.tool.ToolIconKey
import com.mine.toolbox.core.tool.ToolRegistry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ToolboxViewModelTest {
    private val mainDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `selecting current destination toggles rail`() = runTest {
        val viewModel = toolboxViewModel()

        viewModel.select(ToolboxDestination.Home)
        assertTrue(viewModel.uiState.value.railExpanded)

        viewModel.select(ToolboxDestination.Home)
        assertFalse(viewModel.uiState.value.railExpanded)
    }

    @Test
    fun `selecting another destination while expanded collapses rail`() = runTest {
        val viewModel = toolboxViewModel()

        viewModel.toggleRail()
        viewModel.select(ToolboxDestination.Tool("text"))

        assertEquals(ToolboxDestination.Tool("text"), viewModel.uiState.value.destination)
        assertFalse(viewModel.uiState.value.railExpanded)
    }

    @Test
    fun `hiding selected tool returns home`() = runTest {
        val favorites = InMemoryFavoriteToolsRepository(listOf("text", "qr"))
        val viewModel = toolboxViewModel(favorites)

        viewModel.select(ToolboxDestination.Tool("qr"))
        viewModel.setToolVisible("qr", false)
        advanceUntilIdle()

        assertEquals(ToolboxDestination.Home, viewModel.uiState.value.destination)
    }

    @Test
    fun `hiding tool viewed before settings returns home and clears invalid history`() = runTest {
        val favorites = InMemoryFavoriteToolsRepository(listOf("text", "qr"))
        val viewModel = toolboxViewModel(favorites)

        viewModel.select(ToolboxDestination.Tool("qr"))
        viewModel.select(ToolboxDestination.Settings)
        viewModel.setToolVisible("qr", false)
        advanceUntilIdle()

        assertEquals(ToolboxDestination.Home, viewModel.uiState.value.destination)
        assertFalse(viewModel.canHandleBack)
        assertFalse(viewModel.handleBack())
    }

    @Test
    fun `back collapses rail before navigating`() = runTest {
        val viewModel = toolboxViewModel()

        viewModel.select(ToolboxDestination.Tool("text"))
        viewModel.toggleRail()

        assertTrue(viewModel.handleBack())
        assertFalse(viewModel.uiState.value.railExpanded)
        assertEquals(ToolboxDestination.Tool("text"), viewModel.uiState.value.destination)
    }

    @Test
    fun `back navigates history then home then lets system handle it`() = runTest {
        val viewModel = toolboxViewModel()

        viewModel.select(ToolboxDestination.Tool("text"))
        viewModel.select(ToolboxDestination.Settings)

        assertTrue(viewModel.handleBack())
        assertEquals(ToolboxDestination.Tool("text"), viewModel.uiState.value.destination)
        assertTrue(viewModel.handleBack())
        assertEquals(ToolboxDestination.Home, viewModel.uiState.value.destination)
        assertFalse(viewModel.handleBack())
    }

    @Test
    fun `can handle back reflects rail destination and history`() = runTest {
        val viewModel = toolboxViewModel()

        assertFalse(viewModel.canHandleBack)

        viewModel.select(ToolboxDestination.Tool("text"))
        assertTrue(viewModel.canHandleBack)

        assertTrue(viewModel.handleBack())
        assertFalse(viewModel.canHandleBack)

        viewModel.toggleRail()
        assertTrue(viewModel.canHandleBack)
    }

    @Test
    fun `state restores selected destination and rail expansion`() = runTest {
        val savedStateHandle = SavedStateHandle()
        val firstViewModel = toolboxViewModel(
            savedStateHandle = savedStateHandle,
        )

        firstViewModel.select(ToolboxDestination.Tool("qr"))
        firstViewModel.toggleRail()

        val restoredViewModel = toolboxViewModel(
            savedStateHandle = savedStateHandle,
        )

        assertEquals(ToolboxDestination.Tool("qr"), restoredViewModel.uiState.value.destination)
        assertTrue(restoredViewModel.uiState.value.railExpanded)
    }

    @Test
    fun `visible tools use registered metadata in favorite order`() = runTest {
        val favorites = InMemoryFavoriteToolsRepository(listOf("qr", "missing", "text"))
        val viewModel = toolboxViewModel(favorites)

        assertEquals(listOf("qr", "text"), viewModel.uiState.value.visibleTools.map(ToolFeature::id))
    }

    @Test
    fun `moving a tool updates its visible order`() = runTest {
        val favorites = InMemoryFavoriteToolsRepository(listOf("text", "qr"))
        val viewModel = toolboxViewModel(favorites)

        viewModel.moveTool(0, 1)
        advanceUntilIdle()

        assertEquals(listOf("qr", "text"), viewModel.uiState.value.visibleTools.map(ToolFeature::id))
    }

    @Test
    fun `successful hidden tool save interleaved with settings selection returns home`() = runTest {
        val favorites = ControlledFavoriteToolsRepository(listOf("text", "qr"))
        val viewModel = toolboxViewModel(favorites)

        viewModel.select(ToolboxDestination.Tool("qr"))
        viewModel.setToolVisible("qr", false)
        runCurrent()
        viewModel.select(ToolboxDestination.Settings)
        favorites.complete(success = true)
        advanceUntilIdle()

        assertEquals(ToolboxDestination.Home, viewModel.uiState.value.destination)
        assertEquals(listOf("text"), viewModel.uiState.value.visibleTools.map(ToolFeature::id))
    }

    @Test
    fun `failed favorite save retains selected tool and emits non blocking error`() = runTest {
        val favorites = ControlledFavoriteToolsRepository(listOf("text", "qr"))
        val viewModel = toolboxViewModel(favorites)

        viewModel.select(ToolboxDestination.Tool("qr"))
        viewModel.setToolVisible("qr", false)
        runCurrent()

        assertEquals(ToolboxDestination.Tool("qr"), viewModel.uiState.value.destination)
        assertEquals(0L, viewModel.uiState.value.favoriteSaveFailureCount)

        favorites.complete(success = false)
        advanceUntilIdle()

        assertEquals(ToolboxDestination.Tool("qr"), viewModel.uiState.value.destination)
        assertEquals(listOf("text", "qr"), viewModel.uiState.value.visibleTools.map(ToolFeature::id))
        assertEquals(1L, viewModel.uiState.value.favoriteSaveFailureCount)
    }

    @Test
    fun `double rail toggle leaves history available for back navigation`() = runTest {
        val viewModel = toolboxViewModel()

        viewModel.select(ToolboxDestination.Tool("text"))
        viewModel.select(ToolboxDestination.Settings)
        viewModel.toggleRail()
        viewModel.toggleRail()

        assertFalse(viewModel.uiState.value.railExpanded)
        assertTrue(viewModel.handleBack())
        assertEquals(ToolboxDestination.Tool("text"), viewModel.uiState.value.destination)
        assertTrue(viewModel.handleBack())
        assertEquals(ToolboxDestination.Home, viewModel.uiState.value.destination)
    }

    @Test
    fun `clearing ViewModelStore cancels favorite collection`() = runTest {
        val favorites = InMemoryFavoriteToolsRepository(listOf("text", "qr"))
        val store = ViewModelStore()
        val owner = object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = store
        }
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                toolboxViewModel(favorites) as T
        }
        val viewModel = ViewModelProvider(owner, factory)[ToolboxViewModel::class.java]
        advanceUntilIdle()

        store.clear()
        favorites.setVisible("qr", false)
        advanceUntilIdle()

        assertEquals(listOf("text", "qr"), viewModel.uiState.value.visibleTools.map(ToolFeature::id))
    }

    private fun toolboxViewModel(
        favorites: FavoriteToolsRepository = InMemoryFavoriteToolsRepository(listOf("text", "qr")),
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
    ): ToolboxViewModel = ToolboxViewModel(
        registry = ToolRegistry(listOf(feature("text"), feature("qr"))),
        favorites = favorites,
        savedStateHandle = savedStateHandle,
    )

    private fun feature(id: String) = ToolFeature(
        id = id,
        titleRes = 1,
        iconKey = ToolIconKey.TEXT,
        category = ToolCategory.GENERAL,
        defaultVisible = true,
        content = {},
    )

    private class ControlledFavoriteToolsRepository(
        initialVisibleIds: List<String>,
    ) : FavoriteToolsRepository {
        private val mutableVisibleIds = MutableStateFlow(initialVisibleIds)
        private val completion = CompletableDeferred<Boolean>()
        override val visibleIds: StateFlow<List<String>> = mutableVisibleIds

        override suspend fun setVisible(id: String, visible: Boolean): Boolean {
            val success = completion.await()
            if (success && !visible) mutableVisibleIds.value -= id
            return success
        }

        override suspend fun move(fromIndex: Int, toIndex: Int): Boolean = true

        fun complete(success: Boolean) {
            completion.complete(success)
        }
    }
}
