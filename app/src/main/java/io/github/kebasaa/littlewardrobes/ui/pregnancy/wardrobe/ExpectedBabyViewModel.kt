package io.github.kebasaa.littlewardrobes.ui.pregnancy.wardrobe

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

internal sealed interface ExpectedBabyState {
    /** @property number tells babies without a name apart, for the label; null if not needed. */
    data class Shown(val baby: ChildEntity, val number: Int?) : ExpectedBabyState

    /**
     * The baby was born, or the pregnancy was closed or no longer counts it, e.g. on the other parent's phone. The
     * wardrobe is kept, but its screens are left.
     */
    data object Hidden : ExpectedBabyState
}

/**
 * One expected baby, for its wardrobe and the options of that. The options are fields of the child's
 * profile, so they simply carry on after the birth (B11).
 */
internal class ExpectedBabyViewModel(
    private val childId: String,
    pregnancies: PregnancyRepository,
    children: ChildRepository,
    private val tables: SyncedTables,
    private val writer: SyncedWriter,
) : ViewModel() {
    /** Null until everything has been read. */
    val state: StateFlow<ExpectedBabyState?> =
        combine(pregnancies.babiesWithWardrobe, children.numbers) { babies, numbers ->
            val baby = babies.firstOrNull { it.id == childId }
            if (baby == null) ExpectedBabyState.Hidden else ExpectedBabyState.Shown(baby, numbers.numberOf(baby))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    fun setGender(gender: Gender) = change { it.copy(gender = gender) }

    fun setSizeSystem(sizeSystem: SizeSystem) = change { it.copy(sizeSystem = sizeSystem) }

    fun setFourSeasons(on: Boolean) = change { it.copy(fourSeasons = on) }

    /** Not with `ChildRepository.update`: that one is for children, who have a date of birth. */
    private fun change(transform: (ChildEntity) -> ChildEntity) =
        launchChange { writer.update(tables.children, childId, transform) }

    companion object {
        fun factory(childId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                ExpectedBabyViewModel(
                    childId = childId,
                    pregnancies = container.pregnancies,
                    children = container.children,
                    tables = container.tables,
                    writer = container.writer,
                )
            }
        }
    }
}
