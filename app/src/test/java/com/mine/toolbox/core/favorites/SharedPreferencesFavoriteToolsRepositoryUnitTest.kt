package com.mine.toolbox.core.favorites

import com.mine.toolbox.core.tool.ToolCategory
import com.mine.toolbox.core.tool.ToolFeature
import com.mine.toolbox.core.tool.ToolIconKey
import com.mine.toolbox.core.tool.ToolRegistry
import java.util.concurrent.CancellationException
import java.util.concurrent.Executors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedPreferencesFavoriteToolsRepositoryUnitTest {
    @Test
    fun `hidden default remains hidden after repository rebuild`() = runTest {
        val storage = FakeFavoriteToolsStorage()
        val registry = registry("text", "qr")
        val repository = repository(storage, registry)

        assertTrue(repository.setVisible("qr", false))

        assertEquals(listOf("text"), repository(storage, registry).visibleIds.value)
    }

    @Test
    fun `hidden defaults remain hidden after move and another visibility change`() = runTest {
        val storage = FakeFavoriteToolsStorage()
        val registry = registry("text", "http", "qr")
        val repository = repository(storage, registry)

        assertTrue(repository.setVisible("qr", false))
        assertTrue(repository.move(1, 0))
        assertTrue(repository.setVisible("http", false))

        assertEquals(listOf("text"), repository(storage, registry).visibleIds.value)
    }

    @Test
    fun `new default appends without restoring a known hidden default`() {
        val storage = FakeFavoriteToolsStorage(
            StoredFavoriteTools.Versioned(
                visibleIds = listOf("missing", "http", "text"),
                knownIds = setOf("missing", "text", "http", "transfer"),
            ),
        )

        val repository = repository(storage, registry("text", "http", "transfer", "qr"))

        assertEquals(listOf("http", "text", "qr"), repository.visibleIds.value)
    }

    @Test
    fun `corrupt configuration restores registry defaults`() {
        val storage = FakeFavoriteToolsStorage(StoredFavoriteTools.Corrupt)

        val repository = repository(storage, registry("text", "qr"))

        assertEquals(listOf("text", "qr"), repository.visibleIds.value)
    }

    @Test
    fun `legacy visible list migrates with omitted defaults treated as known hidden`() = runTest {
        val storage = FakeFavoriteToolsStorage(
            StoredFavoriteTools.Legacy(visibleIds = listOf("text")),
        )
        val registry = registry("text", "qr")
        val repository = repository(storage, registry)

        assertTrue(repository.setVisible("text", true))

        assertEquals(
            StoredFavoriteTools.Versioned(
                visibleIds = listOf("text"),
                knownIds = setOf("text", "qr"),
            ),
            storage.state,
        )
        assertEquals(listOf("text"), repository(storage, registry).visibleIds.value)
    }

    @Test
    fun `failed save keeps last durable and published state`() = runTest {
        val initial = StoredFavoriteTools.Versioned(
            visibleIds = listOf("text", "qr"),
            knownIds = setOf("text", "qr"),
        )
        val storage = FakeFavoriteToolsStorage(initial, writeSucceeds = false)
        val repository = repository(storage, registry("text", "qr"))

        assertFalse(repository.setVisible("qr", false))

        assertEquals(initial, storage.state)
        assertEquals(listOf("text", "qr"), repository.visibleIds.value)
    }

    @Test
    fun `save exception is reported as failure and keeps last state`() = runTest {
        val initial = StoredFavoriteTools.Versioned(
            visibleIds = listOf("text", "qr"),
            knownIds = setOf("text", "qr"),
        )
        val storage = FakeFavoriteToolsStorage(initial, throwOnWrite = true)
        val repository = repository(storage, registry("text", "qr"))

        assertFalse(repository.setVisible("qr", false))

        assertEquals(initial, storage.state)
        assertEquals(listOf("text", "qr"), repository.visibleIds.value)
    }

    @Test
    fun `cancellation after durable write resynchronizes flow before propagating`() = runTest {
        val writeCommitted = CompletableDeferred<Unit>()
        val keepWriteSuspended = CompletableDeferred<Unit>()
        val storage = FakeFavoriteToolsStorage(
            StoredFavoriteTools.Versioned(
                visibleIds = listOf("text", "qr"),
                knownIds = setOf("text", "qr"),
            ),
        ).apply {
            afterDurableWrite = {
                writeCommitted.complete(Unit)
                keepWriteSuspended.await()
            }
        }
        val repository = repository(storage, registry("text", "qr"))

        val mutation = async { repository.setVisible("qr", false) }
        writeCommitted.await()
        mutation.cancel()
        val cancellation = runCatching { mutation.await() }.exceptionOrNull()

        assertTrue(cancellation is CancellationException)
        assertEquals(
            StoredFavoriteTools.Versioned(
                visibleIds = listOf("text"),
                knownIds = setOf("text", "qr"),
            ),
            storage.state,
        )
        assertEquals(listOf("text"), repository.visibleIds.value)
    }

    @Test
    fun `persistence runs on injected IO dispatcher`() = runTest {
        val storage = FakeFavoriteToolsStorage()
        val ioDispatcher = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "favorites-storage-io")
        }.asCoroutineDispatcher()
        try {
            val repository = SharedPreferencesFavoriteToolsRepository(
                storage = storage,
                registry = registry("text", "qr"),
                ioDispatcher = ioDispatcher,
            )

            assertTrue(repository.setVisible("qr", false))

            assertEquals("favorites-storage-io", storage.writeThreadName)
        } finally {
            ioDispatcher.close()
        }
    }

    @Test
    fun `independent repositories serialize writes and merge latest durable state`() = runTest {
        val firstWriteStarted = CompletableDeferred<Unit>()
        val releaseFirstWrite = CompletableDeferred<Unit>()
        val storage = FakeFavoriteToolsStorage().apply {
            beforeWrite = {
                if (writes == 0) {
                    firstWriteStarted.complete(Unit)
                    releaseFirstWrite.await()
                }
            }
        }
        val registry = registry("text", "http", "qr", defaultVisible = setOf("text"))
        val firstRepository = repository(storage, registry)
        val secondRepository = repository(storage, registry)

        val first = async { firstRepository.setVisible("http", true) }
        firstWriteStarted.await()
        val second = async { secondRepository.setVisible("qr", true) }
        yield()

        assertFalse(second.isCompleted)
        releaseFirstWrite.complete(Unit)
        assertTrue(first.await())
        assertTrue(second.await())
        assertEquals(
            listOf("text", "http", "qr"),
            repository(storage, registry).visibleIds.value,
        )
    }

    private fun repository(
        storage: FavoriteToolsStorage,
        registry: ToolRegistry,
    ) = SharedPreferencesFavoriteToolsRepository(
        storage = storage,
        registry = registry,
        ioDispatcher = kotlinx.coroutines.Dispatchers.Unconfined,
    )

    private fun registry(
        vararg ids: String,
        defaultVisible: Set<String> = ids.toSet(),
    ) = ToolRegistry(ids.map { id -> feature(id, id in defaultVisible) })

    private fun feature(id: String, defaultVisible: Boolean) = ToolFeature(
        id = id,
        titleRes = 1,
        iconKey = ToolIconKey.TEXT,
        category = ToolCategory.GENERAL,
        defaultVisible = defaultVisible,
        content = {},
    )

    private class FakeFavoriteToolsStorage(
        initialState: StoredFavoriteTools = StoredFavoriteTools.Missing,
        private val writeSucceeds: Boolean = true,
        private val throwOnWrite: Boolean = false,
    ) : FavoriteToolsStorage {
        var state: StoredFavoriteTools = initialState
            private set
        var writes = 0
            private set
        var writeThreadName: String? = null
            private set
        var beforeWrite: (suspend () -> Unit)? = null
        var afterDurableWrite: (suspend () -> Unit)? = null

        override fun read(): StoredFavoriteTools = state

        override suspend fun write(configuration: StoredFavoriteTools.Versioned): Boolean {
            writeThreadName = Thread.currentThread().name
            beforeWrite?.invoke()
            writes += 1
            if (throwOnWrite) error("disk unavailable")
            if (writeSucceeds) {
                state = configuration
                afterDurableWrite?.invoke()
            }
            return writeSucceeds
        }
    }
}
