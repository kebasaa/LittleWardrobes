package io.github.kebasaa.littlewardrobes.ui.inventory.shoes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.data.repo.ShoeSizeBasis
import io.github.kebasaa.littlewardrobes.data.repo.ShoeSizeStatus
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSize
import io.github.kebasaa.littlewardrobes.ui.common.AppSheet
import io.github.kebasaa.littlewardrobes.ui.common.EstimateText
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SizeNote
import io.github.kebasaa.littlewardrobes.ui.inventory.components.shoeSizeLabel
import io.github.kebasaa.littlewardrobes.ui.inventory.components.sizeHeading

/**
 * What the wardrobe says about the shoe size, below the sizes: the one that is shown and the one the child wears now
 * (INV-14). A tap shows what that comes from, and leads to all shoe sizes and to a new one.
 *
 * @param size the one that is shown.
 * @param status null if the size worn now is not known.
 * @param isBorn an expected baby wears no size yet.
 * @param onHistory shows all shoe sizes; null where that is not possible, as [onNewSize].
 */
@Composable
internal fun ShoeSizeSection(
    size: ShoeSize,
    status: ShoeSizeStatus?,
    isBorn: Boolean,
    onHistory: (() -> Unit)?,
    onNewSize: (() -> Unit)?,
) {
    // Shoes have one size system for all children.
    val heading = sizeHeading(size, SizeSystem.EU)
    if (!isBorn) {
        SizeNote(heading)
        return
    }
    var open by rememberSaveable { mutableStateOf(false) }
    SizeNote(
        heading = heading,
        onOpen = { open = true },
        openLabel = stringResource(R.string.prediction_explain),
    ) {
        ShoeSizeLine(status)
    }
    if (!open) return
    AppSheet(title = stringResource(R.string.shoes_size_now), onClose = { open = false }) { closeAnd ->
        Column { ShoeSizeLines(status) }
        val button = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
        if (onNewSize != null && LocalCanChange.current) {
            Button(onClick = { closeAnd(onNewSize) }, modifier = button) {
                Text(stringResource(R.string.shoes_size_new))
            }
        }
        if (onHistory != null) {
            OutlinedButton(onClick = { closeAnd(onHistory) }, modifier = button) {
                Text(stringResource(R.string.shoes_sizes_all))
            }
        }
    }
}

/** "Estimate: size EU 24 now", "Worn since 5 October 2026", or that it is not known. */
@Composable
private fun ShoeSizeLine(status: ShoeSizeStatus?) {
    val basis = status?.basis
    if (status != null && basis is ShoeSizeBasis.FootLength) {
        EstimateText(stringResource(R.string.prediction_now, shoeSizeLabel(status.size).primary))
        return
    }
    Text(
        text = if (status != null && basis is ShoeSizeBasis.SetByParents) {
            stringResource(R.string.shoes_worn_since, shoeSizeLabel(status.size).primary, formatDate(basis.date))
        } else {
            stringResource(R.string.shoes_size_none_hint)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
