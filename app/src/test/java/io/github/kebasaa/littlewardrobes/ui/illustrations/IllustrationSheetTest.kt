package io.github.kebasaa.littlewardrobes.ui.illustrations

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.reference.CatalogueNames
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryCatalogueLoader
import io.github.kebasaa.littlewardrobes.reference.inventory.NEUTRAL_ILLUSTRATION
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.theme.BrandBrown
import io.github.kebasaa.littlewardrobes.ui.theme.BrandCream
import io.github.kebasaa.littlewardrobes.ui.theme.DarkColors
import io.github.kebasaa.littlewardrobes.ui.theme.LightColors
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The review sheet of all illustrations with their names (work_plan.md B10): drawn by Android at
 * 48 dp, as in the app's lists, on the background of both themes. The images land in
 * app/build/outputs/screenshots/, which the CI offers as the "screenshots" artifact.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "xhdpi")
class IllustrationSheetTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val density = context.resources.displayMetrics.density

    /** A heading with the drawings below it. */
    private class Section(val title: String, val drawings: List<Drawing>)

    private class Drawing(val illustration: String, val name: String)

    @Test
    fun lightSheet() = drawSheet(LightColors, "illustrations-light")

    @Test
    fun darkSheet() = drawSheet(DarkColors, "illustrations-dark")

    private fun sections(): List<Section> {
        val catalogue = InventoryCatalogueLoader.load(context.assets, SizeSlots.load(context.assets))
        val names = CatalogueNames(context)
        return catalogue.categories.map { category ->
            val title = names.category(category.key)
            // Essentials without a drawing of their own show the category's, which comes first.
            val items = catalogue.itemsIn(category.key).filter { it.illustration != category.illustration }
            Section(
                title = title,
                drawings = listOf(Drawing(category.illustration, "$title (category)")) +
                    items.map { Drawing(it.illustration, names.item(it.key)) },
            )
        } + Section("Own items", listOf(Drawing(NEUTRAL_ILLUSTRATION, "Neutral tag")))
    }

    private fun drawSheet(colors: ColorScheme, fileName: String) {
        val sections = sections()
        val rows = sections.sumOf { rowsOf(it) }
        val bitmap = Bitmap.createBitmap(
            px(COLUMNS * CELL_WIDTH),
            px(sections.size * HEADING_HEIGHT + rows * CELL_HEIGHT),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(bitmap)
        canvas.drawColor(colors.background.toArgb())
        val heading = textPaint(colors.onBackground, 16)
        val label = textPaint(colors.onBackground, 10)

        var top = 0
        sections.forEach { section ->
            canvas.drawText(section.title, px(8).toFloat(), px(top + 26).toFloat(), heading)
            top += HEADING_HEIGHT
            section.drawings.forEachIndexed { index, drawing ->
                val x = index % COLUMNS * CELL_WIDTH
                val y = top + index / COLUMNS * CELL_HEIGHT
                drawIllustration(drawing, canvas, px(x + (CELL_WIDTH - SIZE) / 2), px(y))
                checkIllustration(drawing, bitmap, px(x + (CELL_WIDTH - SIZE) / 2), px(y))
                drawLabel(drawing.name, canvas, label, px(x + 4), px(y + SIZE + 4))
            }
            top += rowsOf(section) * CELL_HEIGHT
        }

        val dir = File("build/outputs/screenshots").apply { mkdirs() }
        File(dir, "$fileName.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun drawIllustration(drawing: Drawing, canvas: Canvas, left: Int, top: Int) {
        val id = context.illustrationId(drawing.illustration)
        val drawable = requireNotNull(context.getDrawable(id)) { "No drawable ${drawing.illustration}" }
        drawable.setBounds(left, top, left + px(SIZE), top + px(SIZE))
        drawable.draw(canvas)
    }

    /** The cream tile is there and the drawing on it has its brown outline, in both themes. */
    private fun checkIllustration(drawing: Drawing, bitmap: Bitmap, left: Int, top: Int) {
        val size = px(SIZE)
        assertTrue(
            "${drawing.illustration} has no cream tile",
            isClose(BrandCream, bitmap.getPixel(left + size / 2, top + 1)),
        )
        val pixels = IntArray(size * size)
        bitmap.getPixels(pixels, 0, size, left, top, size, size)
        assertTrue("${drawing.illustration} has no outline", pixels.any { isClose(BrandBrown, it) })
    }

    private fun drawLabel(text: String, canvas: Canvas, paint: TextPaint, left: Int, top: Int) {
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, px(CELL_WIDTH - 8))
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(3)
            .build()
        canvas.save()
        canvas.translate(left.toFloat(), top.toFloat())
        layout.draw(canvas)
        canvas.restore()
    }

    private fun textPaint(textColor: Color, sizeDp: Int) = TextPaint().apply {
        isAntiAlias = true
        color = textColor.toArgb()
        textSize = px(sizeDp).toFloat()
    }

    private fun isClose(expected: Color, actual: Int): Boolean {
        val e = expected.toArgb()
        return listOf(16, 8, 0).all { shift -> abs((e shr shift and 0xFF) - (actual shr shift and 0xFF)) <= 3 }
    }

    private fun rowsOf(section: Section): Int = (section.drawings.size + COLUMNS - 1) / COLUMNS

    private fun px(dp: Int): Int = (dp * density).toInt()

    private companion object {
        const val COLUMNS = 8

        // In dp.
        const val SIZE = 48
        const val CELL_WIDTH = 104
        const val CELL_HEIGHT = 100
        const val HEADING_HEIGHT = 36
    }
}
