package com.mine.toolbox.core.tool

class ToolRegistry(features: List<ToolFeature>) {
    val all = features.toList()

    init {
        require(all.map { it.id }.distinct().size == all.size)
    }

    fun find(id: String): ToolFeature? = all.firstOrNull { it.id == id }
}
