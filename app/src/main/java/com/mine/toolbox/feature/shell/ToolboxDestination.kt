package com.mine.toolbox.feature.shell

sealed interface ToolboxDestination {
    data object Home : ToolboxDestination
    data object Settings : ToolboxDestination
    data class Tool(val id: String) : ToolboxDestination
}
