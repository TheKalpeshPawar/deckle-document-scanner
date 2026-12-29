package com.thekalpeshpawar.documentscanner

import java.io.File
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE

/** Lock on the data folder, held until the app ends. */
private var dataLock: FileLock? = null

/** Reserves [folder] for this run of the app, and returns false when another run already uses it. */
internal fun reserve(folder: File): Boolean {
    folder.mkdirs()
    val channel = FileChannel.open(folder.resolve("app.lock").toPath(), CREATE, WRITE)
    dataLock = channel.tryLock()
    if (dataLock == null) channel.close()
    return dataLock != null
}
