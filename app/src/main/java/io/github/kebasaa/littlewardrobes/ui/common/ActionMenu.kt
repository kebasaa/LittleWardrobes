package io.github.kebasaa.littlewardrobes.ui.common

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

/**
 * Something the parents can do with a row or a group of rows, e.g. with a size, a category or a line. Each one
 * changes something, so a phone with viewing only shows none ([LocalCanChange]).
 */
data class MenuAction(@param:StringRes val label: Int, val onClick: () -> Unit)

/** The button with three dots for [actions]. Nothing is shown if there are none, or on a phone with viewing only. */
@Composable
fun ActionMenu(actions: List<MenuAction>, contentDescription: String) {
    if (actions.isEmpty() || !LocalCanChange.current) return
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = contentDescription)
        }
        ActionsDropdown(actions, expanded = open, onDismiss = { open = false })
    }
}

/** The open menu with [actions], beside whatever it is placed in. Nothing on a phone with viewing only. */
@Composable
internal fun ActionsDropdown(actions: List<MenuAction>, expanded: Boolean, onDismiss: () -> Unit) {
    if (!LocalCanChange.current) return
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
