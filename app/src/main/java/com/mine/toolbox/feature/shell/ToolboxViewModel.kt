package com.mine.toolbox.feature.shell

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mine.toolbox.core.favorites.FavoriteToolsRepository
import com.mine.toolbox.core.tool.ToolFeature
import com.mine.toolbox.core.tool.ToolRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ToolboxViewModel(
    private val registry: ToolRegistry,
    private val favorites: FavoriteToolsRepository,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val stateLock = Any()
    private val history = ArrayDeque<ToolboxDestination>()
    private var lastNonSettingsDestination: ToolboxDestination = ToolboxDestination.Home
    private val mutableUiState: MutableStateFlow<ToolboxUiState>
    val uiState: StateFlow<ToolboxUiState>

    val canHandleBack: Boolean
        get() = synchronized(stateLock) {
            val state = mutableUiState.value
            state.railExpanded ||
                state.destination != ToolboxDestination.Home ||
                history.any { destination ->
                    normalizeDestination(destination, state.visibleTools) != state.destination
                }
        }

    init {
        val initialVisibleTools = visibleToolsFor(favorites.visibleIds.value)
        val initialState = synchronized(stateLock) {
            val destination = normalizeDestination(restoredDestination(), initialVisibleTools)
            lastNonSettingsDestination = if (destination == ToolboxDestination.Settings) {
                normalizeDestination(restoredLastNonSettingsDestination(), initialVisibleTools)
            } else {
                destination
            }
            ToolboxUiState(
                destination = destination,
                railExpanded = savedStateHandle[RAIL_EXPANDED_KEY] ?: false,
                visibleTools = initialVisibleTools,
            ).also(::persistStateLocked)
        }
        mutableUiState = MutableStateFlow(initialState)
        uiState = mutableUiState.asStateFlow()

        viewModelScope.launch {
            favorites.visibleIds.collect { ids ->
                updateVisibleTools(ids)
            }
        }
    }

    fun select(destination: ToolboxDestination) {
        synchronized(stateLock) {
            val selected = normalizeDestination(destination, mutableUiState.value.visibleTools)
            val current = mutableUiState.value.destination
            if (selected == current) return

            lastNonSettingsDestination = if (selected == ToolboxDestination.Settings) {
                current.takeUnless { it == ToolboxDestination.Settings }
                    ?: lastNonSettingsDestination
            } else {
                selected
            }
            history.addLast(current)
            updateStateLocked { it.copy(destination = selected) }
        }
    }

    fun toggleRail() {
        synchronized(stateLock) {
            updateStateLocked { it.copy(railExpanded = !it.railExpanded) }
        }
    }

    fun setToolVisible(id: String, visible: Boolean) {
        if (registry.find(id) == null) return
        if (!visible) {
            synchronized(stateLock) {
                val hiddenDestination = ToolboxDestination.Tool(id)
                removeUnavailableHistory(setOf(id))
                val hidesManagedContent = mutableUiState.value.destination == hiddenDestination ||
                    mutableUiState.value.destination == ToolboxDestination.Settings &&
                    lastNonSettingsDestination == hiddenDestination
                if (lastNonSettingsDestination == hiddenDestination) {
                    lastNonSettingsDestination = ToolboxDestination.Home
                }
                if (hidesManagedContent) {
                    updateStateLocked { it.copy(destination = ToolboxDestination.Home) }
                } else {
                    persistStateLocked(mutableUiState.value)
                }
            }
        }
        viewModelScope.launch {
            favorites.setVisible(id, visible)
        }
    }

    fun moveTool(from: Int, to: Int) {
        viewModelScope.launch {
            favorites.move(from, to)
        }
    }

    fun handleBack(): Boolean = synchronized(stateLock) {
        val state = mutableUiState.value
        if (state.railExpanded) {
            updateStateLocked { it.copy(railExpanded = false) }
            return@synchronized true
        }

        while (history.isNotEmpty()) {
            val destination = normalizeDestination(history.removeLast(), state.visibleTools)
            if (destination != state.destination) {
                updateStateLocked { it.copy(destination = destination) }
                return@synchronized true
            }
        }

        if (state.destination != ToolboxDestination.Home) {
            updateStateLocked { it.copy(destination = ToolboxDestination.Home) }
            return@synchronized true
        }
        false
    }

    private fun visibleToolsFor(ids: List<String>) = ids.mapNotNull(registry::find)

    private fun updateVisibleTools(ids: List<String>) {
        val visibleTools = visibleToolsFor(ids)
        synchronized(stateLock) {
            val previousLastNonSettings = lastNonSettingsDestination
            lastNonSettingsDestination = normalizeDestination(previousLastNonSettings, visibleTools)
            val unavailableIds = registry.all.map(ToolFeature::id) - visibleTools.map(ToolFeature::id).toSet()
            removeUnavailableHistory(unavailableIds.toSet())
            val currentDestination = mutableUiState.value.destination
            val destination = if (
                currentDestination == ToolboxDestination.Settings &&
                previousLastNonSettings is ToolboxDestination.Tool &&
                lastNonSettingsDestination == ToolboxDestination.Home
            ) {
                ToolboxDestination.Home
            } else {
                normalizeDestination(currentDestination, visibleTools)
            }
            updateStateLocked { state ->
                state.copy(destination = destination, visibleTools = visibleTools)
            }
        }
    }

    private fun removeUnavailableHistory(unavailableIds: Set<String>) {
        val validHistory = history.filterNot { destination ->
            destination is ToolboxDestination.Tool && destination.id in unavailableIds
        }
        history.clear()
        history.addAll(validHistory)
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

    private fun restoredLastNonSettingsDestination(): ToolboxDestination = when (
        savedStateHandle.get<String>(LAST_DESTINATION_KIND_KEY)
    ) {
        DESTINATION_TOOL -> savedStateHandle.get<String>(LAST_DESTINATION_TOOL_ID_KEY)
            ?.takeIf { registry.find(it) != null }
            ?.let(ToolboxDestination::Tool)
            ?: ToolboxDestination.Home
        else -> ToolboxDestination.Home
    }

    private fun updateStateLocked(transform: (ToolboxUiState) -> ToolboxUiState) {
        mutableUiState.value = transform(mutableUiState.value).also(::persistStateLocked)
    }

    private fun persistStateLocked(state: ToolboxUiState) {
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
        when (val destination = lastNonSettingsDestination) {
            is ToolboxDestination.Tool -> {
                savedStateHandle[LAST_DESTINATION_KIND_KEY] = DESTINATION_TOOL
                savedStateHandle[LAST_DESTINATION_TOOL_ID_KEY] = destination.id
            }

            ToolboxDestination.Home,
            ToolboxDestination.Settings,
            -> {
                savedStateHandle[LAST_DESTINATION_KIND_KEY] = DESTINATION_HOME
                savedStateHandle.remove<String>(LAST_DESTINATION_TOOL_ID_KEY)
            }
        }
    }

    private companion object {
        const val DESTINATION_KIND_KEY = "toolbox.destination.kind"
        const val DESTINATION_TOOL_ID_KEY = "toolbox.destination.tool_id"
        const val RAIL_EXPANDED_KEY = "toolbox.rail.expanded"
        const val LAST_DESTINATION_KIND_KEY = "toolbox.last_non_settings.kind"
        const val LAST_DESTINATION_TOOL_ID_KEY = "toolbox.last_non_settings.tool_id"

        const val DESTINATION_HOME = "home"
        const val DESTINATION_SETTINGS = "settings"
        const val DESTINATION_TOOL = "tool"
    }
}
