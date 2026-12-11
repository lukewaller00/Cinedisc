package com.collector.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.collector.app.data.settings.AppSettings
import com.collector.app.data.settings.SettingsRepository
import com.collector.app.ui.navigation.CollectorNavHost
import com.collector.app.ui.theme.CollectorTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var settingsRepository: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            CollectorTheme(themeMode = settings.themeMode, dynamicColor = settings.dynamicColor) {
                CollectorNavHost()
            }
        }
    }
}
