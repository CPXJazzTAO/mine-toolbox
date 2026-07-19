package com.mine.toolbox.feature.home

import com.mine.toolbox.core.model.RunMode

data class ToolEntry(
    val id: String,
    val title: String,
)

data class HomeUiState(
    val mode: RunMode = RunMode.LOCAL,
    val tools: List<ToolEntry> = emptyList(),
)
