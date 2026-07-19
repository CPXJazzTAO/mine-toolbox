package com.mine.toolbox.feature.home

import com.mine.toolbox.core.mode.ModeRepository
import com.mine.toolbox.core.tool.DefaultToolRegistry
import com.mine.toolbox.core.tool.ToolFeature
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class HomeViewModel(
    repository: ModeRepository,
    scope: CoroutineScope,
    tools: List<ToolFeature> = DefaultToolRegistry.create().all,
) {
    val uiState: StateFlow<HomeUiState> = repository.mode
        .map { HomeUiState(mode = it, tools = tools) }
        .stateIn(scope, SharingStarted.Eagerly, HomeUiState(tools = tools))
}
