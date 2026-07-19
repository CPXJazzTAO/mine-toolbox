package com.mine.toolbox

import android.app.Application
import com.mine.toolbox.core.favorites.SharedPreferencesFavoriteToolsRepository
import com.mine.toolbox.core.tool.DefaultToolRegistry

class ToolboxApplication : Application() {
    val toolRegistry by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        DefaultToolRegistry.create()
    }

    val favoriteToolsRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        SharedPreferencesFavoriteToolsRepository(this, toolRegistry)
    }
}
