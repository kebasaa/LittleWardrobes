package io.github.kebasaa.littlewardrobes.ui.prediction

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.ui.common.EstimateText
import io.github.kebasaa.littlewardrobes.ui.inventory.components.sizeLabel

/**
 * The question about an outgrown size, in the page and never on top of it (PRED-07).
 *
 * @param isSetByParents the size in use now is not an estimate, and so neither is that this one is outgrown.
 */
@Composable
internal fun OutgrownCard(
    question: OutgrownQuestion,
    isSetByParents: Boolean,
    system: SizeSystem,
    onYes: () -> Unit,
    onNo: () -> Unit,
) {
    val isAboutMoving = question.isAboutMoving
    val size = sizeLabel(question.size, system).primary
    val current = sizeLabel(question.current, system).primary
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(
                text = stringResource(
                    if (isAboutMoving) R.string.prediction_move_title else R.string.prediction_remove_title,
                ),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            if (isSetByParents) {
                Text(
                    text = stringResource(R.string.prediction_outgrown_set_by_you, current),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                EstimateText(stringResource(R.string.prediction_outgrown, size))
            }
            Spacer(Modifier.height(4.dp))
            Text(text = questionText(question, size, current), style = MaterialTheme.typography.bodyMedium)
            // With large text the buttons go below each other.
            FlowRow(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onNo, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.prediction_no))
                }
                TextButton(onClick = onYes, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(
                        stringResource(
                            if (isAboutMoving) R.string.prediction_move_yes else R.string.prediction_remove_yes,
                        ),
                    )
                }
            }
        }
    }
}

/** What a yes does, also with the clothes the family has. */
@Composable
private fun questionText(question: OutgrownQuestion, size: String, current: String): String {
    val have = question.haveCount
    val wanted = question.wantedCount
    return when {
        question.isAboutMoving -> {
            val move = pluralStringResource(R.plurals.prediction_move_text, wanted, wanted, size, current)
            if (have > 0) stringResource(R.string.prediction_move_text_keeps, size, move) else move
        }
        have > 0 -> pluralStringResource(R.plurals.prediction_remove_text, have, have, size)
        else -> stringResource(R.string.prediction_remove_text_empty, size)
    }
}
