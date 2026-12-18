package io.github.kebasaa.littlewardrobes.ui.milestones.reference

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.domain.milestones.MilestoneAge
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneReference

/** The child's age in an [AgeBand]: where it is, and the words for it. */
internal class ShownAge(val age: MilestoneAge, val text: String)

/** The marks are told apart by their shapes; the colours say nothing about the child (REF-05). */
private class BandColors(val track: Color, val band: Color, val line: Color, val age: Color, val behind: Color)

private val BAND_HEIGHT = 14.dp
private val MEDIAN_HEIGHT = 24.dp
private val DOT_SIZE = 12.dp
private val DOT_RING = 2.dp

/**
 * The window as a band on a line that starts at the birth, with a thin mark for the median and a dot
 * for the child's age, which is longer for an approximate age. Below it every mark is explained, so
 * that nothing depends on colours or on guessing positions. TalkBack reads all of it as one picture.
 *
 * @param shown null to show the window alone.
 */
@Composable
internal fun AgeBand(window: MilestoneReference.Window, shown: ShownAge?, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val colors = BandColors(
        track = scheme.outline,
        band = scheme.primaryContainer,
        line = scheme.primary,
        age = scheme.onSurface,
        behind = scheme.surfaceContainer,
    )
    val resources = LocalResources.current
    val rangeLabel = windowText(resources, window)
    val median = window.medianMonths
    val medianLabel = median?.let { medianText(resources, it) }
    val description = listOfNotNull(rangeLabel, medianLabel, shown?.text).joinToString(". ")

    Column(modifier) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(32.dp)
                .semantics {
                    contentDescription = description
                    role = Role.Image
                },
        ) {
            // Room beyond the end of the band, so that a later age has its place too.
            val lastMonth = maxOf(window.toMonths, shown?.age?.untilMonths ?: 0.0) * 1.15
            val inset = DOT_SIZE.toPx() / 2 + DOT_RING.toPx()

            fun x(months: Double): Float {
                val fromStart = inset + (size.width - 2 * inset) * (months / lastMonth).toFloat()
                return if (layoutDirection == LayoutDirection.Rtl) size.width - fromStart else fromStart
            }
            drawLine(
                color = colors.track,
                start = Offset(x(0.0), center.y),
                end = Offset(x(lastMonth), center.y),
                strokeWidth = 1.dp.toPx(),
            )
            drawBand(colors, x(window.fromMonths), x(window.toMonths))
            if (median != null) drawMedian(colors, x(median))
            if (shown != null) drawAge(colors, x(shown.age.fromMonths), x(shown.age.untilMonths))
        }
        LegendLine(rangeLabel) { drawBand(colors, 0f, size.width) }
        if (medianLabel != null) LegendLine(medianLabel) { drawMedian(colors, center.x) }
        if (shown != null) LegendLine(shown.text) { drawAge(colors, center.x, center.x) }
    }
}

/** One mark of the band and what it stands for. Not for TalkBack, which has read it with the band. */
@Composable
private fun LegendLine(text: String, draw: DrawScope.() -> Unit) {
    val style = MaterialTheme.typography.bodyMedium
    // As high as the first line of the text, whatever its size is.
    val lineHeight = with(LocalDensity.current) { style.lineHeight.toDp() }
    Row(
        Modifier
            .padding(top = 4.dp)
            .clearAndSetSemantics {},
    ) {
        Canvas(modifier = Modifier.size(width = 24.dp, height = lineHeight), onDraw = draw)
        Text(text = text, style = style, modifier = Modifier.padding(start = 12.dp))
    }
}

private fun DrawScope.drawBand(colors: BandColors, x1: Float, x2: Float) {
    val height = BAND_HEIGHT.toPx()
    val border = 1.dp.toPx()
    val topLeft = Offset(minOf(x1, x2) + border / 2, center.y - height / 2)
    val area = Size(maxOf(x1, x2) - minOf(x1, x2) - border, height)
    val corners = CornerRadius(height / 2)
    drawRoundRect(color = colors.band, topLeft = topLeft, size = area, cornerRadius = corners)
    drawRoundRect(color = colors.line, topLeft = topLeft, size = area, cornerRadius = corners, style = Stroke(border))
}

private fun DrawScope.drawMedian(colors: BandColors, x: Float) {
    // Not higher than the line of the legend.
    val half = minOf(MEDIAN_HEIGHT.toPx(), size.height) / 2
    drawLine(
        color = colors.line,
        start = Offset(x, center.y - half),
        end = Offset(x, center.y + half),
        strokeWidth = 2.dp.toPx(),
    )
}

/** A dot for one day, a longer mark for a range; with a ring, so that it stands out from the band. */
private fun DrawScope.drawAge(colors: BandColors, x1: Float, x2: Float) {
    val dot = DOT_SIZE.toPx()
    val middle = (x1 + x2) / 2
    val length = maxOf(maxOf(x1, x2) - minOf(x1, x2), dot)

    fun mark(color: Color, ring: Float) {
        val area = Size(length + 2 * ring, dot + 2 * ring)
        drawRoundRect(
            color = color,
            topLeft = Offset(middle - area.width / 2, center.y - area.height / 2),
            size = area,
            cornerRadius = CornerRadius(area.height / 2),
        )
    }
    mark(colors.behind, DOT_RING.toPx())
    mark(colors.age, 0f)
}
