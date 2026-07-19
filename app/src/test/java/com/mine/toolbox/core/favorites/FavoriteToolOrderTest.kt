package com.mine.toolbox.core.favorites

import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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

    @Test
    fun `concurrent visibility updates keep every added id`() = runTest {
        val repository = InMemoryFavoriteToolsRepository(listOf("text"))

        repeat(100) {
            repository.runConcurrentVisibilityUpdates("http-$it", "qr-$it")
        }

        assertEquals(
            buildList {
                add("text")
                repeat(100) {
                    add("http-$it")
                    add("qr-$it")
                }
            }.toSet(),
            repository.visibleIds.value.toSet(),
        )
    }

    private suspend fun InMemoryFavoriteToolsRepository.runConcurrentVisibilityUpdates(
        firstId: String,
        secondId: String,
    ) = coroutineScope {
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)
        val first = async(Dispatchers.Default) {
            ready.countDown()
            start.await()
            setVisible(firstId, true)
        }
        val second = async(Dispatchers.Default) {
            ready.countDown()
            start.await()
            setVisible(secondId, true)
        }

        ready.await()
        start.countDown()
        awaitAll(first, second)
    }
}
