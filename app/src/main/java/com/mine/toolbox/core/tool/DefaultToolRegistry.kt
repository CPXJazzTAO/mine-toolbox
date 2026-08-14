package com.mine.toolbox.core.tool

import com.mine.toolbox.R
import com.mine.toolbox.feature.placeholder.PlaceholderToolScreen
import com.mine.toolbox.feature.qr.QrToolRoute
import com.mine.toolbox.feature.text.TextToolRoute

object DefaultToolRegistry {
    fun create(): ToolRegistry = ToolRegistry(
        listOf(
            ToolFeature(
                id = "text",
                titleRes = R.string.tool_text,
                iconKey = ToolIconKey.TEXT,
                category = ToolCategory.GENERAL,
                defaultVisible = true,
                content = { TextToolRoute() },
            ),
            feature("transfer", R.string.tool_transfer, ToolIconKey.TRANSFER, ToolCategory.GENERAL),
            feature("http", R.string.tool_http, ToolIconKey.HTTP, ToolCategory.NETWORK),
            ToolFeature(
                id = "qr",
                titleRes = R.string.tool_qr,
                iconKey = ToolIconKey.QR,
                category = ToolCategory.GENERAL,
                defaultVisible = true,
                content = { QrToolRoute() },
            ),
            feature("memo", R.string.tool_memo, ToolIconKey.MEMO, ToolCategory.AI),
        ),
    )

    private fun feature(
        id: String,
        titleRes: Int,
        iconKey: ToolIconKey,
        category: ToolCategory,
    ) = ToolFeature(
        id = id,
        titleRes = titleRes,
        iconKey = iconKey,
        category = category,
        defaultVisible = true,
        content = { PlaceholderToolScreen(titleRes) },
    )
}
