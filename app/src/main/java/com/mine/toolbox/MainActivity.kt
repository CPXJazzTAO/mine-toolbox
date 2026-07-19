package com.mine.toolbox

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mine.toolbox.feature.shell.ToolboxAction
import com.mine.toolbox.feature.shell.ToolboxShell
import com.mine.toolbox.feature.shell.ToolboxViewModel
import com.mine.toolbox.ui.theme.ToolboxTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val systemBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(
            statusBarStyle = systemBarStyle,
            navigationBarStyle = systemBarStyle,
        )
        val toolboxApplication = application as ToolboxApplication
        val toolboxViewModelFactory = viewModelFactory {
            initializer {
                ToolboxViewModel(
                    registry = toolboxApplication.toolRegistry,
                    favorites = toolboxApplication.favoriteToolsRepository,
                    savedStateHandle = createSavedStateHandle(),
                )
            }
        }
        setContent {
            val toolboxViewModel: ToolboxViewModel = viewModel(factory = toolboxViewModelFactory)
            val uiState = toolboxViewModel.uiState.collectAsState().value
            BackHandler(enabled = toolboxViewModel.canHandleBack) {
                toolboxViewModel.handleBack()
            }
            ToolboxTheme {
                ToolboxShell(
                    registry = toolboxApplication.toolRegistry,
                    state = uiState,
                    onAction = { action ->
                        when (action) {
                            ToolboxAction.ToggleRail -> toolboxViewModel.toggleRail()
                            is ToolboxAction.SelectDestination -> {
                                toolboxViewModel.select(action.destination)
                            }
                            is ToolboxAction.SetToolVisible -> {
                                toolboxViewModel.setToolVisible(action.id, action.visible)
                            }
                            is ToolboxAction.MoveTool -> {
                                toolboxViewModel.moveTool(action.fromIndex, action.toIndex)
                            }
                        }
                    },
                )
            }
        }
    }
}
