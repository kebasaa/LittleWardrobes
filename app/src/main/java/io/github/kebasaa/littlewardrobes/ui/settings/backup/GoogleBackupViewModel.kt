package io.github.kebasaa.littlewardrobes.ui.settings.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.backup.system.GoogleBackupStore
import kotlinx.coroutines.flow.StateFlow

class GoogleBackupViewModel(private val store: GoogleBackupStore) : ViewModel() {

    val enabled: StateFlow<Boolean> = store.enabled

    fun setEnabled(enabled: Boolean) = store.setEnabled(enabled)

    companion object {
        /** Manual DI (work_plan.md B1): the store comes from the AppContainer. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as LittleWardrobesApp
                GoogleBackupViewModel(app.container.googleBackupStore)
            }
        }
    }
}
