package com.mine.toolbox.feature.home

import com.mine.toolbox.core.model.RunMode
import com.mine.toolbox.core.mode.InMemoryModeRepository
import com.mine.toolbox.core.tool.ToolCategory
import com.mine.toolbox.core.tool.ToolFeature
import com.mine.toolbox.core.tool.ToolIconKey
import com.mine.toolbox.core.tool.ToolRegistry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeViewModelTest {
    @Test
    fun usesInjectedRegistryForHomeTools() = runTest {
        val tools = listOf(tool("custom"))
        val viewModel = HomeViewModel(
            repository = InMemoryModeRepository(),
            scope = backgroundScope,
            registry = ToolRegistry(tools),
        )

        assertEquals(RunMode.LOCAL, viewModel.uiState.value.mode)
        assertEquals(listOf("custom"), viewModel.uiState.value.tools.map(ToolFeature::id))
    }

    private fun tool(id: String) = ToolFeature(
        id = id,
        titleRes = 1,
        iconKey = ToolIconKey.TEXT,
        category = ToolCategory.GENERAL,
        defaultVisible = true,
        content = {},
    )
}
