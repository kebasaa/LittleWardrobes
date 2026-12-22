package io.github.kebasaa.littlewardrobes.ui.pregnancy.wardrobe

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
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
import io.github.kebasaa.littlewardrobes.data.db.ChildDao
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.repo.InventoryRepository
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.data.repo.TransferRepository
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.inventory.TransferRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.babyLabel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

/**
 * The way to copy or move what a closed pregnancy's wardrobe holds (B11), at the very end of its record: a
 * plain button that is there for parents who look for it. It is nowhere else, and the app never mentions such
 * a wardrobe by itself (PREG-11).
 *
 * Nothing is shown if there is nothing in the wardrobe, or nobody who could receive it: the next screen would
 * then tell the parents that they have no other child, and nothing on a phone with viewing only.
 *
 * @param onOpen shows the screen of a route.
 */
@Composable
internal fun ClosedWardrobeEntry(profile: PregnancyProfile, onOpen: (route: Any) -> Unit) {
    if (profile.pregnancy.status != PregnancyStatus.CLOSED || !LocalCanChange.current) return
    val pregnancyId = profile.pregnancy.id
    val viewModel: ClosedWardrobeViewModel =
        viewModel(key = "closed-wardrobe:$pregnancyId", factory = ClosedWardrobeViewModel.factory(pregnancyId))
    val babies by viewModel.babies.collectAsStateWithLifecycle()
    if (babies.isEmpty()) return
    val resources = LocalResources.current
    Column(Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
        babies.forEach { baby ->
            TextButton(
                // Nothing is ticked there yet: what to take is up to the parents.
                onClick = { onOpen(TransferRoute(fromChildId = baby.id)) },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                val number = baby.babyIndex
                Text(
                    if (profile.babies.size > 1 && number != null) {
                        stringResource(R.string.suggestion_closed_wardrobe_of, babyLabel(resources, profile, number))
                    } else {
                        stringResource(R.string.suggestion_closed_wardrobe)
                    },
                )
            }
        }
    }
}

internal class ClosedWardrobeViewModel(
    pregnancyId: String,
    childDao: ChildDao,
    private val inventory: InventoryRepository,
    private val transfers: TransferRepository,
) : ViewModel() {
    /** The babies whose wardrobe can be copied or moved. Also empty until everything has been read. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val babies: StateFlow<List<ChildEntity>> = childDao.observeExpectedBabiesOf(pregnancyId)
        .distinctUntilChanged()
        .flatMapLatest { babies ->
            if (babies.isEmpty()) {
                flowOf(emptyList<ChildEntity>())
            } else {
                combine(babies.map { baby -> canBeEmptied(baby.id) }) { can -> babies.filterIndexed { i, _ -> can[i] } }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = emptyList())

    private fun canBeEmptied(babyId: String): Flow<Boolean> = combine(
        inventory.lines(babyId, InventoryKind.CLOTHING),
        inventory.lines(babyId, InventoryKind.SHOES),
        inventory.lines(babyId, InventoryKind.ESSENTIAL),
        transfers.receivers(babyId),
    ) { clothing, shoes, essentials, receivers ->
        receivers.isNotEmpty() && (clothing.isNotEmpty() || shoes.isNotEmpty() || essentials.isNotEmpty())
    }

    companion object {
        fun factory(pregnancyId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                ClosedWardrobeViewModel(
                    pregnancyId = pregnancyId,
                    childDao = container.database.childDao(),
                    inventory = container.inventory,
                    transfers = container.transfers,
                )
            }
        }
    }
}
