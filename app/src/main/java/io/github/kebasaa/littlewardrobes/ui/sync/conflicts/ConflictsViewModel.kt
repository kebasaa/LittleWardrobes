package io.github.kebasaa.littlewardrobes.ui.sync.conflicts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.merge.DeletionQuestionRepository
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.sync.protocol.SyncConflicts
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** "Mia was deleted on another phone. Delete it on this phone too?" */
data class DeletionText(val profile: ProfileKey, val question: String)

/** What there is to review after syncing. */
data class ReviewUi(val conflicts: List<ConflictText>, val deletions: List<DeletionText>) {
    val isEmpty: Boolean get() = conflicts.isEmpty() && deletions.isEmpty()
}

/** The conflicts of the sync and the profiles deleted on another phone, for the parents to choose (SYNC-11). */
class ConflictsViewModel(
    private val conflicts: SyncConflicts,
    private val deletions: DeletionQuestionRepository,
    private val texts: ConflictTexts,
    private val today: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {
    /** Null until it has been read. */
    val ui: StateFlow<ReviewUi?> = combine(conflicts.open, deletions.open) { open, questions ->
        val day = today()
        ReviewUi(
            conflicts = open.map { texts.textOf(it, day) },
            deletions = questions.map { DeletionText(it.profile, texts.deletionOf(it.profile, day)) },
        )
    }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MILLIS), initialValue = null)

    /** Keeps the value that is there now. */
    fun keep(id: Long) {
        viewModelScope.launch { conflicts.keep(id) }
    }

    /** Takes the value of the other phone. */
    fun takeOther(id: Long) {
        viewModelScope.launch { conflicts.takeOther(id) }
    }

    /** Deletes the profile here too. */
    fun delete(profile: ProfileKey) {
        viewModelScope.launch { deletions.delete(profile) }
    }

    /** Keeps the profile on this phone. */
    fun keepProfile(profile: ProfileKey) {
        viewModelScope.launch { deletions.keep(profile) }
    }

    companion object {
        private const val STOP_MILLIS = 5_000L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as LittleWardrobesApp
                ConflictsViewModel(
                    conflicts = app.container.syncConflicts,
                    deletions = app.container.deletionQuestions,
                    texts = ConflictTexts(app, app.container.database),
                )
            }
        }
    }
}
