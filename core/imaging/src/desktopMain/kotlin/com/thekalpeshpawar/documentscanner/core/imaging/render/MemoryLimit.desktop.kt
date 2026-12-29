package com.thekalpeshpawar.documentscanner.core.imaging.render

internal actual fun memoryLimit(): Long = Runtime.getRuntime().maxMemory()
