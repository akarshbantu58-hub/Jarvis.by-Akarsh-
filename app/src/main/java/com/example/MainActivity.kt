package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.JarvisViewModel
import com.example.ui.navigation.JarvisRootApp
import com.example.ui.theme.JarvisTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: JarvisViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            JarvisTheme(
                themeMode = settings.themeMode,
                accentPreset = settings.accentPreset,
                customAccentArgb = settings.customAccentArgb
            ) {
                JarvisRootApp(viewModel = viewModel)
            }
        }
    }
}
