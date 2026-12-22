package io.github.kebasaa.littlewardrobes.ui.milestones.reference

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneReference
import io.github.kebasaa.littlewardrobes.ui.growth.formatNumber
import io.github.kebasaa.littlewardrobes.ui.theme.look
import io.github.kebasaa.littlewardrobes.ui.theme.profileColors
import kotlin.math.ceil

private val BAR_HEIGHT = 12.dp
private val DOT_SIZE = 24.dp
private val DOT_RING = 3.dp
private val GAP = 4.dp

private const val MONTHS_PER_STEP = 6
private const val SHORTEST_BAR = 12

/** Where the bar ends, in months: at a round number with room after the range and the child's age. */
internal fun barEnd(window: MilestoneReference.Window, untilMonths: Double): Int {
    val last = maxOf(window.toMonths, untilMonths) * 1.1
    return (ceil(last / MONTHS_PER_STEP).toInt() * MONTHS_PER_STEP).coerceAtLeast(SHORTEST_BAR)
}

/**
 * The typical range of a milestone on a bar that starts at the birth, with the child's age as a dot, which is longer
 * for an approximate age. The ages are written below, as far as there is room; [AgeBand] in the form explains every
 * mark in words. TalkBack reads it as one picture. The colours say nothing about the child (REF-05).
 *
 * @param name above the dot; null for a child without one.
 */
@Composable
internal fun RangeBar(
    window: MilestoneReference.Window,
    shown: ShownAge,
    name: String?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val track = colors.outlineVariant
    val range = MaterialTheme.look.typicalRange
    val dot = MaterialTheme.profileColors.tag
    val ring = colors.primary
    val nameStyle = MaterialTheme.typography.labelLarge.copy(color = colors.onSurface)
    val labelStyle = MaterialTheme.typography.bodySmall.copy(color = colors.onSurfaceVariant)
    val end = barEnd(window, shown.age.untilMonths)
    // The most important ones first: a label without room is left out.
    val labels = listOf(
        window.fromMonths to formatNumber(window.fromMonths),
        window.toMonths to formatNumber(window.toMonths),
        0.0 to stringResource(R.string.milestones_bar_birth),
        end.toDouble() to stringResource(R.string.milestones_typical_months, end.toString()),
    )
    val description = "${windowText(LocalResources.current, window)}. ${shown.text}"
    val measurer = rememberTextMeasurer()
    val height = with(LocalDensity.current) {
        nameStyle.lineHeight.toDp() + labelStyle.lineHeight.toDp() + DOT_SIZE + GAP * 2
    }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .semantics {
                contentDescription = description
                role = Role.Image
            },
    ) {
        val inset = DOT_SIZE.toPx() / 2
        val whole = Constraints(maxWidth = size.width.toInt())
        fun x(months: Double): Float {
            val fromStart = inset + (size.width - 2 * inset) * (months / end).toFloat()
            return if (layoutDirection == LayoutDirection.Rtl) size.width - fromStart else fromStart
        }

        /** The left edge of a text around [center], within the picture. */
        fun leftOf(text: TextLayoutResult, center: Float): Float =
            (center - text.size.width / 2f).coerceIn(0f, maxOf(0f, size.width - text.size.width))

        val middle = nameStyle.lineHeight.toPx() + GAP.toPx() + DOT_SIZE.toPx() / 2
        drawPill(track, 0f, size.width, middle, BAR_HEIGHT.toPx())
        drawPill(range, x(window.fromMonths), x(window.toMonths), middle, BAR_HEIGHT.toPx())

        val age1 = minOf(x(shown.age.fromMonths), x(shown.age.untilMonths))
        val age2 = maxOf(x(shown.age.fromMonths), x(shown.age.untilMonths))
        val dotRadius = DOT_SIZE.toPx() / 2
        val center = (age1 + age2) / 2
        val left = minOf(age1, center - dotRadius)
        val right = maxOf(age2, center + dotRadius)
        val ringWidth = DOT_RING.toPx()
        drawPill(dot, left, right, middle, DOT_SIZE.toPx())
        // The ring is inside the edge.
        drawPill(
            color = ring,
            x1 = left + ringWidth / 2,
            x2 = right - ringWidth / 2,
            middle = middle,
            height = DOT_SIZE.toPx() - ringWidth,
            stroke = ringWidth,
        )
        if (name != null) {
            val text = measurer.measure(
                text = name,
                style = nameStyle,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                constraints = whole,
            )
            drawText(text, topLeft = Offset(leftOf(text, center), 0f))
        }

        val top = middle + dotRadius + GAP.toPx()
        val taken = mutableListOf<ClosedFloatingPointRange<Float>>()
        labels.forEach { (months, label) ->
            val text = measurer.measure(text = label, style = labelStyle, maxLines = 1, constraints = whole)
            val start = leftOf(text, x(months))
            val stop = start + text.size.width
            if (taken.none { start - GAP.toPx() < it.endInclusive && stop + GAP.toPx() > it.start }) {
                taken += start..stop
                drawText(text, topLeft = Offset(start, top))
            }
        }
    }
}

/** @param stroke the width of the line around it; null to fill it. */
private fun DrawScope.drawPill(
    color: Color,
    x1: Float,
    x2: Float,
    middle: Float,
    height: Float,
    stroke: Float? = null,
) {
    val topLeft = Offset(minOf(x1, x2), middle - height / 2)
    val area = Size(maxOf(x1, x2) - minOf(x1, x2), height)
    val corners = CornerRadius(height / 2)
    if (stroke == null) {
        drawRoundRect(color = color, topLeft = topLeft, size = area, cornerRadius = corners)
    } else {
        drawRoundRect(color = color, topLeft = topLeft, size = area, cornerRadius = corners, style = Stroke(stroke))
    }
}
