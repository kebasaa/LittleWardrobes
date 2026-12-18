package io.github.kebasaa.littlewardrobes.ui.transfer.suggestions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.data.repo.HandDownOffer
import io.github.kebasaa.littlewardrobes.ui.children.childLabel
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.inventory.TransferRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.components.sizeLabel

/**
 * The suggestion to hand clothes down, if there is one, in the page and never on top of it (XFER-08). Takes
 * no room otherwise.
 *
 * @param hasOtherQuestion the wardrobe asks about an outgrown size already. That one comes first: only one
 *   question is shown at a time.
 * @param onTransfer opens the selection with the clothes; null where copying and moving is not possible.
 */
@Composable
internal fun HandDownSection(
    state: HandDownState,
    hasOtherQuestion: Boolean,
    system: SizeSystem,
    viewModel: HandDownViewModel,
    onTransfer: ((TransferRoute) -> Unit)?,
) {
    val offer = state.offer ?: return
    if (hasOtherQuestion) {
        // Also not right after the answer to the other one.
        LaunchedEffect(offer) { viewModel.giveWay() }
    } else if (onTransfer != null) {
        val resources = LocalResources.current
        val today = rememberToday()
        HandDownCard(
            offer = offer,
            from = childLabel(resources, offer.from, state.numbers[offer.from.id], today),
            to = childLabel(resources, offer.to, state.numbers[offer.to.id], today),
            size = sizeLabel(offer.size, system).primary,
            onNo = { viewModel.dismiss(offer) },
            onLater = { viewModel.postpone(offer) },
            onYes = {
                viewModel.accept(offer)
                val (fromChildId, toChildId, sizeKey) = offer.handDown
                onTransfer(
                    TransferRoute(
                        fromChildId = fromChildId,
                        sizeKey = sizeKey,
                        toChildId = toChildId,
                        // Not the others of that size, for example those for another gender (XFER-08).
                        lineIds = offer.lineIds,
                        neutralOnly = offer.neutralOnly,
                    ),
                )
            },
        )
    }
}

/** Looks like the question about an outgrown size (`OutgrownCard`), which can be in the same place. */
@Composable
private fun HandDownCard(
    offer: HandDownOffer,
    from: String,
    to: String,
    size: String,
    onNo: () -> Unit,
    onLater: () -> Unit,
    onYes: () -> Unit,
) {
    OutlinedCard(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(
                text = stringResource(R.string.suggestion_title, size),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = pluralStringResource(R.plurals.suggestion_text, offer.pieces, offer.pieces, from, size, to),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp),
            )
            // With large text the buttons go below each other.
            FlowRow(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                val buttonModifier = Modifier.heightIn(min = 48.dp)
                TextButton(onClick = onNo, modifier = buttonModifier) {
                    Text(stringResource(R.string.suggestion_no))
                }
                TextButton(onClick = onLater, modifier = buttonModifier) {
                    Text(stringResource(R.string.suggestion_later))
                }
                TextButton(onClick = onYes, modifier = buttonModifier) {
                    Text(stringResource(R.string.suggestion_yes))
                }
            }
        }
    }
}
