package com.mine.toolbox.feature.text

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mine.toolbox.feature.text.domain.DefaultTextProcessor

@Composable
fun TextToolRoute() {
    val viewModel = viewModel<TextToolViewModel> {
        TextToolViewModel(
            processor = DefaultTextProcessor(),
            savedStateHandle = createSavedStateHandle(),
        )
    }
    val state by viewModel.uiState.collectAsState()
    DisposableEffect(viewModel) {
        onDispose(viewModel::cancelProcessing)
    }
    TextToolScreen(
        state = state,
        onAction = { action ->
            when (action) {
                is TextToolAction.SelectCategory -> viewModel.selectCategory(action.category)
                is TextToolAction.SelectOperation -> viewModel.selectOperation(action.operation)
                is TextToolAction.UpdateInput -> viewModel.updateInput(action.input)
                is TextToolAction.UpdateOptions -> viewModel.updateOptions(action.options)
                TextToolAction.Execute -> viewModel.execute()
                is TextToolAction.UseResultAsInput -> {
                    viewModel.useResultAsInput(action.renderedOutput)
                }
                TextToolAction.ClearInput -> viewModel.clearInput()
                TextToolAction.ClearResult -> viewModel.clearResult()
            }
        },
    )
}
