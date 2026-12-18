package io.github.kebasaa.littlewardrobes.ui.timeline.events

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.ui.children.childLabel
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * Which child a form is about. A reminder can open the one of another child than the current one, so it
 * says so, unless there is only one.
 *
 * @param number of a child without a name, see [childLabel].
 */
data class ChildHint(val child: ChildEntity, val number: Int?)

internal fun ChildRepository.childHint(childId: String): Flow<ChildHint?> =
    combine(children, numbers) { all, numbers ->
        all.firstOrNull { it.id == childId && all.size > 1 }?.let { ChildHint(it, numbers[it.id]) }
    }

/** Draws nothing without a [hint]. */
@Composable
internal fun ChildHintText(hint: ChildHint?, modifier: Modifier = Modifier) {
    if (hint == null) return
    Text(
        text = childLabel(LocalResources.current, hint.child, hint.number, rememberToday()),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
