package com.thekalpeshpawar.documentscanner.core.imaging.render

import com.thekalpeshpawar.documentscanner.core.common.Error
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.NormalizedPoint
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.transform.FineRotation
import com.thekalpeshpawar.documentscanner.core.model.transform.Keystone
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import com.thekalpeshpawar.documentscanner.core.model.transform.Rotation
import com.thekalpeshpawar.documentscanner.core.processing.ImageLoad
import com.thekalpeshpawar.documentscanner.core.processing.PageScheduler
import com.thekalpeshpawar.documentscanner.core.processing.WorkKind
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow

/** A quad from x and y values, clockwise from the top left. */
fun quadOf(vararg values: Float): CropQuad =
    CropQuad.ordered(values.toList().chunked(2) { (x, y) -> NormalizedPoint(x, y) }).getOrNull()!!

fun fine(degrees: Float): FineRotation = FineRotation.create(degrees).getOrNull()!!

/** Every combination of keystone, fine rotation, quarter turn and flips. */
fun allTransforms(): List<PageTransform> {
    val keystones = listOf(Keystone.NONE, Keystone(quadOf(0.1f, 0f, 0.95f, 0.05f, 1f, 1f, 0f, 0.9f)))
    return keystones.flatMap { keystone ->
        listOf(-15f, 0f, 6.5f).flatMap { degrees ->
            Rotation.entries.flatMap { rotation ->
                listOf(false, true).flatMap { horizontal ->
                    listOf(false, true).map { PageTransform(keystone, fine(degrees), rotation, horizontal, it) }
                }
            }
        }
    }
}

/** A new page of [original] with the given edits. */
fun pageOf(original: ImageRef, quad: CropQuad = CropQuad.FULL, transform: PageTransform = PageTransform()): Page =
    Page.captured(PageId("page"), DocumentId("document"), 0, original, quad, Instant.fromEpochSeconds(0)).copy(transform = transform)

/** A BMP file whose pixels are the RGB colours that [color] returns. */
fun bmpOf(width: Int, height: Int, color: (x: Int, y: Int) -> Int): ByteArray {
    val rowBytes = (width * 3 + 3) / 4 * 4
    val file = ByteArray(54 + rowBytes * height)
    fun number(offset: Int, value: Int, size: Int = 4) = repeat(size) { file[offset + it] = (value shr (8 * it)).toByte() }
    file[0] = 'B'.code.toByte()
    file[1] = 'M'.code.toByte()
    number(2, file.size)
    number(10, 54)
    number(14, 40)
    number(18, width)
    number(22, height)
    number(26, 1, 2)
    number(28, 24, 2)
    number(34, rowBytes * height)
    for (y in 0 until height) for (x in 0 until width) number(54 + (height - 1 - y) * rowBytes + x * 3, color(x, y), 3)
    return file
}

/** Runs everything at once and counts the tasks of each kind. */
class CountingScheduler : PageScheduler {
    val started = mutableListOf<WorkKind>()

    /** Called with the result of each task before the caller receives it. */
    var afterWork: suspend () -> Unit = {}

    override val isWaitingForMemory = MutableStateFlow(false)

    override suspend fun <T, E : Error> run(kind: WorkKind, load: ImageLoad, work: suspend () -> Result<T, E>): Result<T, E> {
        started += kind
        return work().also { afterWork() }
    }
}
