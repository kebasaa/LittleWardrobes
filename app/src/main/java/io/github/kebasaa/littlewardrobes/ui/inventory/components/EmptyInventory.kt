package io.github.kebasaa.littlewardrobes.ui.inventory.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R

/**
 * In place of the lines while there are none: says what belongs here and leads to the catalogue.
 *
 * @param illustration the name of a drawing, as for [ItemIllustration].
 * @param onAddItems without it there is no button.
 */
@Composable
internal fun EmptyInventory(illustration: String, text: String, onAddItems: (() -> Unit)?) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp),
    ) {
        ItemIllustration(illustration, size = 72.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.inventory_empty_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (onAddItems != null) {
            Spacer(Modifier.height(24.dp))
            Button(onClick = onAddItems, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.inventory_add_items))
            }
        }
    }
}

/** The floating button over a list that has lines already. */
@Composable
internal fun AddItemsButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    ExtendedFloatingActionButton(
        text = { Text(stringResource(R.string.inventory_add_items)) },
        icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
        onClick = onClick,
        modifier = modifier,
    )
}
