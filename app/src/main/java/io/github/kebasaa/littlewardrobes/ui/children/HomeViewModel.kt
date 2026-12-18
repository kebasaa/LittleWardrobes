package io.github.kebasaa.littlewardrobes.ui.children

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileRepository
import io.github.kebasaa.littlewardrobes.data.repo.ProfilesState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The profiles and the current one, for the start, the switcher and the selection screen. */
class HomeViewModel(private val profiles: ProfileRepository) : ViewModel() {

    /** Null until the database has been read, so that the app never starts on the wrong screen. */
    val state: StateFlow<ProfilesState?> = profiles.state
        // A child that is the only one is the current one. Noting that keeps it current when a
        // second child arrives, e.g. by a sync.
        .onEach { state -> state.profiles.singleOrNull()?.let { profiles.select(it.key) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    /** Makes [key] the current profile; returns when [state] says so. */
    suspend fun open(key: ProfileKey) {
        // A profile that was just created: wait until it is listed, or the choice would not count.
        state.first { state -> state != null && state.profiles.any { it.key == key } }
        profiles.select(key)
        state.first { it?.current?.key == key }
    }

    fun select(key: ProfileKey) {
        viewModelScope.launch { profiles.select(key) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as LittleWardrobesApp
                HomeViewModel(app.container.profiles)
            }
        }
    }
}
