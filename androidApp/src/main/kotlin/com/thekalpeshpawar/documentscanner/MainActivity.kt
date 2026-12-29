package com.thekalpeshpawar.documentscanner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.thekalpeshpawar.documentscanner.core.data.SettingsRepository
import com.thekalpeshpawar.documentscanner.feature.conflict.askForNotifications
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get

/** The single activity hosting the shared Compose UI. */
class MainActivity : ComponentActivity() {
    /** True when the settings that decide the first screen are loaded. */
    private var isReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { !isReady }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        askForNotifications(get())
        lifecycleScope.launch {
            get<SettingsRepository>().telemetryConsent.first()
            isReady = true
        }
        setContent {
            App()
        }
    }
}
