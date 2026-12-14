package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.ui.SochixScreen
import com.example.ui.SochixViewModel
import com.example.ui.theme.SochixTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before rendering UI or creating ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            val sochixViewModel: SochixViewModel = viewModel()
            val themeMode by sochixViewModel.themeMode.collectAsStateWithLifecycle()

            SochixTheme(themeMode = themeMode) {
                SochixScreen(viewModel = sochixViewModel)
            }
        }
    }
}
