package com.mine.toolbox.feature.shell

import androidx.lifecycle.SavedStateHandle
import com.mine.toolbox.core.favorites.FavoriteToolsRepository
import com.mine.toolbox.core.tool.ToolFeature
import com.mine.toolbox.core.tool.ToolRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ToolboxViewModel(
    private val registry: ToolRegistry,
    private val favorites: FavoriteToolsRepository,
    private val savedStateHandle: SavedStateHandle,
    private val scope: CoroutineScope,
) {
    private val history = ArrayDeque<ToolboxDestination>()
    private val mutableUiState = MutableStateFlow(
        ToolboxUiState(
            destination = restoredDestination(),
            railExpanded = savedStateHandle[RAIL_EXPANDED_KEY] ?: false,
            visibleTools = visibleToolsFor(favorites.visibleIds.value),
        ),
    )

    val uiState: StateFlow<ToolboxUiState> = mutableUiState.asStateFlow()

    init {
        persistState(mutableUiState.value)
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            favorites.visibleIds.collect { ids ->
                updateVisibleTools(ids)
            }
        }
    }

    fun select(destination: ToolboxDestination) {
        val selected = normalizeDestination(destination, mutableUiState.value.visibleTools)
        val current = mutableUiState.value.destination
        if (selected == current) return

        history.addLast(current)
        updateState { it.copy(destination = selected) }
    }

    fun toggleRail() {
        updateState { it.copy(railExpanded = !it.railExpanded) }
    }

    fun setToolVisible(id: String, visible: Boolean) {
        if (registry.find(id) == null) return
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            favorites.setVisible(id, visible)
            updateVisibleTools(favorites.visibleIds.value)
        }
    }

    fun moveTool(from: Int, to: Int) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            favorites.move(from, to)
            updateVisibleTools(favorites.visibleIds.value)
        }
    }

    fun handleBack(): Boolean {
        val state = mutableUiState.value
        if (state.railExpanded) {
            updateState { it.copy(railExpanded = false) }
            return true
        }

        while (history.isNotEmpty()) {
            val destination = normalizeDestination(history.removeLast(), state.visibleTools)
            if (destination != state.destination) {
                updateState { it.copy(destination = destination) }
                return true
            }
        }

        if (state.destination != ToolboxDestination.Home) {
            updateState { it.copy(destination = ToolboxDestination.Home) }
            return true
        }
        return false
    }

    private fun visibleToolsFor(ids: List<String>) = ids.mapNotNull(registry::find)

    private fun updateVisibleTools(ids: List<String>) {
        val visibleTools = visibleToolsFor(ids)
        val destination = normalizeDestination(mutableUiState.value.destination, visibleTools)
        updateState { state ->
            state.copy(destination = destination, visibleTools = visibleTools)
        }
    }

    private fun normalizeDestination(
        destination: ToolboxDestination,
        visibleTools: List<ToolFeature>,
    ): ToolboxDestination = when (destination) {
        ToolboxDestination.Home,
        ToolboxDestination.Settings,
        -> destination

        is ToolboxDestination.Tool -> {
            if (visibleTools.any { it.id == destination.id }) destination else ToolboxDestination.Home
        }
    }

    private fun restoredDestination(): ToolboxDestination = when (savedStateHandle.get<String>(DESTINATION_KIND_KEY)) {
        DESTINATION_SETTINGS -> ToolboxDestination.Settings
        DESTINATION_TOOL -> savedStateHandle.get<String>(DESTINATION_TOOL_ID_KEY)
            ?.takeIf { registry.find(it) != null }
            ?.let(ToolboxDestination::Tool)
            ?: ToolboxDestination.Home
        else -> ToolboxDestination.Home
    }

    private fun updateState(transform: (ToolboxUiState) -> ToolboxUiState) {
        mutableUiState.value = transform(mutableUiState.value).also(::persistState)
    }

    private fun persistState(state: ToolboxUiState) {
        savedStateHandle[RAIL_EXPANDED_KEY] = state.railExpanded
        when (val destination = state.destination) {
            ToolboxDestination.Home -> {
                savedStateHandle[DESTINATION_KIND_KEY] = DESTINATION_HOME
                savedStateHandle.remove<String>(DESTINATION_TOOL_ID_KEY)
            }

            ToolboxDestination.Settings -> {
                savedStateHandle[DESTINATION_KIND_KEY] = DESTINATION_SETTINGS
                savedStateHandle.remove<String>(DESTINATION_TOOL_ID_KEY)
            }

            is ToolboxDestination.Tool -> {
                savedStateHandle[DESTINATION_KIND_KEY] = DESTINATION_TOOL
                savedStateHandle[DESTINATION_TOOL_ID_KEY] = destination.id
            }
        }
    }

    private companion object {
        const val DESTINATION_KIND_KEY = "toolbox.destination.kind"
        const val DESTINATION_TOOL_ID_KEY = "toolbox.destination.tool_id"
        const val RAIL_EXPANDED_KEY = "toolbox.rail.expanded"

        const val DESTINATION_HOME = "home"
        const val DESTINATION_SETTINGS = "settings"
        const val DESTINATION_TOOL = "tool"
    }
}
