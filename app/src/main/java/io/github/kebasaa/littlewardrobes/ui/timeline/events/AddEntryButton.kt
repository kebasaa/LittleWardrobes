package io.github.kebasaa.littlewardrobes.ui.timeline.events

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.common.AddButton
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange

/** The floating button of the timeline, for what has no place in another section. Not on a phone with viewing only. */
@Composable
internal fun AddEntryButton(onAddPhoto: () -> Unit, onAddEvent: () -> Unit) {
    if (!LocalCanChange.current) return
    var isOpen by remember { mutableStateOf(false) }
    val choose: (() -> Unit) -> Unit = { open ->
        isOpen = false
        open()
    }
    Box {
        AddButton(text = stringResource(R.string.timeline_add), onClick = { isOpen = true })
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            Choice(R.string.timeline_add_photo, R.drawable.ic_media_image) { choose(onAddPhoto) }
            Choice(R.string.timeline_add_event, R.drawable.ic_calendar_today) { choose(onAddEvent) }
        }
    }
}

@Composable
private fun Choice(@StringRes label: Int, @DrawableRes icon: Int, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        onClick = onClick,
        leadingIcon = { Icon(painterResource(icon), contentDescription = null) },
    )
}
