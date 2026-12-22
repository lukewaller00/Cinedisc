package com.cinedisc.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cinedisc.app.data.settings.AppSettings
import com.cinedisc.app.data.settings.SettingsRepository
import com.cinedisc.app.ui.navigation.CinediscNavHost
import com.cinedisc.app.ui.theme.CinediscTheme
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
            CinediscTheme(themeMode = settings.themeMode, dynamicColor = settings.dynamicColor) {
                CinediscNavHost()
            }
        }
    }
}
