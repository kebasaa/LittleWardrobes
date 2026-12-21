package io.github.kebasaa.littlewardrobes.ui.pregnancy.birth

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import io.github.kebasaa.littlewardrobes.ui.pregnancy.pregnancyLabel
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The reminder appears from this many days before the due date until as many after it. */
private const val REMINDER_DAYS = 14L

/**
 * Whether to offer entering the birth of [pregnancy] when the app is opened on [today] (PREG-15): only
 * around the due date, while the pregnancy is ongoing, and at most once a day.
 */
internal fun isBirthReminderDue(
    pregnancy: PregnancyEntity,
    today: LocalDate,
    answers: BirthReminderAnswers,
): Boolean {
    val dueDate = pregnancy.dueDate ?: return false
    return pregnancy.status == PregnancyStatus.ONGOING &&
        today in dueDate.minusDays(REMINDER_DAYS)..dueDate.plusDays(REMINDER_DAYS) &&
        pregnancy.id !in answers.switchedOff &&
        answers.answeredOn[pregnancy.id] != today
}

/** The reminder for the parents who have just opened the app. */
internal class BirthReminderViewModel(
    private val pregnancies: PregnancyRepository,
    private val store: BirthReminderStore,
) : ViewModel() {
    /** When the app was opened, and the pregnancies to remind of then. Not those added or changed since. */
    private data class Opening(val day: LocalDate, val pregnancyIds: Set<String>)

    private val opening = MutableStateFlow<Opening?>(null)

    private var reading: Job? = null

    /** The pregnancy to ask about, null for none. After the answer it is the next one, if there are two. */
    val pregnancy: StateFlow<PregnancyProfile?> =
        combine(opening, pregnancies.ongoing, store.answers) { opened, ongoing, answers ->
            if (opened == null) {
                null
            } else {
                ongoing.firstOrNull {
                    it.pregnancy.id in opened.pregnancyIds && isBirthReminderDue(it.pregnancy, opened.day, answers)
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    /** Also after a rotation, which changes nothing: what was answered stays answered. */
    fun onAppOpened(today: LocalDate) {
        reading?.cancel()
        reading = viewModelScope.launch {
            val answers = store.answers.first()
            val due = pregnancies.ongoing.first().filter { isBirthReminderDue(it.pregnancy, today, answers) }
            opening.value = Opening(today, due.map { it.pregnancy.id }.toSet())
        }
    }

    /** No reminder until the app is opened the next time. */
    fun skip() {
        reading?.cancel()
        opening.value = null
    }

    /** Not again today: "Later", and also if the parents go on to the form, which they may leave empty. */
    fun answer(pregnancyId: String) {
        val day = opening.value?.day ?: return
        launchChange { store.setAnswered(pregnancyId, day) }
    }

    fun switchOff(pregnancyId: String) = launchChange { store.switchOff(pregnancyId) }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                BirthReminderViewModel(container.pregnancies, container.birthReminderStore)
            }
        }
    }
}

/**
 * Asks at most once a day around the due date whether the parents want to enter the birth (PREG-15, B11).
 * Never a notification, and never on top of anything but the first screens: a form could hold unsaved input.
 * Never on a phone with viewing only, which does not enter the birth.
 *
 * @param isAtHome one of the first screens is shown.
 * @param isForSomethingElse the app was opened for something else, such as a photo reminder. Then it waits
 *   for the next time.
 * @param onEnter opens "The baby is born".
 */
@Composable
internal fun BirthReminder(
    isAtHome: Boolean,
    isForSomethingElse: Boolean,
    onEnter: (pregnancyId: String) -> Unit,
    viewModel: BirthReminderViewModel = viewModel(factory = BirthReminderViewModel.Factory),
) {
    if (!LocalCanChange.current) return
    val isSkipped by rememberUpdatedState(isForSomethingElse)
    LifecycleResumeEffect(viewModel) {
        if (!isSkipped) viewModel.onAppOpened(LocalDate.now())
        onPauseOrDispose {}
    }
    // Arrives a moment after that if the app was in the background.
    LaunchedEffect(isForSomethingElse) {
        if (isForSomethingElse) viewModel.skip()
    }

    val pregnancy by viewModel.pregnancy.collectAsStateWithLifecycle()
    val shown = pregnancy
    if (shown == null || !isAtHome || isForSomethingElse) return
    val id = shown.pregnancy.id
    BirthReminderDialog(
        names = pregnancyLabel(shown),
        onEnter = {
            viewModel.answer(id)
            onEnter(id)
        },
        onLater = { viewModel.answer(id) },
        onNever = { viewModel.switchOff(id) },
    )
}

/** @param names what the babies are called. */
@Composable
internal fun BirthReminderDialog(
    names: String,
    onEnter: () -> Unit,
    onLater: () -> Unit,
    onNever: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onLater,
        title = { Text(stringResource(R.string.birth_reminder_title, names)) },
        text = { Text(stringResource(R.string.birth_reminder_text)) },
        confirmButton = {
            TextButton(onClick = onEnter, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.birth_reminder_enter))
            }
        },
        // The dialog puts buttons that do not fit beside each other on lines of their own.
        dismissButton = {
            TextButton(onClick = onNever, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.birth_reminder_never))
            }
            TextButton(onClick = onLater, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.birth_reminder_later))
            }
        },
    )
}
