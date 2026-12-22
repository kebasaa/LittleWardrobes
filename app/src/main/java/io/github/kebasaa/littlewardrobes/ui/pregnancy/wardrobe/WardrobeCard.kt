package io.github.kebasaa.littlewardrobes.ui.pregnancy.wardrobe

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.children.childLabel
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.inventory.StillNeededRoute

/**
 * The wardrobes of the expected babies on the page of the pregnancy (PREG-13), one row for each baby.
 * It is one quiet row until the parents start one. Nothing is shown for a pregnancy that is closed. After a birth, the
 * wardrobe of a baby that is still to come stays here, if one was started. A phone with viewing only shows only the
 * wardrobes that have been started.
 *
 * @param onOpen shows the screen of a route.
 */
@Composable
internal fun WardrobeCard(
    pregnancyId: String,
    onOpen: (route: Any) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: WardrobeCardViewModel =
        viewModel(key = "wardrobes:$pregnancyId", factory = WardrobeCardViewModel.factory(pregnancyId)),
) {
    val all by viewModel.wardrobes.collectAsStateWithLifecycle()
    val canChange = LocalCanChange.current
    val wardrobes = if (canChange) all else all.filter { it.isStarted }
    if (wardrobes.isEmpty()) return
    val resources = LocalResources.current
    val today = rememberToday()
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column {
            wardrobes.forEachIndexed { position, wardrobe ->
                if (position > 0) HorizontalDivider()
                // The header of the page says it already if there is only one, but not after the birth of another one.
                val name = if (wardrobes.size > 1 || wardrobe.isLeftOut) {
                    childLabel(resources, wardrobe.baby, wardrobe.babyNumber, today)
                } else {
                    null
                }
                WardrobeRow(
                    wardrobe = wardrobe,
                    name = name,
                    onOpen = { onOpen(BabyWardrobeRoute(wardrobe.baby.id)) },
                    onStillNeeded = { onOpen(StillNeededRoute(wardrobe.baby.id)) },
                )
            }
        }
    }
}

/** @param name what the baby is called, if there are several. */
@Composable
private fun WardrobeRow(
    wardrobe: BabyWardrobe,
    name: String?,
    onOpen: () -> Unit,
    onStillNeeded: () -> Unit,
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onOpen)
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_nav_wardrobe),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(16.dp))
            Text(
                text = when {
                    name == null && wardrobe.isStarted -> stringResource(R.string.pregnancy_wardrobe)
                    name == null -> stringResource(R.string.pregnancy_wardrobe_prepare)
                    wardrobe.isStarted -> stringResource(R.string.pregnancy_wardrobe_of, name)
                    else -> stringResource(R.string.pregnancy_wardrobe_prepare_for, name)
                },
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
        }
        if (wardrobe.neededCount > 0) {
            val needed =
                pluralStringResource(R.plurals.pregnancy_wardrobe_needed, wardrobe.neededCount, wardrobe.neededCount)
            val description =
                if (name == null) needed else stringResource(R.string.pregnancy_wardrobe_needed_of, name, needed)
            TextButton(
                onClick = onStillNeeded,
                modifier = Modifier
                    // With the padding of the button, its text is below the title.
                    .padding(start = 44.dp, end = 4.dp, bottom = 4.dp)
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = description },
            ) {
                Text(needed)
            }
        }
    }
}
