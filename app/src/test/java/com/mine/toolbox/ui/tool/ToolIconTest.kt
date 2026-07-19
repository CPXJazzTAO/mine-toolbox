package com.mine.toolbox.ui.tool

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.QrCode
import com.mine.toolbox.core.tool.ToolIconKey
import org.junit.Assert.assertSame
import org.junit.Test

class ToolIconTest {
    @Test
    fun every_tool_icon_key_resolves_from_the_shared_mapping() {
        assertSame(Icons.Outlined.Description, ToolIconKey.TEXT.imageVector())
        assertSame(Icons.AutoMirrored.Outlined.Send, ToolIconKey.TRANSFER.imageVector())
        assertSame(Icons.Outlined.Code, ToolIconKey.HTTP.imageVector())
        assertSame(Icons.Outlined.QrCode, ToolIconKey.QR.imageVector())
        assertSame(Icons.AutoMirrored.Outlined.EventNote, ToolIconKey.MEMO.imageVector())
    }
}
