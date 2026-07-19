package com.mine.toolbox.core.favorites

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mine.toolbox.core.tool.ToolCategory
import com.mine.toolbox.core.tool.ToolFeature
import com.mine.toolbox.core.tool.ToolIconKey
import com.mine.toolbox.core.tool.ToolRegistry
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.json.JSONArray

@RunWith(AndroidJUnit4::class)
class SharedPreferencesFavoriteToolsRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Before
    @After
    fun clearPreferences() {
        context.getSharedPreferences("favorite_tools", android.content.Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun recreatedRepositoryRestoresVisibleIdOrder() = runTest {
        val registry = ToolRegistry(
            listOf(feature("text", defaultVisible = true), feature("qr", defaultVisible = true)),
        )
        val repository = SharedPreferencesFavoriteToolsRepository(context, registry)
        repository.move(1, 0)

        val recreatedRepository = SharedPreferencesFavoriteToolsRepository(context, registry)

        assertEquals(listOf("qr", "text"), recreatedRepository.visibleIds.value)
    }

    @Test
    fun recreatedRepositoryKeepsDefaultToolHiddenAfterAnotherMutation() = runTest {
        val registry = ToolRegistry(
            listOf(
                feature("text", defaultVisible = true),
                feature("http", defaultVisible = true),
                feature("qr", defaultVisible = true),
            ),
        )
        val repository = SharedPreferencesFavoriteToolsRepository(context, registry)

        assertTrue(repository.setVisible("qr", false))
        assertTrue(repository.move(1, 0))

        assertEquals(
            listOf("http", "text"),
            SharedPreferencesFavoriteToolsRepository(context, registry).visibleIds.value,
        )
    }

    @Test
    fun newlyRegisteredDefaultAppendsWithoutRestoringKnownHiddenTool() = runTest {
        val originalRegistry = ToolRegistry(
            listOf(
                feature("text", defaultVisible = true),
                feature("qr", defaultVisible = true),
            ),
        )
        val repository = SharedPreferencesFavoriteToolsRepository(context, originalRegistry)
        assertTrue(repository.setVisible("qr", false))

        val upgradedRegistry = ToolRegistry(
            listOf(
                feature("text", defaultVisible = true),
                feature("qr", defaultVisible = true),
                feature("transfer", defaultVisible = true),
            ),
        )

        assertEquals(
            listOf("text", "transfer"),
            SharedPreferencesFavoriteToolsRepository(context, upgradedRegistry).visibleIds.value,
        )
    }

    @Test
    fun legacyVisibleIdsMigrateToVersionedConfiguration() = runTest {
        val preferences = context.getSharedPreferences(
            "favorite_tools",
            android.content.Context.MODE_PRIVATE,
        )
        preferences.edit()
            .putString("visible_ids_v1", JSONArray(listOf("text")).toString())
            .commit()
        val registry = ToolRegistry(
            listOf(feature("text", defaultVisible = true), feature("qr", defaultVisible = true)),
        )
        val repository = SharedPreferencesFavoriteToolsRepository(context, registry)

        assertEquals(listOf("text"), repository.visibleIds.value)
        assertTrue(repository.setVisible("text", true))

        assertFalse(preferences.contains("visible_ids_v1"))
        assertTrue(preferences.getString("configuration_v2", null)?.contains("knownIds") == true)
        assertEquals(
            listOf("text"),
            SharedPreferencesFavoriteToolsRepository(context, registry).visibleIds.value,
        )
    }

    @Test
    fun concurrentVisibilityUpdatesPersistEveryAddedId() = runTest {
        val registry = ToolRegistry(
            buildList {
                add(feature("text", defaultVisible = true))
                repeat(100) {
                    add(feature("http-$it"))
                    add(feature("qr-$it"))
                }
            },
        )
        val repository = SharedPreferencesFavoriteToolsRepository(context, registry)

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
            SharedPreferencesFavoriteToolsRepository(context, registry).visibleIds.value.toSet(),
        )
    }

    @Test
    fun independentRepositoriesMergeConcurrentUpdatesBeforeRecreation() = runTest {
        val registry = ToolRegistry(
            listOf(
                feature("text", defaultVisible = true),
                feature("http"),
                feature("qr"),
            ),
        )
        val firstRepository = SharedPreferencesFavoriteToolsRepository(context, registry)
        val secondRepository = SharedPreferencesFavoriteToolsRepository(context, registry)

        runConcurrentVisibilityUpdates(
            firstRepository,
            "http",
            secondRepository,
            "qr",
        )

        val restoredIds = SharedPreferencesFavoriteToolsRepository(context, registry).visibleIds.value
        assertEquals("text", restoredIds.first())
        assertEquals(listOf("text", "http", "qr").toSet(), restoredIds.toSet())
        assertEquals(3, restoredIds.size)
    }

    @Test
    fun corruptedPreferenceValuesRecoverToDefaults() {
        val registry = ToolRegistry(listOf(feature("text", defaultVisible = true), feature("qr")))
        val preferences = context.getSharedPreferences("favorite_tools", android.content.Context.MODE_PRIVATE)

        preferences.edit().putInt("visible_ids_v1", 42).commit()
        assertEquals(
            listOf("text"),
            SharedPreferencesFavoriteToolsRepository(context, registry).visibleIds.value,
        )

        preferences.edit().putString("visible_ids_v1", "not json").commit()
        assertEquals(
            listOf("text"),
            SharedPreferencesFavoriteToolsRepository(context, registry).visibleIds.value,
        )

        preferences.edit()
            .remove("visible_ids_v1")
            .putString("configuration_v2", "not json")
            .commit()
        assertEquals(
            listOf("text"),
            SharedPreferencesFavoriteToolsRepository(context, registry).visibleIds.value,
        )
    }

    private suspend fun SharedPreferencesFavoriteToolsRepository.runConcurrentVisibilityUpdates(
        firstId: String,
        secondId: String,
    ) = runConcurrentVisibilityUpdates(this, firstId, this, secondId)

    private suspend fun runConcurrentVisibilityUpdates(
        firstRepository: SharedPreferencesFavoriteToolsRepository,
        firstId: String,
        secondRepository: SharedPreferencesFavoriteToolsRepository,
        secondId: String,
    ) = coroutineScope {
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)
        val first = async(Dispatchers.Default) {
            ready.countDown()
            start.await()
            firstRepository.setVisible(firstId, true)
        }
        val second = async(Dispatchers.Default) {
            ready.countDown()
            start.await()
            secondRepository.setVisible(secondId, true)
        }

        ready.await()
        start.countDown()
        awaitAll(first, second)
    }

    private fun feature(id: String, defaultVisible: Boolean = false) = ToolFeature(
        id = id,
        titleRes = 1,
        iconKey = ToolIconKey.TEXT,
        category = ToolCategory.GENERAL,
        defaultVisible = defaultVisible,
        content = {},
    )
}
