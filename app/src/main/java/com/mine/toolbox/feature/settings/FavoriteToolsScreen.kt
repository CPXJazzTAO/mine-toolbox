package com.mine.toolbox.feature.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mine.toolbox.R
import com.mine.toolbox.core.tool.ToolFeature
import com.mine.toolbox.ui.theme.TextSecondary

@Composable
fun FavoriteToolsScreen(
    tools: List<ToolFeature>,
    visibleIds: List<String>,
    onVisibilityChange: (id: String, visible: Boolean) -> Unit,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit,
) {
    val toolsById = remember(tools) { tools.associateBy(ToolFeature::id) }
    val validVisibleIds = remember(toolsById, visibleIds) {
        visibleIds.distinct().filter(toolsById::containsKey)
    }
    val visibleIdSet = remember(validVisibleIds) { validVisibleIds.toSet() }
    val orderedTools = remember(tools, toolsById, validVisibleIds, visibleIdSet) {
        validVisibleIds.mapNotNull(toolsById::get) + tools.filter { it.id !in visibleIdSet }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(vertical = 8.dp),
    ) {
        itemsIndexed(orderedTools, key = { _, tool -> tool.id }) { _, tool ->
            val visibleIndex = validVisibleIds.indexOf(tool.id)
            ReorderableToolRow(
                tool = tool,
                visible = visibleIndex >= 0,
                visibilityEnabled = visibleIndex < 0 || validVisibleIds.size > 1,
                currentIndex = visibleIndex,
                itemCount = validVisibleIds.size,
                onVisibilityChange = { visible ->
                    if (visible || validVisibleIds.size > 1) {
                        onVisibilityChange(tool.id, visible)
                    }
                },
                onMove = onMove,
            )
        }
        if (validVisibleIds.size == 1) {
            item {
                Text(
                    text = stringResource(R.string.favorite_tool_minimum_visible),
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}
