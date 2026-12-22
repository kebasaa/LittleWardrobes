package io.github.kebasaa.littlewardrobes.ui.children

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.Profile
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.ui.common.AppSheet
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.common.SheetChoice
import io.github.kebasaa.littlewardrobes.ui.navigation.OverflowDestination
import io.github.kebasaa.littlewardrobes.ui.navigation.OverflowMenu
import io.github.kebasaa.littlewardrobes.ui.sync.status.SyncIndicator

/** The first start, without any child or ongoing pregnancy. */
@Composable
fun WelcomeScreen(
    onAddChild: () -> Unit,
    onAddPregnancy: () -> Unit,
    onImport: () -> Unit,
    onJoinHousehold: () -> Unit,
    onManageChildren: () -> Unit,
    onOverflowItem: (OverflowDestination) -> Unit,
    viewModel: ManageChildrenViewModel = viewModel(factory = ManageChildrenViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    StartScaffold(title = {}, onOverflowItem = onOverflowItem) { modifier ->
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
                // A phone with viewing only waits for the sync.
                val canChange = LocalCanChange.current
                if (canChange) {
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
                }
                // A phone that joins a household gets its children with the first sync.
                TextButton(onClick = onJoinHousehold, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.sync_join_button))
                }
                // Every child is archived: the way to bring one back.
                if (canChange && state?.archived.orEmpty().isNotEmpty()) {
                    TextButton(onClick = onManageChildren) { Text(stringResource(R.string.children_manage)) }
                }
            }
        }
    }
}

/**
 * The start, also with a single profile (NAV-01, NAV-02): a card for each child and ongoing pregnancy, one below the
 * other, and then the button to add one. That asks which of the two: a second question once a year is better than
 * two buttons on every start.
 */
@Composable
fun ProfileSelectionScreen(
    profiles: List<Profile>,
    onSelect: (ProfileKey) -> Unit,
    onAddChild: () -> Unit,
    onAddPregnancy: () -> Unit,
    onJoinHousehold: () -> Unit,
    onManageChildren: () -> Unit,
    onOverflowItem: (OverflowDestination) -> Unit,
    viewModel: StartViewModel = viewModel(factory = StartViewModel.Factory),
) {
    val today = rememberToday()
    LaunchedEffect(viewModel, today) { viewModel.onShown(today) }
    val loaded by viewModel.summaries.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    val canChange = LocalCanChange.current
    StartScaffold(title = { AppTitle() }, onOverflowItem = onOverflowItem) { modifier ->
        val summaries = loaded ?: return@StartScaffold
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize(),
            ) {
                items(profiles, key = { it.key.id }) { profile ->
                    ProfileCard(profile, summaries[profile.key.id], onClick = { onSelect(profile.key) })
                }
                if (canChange) {
                    item(key = "add") { AddProfileButton(onClick = { adding = true }) }
                }
                item(key = "more") {
                    // With large text one below the other.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        // Scanning the code of another phone of the household: its children come with the sync.
                        TextButton(onClick = onJoinHousehold, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.sync_join_button))
                        }
                        if (canChange) {
                            TextButton(onClick = onManageChildren, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(stringResource(R.string.children_manage))
                            }
                        }
                    }
                }
            }
        }
    }
    if (adding && canChange) {
        AppSheet(title = stringResource(R.string.start_add), onClose = { adding = false }) { closeAnd ->
            SheetChoice(stringResource(R.string.children_add), onClick = { closeAnd(onAddChild) })
            SheetChoice(stringResource(R.string.pregnancy_add), onClick = { closeAnd(onAddPregnancy) })
        }
    }
}

/** The name of the app as in its logo, the first word in blue and the rest in green. */
@Composable
private fun AppTitle() {
    val name = stringResource(R.string.app_name)
    val colors = MaterialTheme.colorScheme
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = colors.primary)) { append(name.substringBefore(' ')) }
            withStyle(SpanStyle(color = colors.secondary)) { append(name.removePrefix(name.substringBefore(' '))) }
        },
        style = MaterialTheme.typography.headlineMedium,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun AddProfileButton(onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxWidth()
            .drawWithContent {
                drawContent()
                val width = 2.dp.toPx()
                drawRoundRect(
                    color = color,
                    topLeft = Offset(width / 2, width / 2),
                    size = Size(size.width - width, size.height - width),
                    cornerRadius = CornerRadius(28.dp.toPx()),
                    style = Stroke(
                        width = width,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())),
                    ),
                )
            },
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = 76.dp)
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.start_add), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** A start screen has no back arrow, but the overflow menu: a second phone begins with a sync. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartScaffold(
    title: @Composable () -> Unit,
    onOverflowItem: (OverflowDestination) -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = title,
                actions = {
                    SyncIndicator(onClick = { onOverflowItem(OverflowDestination.HOUSEHOLD) })
                    OverflowMenu(onOverflowItem)
                },
            )
        },
    ) { padding -> content(Modifier.padding(padding)) }
}
