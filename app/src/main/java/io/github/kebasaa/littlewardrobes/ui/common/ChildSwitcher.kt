package io.github.kebasaa.littlewardrobes.ui.common

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.Profile
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.ui.children.profileDetail
import io.github.kebasaa.littlewardrobes.ui.children.profileLabel
import io.github.kebasaa.littlewardrobes.ui.theme.profileColors
import kotlinx.coroutines.launch

/**
 * The current profile in the header: picture, name and age. A tap opens a sheet to switch to another one
 * (NAV-03). [profiles] are children and ongoing pregnancies (B11).
 *
 * @param onAddPregnancy null: the sheet does not offer it.
 */
@Composable
fun ChildSwitcher(
    profiles: List<Profile>,
    current: Profile?,
    onSelect: (ProfileKey) -> Unit,
    onAddChild: () -> Unit,
    onManageChildren: () -> Unit,
    onAddPregnancy: (() -> Unit)? = null,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val description = if (current == null) {
        stringResource(R.string.switch_child)
    } else {
        stringResource(R.string.child_switcher_description, profileLabel(current))
    }
    val detail = current?.let { profileDetail(it) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = { open = true })
            .semantics {
                contentDescription = description
                if (detail != null) stateDescription = detail
            }
            .padding(4.dp),
    ) {
        PictureOnColour(current?.picture, current?.gender, size = 52.dp)
        Spacer(Modifier.width(12.dp))
        // Read out with the button, not once more on its own.
        Column(Modifier.clearAndSetSemantics {}) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = current?.let { profileLabel(it) }.orEmpty(),
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(painterResource(R.drawable.ic_keyboard_arrow_down), contentDescription = null)
            }
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.profileColors.detail,
                )
            }
        }
    }
    if (open) {
        SwitcherSheet(
            profiles = profiles,
            current = current,
            onSelect = onSelect,
            onAddChild = onAddChild,
            onAddPregnancy = onAddPregnancy,
            onManageChildren = onManageChildren,
            onClose = { open = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwitcherSheet(
    profiles: List<Profile>,
    current: Profile?,
    onSelect: (ProfileKey) -> Unit,
    onAddChild: () -> Unit,
    onAddPregnancy: (() -> Unit)?,
    onManageChildren: () -> Unit,
    onClose: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun closeAnd(action: () -> Unit) {
        scope.launch {
            sheetState.hide()
            onClose()
            action()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.switch_child),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                    .semantics { heading() },
            )
            Column(Modifier.selectableGroup()) {
                profiles.forEach { profile ->
                    val selected = profile.key == current?.key
                    ProfileRow(
                        profile = profile,
                        modifier = Modifier
                            .background(
                                if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
                            )
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { closeAnd { onSelect(profile.key) } },
                            )
                            .padding(horizontal = 24.dp, vertical = 8.dp),
                    )
                }
            }
            // A phone with viewing only can only switch.
            if (LocalCanChange.current) {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                ActionRow(R.drawable.ic_add, R.string.children_add) { closeAnd(onAddChild) }
                if (onAddPregnancy != null) {
                    ActionRow(R.drawable.ic_add, R.string.pregnancy_add) { closeAnd(onAddPregnancy) }
                }
                ActionRow(R.drawable.ic_edit, R.string.children_manage) { closeAnd(onManageChildren) }
            }
        }
    }
}

/** A profile as a row: avatar, label, age. [trailing] is at the end of the row. */
@Composable
fun ProfileRow(
    profile: Profile,
    modifier: Modifier = Modifier,
    avatarSize: Dp = 48.dp,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
    ) {
        ChildAvatar(profile.picture, profile.gender, size = avatarSize)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(profileLabel(profile), style = MaterialTheme.typography.titleMedium)
            profileDetail(profile)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
        trailing()
    }
}

@Composable
private fun ActionRow(@DrawableRes icon: Int, @StringRes label: Int, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 8.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier
                .padding(horizontal = 12.dp)
                .size(24.dp),
        )
        Spacer(Modifier.width(16.dp))
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
    }
}
