package io.github.kebasaa.littlewardrobes.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import io.github.kebasaa.littlewardrobes.R

// What the app calculates (percentiles, predictions) has its own look, so that nobody takes it for
// something measured or entered (GEN-02, work_plan.md Part D).

/** "Estimate: around the 60th percentile" */
@Composable
fun estimateText(estimate: String): String = stringResource(R.string.common_estimate, estimate)

/**
 * A calculated value: in italics and with the word "Estimate", which TalkBack reads too. Measured
 * and entered values are upright and stand alone.
 */
@Composable
fun EstimateText(
    estimate: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Text(
        text = estimateText(estimate),
        modifier = modifier,
        style = style.copy(fontStyle = FontStyle.Italic),
        color = color,
    )
}

/**
 * Belongs on every screen that compares a child with others (work_plan.md B6).
 *
 * @param corrected the comparison uses the corrected age of a child born early (GRO-07); the text says so.
 */
@Composable
fun ComparisonDisclaimer(modifier: Modifier = Modifier, corrected: Boolean = false) {
    val disclaimer = stringResource(R.string.common_comparison_disclaimer)
    Text(
        text = if (corrected) "$disclaimer ${stringResource(R.string.corrected_age_disclaimer)}" else disclaimer,
        modifier = modifier,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
