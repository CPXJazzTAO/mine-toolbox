package com.mine.toolbox.feature.home

import com.mine.toolbox.core.mode.ModeRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class HomeViewModel(
    repository: ModeRepository,
    scope: CoroutineScope,
) {
    private val tools = listOf(
        ToolEntry("text", "文本处理"),
        ToolEntry("transfer", "文件快传"),
        ToolEntry("http", "HTTP 测试"),
        ToolEntry("qr", "二维码"),
        ToolEntry("memo", "AI 备忘录"),
    )

    val uiState: StateFlow<HomeUiState> = repository.mode
        .map { HomeUiState(mode = it, tools = tools) }
        .stateIn(scope, SharingStarted.Eagerly, HomeUiState(tools = tools))
}
