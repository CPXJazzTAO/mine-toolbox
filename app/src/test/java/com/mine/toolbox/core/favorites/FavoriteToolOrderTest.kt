package com.mine.toolbox.core.favorites

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class FavoriteToolOrderTest {
    @Test
    fun `invalid ids are removed and new defaults append`() {
        val registryIds = listOf("text", "http", "qr")
        val defaults = setOf("text", "http", "qr")

        assertEquals(
            listOf("http", "text", "qr"),
            resolveVisibleIds(listOf("missing", "http", "text"), registryIds, defaults),
        )
    }

    @Test
    fun `at least one favorite remains`() = runTest {
        val repository = InMemoryFavoriteToolsRepository(listOf("text"))

        repository.setVisible("text", false)

        assertEquals(listOf("text"), repository.visibleIds.value)
    }

    @Test
    fun `moving favorite changes its saved order`() = runTest {
        val repository = InMemoryFavoriteToolsRepository(listOf("text", "http", "qr"))

        repository.move(2, 0)

        assertEquals(listOf("qr", "text", "http"), repository.visibleIds.value)
    }

    @Test
    fun `moving favorite with out of bounds index keeps order`() = runTest {
        val repository = InMemoryFavoriteToolsRepository(listOf("text", "http"))

        repository.move(-1, 1)

        assertEquals(listOf("text", "http"), repository.visibleIds.value)
    }
}
