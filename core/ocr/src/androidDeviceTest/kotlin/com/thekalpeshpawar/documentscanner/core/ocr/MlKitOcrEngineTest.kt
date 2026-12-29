package com.thekalpeshpawar.documentscanner.core.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.isEqualTo
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import kotlin.test.Test
import kotlinx.coroutines.runBlocking

actual fun emptyImage(): DecodedImage = DecodedImage(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))

class MlKitOcrEngineTest {
    private val engine = MlKitOcrEngine()

    private fun pageOf(vararg lines: String) = DecodedImage(
        Bitmap.createBitmap(2100, 2970, Bitmap.Config.ARGB_8888).also { bitmap ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 72f
            }
            Canvas(bitmap).apply {
                drawColor(Color.WHITE)
                lines.forEachIndexed { index, line -> drawText(line, 150f, 300f + index * 140, paint) }
            }
        },
    )

    @Test
    fun englishAndHindiAreRecognisedOnOnePage() = runBlocking {
        val text = engine.recognize(pageOf("Electricity bill March 2026", "Total amount 1,482.50", "बिजली का बिल")).getOrNull()!!
        listOf("Electricity bill March 2026", "1,482.50", "बिजली का बिल").forEach { assertThat(text).contains(it) }
    }

    @Test
    fun emptyPageHasNoText() = runBlocking {
        assertThat(engine.recognize(pageOf())).isEqualTo(Result.Success(""))
    }
}
