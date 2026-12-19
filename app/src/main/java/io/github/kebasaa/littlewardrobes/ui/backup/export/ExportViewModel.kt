package io.github.kebasaa.littlewardrobes.ui.backup.export

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.backup.export.DocumentTarget
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportRunner
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportScope
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportState
import io.github.kebasaa.littlewardrobes.data.backup.export.exportFileName
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import io.github.kebasaa.littlewardrobes.data.repo.ChildProfile
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.data.repo.Profile
import io.github.kebasaa.littlewardrobes.data.repo.ProfileRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * A child or an ongoing pregnancy that can be exported.
 *
 * @property hasPregnancy the child is linked to a pregnancy, which can be included.
 */
data class ExportChoice(val profile: Profile, val hasPregnancy: Boolean, val isArchived: Boolean) {
    val id: String get() = profile.key.id

    fun scope(withPregnancy: Boolean): ExportScope = when (profile) {
        is ChildProfile -> ExportScope(ExportScope.Kind.CHILD, id, withPregnancy && hasPregnancy)
        is PregnancyProfile -> ExportScope(ExportScope.Kind.PREGNANCY, id)
    }

    /** Without the number or the age that the app shows for a child without a name. */
    private val names: List<String>
        get() = when (profile) {
            is ChildProfile -> listOfNotNull(profile.child.name)
            is PregnancyProfile -> profile.names.filterNotNull()
        }

    fun fileName(today: LocalDate): String =
        exportFileName(scope(withPregnancy = false).kind, names.joinToString(" "), today)
}

/** The export itself runs in [ExportRunner], also when this screen is left. */
class ExportViewModel(
    profiles: ProfileRepository,
    pregnancies: Flow<List<PregnancyEntity>>,
    private val runner: ExportRunner,
) : ViewModel() {
    /** The profiles in the parents' order, then the archived children. */
    val choices: StateFlow<List<ExportChoice>> =
        combine(profiles.state, profiles.archivedChildren, pregnancies) { state, archived, all ->
            val pregnancyIds = all.map { it.id }.toSet()
            fun choice(profile: Profile, isArchived: Boolean) = ExportChoice(
                profile = profile,
                hasPregnancy = profile is ChildProfile && profile.child.pregnancyId in pregnancyIds,
                isArchived = isArchived,
            )
            state.profiles.map { choice(it, isArchived = false) } + archived.map { choice(it, isArchived = true) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = emptyList())

    val state: StateFlow<ExportState> = runner.state

    init {
        runner.clearInterrupted()
    }

    /** @param uri of the file that the user has chosen. */
    fun start(scope: ExportScope, context: Context, uri: Uri) =
        runner.start(scope, DocumentTarget(context.applicationContext, uri))

    fun cancel() = runner.cancel()

    fun dismiss() = runner.dismiss()

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                ExportViewModel(container.profiles, container.database.pregnancyDao().observeAll(), container.exports)
            }
        }
    }
}
