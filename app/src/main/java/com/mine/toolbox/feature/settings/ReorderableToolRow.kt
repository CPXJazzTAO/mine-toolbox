package com.mine.toolbox.feature.settings

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mine.toolbox.R
import com.mine.toolbox.core.tool.ToolFeature
import com.mine.toolbox.core.tool.ToolIconKey

@Composable
fun ReorderableToolRow(
    tool: ToolFeature,
    visible: Boolean,
    visibilityEnabled: Boolean,
    currentIndex: Int,
    itemCount: Int,
    onVisibilityChange: (visible: Boolean) -> Unit,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var rowHeightPx by remember { mutableFloatStateOf(0f) }
    val latestCurrentIndex by rememberUpdatedState(currentIndex)
    val latestItemCount by rememberUpdatedState(itemCount)
    val latestOnMove by rememberUpdatedState(onMove)
    val title = stringResource(tool.titleRes)
    val visibilityDescription = stringResource(R.string.favorite_tool_visibility, title)
    val handleDescription = stringResource(R.string.favorite_tool_drag_handle, title)
    val moveUpLabel = stringResource(R.string.favorite_tool_move_up)
    val moveDownLabel = stringResource(R.string.favorite_tool_move_down)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .onSizeChanged { rowHeightPx = it.height.toFloat() }
            .padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = toolIcon(tool.iconKey),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
        )
        Text(
            text = title,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
        )
        Switch(
            checked = visible,
            onCheckedChange = onVisibilityChange,
            enabled = visibilityEnabled,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .semantics {
                    contentDescription = visibilityDescription
                },
        )
        Box(
            modifier = Modifier
                .size(48.dp)
                .pointerInput(tool.id) {
                    var accumulatedDrag = 0f
                    var dragIndex = latestCurrentIndex
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            accumulatedDrag = 0f
                            dragIndex = latestCurrentIndex
                        },
                        onDragEnd = { accumulatedDrag = 0f },
                        onDragCancel = { accumulatedDrag = 0f },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            accumulatedDrag += dragAmount.y
                            val halfRow = rowHeightPx / 2f
                            val direction = when {
                                halfRow <= 0f -> 0
                                accumulatedDrag > halfRow -> 1
                                accumulatedDrag < -halfRow -> -1
                                else -> 0
                            }
                            if (direction != 0) {
                                val targetIndex = dragIndex + direction
                                if (dragIndex in 0 until latestItemCount &&
                                    targetIndex in 0 until latestItemCount
                                ) {
                                    latestOnMove(dragIndex, targetIndex)
                                    dragIndex = targetIndex
                                }
                                accumulatedDrag = 0f
                            }
                        },
                    )
                }
                .semantics {
                    contentDescription = handleDescription
                    customActions = listOf(
                        CustomAccessibilityAction(moveUpLabel) {
                            if (currentIndex > 0) {
                                onMove(currentIndex, currentIndex - 1)
                                true
                            } else {
                                false
                            }
                        },
                        CustomAccessibilityAction(moveDownLabel) {
                            if (currentIndex >= 0 && currentIndex < itemCount - 1) {
                                onMove(currentIndex, currentIndex + 1)
                                true
                            } else {
                                false
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.DragHandle,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

private fun toolIcon(iconKey: ToolIconKey): ImageVector = when (iconKey) {
    ToolIconKey.TEXT -> Icons.Outlined.Description
    ToolIconKey.TRANSFER -> Icons.AutoMirrored.Outlined.Send
    ToolIconKey.HTTP -> Icons.Outlined.Code
    ToolIconKey.QR -> Icons.Outlined.QrCode
    ToolIconKey.MEMO -> Icons.AutoMirrored.Outlined.EventNote
}
