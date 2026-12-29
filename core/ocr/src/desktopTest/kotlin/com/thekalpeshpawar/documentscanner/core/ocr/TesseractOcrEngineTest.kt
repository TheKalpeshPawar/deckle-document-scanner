package com.thekalpeshpawar.documentscanner.core.ocr

import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.isEqualTo
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking

actual fun emptyImage(): DecodedImage = DecodedImage(BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB))

class TesseractOcrEngineTest {
    private val folder = Files.createTempDirectory("ocr").toFile()
    private val engine = TesseractOcrEngine(folder)

    private fun font(name: String) =
        Font.createFont(Font.TRUETYPE_FONT, File("../designsystem/src/commonMain/composeResources/font/$name.ttf")).deriveFont(72f)

    private val latin = font("ibm_plex_sans_regular")
    private val devanagari = font("ibm_plex_sans_devanagari_regular")

    @AfterTest
    fun deleteFiles() {
        folder.deleteRecursively()
    }

    private fun pageOf(vararg lines: String): DecodedImage {
        val image = BufferedImage(2100, 2970, BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            color = Color.WHITE
            fillRect(0, 0, image.width, image.height)
            color = Color.BLACK
            lines.forEachIndexed { index, line ->
                font = if (line.any { it in 'ऀ'..'ॿ' }) devanagari else latin
                drawString(line, 150, 300 + index * 140)
            }
            dispose()
        }
        return DecodedImage(image)
    }

    @Test
    fun englishAndHindiAreRecognisedOnOnePage() = runBlocking {
        val text = engine.recognize(pageOf("Electricity bill March 2026", "Total amount 1,482.50", "बिजली का बिल")).getOrNull()!!
        listOf("Electricity bill March 2026", "1,482.50", "बिजली का बिल").forEach { assertThat(text).contains(it) }
    }

    @Test
    fun emptyPageHasNoText() = runBlocking {
        assertThat(engine.recognize(pageOf())).isEqualTo(Result.Success(""))
    }

    @Test
    fun pagesAreRecognisedInParallelWithoutMixingThem() = runBlocking {
        val texts = (1..6).map { number -> async { engine.recognize(pageOf("Invoice number 48$number", "Page $number")).getOrNull() } }.awaitAll()
        texts.forEachIndexed { index, text -> assertThat(text!!).contains("48${index + 1}") }
    }

    @Test
    fun damagedLanguageDataIsReplaced() = runBlocking {
        folder.resolve("tessdata").mkdirs()
        folder.resolve("tessdata/eng.traineddata").writeText("cut off")
        assertThat(engine.recognize(pageOf("Receipt")).getOrNull()!!).contains("Receipt")
    }
}
