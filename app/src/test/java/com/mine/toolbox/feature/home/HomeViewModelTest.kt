package com.mine.toolbox.feature.home

import com.mine.toolbox.core.model.RunMode
import com.mine.toolbox.core.mode.InMemoryModeRepository
import com.mine.toolbox.core.tool.ToolFeature
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeViewModelTest {
    @Test
    fun exposesLocalModeAndFirstReleaseTools() = runTest {
        val viewModel = HomeViewModel(InMemoryModeRepository(), backgroundScope)

        assertEquals(RunMode.LOCAL, viewModel.uiState.value.mode)
        assertEquals(
            listOf("text", "transfer", "http", "qr", "memo"),
            viewModel.uiState.value.tools.map(ToolFeature::id),
        )
    }
}
