package com.mine.toolbox.core.mode

import com.mine.toolbox.core.model.RunMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class InMemoryModeRepository : ModeRepository {
    private val mutableMode = MutableStateFlow(RunMode.LOCAL)

    override val mode: StateFlow<RunMode> = mutableMode.asStateFlow()

    override suspend fun setMode(mode: RunMode) {
        mutableMode.value = mode
    }
}
