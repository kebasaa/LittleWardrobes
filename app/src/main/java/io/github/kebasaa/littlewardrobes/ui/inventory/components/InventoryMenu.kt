package io.github.kebasaa.littlewardrobes.ui.inventory.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.github.kebasaa.littlewardrobes.R

/** Something the parents can do with a size, a category or a line, beyond counting. */
data class InventoryAction(@param:StringRes val label: Int, val onClick: () -> Unit)

/** The button with three dots for [actions]. Nothing is shown if there are none. */
@Composable
fun InventoryMenu(actions: List<InventoryAction>, contentDescription: String) {
    if (actions.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = contentDescription)
        }
        ActionsDropdown(actions, expanded = open, onDismiss = { open = false })
    }
}

/** The open menu with [actions], beside whatever it is placed in. */
@Composable
internal fun ActionsDropdown(actions: List<InventoryAction>, expanded: Boolean, onDismiss: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        actions.forEach { action ->
            DropdownMenuItem(
                text = { Text(stringResource(action.label)) },
                onClick = {
                    onDismiss()
                    action.onClick()
                },
            )
        }
    }
}
