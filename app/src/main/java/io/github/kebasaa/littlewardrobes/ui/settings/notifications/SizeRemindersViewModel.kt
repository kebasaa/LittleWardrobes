package io.github.kebasaa.littlewardrobes.ui.settings.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.repo.ChildProfile
import io.github.kebasaa.littlewardrobes.data.repo.ProfileRepository
import io.github.kebasaa.littlewardrobes.data.repo.SizeReminderRepository
import io.github.kebasaa.littlewardrobes.ui.inventory.launchChange
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** The reminder of one child. */
data class ChildReminder(val profile: ChildProfile, val isOn: Boolean)

/** @property children those that are listed, in the parents' order: born and not archived. */
data class SizeRemindersState(val children: List<ChildReminder>, val warningWeeks: Int) {
    val isAnyOn: Boolean get() = children.any { it.isOn }
}

/** `SizeReminderWorker` follows what is stored here by itself. */
class SizeRemindersViewModel(
    profiles: ProfileRepository,
    private val reminders: SizeReminderRepository,
) : ViewModel() {
    /** Null until everything has been read. */
    val state: StateFlow<SizeRemindersState?> =
        combine(profiles.children, reminders.settings) { children, settings ->
            SizeRemindersState(
                children = children.map { ChildReminder(it, isOn = it.child.id in settings.childIds) },
                warningWeeks = settings.warningWeeks,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    fun setOn(childId: String, isOn: Boolean) = launchChange { reminders.setOn(childId, isOn) }

    fun changeWarningWeeks(by: Int) = launchChange { reminders.changeWarningWeeks(by) }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                SizeRemindersViewModel(container.profiles, container.sizeReminders)
            }
        }
    }
}
