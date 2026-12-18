package io.github.kebasaa.littlewardrobes.ui.transfer

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.TransferMode
import io.github.kebasaa.littlewardrobes.data.repo.ChildProfile
import io.github.kebasaa.littlewardrobes.ui.children.childLabel
import io.github.kebasaa.littlewardrobes.ui.children.profileDetail
import io.github.kebasaa.littlewardrobes.ui.common.ChildAvatar

/** What copying or moving means, in the words of XFER-04. Its argument is the other child. */
@get:StringRes
internal val TransferMode.textRes: Int
    get() = when (this) {
        TransferMode.COPY -> R.string.transfer_copy_text
        TransferMode.MOVE -> R.string.transfer_move_text
    }

/**
 * The second step: the other child, then copy or move (XFER-04). The two are alike, with neither chosen
 * beforehand, and a tap on one only leads on to the preview. They appear once it is clear to whom, since
 * their texts name the child.
 */
@Composable
internal fun ChooseStep(
    state: TransferState,
    onReceiver: (childId: String) -> Unit,
    onMode: (TransferMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        Text(
            text = pluralStringResource(R.plurals.transfer_selected, state.selected.size, state.selected.size),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Text(
            text = stringResource(R.string.transfer_to),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .semantics { heading() },
        )
        Receivers(state.receivers, state.receiver, onReceiver)
        if (state.receiver != null) {
            val label = childLabel(state.receiver)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
                ModeCard(
                    title = R.string.transfer_copy,
                    text = stringResource(TransferMode.COPY.textRes, label),
                    icon = R.drawable.ic_content_copy,
                    onClick = { onMode(TransferMode.COPY) },
                )
                ModeCard(
                    title = R.string.transfer_move,
                    text = stringResource(TransferMode.MOVE.textRes, label),
                    icon = R.drawable.ic_arrow_forward,
                    onClick = { onMode(TransferMode.MOVE) },
                )
            }
        }
    }
}

/** With only one, there is nothing to choose. */
@Composable
private fun Receivers(receivers: List<ChildProfile>, chosen: ChildProfile?, onChoose: (childId: String) -> Unit) {
    if (receivers.size == 1) {
        ReceiverRow(receivers.single())
        return
    }
    Column(Modifier.selectableGroup()) {
        receivers.forEach { receiver ->
            val isSelected = receiver.child.id == chosen?.child?.id
            ReceiverRow(
                receiver = receiver,
                modifier = Modifier.selectable(
                    selected = isSelected,
                    role = Role.RadioButton,
                    onClick = { onChoose(receiver.child.id) },
                ),
            ) {
                // The row handles the tap; the button only shows the state.
                RadioButton(selected = isSelected, onClick = null)
            }
        }
    }
}

/** A child or an expected baby, which has no age yet. */
@Composable
private fun ReceiverRow(
    receiver: ChildProfile,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    val detail = if (receiver.child.birthDate == null) {
        stringResource(R.string.transfer_expected)
    } else {
        profileDetail(receiver)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        ChildAvatar(receiver.picture, receiver.gender, size = 48.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(childLabel(receiver), style = MaterialTheme.typography.bodyLarge)
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing()
    }
}

@Composable
private fun ModeCard(@StringRes title: Int, text: String, @DrawableRes icon: Int, onClick: () -> Unit) {
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { role = Role.Button },
    ) {
        Row(Modifier.padding(16.dp)) {
            Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
