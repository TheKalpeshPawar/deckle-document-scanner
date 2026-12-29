package com.thekalpeshpawar.documentscanner

import io.sentry.Sentry

/** Whether the app was started from an installed package. */
private val isPackaged: Boolean = System.getProperty("jpackage.app-path") != null

/** Sends crashes of the Desktop app to Sentry when a DSN is set; no usage, performance or log data. */
class SentryCrashReporter : CrashReporter {
    override fun start() {
        val dsn = System.getenv("SENTRY_DSN") ?: System.getProperty("sentry.dsn").orEmpty().ifBlank { return }
        Sentry.init { options ->
            options.dsn = dsn
            options.environment = System.getenv("SENTRY_ENVIRONMENT") ?: if (isPackaged) "production" else "development"
            options.release = System.getenv("SENTRY_RELEASE") ?: System.getProperty("app.version")
            options.isEnableAutoSessionTracking = false
            options.dataCollection.setUserInfo(false)
            options.dataCollection.setFilePaths(false)
        }
    }

    override fun stop() = Sentry.close()
}
