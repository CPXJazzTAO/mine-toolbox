package com.mine.toolbox.core.favorites

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mine.toolbox.core.tool.ToolCategory
import com.mine.toolbox.core.tool.ToolFeature
import com.mine.toolbox.core.tool.ToolIconKey
import com.mine.toolbox.core.tool.ToolRegistry
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SharedPreferencesFavoriteToolsRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @After
    fun clearPreferences() {
        context.getSharedPreferences("favorite_tools", android.content.Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun recreatedRepositoryRestoresVisibleIdOrder() = runTest {
        val registry = ToolRegistry(listOf(feature("text"), feature("qr")))
        val repository = SharedPreferencesFavoriteToolsRepository(context, registry)
        repository.move(1, 0)

        val recreatedRepository = SharedPreferencesFavoriteToolsRepository(context, registry)

        assertEquals(listOf("qr", "text"), recreatedRepository.visibleIds.value)
    }

    private fun feature(id: String) = ToolFeature(
        id = id,
        titleRes = 1,
        iconKey = ToolIconKey.TEXT,
        category = ToolCategory.GENERAL,
        defaultVisible = true,
        content = {},
    )
}
