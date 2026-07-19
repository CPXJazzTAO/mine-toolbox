package com.mine.toolbox.core.favorites

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class InMemoryFavoriteToolsRepository(initialVisibleIds: List<String>) : FavoriteToolsRepository {
    private val mutableVisibleIds = MutableStateFlow(initialVisibleIds.distinct())

    init {
        require(mutableVisibleIds.value.isNotEmpty())
    }

    override val visibleIds: StateFlow<List<String>> = mutableVisibleIds.asStateFlow()

    override suspend fun setVisible(id: String, visible: Boolean) {
        val currentIds = mutableVisibleIds.value
        val updatedIds = when {
            visible && id !in currentIds -> currentIds + id
            !visible && id in currentIds && currentIds.size > 1 -> currentIds - id
            else -> currentIds
        }
        mutableVisibleIds.value = updatedIds
    }

    override suspend fun move(fromIndex: Int, toIndex: Int) {
        val currentIds = mutableVisibleIds.value
        if (fromIndex !in currentIds.indices || toIndex !in currentIds.indices) return

        val updatedIds = currentIds.toMutableList().apply {
            add(toIndex, removeAt(fromIndex))
        }
        mutableVisibleIds.value = updatedIds
    }
}
