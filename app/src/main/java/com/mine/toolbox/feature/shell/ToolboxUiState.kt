package com.mine.toolbox.feature.shell

import com.mine.toolbox.core.tool.ToolFeature

data class ToolboxUiState(
    val destination: ToolboxDestination = ToolboxDestination.Home,
    val railExpanded: Boolean = false,
    val allTools: List<ToolFeature> = emptyList(),
    val visibleTools: List<ToolFeature> = emptyList(),
)
