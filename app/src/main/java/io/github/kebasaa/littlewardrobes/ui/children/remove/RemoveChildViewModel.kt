package io.github.kebasaa.littlewardrobes.ui.children.remove

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.repo.ErasureRepository
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import io.github.kebasaa.littlewardrobes.notifications.PhotoReminderWorker
import io.github.kebasaa.littlewardrobes.ui.common.launchChange

/** Deletes a profile for good, once the question of [RemoveProfile] has been answered. */
internal class RemoveChildViewModel(
    private val erasure: ErasureRepository,
    /** The photo reminder of the child stops. */
    private val onRemoved: () -> Unit,
) : ViewModel() {
    fun remove(key: ProfileKey) = launchChange {
        when (key.kind) {
            ProfileKind.CHILD -> erasure.eraseChild(key.id)
            ProfileKind.PREGNANCY -> erasure.erasePregnancy(key.id)
        }
        onRemoved()
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as LittleWardrobesApp
                RemoveChildViewModel(app.container.erasure, onRemoved = { PhotoReminderWorker.schedule(app) })
            }
        }
    }
}
