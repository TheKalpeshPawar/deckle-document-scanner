package com.thekalpeshpawar.documentscanner.core.drive

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp

internal actual fun httpEngine(): HttpClientEngine = OkHttp.create()
