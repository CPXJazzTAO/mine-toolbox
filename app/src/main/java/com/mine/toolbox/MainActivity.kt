package com.mine.toolbox

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.mine.toolbox.core.mode.InMemoryModeRepository
import com.mine.toolbox.feature.home.HomeScreen
import com.mine.toolbox.feature.home.HomeViewModel
import com.mine.toolbox.ui.theme.ToolboxTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val systemBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(
            statusBarStyle = systemBarStyle,
            navigationBarStyle = systemBarStyle,
        )
        val homeViewModel = HomeViewModel(InMemoryModeRepository(), lifecycleScope)
        setContent {
            val uiState by homeViewModel.uiState.collectAsState()
            var memoText by rememberSaveable { mutableStateOf("") }
            ToolboxTheme {
                HomeScreen(
                    state = uiState,
                    memoText = memoText,
                    onMemoTextChange = { memoText = it },
                    onMemoSubmit = {},
                    onToolClick = {},
                    onSettingsClick = {},
                )
            }
        }
    }
}
