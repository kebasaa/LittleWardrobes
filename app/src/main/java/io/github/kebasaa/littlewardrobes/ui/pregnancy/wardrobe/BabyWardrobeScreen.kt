package io.github.kebasaa.littlewardrobes.ui.pregnancy.wardrobe

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.children.childLabel
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.inventory.InventoryLinks
import io.github.kebasaa.littlewardrobes.ui.inventory.InventoryScreen

/**
 * The inventory of an expected baby (PREG-13): the same screen as after the birth, for the same
 * profile. Only the bar above it belongs to the pregnancy, since the Wardrobe tab shows a child.
 *
 * @param links of the inventory. All of them lead on with this baby's ID.
 * @param onOptions shows [BabyOptionsScreen].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BabyWardrobeScreen(
    childId: String,
    links: InventoryLinks,
    onOptions: () -> Unit,
    onBack: () -> Unit,
    viewModel: ExpectedBabyViewModel = viewModel(factory = ExpectedBabyViewModel.factory(childId)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val shown = state as? ExpectedBabyState.Shown
    LeaveIfHidden(state, onBack)
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (shown != null) {
                        Text(
                            text = stringResource(
                                R.string.pregnancy_wardrobe_of,
                                childLabel(LocalResources.current, shown.baby, shown.number, rememberToday()),
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.navigate_back))
                    }
                },
                actions = {
                    // Gender, sizes and seasons of the baby, which a phone with viewing only does not change.
                    if (LocalCanChange.current) {
                        IconButton(onClick = onOptions) {
                            Icon(
                                painter = painterResource(R.drawable.ic_edit),
                                contentDescription = stringResource(R.string.pregnancy_wardrobe_options),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (shown != null) {
            InventoryScreen(
                childId = childId,
                links = links,
                modifier = Modifier
                    .padding(padding)
                    .consumeWindowInsets(padding),
                hasAddButton = true,
            )
        }
    }
}

/** Back to the page of the pregnancy, once, if there is no wardrobe to show any more. */
@Composable
internal fun LeaveIfHidden(state: ExpectedBabyState?, onBack: () -> Unit) {
    val isHidden = state == ExpectedBabyState.Hidden
    LaunchedEffect(isHidden) {
        if (isHidden) onBack()
    }
}
