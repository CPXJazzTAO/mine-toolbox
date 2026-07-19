package com.mine.toolbox.core.favorites

import kotlinx.coroutines.flow.StateFlow

interface FavoriteToolsRepository {
    val visibleIds: StateFlow<List<String>>

    suspend fun setVisible(id: String, visible: Boolean)

    suspend fun move(fromIndex: Int, toIndex: Int)
}

fun resolveVisibleIds(
    savedIds: List<String>,
    registryIds: List<String>,
    defaultVisibleIds: Set<String>,
): List<String> {
    val validSaved = savedIds.distinct().filter { it in registryIds }
    val newDefaults = registryIds.filter { it in defaultVisibleIds && it !in validSaved }
    return (validSaved + newDefaults).ifEmpty { registryIds.take(1) }
}
