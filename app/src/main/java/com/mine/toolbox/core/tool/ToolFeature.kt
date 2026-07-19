package com.mine.toolbox.core.tool

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable

enum class ToolCategory { GENERAL, NETWORK, AI }

enum class ToolIconKey { TEXT, TRANSFER, HTTP, QR, MEMO }

data class ToolFeature(
    val id: String,
    @param:StringRes val titleRes: Int,
    val iconKey: ToolIconKey,
    val category: ToolCategory,
    val defaultVisible: Boolean,
    val content: @Composable () -> Unit,
) {
    init {
        require(id.matches(Regex("[a-z][a-z0-9_-]*")))
    }
}
