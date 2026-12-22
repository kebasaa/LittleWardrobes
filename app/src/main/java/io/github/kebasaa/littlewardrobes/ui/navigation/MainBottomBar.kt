package io.github.kebasaa.littlewardrobes.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.theme.profileColors

/** The labels of the bottom bar grow with the size of the text up to here; there is no more room for them. */
private const val LARGEST_LABEL_SCALE = 1.2f

/**
 * The four main sections with the "+" in the middle (work_plan.md B2 "Main navigation"). The open one is in the
 * colour of the child.
 *
 * @param addDescription of the "+", for TalkBack: for whom it adds something.
 * @param onAdd null on a phone with viewing only: there is no "+" then.
 */
@Composable
internal fun MainBottomBar(
    selected: TopLevelDestination,
    onSelect: (TopLevelDestination) -> Unit,
    addDescription: String,
    onAdd: (() -> Unit)?,
) {
    val middle = TopLevelDestination.entries.size / 2
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(NavigationBarDefaults.windowInsets)
                .heightIn(min = 78.dp)
                .padding(horizontal = 4.dp)
                .selectableGroup(),
        ) {
            TopLevelDestination.entries.forEachIndexed { index, destination ->
                if (index == middle && onAdd != null) PlusButton(addDescription, onAdd)
                BottomBarItem(destination, selected = destination == selected, onClick = { onSelect(destination) })
            }
        }
    }
}

@Composable
private fun RowScope.BottomBarItem(destination: TopLevelDestination, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val profile = MaterialTheme.profileColors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        modifier = Modifier
            .weight(1f)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .heightIn(min = 70.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = 56.dp, height = 30.dp)
                .background(if (selected) profile.container else Color.Transparent, CircleShape),
        ) {
            // The label names the item for TalkBack, so the icon needs no description.
            Icon(
                painter = painterResource(destination.iconRes),
                contentDescription = null,
                tint = if (selected) profile.content else colors.onSurfaceVariant,
            )
        }
        val density = LocalDensity.current
        val smaller = Density(density.density, density.fontScale.coerceAtMost(LARGEST_LABEL_SCALE))
        CompositionLocalProvider(LocalDensity provides smaller) {
            Text(
                text = stringResource(destination.labelRes),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) colors.onSurface else colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PlusButton(description: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = colors.primary,
        contentColor = colors.onPrimary,
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .size(58.dp)
            .semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(30.dp))
        }
    }
}
