package com.thekalpeshpawar.documentscanner.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.thekalpeshpawar.documentscanner.core.designsystem.preview.PreviewSurface
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme

private val PageTopLeft = Offset(48f, 14f)
private val PageSize = Size(64f, 88f)

/** Illustration for an empty library: a page between corner marks. */
@Composable
fun ScanPageArt(modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    Canvas(modifier = modifier.size(160.dp, 120.dp)) {
        drawOnArtGrid {
            drawRoundRect(colors.surface, PageTopLeft, PageSize, CornerRadius(2f))
            drawRoundRect(colors.outlineVariant, PageTopLeft, PageSize, CornerRadius(2f), Stroke(2f))
            listOf(34f to 40f, 44f to 44f, 54f to 36f, 64f to 40f).forEach { (y, length) ->
                drawLine(colors.outline, Offset(58f, y), Offset(58f + length, y), 3f, StrokeCap.Round)
            }
            val marks = Path().apply {
                corner(40f, 10f, 12f, 12f)
                corner(120f, 10f, -12f, 12f)
                corner(40f, 106f, 12f, -12f)
                corner(120f, 106f, -12f, -12f)
            }
            drawPath(marks, colors.signal, style = Stroke(4f))
        }
    }
}

/** Illustration for a document whose images are gone: a dashed page with a cross. */
@Composable
fun MissingPageArt(modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    Canvas(modifier = modifier.size(160.dp, 120.dp)) {
        drawOnArtGrid {
            val dashes = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)))
            drawRoundRect(colors.surfaceContainer, PageTopLeft, PageSize, CornerRadius(2f))
            drawRoundRect(colors.outline, PageTopLeft, PageSize, CornerRadius(2f), dashes)
            drawLine(colors.onSurfaceVariant, Offset(68f, 50f), Offset(92f, 74f), 4f, StrokeCap.Round)
            drawLine(colors.onSurfaceVariant, Offset(92f, 50f), Offset(68f, 74f), 4f, StrokeCap.Round)
        }
    }
}

/** Drawn text lines standing in for a page image in previews. */
@Composable
internal fun SamplePage() {
    val ink = AppTheme.colors.viewfinder
    Canvas(modifier = Modifier.fillMaxSize()) {
        val left = size.width * 0.14f
        drawRect(ink, Offset(left, size.height * 0.12f), Size(size.width * 0.45f, 3.dp.toPx()), alpha = 0.7f)
        var y = size.height * 0.28f
        while (y < size.height * 0.88f) {
            drawRect(ink, Offset(left, y), Size(size.width * 0.72f, 1.5.dp.toPx()), alpha = 0.3f)
            y += 8.dp.toPx()
        }
    }
}

private fun DrawScope.drawOnArtGrid(draw: DrawScope.() -> Unit) = scale(size.width / 160f, size.height / 120f, Offset.Zero, draw)

private fun Path.corner(x: Float, y: Float, horizontal: Float, vertical: Float) {
    moveTo(x, y + vertical)
    lineTo(x, y)
    lineTo(x + horizontal, y)
}

@Preview(name = "Scan page")
@Composable
private fun ScanPagePreview() = PreviewSurface { ScanPageArt() }

@Preview(name = "Missing page")
@Composable
private fun MissingPagePreview() = PreviewSurface { MissingPageArt() }

@Preview(name = "Dark")
@Composable
private fun DarkPreview() = PreviewSurface(darkTheme = true) {
    ScanPageArt()
    MissingPageArt()
}
