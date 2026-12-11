package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.remote.configureAppCheck
import com.example.ui.AssistantViewModel
import com.example.ui.screens.AssistantScreen
import com.example.ui.theme.AetherAiTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure App Check with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val viewModel: AssistantViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            AetherAiTheme(themeMode = uiState.preferences.themeMode) {
                AssistantScreen(
                    uiState = uiState,
                    viewModel = viewModel
                )
            }
        }
    }
}
