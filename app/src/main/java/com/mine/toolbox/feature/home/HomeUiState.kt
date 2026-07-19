package com.mine.toolbox.feature.home

import com.mine.toolbox.core.model.RunMode
import com.mine.toolbox.core.tool.ToolFeature

data class HomeUiState(
    val mode: RunMode = RunMode.LOCAL,
    val tools: List<ToolFeature> = emptyList(),
)
