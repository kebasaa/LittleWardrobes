package io.github.kebasaa.littlewardrobes.ui.inventory.shoes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.ShoeSizeBasis
import io.github.kebasaa.littlewardrobes.data.repo.ShoeSizeRepository
import io.github.kebasaa.littlewardrobes.data.repo.ShoeSizeStatus
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.ui.common.EstimateText
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.Quantity
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.valueText
import io.github.kebasaa.littlewardrobes.ui.growth.sizes.SizeCard
import io.github.kebasaa.littlewardrobes.ui.growth.sizes.SizeCardText
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** The shoe size a child wears now, for the Growth tab. */
class ShoeSizeCardViewModel(childId: String, shoeSizes: ShoeSizeRepository) : ViewModel() {
    /** Read: the size worn now, null if it is not known. */
    data class Loaded(val status: ShoeSizeStatus?)

    /** Null until it has been read. */
    val state: StateFlow<Loaded?> = shoeSizes.status(childId)
        .map { Loaded(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    companion object {
        fun factory(childId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                ShoeSizeCardViewModel(childId, container.shoeSizeStatus)
            }
        }
    }
}

/**
 * The shoe size a child wears now, beside the clothing size on the Growth tab (INV-14). A tap shows all shoe
 * sizes, with what the estimate is from; [onOpen] gets the route.
 */
@Composable
fun CurrentShoeSize(
    childId: String,
    onOpen: (route: Any) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ShoeSizeCardViewModel = viewModel(
        key = "shoe-size-$childId",
        factory = ShoeSizeCardViewModel.factory(childId),
    ),
) {
    val loaded by viewModel.state.collectAsStateWithLifecycle()
    val state = loaded
    if (state == null) {
        // Keeps its place beside the other card.
        Spacer(modifier)
        return
    }
    val status = state.status
    SizeCard(
        tag = status?.size?.euSize?.toString(),
        title = stringResource(R.string.shoes_size_now),
        onClickLabel = stringResource(R.string.shoes_sizes_open),
        onClick = { onOpen(ShoeSizesRoute(childId)) },
        modifier = modifier,
    ) {
        if (status == null) {
            SizeCardText(stringResource(R.string.shoes_size_none))
        } else {
            val text = stringResource(R.string.shoes_size_label, status.size.euSize, status.size.uk, status.size.us)
            when (val basis = status.basis) {
                is ShoeSizeBasis.FootLength ->
                    EstimateText(estimate = text, style = MaterialTheme.typography.bodySmall)
                is ShoeSizeBasis.SetByParents -> {
                    SizeCardText(text)
                    SizeCardText(stringResource(R.string.growth_size_since, formatDate(basis.date)))
                }
            }
        }
    }
}

/**
 * The shoe size worn now: estimated from the latest foot length, in the style of an estimate (GEN-02), or as the
 * parents set it. The button sets a new one, only on a phone that may change things.
 */
@Composable
internal fun ShoeSizeCard(
    status: ShoeSizeStatus?,
    onNewSize: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        // With large text the button goes to a second row.
        FlowRow(
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Column(Modifier.padding(end = 8.dp)) {
                Text(
                    text = stringResource(R.string.shoes_size_now),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                ShoeSizeLines(status)
            }
            if (LocalCanChange.current) {
                FilledTonalButton(onClick = onNewSize, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.shoes_size_new))
                }
            }
        }
    }
}

@Composable
internal fun ShoeSizeLines(status: ShoeSizeStatus?) {
    val colors = MaterialTheme.colorScheme
    if (status == null) {
        Text(text = stringResource(R.string.shoes_size_none), style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(R.string.shoes_size_none_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        return
    }
    val text = stringResource(R.string.shoes_size_label, status.size.euSize, status.size.uk, status.size.us)
    when (val basis = status.basis) {
        is ShoeSizeBasis.FootLength -> {
            EstimateText(estimate = text, style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(
                    R.string.shoes_size_from_foot,
                    valueText(Quantity.FOOT, basis.footCm),
                    formatDate(basis.date),
                    ShoeSizes.GROWTH_ALLOWANCE_MM,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.shoes_size_note),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
        is ShoeSizeBasis.SetByParents -> {
            Text(text = text, style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(R.string.shoes_size_set_since, formatDate(basis.date)),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }
}
