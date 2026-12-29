package com.thekalpeshpawar.documentscanner.feature.export

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.appLogger
import com.thekalpeshpawar.documentscanner.core.export.ExportedFile
import com.thekalpeshpawar.documentscanner.core.image.storage.fileResult
import com.thekalpeshpawar.documentscanner.feature.export.resources.Res
import com.thekalpeshpawar.documentscanner.feature.export.resources.save_images
import com.thekalpeshpawar.documentscanner.feature.export.resources.save_pdf
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import javax.swing.JFileChooser
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

@Composable
internal actual fun rememberDestinationPicker(onPicked: (ExportDestination) -> Unit): (SaveRequest) -> Unit {
    val fileTitle = stringResource(Res.string.save_pdf)
    val folderTitle = stringResource(Res.string.save_images)
    val currentOnPicked by rememberUpdatedState(onPicked)
    return remember(fileTitle, folderTitle) {
        { request ->
            when (request) {
                is SaveRequest.File -> chooseFile(if (request.name.endsWith(".pdf")) fileTitle else folderTitle, request.name)?.let(::FileDestination)
                SaveRequest.Folder -> chooseFolder(folderTitle)?.let(::FolderDestination)
            }?.let(currentOnPicked)
        }
    }
}

@Composable
internal actual fun rememberShare(): ((List<ExportedFile>) -> Unit)? = null

/** Shows the save dialog of the system with the suggested [name]; the result always has its ending. */
private fun chooseFile(title: String, name: String): File? {
    val dialog = FileDialog(null as Frame?, title, FileDialog.SAVE)
    dialog.file = name
    dialog.isVisible = true
    val file = dialog.files.firstOrNull()
    dialog.dispose()
    return file?.withEnding(name.substringAfterLast('.'))
}

/** This file when it ends with [ending], and otherwise a new file with the ending added. */
internal fun File.withEnding(ending: String): File =
    if (extension.equals(ending, ignoreCase = true)) this else resolveSibling("$name.$ending").unused()

/** This file when it does not exist, and otherwise one with a number, for example "Bill (2).pdf". */
internal fun File.unused(): File =
    if (!exists()) this else generateSequence(2) { it + 1 }.map { resolveSibling("$nameWithoutExtension ($it).$extension") }.first { !it.exists() }

private fun chooseFolder(title: String): File? {
    val dialog = JFileChooser().apply {
        dialogTitle = title
        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
    }
    return if (dialog.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) dialog.selectedFile else null
}

/** The file [target]; an existing one is replaced only by a complete export. */
internal class FileDestination(private val target: File) : ExportDestination {
    /** True when this export created the file instead of replacing one. */
    private var isNew = false

    override suspend fun save(files: List<ExportedFile>): Result<SavedExport, DataError.Local> = withContext(Dispatchers.IO) {
        fileResult {
            val existed = target.exists()
            files.single().copyTo(target)
            isNew = !existed
            Result.Success(SavedExport(target.name, 1) { open(target) })
        }
    }

    override suspend fun discard() = withContext(Dispatchers.IO) {
        if (isNew) Files.deleteIfExists(target.toPath())
        Unit
    }
}

/** The folder [folder], where files with the same names are kept. */
internal class FolderDestination(private val folder: File) : ExportDestination {
    private val created = mutableListOf<File>()

    override suspend fun save(files: List<ExportedFile>): Result<SavedExport, DataError.Local> = withContext(Dispatchers.IO) {
        fileResult {
            files.forEach { file ->
                currentCoroutineContext().ensureActive()
                val target = folder.resolve(file.name).unused()
                file.copyTo(target)
                created += target
            }
            Result.Success(SavedExport(name = null, fileCount = files.size) { open(folder) })
        }
    }

    override suspend fun discard() = withContext(Dispatchers.IO) { created.forEach { it.delete() } }
}

/** Copies this file to [target] completely or not at all. */
private fun ExportedFile.copyTo(target: File) {
    val partial = File.createTempFile("export", ".partial", target.absoluteFile.parentFile).toPath()
    try {
        Files.copy(path.toNioPath(), partial, REPLACE_EXISTING)
        Files.move(partial, target.toPath(), REPLACE_EXISTING)
    } finally {
        Files.deleteIfExists(partial)
    }
}

/** Opens [file] with the app that the user prefers for it, or returns false when the system cannot do that. */
private fun open(file: File): Boolean {
    if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) return false
    thread(isDaemon = true) {
        try {
            Desktop.getDesktop().open(file)
        } catch (exception: IOException) {
            appLogger("Export").w(exception) { "The export could not be opened" }
        }
    }
    return true
}
