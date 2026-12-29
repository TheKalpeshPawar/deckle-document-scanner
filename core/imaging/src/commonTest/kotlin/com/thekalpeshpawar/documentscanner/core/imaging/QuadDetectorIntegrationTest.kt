package com.thekalpeshpawar.documentscanner.core.imaging

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isLessThan
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.DefaultDispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.image.storage.FilePageImageStore
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.NormalizedPoint
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.uuid.Uuid
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.SYSTEM

class QuadDetectorIntegrationTest {
    private val root = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "detection-${Uuid.random()}"
    private val dispatchers = DefaultDispatcherProvider()
    private val store = FilePageImageStore(root, dispatchers)
    private val detector = OpenCvQuadDetector(store, dispatchers)

    private val upright = quad(0.25f, 0.1f, 0.75f, 0.1f, 0.75f, 0.9f, 0.25f, 0.9f)
    private val tilted = quad(0.3f, 0.12f, 0.8f, 0.25f, 0.68f, 0.9f, 0.18f, 0.75f)

    init {
        loadOpenCv()
    }

    @AfterTest
    fun deleteFiles() = FileSystem.SYSTEM.deleteRecursively(root)

    @Test
    fun uprightPageIsFound() = finds(TestScene(upright))

    @Test
    fun tiltedPageIsFound() = finds(TestScene(tilted))

    @Test
    fun pagePhotographedAtAnAngleIsFound() =
        finds(TestScene(quad(0.35f, 0.2f, 0.65f, 0.2f, 0.9f, 0.88f, 0.1f, 0.88f)))

    @Test
    fun pageInAPortraitPhotoIsFound() = finds(TestScene(tilted, width = 1200, height = 1600))

    @Test
    fun paperOnALightTableIsFound() = finds(TestScene(tilted, paper = 215, table = 185))

    @Test
    fun darkPageOnALightTableIsFound() = finds(TestScene(upright, paper = 90, table = 220))

    @Test
    fun pageInAShadowIsFound() = finds(TestScene(tilted, shadow = 0.6))

    @Test
    fun pageOnAWoodenTableIsFound() = finds(TestScene(tilted, table = 110, grain = 25))

    @Test
    fun pageOutlineWinsOverAPrintedFrame() = finds(TestScene(tilted, hasPrintedFrame = true))

    @Test
    fun pageHeldByAFingerIsFound() = finds(TestScene(upright, hasFinger = true))

    @Test
    fun bentNotebookPageIsFound() = listOf(60, 130, 185).forEach { table ->
        finds(TestScene(upright, table = table, isRuled = true, bend = 14), maxError = 0.02f)
    }

    @Test
    fun paperOnATableOfTheSameBrightnessIsFoundByItsColour() =
        finds(TestScene(tilted, paper = 200, table = 200, tableTint = 0x000032, noise = 3))

    @Test
    fun ruledPageIsFound() = finds(TestScene(tilted, isRuled = true))

    @Test
    fun ruledPageWithOnlyItsRightEdgeInThePhotoIsCutThere() = finds(
        TestScene(quad(-0.2f, -0.2f, 0.8f, -0.2f, 0.85f, 1.3f, -0.2f, 1.3f), width = 1200, height = 1600, isRuled = true),
        expected = quad(0f, 0f, 0.807f, 0f, 0.84f, 1f, 0f, 1f),
    )

    @Test
    fun pageWithOneCornerInThePhotoIsCutAtBothEdges() = finds(
        TestScene(quad(-0.2f, -0.2f, 0.85f, -0.2f, 0.88f, 0.9f, -0.2f, 0.92f), isRuled = true),
        expected = quad(0f, 0f, 0.855f, 0f, 0.88f, 0.9f, 0f, 0.916f),
    )

    @Test
    fun ruledPaperWithoutEdgesGivesTheFullFrame() = runTest {
        val scene = TestScene(quad(-0.2f, -0.2f, 1.2f, -0.2f, 1.2f, 1.2f, -0.2f, 1.2f), isRuled = true)
        assertThat(detect(scene.draw())).isEqualTo(CropQuad.FULL)
    }

    @Test
    fun plainSurfaceGivesTheFullFrame() = findsNothing(imageOf(1600, 1200) { _, _ -> gray(128) })

    @Test
    fun grainySurfaceGivesTheFullFrame() = listOf(10, 15, 20, 30, 40, 60, 90, 120).forEach { grain ->
        findsNothing(imageOf(1600, 1200) { x, y -> gray(128 + noiseAt(x, y, grain)) })
    }

    @Test
    fun roundPlateGivesTheFullFrame() = findsNothing(
        imageOf(1600, 1200) { x, y -> gray(if (hypot(x - 800.0, y - 600.0) < 450) 230 else 60) },
    )

    @Test
    fun smallCardGivesTheFullFrame() = findsNothing(
        imageOf(1600, 1200) { x, y -> gray(if (abs(x - 800) < 160 && abs(y - 600) < 100) 230 else 60) },
    )

    @Test
    fun singlePixelGivesTheFullFrame() = findsNothing(imageOf(1, 1) { _, _ -> 0 })

    @Test
    fun missingImageIsAnError() = runTest {
        assertThat(detector.detect(ImageRef("pages/none/original.jpg"))).isEqualTo(Result.Error(DataError.Local.NOT_FOUND))
    }

    private fun finds(
        scene: TestScene,
        expected: List<NormalizedPoint> = scene.corners,
        maxError: Float = MAX_CORNER_ERROR,
    ) = runTest {
        val found = detect(scene.draw())!!
        val errors = found.corners.zip(expected) { a, b -> hypot(a.x - b.x, a.y - b.y) }
        assertThat(errors.max(), "largest corner error of $found").isLessThan(maxError)
    }

    private fun findsNothing(image: DecodedImage) = runTest {
        assertThat(detect(image)).isEqualTo(CropQuad.FULL)
    }

    private suspend fun detect(image: DecodedImage): CropQuad? {
        val saved = store.saveWarped(PageId("photo"), image).getOrNull()!!
        return detector.detect(saved).getOrNull()
    }

    /** Corners from x and y values, clockwise from the top left. */
    private fun quad(vararg values: Float): List<NormalizedPoint> =
        values.toList().chunked(2) { (x, y) -> NormalizedPoint(x, y) }

    private companion object {
        /** Largest accepted distance between a found and a real corner, as a share of the image size. */
        const val MAX_CORNER_ERROR = 0.01f
    }
}
