package com.mine.toolbox.core.mode

import com.mine.toolbox.core.model.RunMode
import kotlinx.coroutines.flow.StateFlow

interface ModeRepository {
    val mode: StateFlow<RunMode>

    suspend fun setMode(mode: RunMode)
}
