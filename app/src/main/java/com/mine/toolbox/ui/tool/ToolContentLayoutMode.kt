package com.mine.toolbox.ui.tool

import androidx.compose.runtime.staticCompositionLocalOf

enum class ToolContentLayoutMode {
    AUTO,
    COMPACT,
    WIDE,
}

val LocalToolContentLayoutMode = staticCompositionLocalOf {
    ToolContentLayoutMode.AUTO
}
