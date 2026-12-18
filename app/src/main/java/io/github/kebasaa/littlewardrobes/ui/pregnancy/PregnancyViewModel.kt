package io.github.kebasaa.littlewardrobes.ui.pregnancy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntry
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import io.github.kebasaa.littlewardrobes.ui.inventory.launchChange
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** @property entries oldest first. */
internal data class PregnancyPageState(val profile: PregnancyProfile, val entries: List<PregnancyEntry>)

/** One pregnancy with its entries, ongoing or not. */
internal class PregnancyViewModel(
    private val pregnancyId: String,
    private val pregnancies: PregnancyRepository,
) : ViewModel() {
    /** Null until everything has been read, or if there is no such pregnancy. */
    val state: StateFlow<PregnancyPageState?> =
        combine(pregnancies.pregnancy(pregnancyId), pregnancies.entries(pregnancyId)) { profile, entries ->
            profile?.let { PregnancyPageState(it, entries) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    init {
        // Another phone may have changed the number of babies.
        viewModelScope.launch {
            pregnancies.pregnancy(pregnancyId).collect { if (it != null) pregnancies.alignBabies(pregnancyId) }
        }
    }

    fun undoRemoval(entryId: String) = launchChange { pregnancies.restoreEntry(entryId) }

    fun reopen() = launchChange { pregnancies.reopen(pregnancyId) }

    companion object {
        fun factory(pregnancyId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                PregnancyViewModel(pregnancyId, container.pregnancies)
            }
        }
    }
}
