package io.github.kebasaa.littlewardrobes.ui.growth.sizes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.common.PlainSizeTag
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.inventory.components.sizeLabel

/** In place of a size that is not known. */
private const val NO_SIZE = "\u2013"

/**
 * A size a child wears now as a tag, with what it is for and since when beside it: the clothing and the shoe size on
 * the Growth tab.
 *
 * @param tag the size, null if it is not known. Not read out: [lines] say it too.
 * @param onClick null if there is nothing to open.
 */
@Composable
internal fun SizeCard(
    tag: String?,
    title: String,
    onClickLabel: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    lines: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    val open = if (onClick == null) {
        Modifier.semantics(mergeDescendants = true) {}
    } else {
        Modifier.clickable(onClickLabel = onClickLabel, onClick = onClick)
    }
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .clip(shape)
            .then(open),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp),
        ) {
            PlainSizeTag(tag ?: NO_SIZE, Modifier.clearAndSetSemantics {})
            Column(Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.labelLarge)
                lines()
            }
        }
    }
}

/** A line of a [SizeCard]. */
@Composable
internal fun SizeCardText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/**
 * The clothing size the child wears now, as the parents recorded it (GRO-06). A tap shows all of them, or records
 * the first one.
 */
@Composable
internal fun ClothingSizeCard(
    size: RecordedSize?,
    system: SizeSystem,
    onOpenHistory: () -> Unit,
    onNewSize: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.growth_size)
    if (size == null) {
        SizeCard(
            tag = null,
            title = title,
            onClickLabel = stringResource(R.string.growth_size_new),
            onClick = onNewSize.takeIf { LocalCanChange.current },
            modifier = modifier,
        ) {
            SizeCardText(stringResource(R.string.growth_size_none))
        }
        return
    }
    val label = size.slot?.let { sizeLabel(it, system) }
    val description = sizeText(size, system)
    SizeCard(
        tag = label?.primary,
        title = title,
        onClickLabel = stringResource(R.string.growth_sizes_open),
        onClick = onOpenHistory,
        modifier = modifier,
    ) {
        // The size of the other system (SIZE-03); TalkBack reads both.
        SizeCardText(
            text = label?.secondary ?: description,
            modifier = Modifier.semantics { contentDescription = description },
        )
        SizeCardText(stringResource(R.string.growth_size_since, formatDate(size.record.date)))
    }
}
