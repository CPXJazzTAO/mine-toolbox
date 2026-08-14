package com.mine.toolbox.core.tool

import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class ToolRegistryTest {
    private fun feature(id: String, visible: Boolean = true) = ToolFeature(
        id = id,
        titleRes = 1,
        iconKey = ToolIconKey.TEXT,
        category = ToolCategory.GENERAL,
        defaultVisible = visible,
        content = {},
    )

    @Test
    fun `duplicate ids are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            ToolRegistry(listOf(feature("text"), feature("text")))
        }
    }

    @Test
    fun `find returns registered feature`() {
        val text = feature("text")
        assertSame(text, ToolRegistry(listOf(text)).find("text"))
        assertNull(ToolRegistry(listOf(text)).find("missing"))
    }

    @Test
    fun `default registry contains one visible QR tool with stable metadata`() {
        val qrTools = DefaultToolRegistry.create().all.filter { it.id == "qr" }

        assertEquals(1, qrTools.size)
        with(qrTools.single()) {
            assertEquals(ToolIconKey.QR, iconKey)
            assertEquals(ToolCategory.GENERAL, category)
            assertEquals(true, defaultVisible)
        }
    }
}
