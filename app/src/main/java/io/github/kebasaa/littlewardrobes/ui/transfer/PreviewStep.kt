package io.github.kebasaa.littlewardrobes.ui.transfer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.data.db.TransferMode
import io.github.kebasaa.littlewardrobes.domain.transfer.LineChange
import io.github.kebasaa.littlewardrobes.domain.transfer.TransferPlan
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSize
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.reference.sizes.InventorySize
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlot
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.children.childLabel
import io.github.kebasaa.littlewardrobes.ui.common.NoteText
import io.github.kebasaa.littlewardrobes.ui.inventory.components.ItemIllustration
import io.github.kebasaa.littlewardrobes.ui.inventory.components.itemName
import io.github.kebasaa.littlewardrobes.ui.inventory.components.labelRes
import io.github.kebasaa.littlewardrobes.ui.inventory.components.neutralLabel
import io.github.kebasaa.littlewardrobes.ui.inventory.components.neutralOnlyText
import io.github.kebasaa.littlewardrobes.ui.inventory.components.sizeHeading
import io.github.kebasaa.littlewardrobes.ui.inventory.customise.Subject
import io.github.kebasaa.littlewardrobes.ui.inventory.customise.subjectName

/** With more new lines than this, only their sizes and seasons are shown until one is opened. */
private const val OPEN_LINES = 12

/**
 * The lines of the receiving child in one size and season, clothing or shoes, or the essentials, which have
 * neither.
 */
internal data class PreviewGroup(val size: InventorySize?, val season: Season?, val changes: List<LineChange>) {
    val key: String get() = "${size?.key}-$season"
}

/** Clothing first, smallest size first, then shoes in the same way, then the essentials. */
private val PreviewGroup.order: Int
    get() = when (val size = size) {
        is SizeSlot -> size.euSize
        is ShoeSize -> SHOES_AFTER_CLOTHING + size.euSize
        else -> Int.MAX_VALUE
    }

/** Above any EU clothing size. */
private const val SHOES_AFTER_CLOTHING = 10_000

/** [changes] by size and season, smallest size first, clothing before shoes, then the essentials. */
internal fun previewGroups(
    slots: SizeSlots,
    changes: List<LineChange>,
    shoeSizes: ShoeSizes = ShoeSizes.NONE,
): List<PreviewGroup> = changes
    .groupBy { it.after.sizeKey to it.after.season }
    .map { (place, inPlace) ->
        PreviewGroup(place.first?.let { slots[it] ?: shoeSizes[it] }, place.second, inPlace)
    }
    .sortedWith(compareBy<PreviewGroup>({ it.order }, { it.season }))

/**
 * The last step: what the other child has afterwards (XFER-06). What is merged comes first, since that is
 * what the parents may want to check; the rest is simply added. The button carries it out.
 */
@Composable
internal fun PreviewStep(
    state: TransferState,
    isWorking: Boolean,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val preview = state.preview ?: return
    val receiver = state.receiver ?: return
    val mode = state.mode ?: return
    val label = childLabel(receiver)
    // As this child's wardrobe shows them, which may have the other size system.
    val system = receiver.child.sizeSystem
    val count = preview.plan.lines.size
    val merged = remember(preview.plan) {
        previewGroups(state.slots, preview.plan.lines.filter { it.isMerged }, state.shoeSizes).flatMap { it.changes }
    }
    val added = remember(preview.plan) {
        previewGroups(state.slots, preview.plan.lines.filter { !it.isMerged }, state.shoeSizes)
    }
    val areOpenAtStart = count - merged.size <= OPEN_LINES
    // The groups that were opened or closed since.
    var toggled by rememberSaveable { mutableStateOf(emptyList<String>()) }

    Column(modifier) {
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), modifier = Modifier.weight(1f)) {
            item(key = "what") {
                Text(
                    text = stringResource(mode.textRes, label),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            item(key = "own") { OwnNames(preview.plan, label) }
            if (merged.isNotEmpty()) {
                item(key = "merged") {
                    SectionTitle(
                        title = stringResource(R.string.transfer_merged_title, label),
                        text = stringResource(R.string.transfer_merged_text),
                    )
                }
                items(merged, key = { "merged-${it.source.id}" }, contentType = { "line" }) { change ->
                    ChangeRow(
                        change = change,
                        source = preview.source[change.source.id],
                        receiver = label,
                        place = placeText(change.after.sizeKey?.let { state.sizeOf(it) }, change.after.season, system),
                    )
                }
            }
            if (added.isNotEmpty()) {
                item(key = "new") { SectionTitle(title = stringResource(R.string.transfer_new_title, label)) }
            }
            added.forEach { group ->
                val isOpen = areOpenAtStart != (group.key in toggled)
                item(key = "group-${group.key}", contentType = "group") {
                    GroupRow(
                        title = placeText(group.size, group.season, system),
                        count = group.changes.size,
                        isOpen = isOpen,
                        onToggle = {
                            toggled = if (group.key in toggled) toggled - group.key else toggled + group.key
                        },
                    )
                }
                if (isOpen) {
                    items(group.changes, key = { "new-${it.source.id}" }, contentType = { "line" }) { change ->
                        ChangeRow(change, preview.source[change.source.id], receiver = label)
                    }
                }
            }
        }
        BottomBar {
            Button(
                onClick = onConfirm,
                enabled = !isWorking && count > 0,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                val text = when (mode) {
                    TransferMode.COPY -> R.plurals.transfer_copy_confirm
                    TransferMode.MOVE -> R.plurals.transfer_move_confirm
                }
                Text(pluralStringResource(text, count, count))
            }
        }
    }
}

/** Which of the parents' own categories and items the other child gets too. Nothing without any. */
@Composable
private fun OwnNames(plan: TransferPlan, receiver: String) {
    val categories = plan.categories.filter { it.before == null && it.after.builtInKey == null }
        .mapNotNull { it.after.name }
    val items = plan.items.filter { it.before == null && it.after.builtInKey == null }.mapNotNull { it.after.name }
    Column(Modifier.padding(horizontal = 16.dp)) {
        if (categories.isNotEmpty()) {
            DetailText(stringResource(R.string.transfer_own_categories, receiver, categories.joinToString(", ")))
        }
        if (items.isNotEmpty()) {
            DetailText(stringResource(R.string.transfer_own_items, receiver, items.joinToString(", ")))
        }
    }
}

@Composable
private fun DetailText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

@Composable
private fun SectionTitle(title: String, text: String? = null) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        if (text != null) DetailText(text)
    }
}

/** "Size 68 · 3–6 months · Winter", "Shoe size EU 24 · UK 7 · US 7.5C · Winter", or "Essentials". */
@Composable
private fun placeText(size: InventorySize?, season: Season?, system: SizeSystem): String {
    if (size == null || season == null) return stringResource(R.string.inventory_essentials)
    return stringResource(R.string.transfer_place, sizeHeading(size, system), stringResource(season.labelRes))
}

@Composable
private fun GroupRow(title: String, count: Int, isOpen: Boolean, onToggle: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = 4.dp),
    ) {
        Column(
            Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) { heading() },
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Text(
                text = pluralStringResource(R.plurals.transfer_items, count, count),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OpenButton(title, isOpen, onToggle)
    }
}

/**
 * A line as the other child has it afterwards, under the name the parents know from the selection. If the
 * other child has another name for the item, that is shown too.
 *
 * @param source the line of the selection. Null only for the moment in which it disappears.
 * @param place of a merged line; new ones are listed by their place.
 */
@Composable
private fun ChangeRow(change: LineChange, source: InventoryLineDetails?, receiver: String, place: String? = null) {
    val item = change.item
    val nameThere = subjectName(Subject(Subject.Level.ITEM, item.id, item.name, item.builtInKey))
    val name = if (source == null) nameThere else itemName(source)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        ItemIllustration(item.illustration, size = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            if (nameThere != name) SmallText(stringResource(R.string.transfer_other_name, nameThere, receiver))
            if (place != null) SmallText(place)
            if (change.before != null) MergedCounts(change, receiver)
            change.rest?.let { rest ->
                val neutral = change.source.have
                SmallText(neutralOnlyText(neutral, have = neutral + rest.after.have))
            }
            neutralLabel(change.after.neutral, change.after.have)?.let { SmallText(it) }
            change.after.note?.takeIf { it.isNotBlank() }?.let { NoteText(it) }
        }
        if (change.before == null) {
            val have = change.after.have
            val want = change.after.want
            val description = stringResource(R.string.inventory_have_want_description, have, want)
            Text(
                text = stringResource(R.string.inventory_have_want, have, want),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .semantics { contentDescription = description },
            )
        }
    }
}

@Composable
private fun SmallText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** "1/4 + 2/6 → 3/6" */
@Composable
private fun MergedCounts(change: LineChange, receiver: String) {
    val before = change.before ?: return
    val added = change.source
    val after = change.after
    val description = stringResource(
        R.string.transfer_merged_description,
        before.have,
        before.want,
        added.have,
        added.want,
        after.have,
        after.want,
        receiver,
    )
    Text(
        text = stringResource(
            R.string.transfer_merged_counts,
            before.have,
            before.want,
            added.have,
            added.want,
            after.have,
            after.want,
        ),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.semantics { contentDescription = description },
    )
}
