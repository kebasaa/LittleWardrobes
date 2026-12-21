package io.github.kebasaa.littlewardrobes.ui.milestones.reference

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.domain.children.AgeBasis
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneCatalogue
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneNames
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

/** Gives the reference ages, and the age of the child to compare with them, to the two places that show them. */
internal class MilestoneReferenceViewModel(
    loading: Deferred<MilestoneCatalogue>,
    private val children: ChildRepository,
) : ViewModel() {
    /** Null until the files have been read, which the screens around have usually waited for already. */
    val catalogue: StateFlow<MilestoneCatalogue?> = flow<MilestoneCatalogue?> { emit(loading.await()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialValue = null)

    /** From when the child's age counts, corrected or not (GRO-07); null without a date of birth. */
    fun ageBasis(childId: String): Flow<AgeBasis?> = children.ageBasis(childId)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                MilestoneReferenceViewModel(container.milestoneCatalogue, container.children)
            }
        }
    }
}

/**
 * The [AgeBasis] of a child, or null while it is loading and for a child without a date of birth. Nothing is
 * compared until it is there, so no comparison by the actual age flashes up for a child born early.
 */
@Composable
internal fun rememberAgeBasis(viewModel: MilestoneReferenceViewModel, childId: String): AgeBasis? {
    val flow = remember(viewModel, childId) { viewModel.ageBasis(childId) }
    val basis by flow.collectAsStateWithLifecycle(initialValue = null)
    return basis
}

@Composable
internal fun rememberMilestoneNames(): MilestoneNames {
    val context = LocalContext.current
    return remember(context) { MilestoneNames(context) }
}

/** A line that opens and closes what is below it. TalkBack says which of the two it is. */
@Composable
internal fun ExpandLine(
    text: String,
    isOpen: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                if (isOpen) {
                    collapse {
                        onToggle()
                        true
                    }
                } else {
                    expand {
                        onToggle()
                        true
                    }
                }
            }
            .clickable(role = Role.Button, onClick = onToggle)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(text = text, style = style, modifier = Modifier.weight(1f))
        Icon(
            painter = painterResource(R.drawable.ic_keyboard_arrow_down),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.rotate(if (isOpen) 180f else 0f),
        )
    }
}

/**
 * The credits of the sources, one tap away from their values (work_plan.md B6), with the notice that
 * the CDC does not endorse the app.
 */
@Composable
internal fun SourceNotes(label: String, sourceIds: List<String>) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    val names = rememberMilestoneNames()
    Column {
        ExpandLine(text = label, isOpen = isOpen, onToggle = { isOpen = !isOpen })
        if (isOpen) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            ) {
                sourceIds.forEach { sourceId ->
                    Text(
                        text = names.sourceNote(sourceId),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
