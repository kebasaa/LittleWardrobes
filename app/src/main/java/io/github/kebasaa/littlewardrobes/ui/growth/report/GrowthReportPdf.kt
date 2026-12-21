package io.github.kebasaa.littlewardrobes.ui.growth.report

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.graphics.toArgb
import io.github.kebasaa.littlewardrobes.ui.theme.LightColors
import java.io.OutputStream

// Draws the pages of GrowthReportLayout.kt into a PDF with Android's own PdfDocument: no library.

/** Measures texts as [writePdf] draws them. */
internal class PaintMeasure : TextMeasure {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun width(text: String, size: Float, bold: Boolean): Float {
        paint.textSize = size
        paint.typeface = typeface(bold)
        return paint.measureText(text)
    }
}

/** Writes [pages] as a PDF of A4 pages to [out], which stays open. */
internal fun writePdf(pages: List<ReportPage>, out: OutputStream) {
    val document = PdfDocument()
    try {
        pages.forEachIndexed { index, page ->
            val info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, index + 1).create()
            val pdfPage = document.startPage(info)
            draw(pdfPage.canvas, page)
            document.finishPage(pdfPage)
        }
        document.writeTo(out)
    } finally {
        document.close()
    }
}

private fun draw(canvas: Canvas, page: ReportPage) {
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    val dashes = DashPathEffect(floatArrayOf(3f, 2f), 0f)
    page.marks.forEach { mark ->
        when (mark) {
            is TextMark -> {
                fill.color = mark.ink.color
                fill.textSize = mark.size
                fill.typeface = typeface(mark.bold)
                fill.textAlign = when (mark.align) {
                    TextAlign.LEFT -> Paint.Align.LEFT
                    TextAlign.CENTER -> Paint.Align.CENTER
                    TextAlign.RIGHT -> Paint.Align.RIGHT
                }
                canvas.drawText(mark.text, mark.x, mark.y, fill)
            }
            is LineMark -> {
                stroke.color = mark.ink.color
                stroke.strokeWidth = mark.width
                stroke.pathEffect = if (mark.dashed) dashes else null
                canvas.drawPath(pathOf(mark.points), stroke)
            }
            is DotMark -> {
                fill.color = mark.ink.color
                canvas.drawCircle(mark.center.x, mark.center.y, mark.radius, fill)
            }
        }
    }
}

private fun pathOf(points: List<Point>): Path = Path().apply {
    points.firstOrNull()?.let { moveTo(it.x, it.y) }
    points.drop(1).forEach { lineTo(it.x, it.y) }
}

private fun typeface(bold: Boolean): Typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT

/** The roles of the app's light scheme, as the charts in the app use them. */
private val Ink.color: Int
    get() = when (this) {
        Ink.TEXT -> LightColors.onSurface
        Ink.MUTED -> LightColors.onSurfaceVariant
        Ink.GRID -> LightColors.outlineVariant
        Ink.FIRST_CURVES -> LightColors.outline
        Ink.SECOND_CURVES -> LightColors.secondary
        Ink.CHILD -> LightColors.primary
    }.toArgb()
