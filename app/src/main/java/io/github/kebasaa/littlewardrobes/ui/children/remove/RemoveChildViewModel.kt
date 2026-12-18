package io.github.kebasaa.littlewardrobes.ui.children.remove

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.repo.ChildProfile
import io.github.kebasaa.littlewardrobes.data.repo.ErasureRepository
import io.github.kebasaa.littlewardrobes.data.repo.Profile
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import io.github.kebasaa.littlewardrobes.data.repo.ProfileRepository
import io.github.kebasaa.littlewardrobes.ui.inventory.launchChange
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** What can be deleted: the children and ongoing pregnancies, and the archived children. */
internal data class RemovableProfiles(val listed: List<Profile>, val archived: List<ChildProfile>) {
    val all: List<Profile> get() = listed + archived
}

internal class RemoveChildViewModel(
    profiles: ProfileRepository,
    private val erasure: ErasureRepository,
) : ViewModel() {
    /** Null until everything has been read. */
    val state: StateFlow<RemovableProfiles?> =
        combine(profiles.state, profiles.archivedChildren) { listed, archived ->
            RemovableProfiles(listed.profiles, archived)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    /** From the answer on, so that nothing is deleted twice. */
    private var isRemoving = false

    /** The profile is gone: the screen is left. */
    var isRemoved: Boolean by mutableStateOf(false)
        private set

    fun remove(key: ProfileKey) {
        if (isRemoving) return
        isRemoving = true
        launchChange {
            when (key.kind) {
                ProfileKind.CHILD -> erasure.eraseChild(key.id)
                ProfileKind.PREGNANCY -> erasure.erasePregnancy(key.id)
            }
            isRemoved = true
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                RemoveChildViewModel(container.profiles, container.erasure)
            }
        }
    }
}
