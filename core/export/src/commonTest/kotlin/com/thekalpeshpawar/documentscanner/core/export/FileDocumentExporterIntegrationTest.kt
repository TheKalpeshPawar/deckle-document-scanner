package com.thekalpeshpawar.documentscanner.core.export

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isLessThan
import assertk.assertions.isTrue
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.DefaultDispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Error
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.image.storage.FilePageImageStore
import com.thekalpeshpawar.documentscanner.core.image.storage.toPageJpeg
import com.thekalpeshpawar.documentscanner.core.imaging.loadOpenCv
import com.thekalpeshpawar.documentscanner.core.imaging.render.OpenCvImageFilters
import com.thekalpeshpawar.documentscanner.core.imaging.render.OpenCvPageRenderer
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.settings.ExportFormat
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import com.thekalpeshpawar.documentscanner.core.model.transform.Rotation
import com.thekalpeshpawar.documentscanner.core.processing.ImageLoad
import com.thekalpeshpawar.documentscanner.core.processing.PageScheduler
import com.thekalpeshpawar.documentscanner.core.processing.WorkKind
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import okio.Buffer
import okio.FileSystem

private const val RED = 0xE02020
private const val GREEN = 0x20C040
private const val BLUE = 0x2040E0
private const val WHITE = 0xF0F0F0

/** Runs one task at a time and calls [before] in front of each. */
private class OneByOne : PageScheduler {
    private val mutex = Mutex()
    val kinds = mutableListOf<WorkKind>()
    var before: suspend () -> Unit = {}

    override val isWaitingForMemory = MutableStateFlow(false)

    override suspend fun <T, E : Error> run(kind: WorkKind, load: ImageLoad, work: suspend () -> Result<T, E>): Result<T, E> =
        mutex.withLock {
            before()
            kinds += kind
            work()
        }
}

class FileDocumentExporterIntegrationTest {
    private val files = FileSystem.SYSTEM
    private val root = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "export-${Uuid.random()}"
    private val exports = root / "exports"
    private val dispatchers = DefaultDispatcherProvider()
    private val store = FilePageImageStore(root, dispatchers)
    private val renderer = OpenCvPageRenderer(store, OpenCvImageFilters(), dispatchers)
    private val scheduler = OneByOne()
    private var now = Clock.System.now()
    private val clock = object : Clock {
        override fun now() = now
    }
    private val exporter = FileDocumentExporter(renderer, store, scheduler, dispatchers, clock, exports)
    private val bill = DocumentName.create("Bill: March").getOrNull()!!

    init {
        loadOpenCv()
    }

    @AfterTest
    fun deleteFiles() = files.deleteRecursively(root)

    /** Red top left, green top right, blue bottom left, white bottom right. */
    private fun corners(x: Int, y: Int, width: Int, height: Int) =
        if (y < height / 2) (if (x < width / 2) RED else GREEN) else (if (x < width / 2) BLUE else WHITE)

    /** A page of a BMP file with [corners]. */
    private suspend fun page(name: String, width: Int = 120, height: Int = 80, transform: PageTransform = PageTransform()): Page {
        val rowBytes = (width * 3 + 3) / 4 * 4
        val bmp = Buffer().writeUtf8("BM").writeIntLe(54 + rowBytes * height).writeIntLe(0).writeIntLe(54)
            .writeIntLe(40).writeIntLe(width).writeIntLe(height).writeShortLe(1).writeShortLe(24).writeIntLe(0)
            .writeIntLe(rowBytes * height).writeIntLe(0).writeIntLe(0).writeIntLe(0).writeIntLe(0)
        for (y in height - 1 downTo 0) {
            for (x in 0 until width) corners(x, y, width, height).let { bmp.writeByte(it).writeByte(it shr 8).writeByte(it shr 16) }
            repeat(rowBytes - width * 3) { bmp.writeByte(0) }
        }
        return pageOf(name, bmp, transform)
    }

    private suspend fun pageOf(name: String, content: Buffer, transform: PageTransform = PageTransform()): Page {
        val image = store.saveOriginal(PageId(name), content).getOrNull()!!
        return Page.captured(PageId(name), DocumentId("d"), 0, image, CropQuad.FULL, Instant.fromEpochSeconds(0)).copy(transform = transform)
    }

    private suspend fun export(pages: List<Page>, format: ExportFormat = ExportFormat.PDF): List<ExportedFile> =
        (exporter.export(bill, pages, format).last() as ExportProgress.Finished).files

    private fun isClose(first: Int, second: Int) =
        listOf(0, 8, 16).all { abs((first shr it and 0xFF) - (second shr it and 0xFF)) < 24 }

    @Test
    fun everyTurnAndFlipLooksInThePdfLikeInTheApp() = runTest {
        val transforms = Rotation.entries.flatMap { rotation ->
            listOf(false, true).flatMap { horizontal -> listOf(false, true).map { PageTransform(rotation = rotation, flipHorizontal = horizontal, flipVertical = it) } }
        }
        val pages = transforms.mapIndexed { index, transform -> page("$index", transform = transform) }
        val shown = shownPages(export(pages).single().path)
        assertThat(shown.size).isEqualTo(pages.size)
        pages.forEachIndexed { index, page ->
            val size = renderer.size(page).getOrNull()!!
            assertThat(shown[index].width > shown[index].height, "${transforms[index]}").isEqualTo(size.width > size.height)
            val places = listOf(0.25, 0.75)
            val seen = places.flatMap { down -> places.map { across -> shown[index].at(across, down) } }
            val turned = expectedCorners(transforms[index])
            seen.zip(turned).forEach { (actual, color) ->
                assertThat(isClose(actual, color), "${transforms[index]}: ${actual.toString(16)} is not ${color.toString(16)}").isTrue()
            }
        }
    }

    /** Colours top left, top right, bottom left and bottom right after [transform]. */
    private fun expectedCorners(transform: PageTransform): List<Int> {
        var colors = listOf(RED, GREEN, BLUE, WHITE)
        repeat(transform.rotation.degrees / 90) { colors = listOf(colors[2], colors[0], colors[3], colors[1]) }
        if (transform.flipHorizontal) colors = listOf(colors[1], colors[0], colors[3], colors[2])
        if (transform.flipVertical) colors = listOf(colors[2], colors[3], colors[0], colors[1])
        return colors
    }

    @Test
    fun filterIsPartOfTheExportedPages() = runTest {
        val page = page("p", transform = PageTransform(filter = PageFilter.GRAYSCALE, rotation = Rotation.CLOCKWISE_90))
        val color = shownPages(export(listOf(page)).single().path).single().at(0.75, 0.25)
        assertThat(abs((color shr 16 and 0xFF) - (color and 0xFF))).isLessThan(4)
    }

    @Test
    fun pagesKeepTheirOrderAndProgressCountsUp() = runTest {
        val pages = List(12) { page("$it", width = 60 + it * 10, height = 200) }
        val progress = exporter.export(bill, pages, ExportFormat.PDF).toList()
        assertThat(progress.dropLast(1)).isEqualTo((0..12).map { ExportProgress.Running(it, 12) })
        val file = (progress.last() as ExportProgress.Finished).files.single()
        assertThat(file.name).isEqualTo("Bill_ March.pdf")
        assertThat(file.byteCount).isEqualTo(files.metadata(file.path).size)
        val widths = shownPages(file.path).map { it.width }
        assertThat(widths).isEqualTo(widths.sorted())
        assertThat(widths.distinct().size).isEqualTo(12)
        assertThat(files.list(file.path.parent!!)).containsExactly(file.path)
        assertThat(scheduler.kinds.distinct()).containsExactly(WorkKind.EXPORT)
    }

    @Test
    fun imagesAreNamedInPageOrder() = runTest {
        val turned = PageTransform(rotation = Rotation.CLOCKWISE_90)
        val exported = export(List(10) { page("$it", transform = turned) }, ExportFormat.IMAGES)
        assertThat(exported.map { it.name }).isEqualTo((1..10).map { "Bill_ March ${it.toString().padStart(2, '0')}.jpg" })
        val copy = store.saveOriginal(PageId("copy"), Buffer().write(files.read(exported[3].path) { readByteArray() })).getOrNull()!!
        assertThat(store.size(copy).getOrNull()?.let { it.width to it.height }).isEqualTo(80 to 120)
    }

    @Test
    fun uneditedJpegKeepsItsPixelsButNotItsMetadata() = runTest {
        val jpeg = renderer.render(page("source")).getOrNull()!!.toPageJpeg(90).bytes
        val camera = "Exif GPS Pixel 9".encodeToByteArray()
        val segment = byteArrayOf(-1, 0xE1.toByte(), 0, (camera.size + 2).toByte()) + camera
        val photo = pageOf("photo", Buffer().write(jpeg, 0, 2).write(segment).write(jpeg, 2, jpeg.size - 2), PageTransform(rotation = Rotation.HALF_TURN))
        val pdf = files.read(export(listOf(photo)).single().path) { readByteString() }
        assertThat(pdf.indexOf(jpeg) > 0).isTrue()
        listOf("Exif", "GPS", "Pixel").forEach { assertThat(pdf.indexOf(it.encodeToByteArray()) >= 0, it).isFalse() }
    }

    @Test
    fun estimatedSizeIsCloseToTheExportedOne() = runTest {
        val pages = List(9) { page("$it", width = 1500, height = 2000, transform = PageTransform(rotation = Rotation.CLOCKWISE_90)) }
        val estimate = exporter.estimateBytes(pages)!!
        val ratio = estimate.toDouble() / export(pages).single().byteCount
        assertThat(ratio > 0.5 && ratio < 2, "$ratio").isTrue()
        assertThat(exporter.estimateBytes(listOf(pages[0].copy(original = ImageRef("none"))))).isEqualTo(null)
    }

    @Test
    fun oneUnreadablePageFailsTheExportAndLeavesNoFile() = runTest {
        val missing = page("a").copy(original = ImageRef("pages/none/original.jpg"))
        ExportFormat.entries.forEach { format ->
            val last = exporter.export(bill, listOf(page("$format"), missing, page("$format-2")), format).last()
            assertThat(last).isEqualTo(ExportProgress.Failed(DataError.Local.NOT_FOUND))
            assertThat(files.list(exports)).isEmpty()
        }
    }

    @Test
    fun cancelledExportLeavesNoFile() = runTest {
        val pages = List(6) { page("$it") }
        val stopped = exporter.export(bill, pages, ExportFormat.PDF).first { it is ExportProgress.Running && it.finished == 3 }
        assertThat(stopped).isInstanceOf<ExportProgress.Running>()
        assertThat(files.list(exports)).isEmpty()
        assertThat(scheduler.kinds.size).isLessThan(6)
    }

    @Test
    fun forgottenFilesAreDeletedAfterADayAndDiscardedOnesAtOnce() = runTest {
        val pages = listOf(page("p"))
        val forgotten = export(pages).single()
        val second = export(pages, ExportFormat.IMAGES)
        assertThat(files.exists(forgotten.path)).isTrue()
        exporter.discard(second)
        assertThat(files.list(exports)).containsExactly(forgotten.path.parent!!)
        now += 2.days
        val third = export(pages).single()
        assertThat(files.list(exports)).containsExactly(third.path.parent!!)
    }

    @Test
    fun extremeShapesAndNamesAreReadable() = runTest {
        val name = DocumentName.create("बिल (1) \\ 😀").getOrNull()!!
        val pages = listOf(page("line", 1, 400), page("dot", 1, 1), page("wide", 900, 2))
        val finished = exporter.export(name, pages, ExportFormat.PDF).last() as ExportProgress.Finished
        assertThat(shownPages(finished.files.single().path).size).isEqualTo(3)
    }
}
