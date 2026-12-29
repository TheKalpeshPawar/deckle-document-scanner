package com.thekalpeshpawar.documentscanner

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.thekalpeshpawar.documentscanner.core.common.AppDirectories
import com.thekalpeshpawar.documentscanner.core.common.AppVersion
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.di.initKoin
import javax.swing.JOptionPane
import org.koin.dsl.module

/** Desktop entry point. */
fun main() {
    val directories = AppDirectories()
    if (!reserve(directories.data)) {
        JOptionPane.showMessageDialog(null, "Deckle is already open.", "Deckle", JOptionPane.INFORMATION_MESSAGE)
        return
    }
    initKoin {
        modules(
            module {
                single { directories }
                single { AppVersion(System.getProperty("app.version") ?: "development") }
                single<CrashReporter> { SentryCrashReporter() }
            },
        )
    }
    startCrashReporting()
    loadNativeLibraries()
    startTextRecognition()
    startSync()
    application {
        Window(onCloseRequest = ::exitApplication, title = "Deckle", icon = AppIcons.App) {
            App()
        }
    }
}
