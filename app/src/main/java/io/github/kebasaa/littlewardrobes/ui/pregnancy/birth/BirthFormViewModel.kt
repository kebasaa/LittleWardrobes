package io.github.kebasaa.littlewardrobes.ui.pregnancy.birth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.toRoute
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import io.github.kebasaa.littlewardrobes.notifications.PhotoReminderWorker
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/** Enters the birth of the babies of one pregnancy (PREG-07). */
internal class BirthFormViewModel(
    private val pregnancyId: String,
    private val savedState: SavedStateHandle,
    private val pregnancies: PregnancyRepository,
    /** A birth that was undone and entered again has its photo reminder back. */
    private val onSaved: () -> Unit,
) : ViewModel() {

    /** Where the form ends. */
    sealed interface Result {
        /** Saved; this is the child, the first one of several. */
        data class Born(val childId: String) : Result

        /** There is no birth to enter any more, e.g. because the other phone has done it. */
        data object Closed : Result
    }

    private var draft: BirthForm? by mutableStateOf(
        savedState.get<String>(DRAFT)?.let { Json.decodeFromString<BirthForm>(it) },
    )

    /** As it was when the form was opened. Null until everything has been read. */
    var pregnancy: PregnancyProfile? by mutableStateOf(null)
        private set

    /** Null until everything has been read. Survives a rotation and the end of the process. */
    val form: BirthForm? get() = draft?.takeIf { pregnancy != null }

    /** How often saving has failed: from the first time on the form says what is missing. */
    var failedSaves: Int by mutableIntStateOf(0)
        private set

    var result: Result? by mutableStateOf(null)
        private set

    private var saving = false

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val profile = pregnancies.pregnancy(pregnancyId).first()
        if (profile == null || profile.pregnancy.status == PregnancyStatus.CLOSED || profile.unborn.isEmpty()) {
            result = Result.Closed
            return
        }
        // A draft from before the process ended counts, unless other babies are counted by now.
        if (draft?.babies?.map { it.number } != profile.unborn.map { it.number }) {
            draft = BirthForm(profile.unborn.map { BabyBirthForm(it) })
        }
        pregnancy = profile
    }

    fun edit(number: Int, change: (BabyBirthForm) -> BabyBirthForm) {
        val new = draft?.changed(number, change) ?: return
        draft = new
        savedState[DRAFT] = Json.encodeToString(new)
    }

    /** @param today as the form shows it, so that nothing changes for it just after midnight. */
    fun save(today: LocalDate) {
        val form = form ?: return
        if (saving) return
        val births = form.toBirths(today)
        if (births == null) {
            failedSaves++
            return
        }
        saving = true
        launchChange {
            val child = pregnancies.recordBirth(pregnancyId, births, before = pregnancy?.unborn.orEmpty()).firstOrNull()
            if (child != null) onSaved()
            result = if (child == null) Result.Closed else Result.Born(child.id)
        }
    }

    companion object {
        private const val DRAFT = "draft"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as LittleWardrobesApp
                val savedState = createSavedStateHandle()
                BirthFormViewModel(
                    pregnancyId = savedState.toRoute<BirthRoute>().pregnancyId,
                    savedState = savedState,
                    pregnancies = app.container.pregnancies,
                    onSaved = { PhotoReminderWorker.schedule(app) },
                )
            }
        }
    }
}
