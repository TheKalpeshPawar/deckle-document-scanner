package com.thekalpeshpawar.documentscanner.feature.export

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.appLogger
import com.thekalpeshpawar.documentscanner.core.export.ExportedFile
import com.thekalpeshpawar.documentscanner.core.image.storage.fileResult
import java.io.FileNotFoundException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.buffer
import okio.sink
import okio.use

private val logger = appLogger("Export")

@Composable
internal actual fun rememberDestinationPicker(onPicked: (ExportDestination) -> Unit): (SaveRequest) -> Unit {
    val context = LocalContext.current.applicationContext
    val launcher = rememberLauncherForActivityResult(PickDestination()) { uri ->
        if (uri != null) onPicked(if (DocumentsContract.isTreeUri(uri)) FolderDestination(uri, context) else FileDestination(uri, context))
    }
    return remember(launcher) { { request -> launcher.launch(request) } }
}

/** Save dialog for a file or a folder; it returns the document that was created, or the folder. */
private class PickDestination : ActivityResultContract<SaveRequest, Uri?>() {
    override fun createIntent(context: Context, input: SaveRequest): Intent = when (input) {
        is SaveRequest.File -> Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(input.mimeType)
            .putExtra(Intent.EXTRA_TITLE, input.name)
        SaveRequest.Folder -> Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? = intent?.data
}

/** One document that the save dialog created. */
private class FileDestination(private val uri: Uri, private val context: Context) : ExportDestination {
    private var isWritten = false

    override suspend fun save(files: List<ExportedFile>): Result<SavedExport, DataError.Local> = documents {
        val file = files.single()
        isWritten = true
        context.write(file, uri)
        Result.Success(SavedExport(context.nameOf(uri) ?: file.name, 1) { context.view(uri, file.mimeType) })
    }

    /** Deletes the document, unless it has content that this export did not write. */
    override suspend fun discard() = withContext(Dispatchers.IO) {
        if (isWritten || context.sizeOf(uri) == 0L) context.deleteDocument(uri)
    }
}

/** A folder that receives one document for each file. */
private class FolderDestination(private val tree: Uri, private val context: Context) : ExportDestination {
    private val created = mutableListOf<Uri>()

    override suspend fun save(files: List<ExportedFile>): Result<SavedExport, DataError.Local> = documents {
        val folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        files.forEach { file ->
            currentCoroutineContext().ensureActive()
            val document = DocumentsContract.createDocument(context.contentResolver, folder, file.mimeType, file.name)
                ?: throw FileNotFoundException("The folder does not accept files")
            created += document
            context.write(file, document)
        }
        Result.Success(SavedExport(name = null, fileCount = files.size, open = null))
    }

    override suspend fun discard() = withContext(Dispatchers.IO) { created.forEach { context.deleteDocument(it) } }
}

/** Runs [block], which works with documents of other apps, in the background. */
private suspend fun <T> documents(block: suspend () -> Result<T, DataError.Local>): Result<T, DataError.Local> =
    withContext(Dispatchers.IO) {
        try {
            fileResult { block() }
        } catch (exception: SecurityException) {
            refused(exception)
        } catch (exception: IllegalArgumentException) {
            refused(exception)
        }
    }

private fun refused(exception: Exception): Result.Error<DataError.Local> {
    logger.w(exception) { "The chosen place refused the export" }
    return Result.Error(DataError.Local.UNKNOWN)
}

private fun Context.write(file: ExportedFile, target: Uri) {
    val stream = contentResolver.openOutputStream(target, "wt") ?: throw FileNotFoundException("The document cannot be written")
    stream.sink().buffer().use { sink -> FileSystem.SYSTEM.source(file.path).use { sink.writeAll(it) } }
}

private fun Context.deleteDocument(uri: Uri) {
    try {
        DocumentsContract.deleteDocument(contentResolver, uri)
    } catch (exception: FileNotFoundException) {
        logger.w(exception) { "An unfinished export was not deleted" }
    } catch (exception: SecurityException) {
        logger.w(exception) { "An unfinished export was not deleted" }
    } catch (exception: IllegalArgumentException) {
        logger.w(exception) { "An unfinished export was not deleted" }
    } catch (exception: UnsupportedOperationException) {
        logger.w(exception) { "An unfinished export was not deleted" }
    }
}

private fun Context.nameOf(uri: Uri): String? = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
    ?.use { if (it.moveToFirst()) it.getString(0) else null }

/** Size of the document in bytes, or null when its app does not tell. */
private fun Context.sizeOf(uri: Uri): Long? = try {
    contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
        ?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }
} catch (exception: SecurityException) {
    logger.w(exception) { "The size of the chosen document cannot be read" }
    null
}

/** Opens the document in another app, or returns false when there is none. */
private fun Context.view(uri: Uri, mimeType: String): Boolean = try {
    startActivity(
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mimeType)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    true
} catch (exception: ActivityNotFoundException) {
    logger.w(exception) { "No app can open the export" }
    false
}

@Composable
internal actual fun rememberShare(): ((List<ExportedFile>) -> Unit)? {
    val context = LocalContext.current
    return remember(context) { { files -> context.share(files) } }
}

/** Shows the share sheet for [files]. */
private fun Context.share(files: List<ExportedFile>) {
    val uris = files.map { FileProvider.getUriForFile(this, "$packageName.exports", it.path.toFile()) }
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.single())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }
    intent.type = files.first().mimeType
    intent.clipData = ClipData.newUri(contentResolver, files.first().name, uris.first())
        .apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    startActivity(Intent.createChooser(intent, null))
}
