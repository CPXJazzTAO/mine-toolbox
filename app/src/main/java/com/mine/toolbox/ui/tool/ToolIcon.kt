package com.mine.toolbox.ui.tool

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.ui.graphics.vector.ImageVector
import com.mine.toolbox.core.tool.ToolIconKey

fun ToolIconKey.imageVector(): ImageVector = when (this) {
    ToolIconKey.TEXT -> Icons.Outlined.Description
    ToolIconKey.TRANSFER -> Icons.AutoMirrored.Outlined.Send
    ToolIconKey.HTTP -> Icons.Outlined.Code
    ToolIconKey.QR -> Icons.Outlined.QrCode
    ToolIconKey.MEMO -> Icons.AutoMirrored.Outlined.EventNote
}
