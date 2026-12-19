package io.github.kebasaa.littlewardrobes.ui.children

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.data.repo.Profile
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.ui.common.ChildAvatar
import io.github.kebasaa.littlewardrobes.ui.navigation.OverflowDestination
import io.github.kebasaa.littlewardrobes.ui.navigation.OverflowMenu

/** The first start, without any child or ongoing pregnancy. */
@Composable
fun WelcomeScreen(
    onAddChild: () -> Unit,
    onAddPregnancy: () -> Unit,
    onImport: () -> Unit,
    onManageChildren: () -> Unit,
    onOverflowItem: (OverflowDestination) -> Unit,
    viewModel: ManageChildrenViewModel = viewModel(factory = ManageChildrenViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    StartScaffold(title = null, onOverflowItem = onOverflowItem) { modifier ->
        // Centred if there is room, scrolling if not (large fonts, landscape).
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 32.dp, vertical = 16.dp)
                    .widthIn(max = 480.dp),
            ) {
                Image(
                    painter = painterResource(R.mipmap.ic_launcher_foreground),
                    contentDescription = null,
                    modifier = Modifier.size(200.dp),
                )
                Text(
                    text = stringResource(R.string.children_welcome_title),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.children_welcome_text),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(32.dp))
                Button(onClick = onAddChild, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.children_add))
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onAddPregnancy, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.pregnancy_add))
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onImport, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.backup_import_welcome))
                }
                // Every child is archived: the way to bring one back.
                if (state?.archived.orEmpty().isNotEmpty()) {
                    TextButton(onClick = onManageChildren) { Text(stringResource(R.string.children_manage)) }
                }
            }
        }
    }
}

/** The start, also with a single profile (NAV-02): the children and ongoing pregnancies, and adding one. */
@Composable
fun ProfileSelectionScreen(
    profiles: List<Profile>,
    onSelect: (ProfileKey) -> Unit,
    onAddChild: () -> Unit,
    onAddPregnancy: () -> Unit,
    onManageChildren: () -> Unit,
    onOverflowItem: (OverflowDestination) -> Unit,
) {
    val title = stringResource(
        if (profiles.any { it is PregnancyProfile }) {
            R.string.pregnancy_select_title
        } else {
            R.string.children_select_title
        },
    )
    StartScaffold(title = title, onOverflowItem = onOverflowItem) { modifier ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 144.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
        ) {
            items(profiles, key = { it.key.id }) { profile ->
                Card(onClick = { onSelect(profile.key) }) {
                    TileContent(label = profileLabel(profile), detail = profileDetail(profile)) {
                        ChildAvatar(profile.picture, profile.gender, size = 96.dp)
                    }
                }
            }
            item { AddTile(stringResource(R.string.children_add), onAddChild) }
            item { AddTile(stringResource(R.string.pregnancy_add), onAddPregnancy) }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.padding(bottom = 16.dp), contentAlignment = Alignment.Center) {
                    TextButton(onClick = onManageChildren) { Text(stringResource(R.string.children_manage)) }
                }
            }
        }
    }
}

@Composable
private fun AddTile(label: String, onClick: () -> Unit) {
    OutlinedCard(onClick = onClick) {
        TileContent(label = label, detail = null) {
            Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp),
                )
            }
        }
    }
}

@Composable
private fun TileContent(label: String, detail: String?, picture: @Composable ColumnScope.() -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 184.dp)
            .padding(16.dp),
    ) {
        picture()
        Spacer(Modifier.height(12.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (detail != null) {
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** A start screen has no back arrow, but the overflow menu: a second phone begins with a sync. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartScaffold(
    title: String?,
    onOverflowItem: (OverflowDestination) -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { if (title != null) Text(title) },
                actions = { OverflowMenu(onOverflowItem) },
            )
        },
    ) { padding -> content(Modifier.padding(padding)) }
}
