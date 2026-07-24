package com.mine.toolbox.feature.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mine.toolbox.R
import com.mine.toolbox.core.tool.ToolFeature
import com.mine.toolbox.core.tool.ToolRegistry
import com.mine.toolbox.feature.home.HomeScreen
import com.mine.toolbox.feature.home.HomeUiState
import com.mine.toolbox.feature.settings.FavoriteToolsScreen
import com.mine.toolbox.ui.theme.Background
import com.mine.toolbox.ui.theme.Primary
import com.mine.toolbox.ui.theme.Surface
import com.mine.toolbox.ui.theme.SurfaceBorder
import com.mine.toolbox.ui.theme.TextPrimary
import com.mine.toolbox.ui.theme.TextSecondary
import com.mine.toolbox.ui.tool.imageVector
import com.mine.toolbox.ui.tool.LocalToolContentLayoutMode
import com.mine.toolbox.ui.tool.ToolContentLayoutMode

private val CollapsedRailWidth = 64.dp
private val ExpandedRailWidth = 240.dp
private const val RailAnimationDurationMillis = 220
private const val ScrimAnimationDurationMillis = 180

sealed interface ToolboxAction {
    data object ToggleRail : ToolboxAction
    data class SelectDestination(val destination: ToolboxDestination) : ToolboxAction
    data class SetToolVisible(val id: String, val visible: Boolean) : ToolboxAction
    data class MoveTool(val fromIndex: Int, val toIndex: Int) : ToolboxAction
}

@Composable
fun ToolboxShell(
    registry: ToolRegistry,
    state: ToolboxUiState,
    onAction: (ToolboxAction) -> Unit,
) {
    val selectedFeature = remember(state.destination, registry) {
        (state.destination as? ToolboxDestination.Tool)?.let { registry.find(it.id) }
    }
    var memoText by rememberSaveable { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }
    val saveFailureMessage = stringResource(R.string.favorite_tools_save_failed)
    LaunchedEffect(state.favoriteSaveFailureCount) {
        if (state.favoriteSaveFailureCount > 0) {
            snackbarHostState.showSnackbar(saveFailureMessage)
        }
    }

    @Composable
    fun MainContent(
        modifier: Modifier = Modifier,
        toolContentLayoutMode: ToolContentLayoutMode = ToolContentLayoutMode.AUTO,
    ) {
        Box(
            modifier
                .testTag("toolbox-main-content")
                .background(Background),
        ) {
            when (state.destination) {
                ToolboxDestination.Home -> HomeScreen(
                    state = HomeUiState(tools = state.visibleTools),
                    memoText = memoText,
                    onMemoTextChange = { memoText = it },
                    onMemoSubmit = {},
                    onToolClick = { id ->
                        onAction(ToolboxAction.SelectDestination(ToolboxDestination.Tool(id)))
                    },
                    onSettingsClick = {
                        onAction(ToolboxAction.SelectDestination(ToolboxDestination.Settings))
                    },
                )

                ToolboxDestination.Settings -> FavoriteToolsScreen(
                    tools = registry.all,
                    visibleIds = state.visibleTools.map(ToolFeature::id),
                    onVisibilityChange = { id, visible ->
                        onAction(ToolboxAction.SetToolVisible(id, visible))
                    },
                    onMove = { fromIndex, toIndex ->
                        onAction(ToolboxAction.MoveTool(fromIndex, toIndex))
                    },
                )

                is ToolboxDestination.Tool -> CompositionLocalProvider(
                    LocalToolContentLayoutMode provides toolContentLayoutMode,
                ) {
                    selectedFeature?.content()
                }
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxWidth < 600.dp
        val toolContentLayoutMode = if (
            compact || maxWidth - ExpandedRailWidth < 600.dp
        ) {
            ToolContentLayoutMode.COMPACT
        } else {
            ToolContentLayoutMode.WIDE
        }
        val railWidth by animateDpAsState(
            targetValue = if (state.railExpanded) ExpandedRailWidth else CollapsedRailWidth,
            animationSpec = tween(
                durationMillis = RailAnimationDurationMillis,
                easing = FastOutSlowInEasing,
            ),
            label = "toolbox rail width",
        )

        if (!compact) {
            Row(Modifier.fillMaxSize()) {
                ToolboxNavigation(
                    state = state,
                    width = railWidth,
                    onAction = onAction,
                )
                MainContent(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    toolContentLayoutMode = toolContentLayoutMode,
                )
            }
        } else {
            Box(Modifier.fillMaxSize()) {
                val scrimDescription = stringResource(R.string.sidebar_scrim_collapse)
                val scrimTransition = updateTransition(
                    targetState = state.railExpanded,
                    label = "toolbox scrim visibility",
                )
                val scrimVisible =
                    scrimTransition.currentState || scrimTransition.targetState
                MainContent(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = CollapsedRailWidth)
                        .then(
                            if (scrimVisible) {
                                Modifier.clearAndSetSemantics {}
                            } else {
                                Modifier
                            },
                        ),
                    toolContentLayoutMode = toolContentLayoutMode,
                )
                scrimTransition.AnimatedVisibility(
                    visible = { expanded -> expanded },
                    enter = fadeIn(tween(ScrimAnimationDurationMillis)),
                    exit = fadeOut(tween(ScrimAnimationDurationMillis)),
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.55f))
                            .clickable { onAction(ToolboxAction.ToggleRail) }
                            .testTag("toolbox-scrim")
                            .semantics {
                                contentDescription = scrimDescription
                                role = Role.Button
                            },
                    )
                }
                ToolboxNavigation(
                    state = state,
                    width = railWidth,
                    onAction = onAction,
                    modifier = Modifier.align(Alignment.CenterStart),
                )
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(16.dp)
                .testTag("toolbox-save-error-snackbar"),
        )
    }
}

@Composable
private fun ToolboxNavigation(
    state: ToolboxUiState,
    width: androidx.compose.ui.unit.Dp,
    onAction: (ToolboxAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(Surface)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .width(width)
            .testTag("toolbox-rail")
            .padding(horizontal = 8.dp, vertical = 12.dp),
    ) {
        val toggleDescription = stringResource(
            if (state.railExpanded) R.string.sidebar_collapse else R.string.sidebar_expand,
        )
        IconButton(
            onClick = { onAction(ToolboxAction.ToggleRail) },
            modifier = Modifier
                .align(Alignment.End)
                .testTag("toolbox-navigation-toggle")
                .size(48.dp),
        ) {
            Icon(
                imageVector = if (state.railExpanded) {
                    Icons.Outlined.ChevronLeft
                } else {
                    Icons.Outlined.ChevronRight
                },
                contentDescription = toggleDescription,
                tint = Primary,
            )
        }
        NavigationEntry(
            title = stringResource(R.string.sidebar_home),
            icon = Icons.Outlined.Home,
            expanded = state.railExpanded,
            selected = state.destination == ToolboxDestination.Home,
            onClick = {
                onAction(ToolboxAction.SelectDestination(ToolboxDestination.Home))
            },
            testTag = "toolbox-navigation-home",
        )
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(state.visibleTools, key = ToolFeature::id) { feature ->
                NavigationEntry(
                    title = stringResource(feature.titleRes),
                    icon = feature.iconKey.imageVector(),
                    expanded = state.railExpanded,
                    selected = state.destination == ToolboxDestination.Tool(feature.id),
                    onClick = {
                        onAction(
                            ToolboxAction.SelectDestination(ToolboxDestination.Tool(feature.id)),
                        )
                    },
                    testTag = "toolbox-navigation-${feature.id}",
                )
            }
        }
        NavigationEntry(
            title = stringResource(R.string.sidebar_settings),
            icon = Icons.Outlined.Settings,
            expanded = state.railExpanded,
            selected = state.destination == ToolboxDestination.Settings,
            onClick = {
                onAction(ToolboxAction.SelectDestination(ToolboxDestination.Settings))
            },
            testTag = "toolbox-navigation-settings",
        )
    }
}

@Composable
private fun NavigationEntry(
    title: String,
    icon: ImageVector,
    expanded: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) SurfaceBorder else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(testTag)
            .semantics {
                role = Role.Button
                this.selected = selected
                if (!expanded) contentDescription = title
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) Primary else TextSecondary,
            modifier = Modifier.size(24.dp),
        )
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(RailAnimationDurationMillis)),
            exit = fadeOut(tween(RailAnimationDurationMillis)),
        ) {
            Text(
                text = title,
                color = if (selected) TextPrimary else TextSecondary,
                fontSize = 16.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}
