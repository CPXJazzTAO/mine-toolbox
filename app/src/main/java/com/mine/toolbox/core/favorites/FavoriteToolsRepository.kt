package com.mine.toolbox.core.favorites

import kotlinx.coroutines.flow.StateFlow

interface FavoriteToolsRepository {
    val visibleIds: StateFlow<List<String>>

    suspend fun setVisible(id: String, visible: Boolean): Boolean

    suspend fun move(fromIndex: Int, toIndex: Int): Boolean
}
