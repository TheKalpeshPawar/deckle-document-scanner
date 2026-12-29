package com.thekalpeshpawar.documentscanner

import android.content.Context
import io.sentry.Sentry
import io.sentry.android.core.SentryAndroid

/** Sends crashes of the Android app to Sentry when a DSN was supplied at build time; no usage, performance or log data. */
class SentryCrashReporter(private val context: Context) : CrashReporter {
    override fun start() {
        val dsn = BuildConfig.SENTRY_DSN.ifBlank { return }
        SentryAndroid.init(context) { options ->
            options.dsn = dsn
            options.environment = if (BuildConfig.DEBUG) "development" else "production"
            options.isEnableAutoSessionTracking = false
            options.isAnrEnabled = false
            options.isTombstoneEnabled = true
            options.dataCollection.setUserInfo(false)
            options.dataCollection.setFilePaths(false)
        }
    }

    override fun stop() = Sentry.close()
}
