package io.github.kebasaa.littlewardrobes.ui.pregnancy

import android.content.res.Resources
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntry
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.AddButton
import io.github.kebasaa.littlewardrobes.ui.common.EstimateText
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.common.Removal
import io.github.kebasaa.littlewardrobes.ui.common.UndoRemoval
import io.github.kebasaa.littlewardrobes.ui.common.media.GalleryItem
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaGallery
import io.github.kebasaa.littlewardrobes.ui.common.media.asGalleryItem
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.pregnancy.entry.label
import io.github.kebasaa.littlewardrobes.ui.pregnancy.entry.valueLines

/**
 * The page of a pregnancy (work_plan.md B11), ongoing or not: who and when, all pictures, then the
 * entries. The app assesses nothing here (PREG-12), and is the same in every week: no milestones of
 * the pregnancy, no congratulations.
 *
 * @param onBack for the page of any pregnancy, which has a top bar with a back arrow. Null for the Timeline tab of
 *   the current one: the app's frame has the header with its name and the "+" to add entries.
 * @param onOpen shows the screen of a route.
 * @param cards below the header, while it is on the screen. Extension point: the wardrobe card
 *   and "The baby is born", filled in Navigation.kt.
 * @param end below everything else on the page, before the disclaimer. Extension point: the wardrobe of a
 *   closed record, filled in Navigation.kt.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PregnancyScreen(
    pregnancyId: String,
    removal: Removal,
    onOpen: (route: Any) -> Unit,
    onBack: (() -> Unit)?,
    cards: @Composable ColumnScope.(PregnancyProfile) -> Unit = {},
    end: @Composable (PregnancyProfile) -> Unit = {},
    viewModel: PregnancyViewModel =
        viewModel(key = "pregnancy:$pregnancyId", factory = PregnancyViewModel.factory(pregnancyId)),
) {
    val current by viewModel.state.collectAsStateWithLifecycle()
    // A phone with viewing only adds, edits and reopens nothing here.
    val canChange = LocalCanChange.current
    val edit: @Composable () -> Unit = {
        if (canChange) {
            IconButton(onClick = { onOpen(PregnancyFormRoute(pregnancyId)) }) {
                Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.pregnancy_edit))
            }
        }
    }
    Scaffold(
        topBar = {
            if (onBack != null) {
                TopAppBar(
                    title = { Text(stringResource(R.string.pregnancy_title)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.navigate_back))
                        }
                    },
                    actions = { edit() },
                )
            }
        },
    ) { padding ->
        val state = current ?: return@Scaffold
        UndoRemoval(
            removal = removal,
            message = stringResource(R.string.pregnancy_entry_removed),
            onUndo = viewModel::undoRemoval,
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding),
        ) {
            val addEntry = { onOpen(PregnancyEntryRoute(pregnancyId)) }
            PregnancyContent(
                state = state,
                isTab = onBack == null,
                edit = edit,
                onAddEntry = addEntry.takeIf { canChange },
                onOpenEntry = { entryId: String -> onOpen(PregnancyEntryRoute(pregnancyId, entryId)) }
                    .takeIf { canChange },
                onChoosePhoto = viewModel::choosePhoto,
                onReopen = (viewModel::reopen).takeIf { canChange },
                cards = cards,
                end = end,
            )
            // Not on a record that is closed: it is there to be looked at. The tab has the "+".
            if (onBack != null && state.entries.isNotEmpty() && state.profile.isOngoing) {
                AddButton(
                    text = stringResource(R.string.pregnancy_entry_add),
                    onClick = addEntry,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp),
                )
            }
        }
    }
}

private val PregnancyProfile.isOngoing: Boolean get() = pregnancy.status == PregnancyStatus.ONGOING

@Composable
private fun PregnancyContent(
    state: PregnancyPageState,
    isTab: Boolean,
    edit: @Composable () -> Unit,
    onAddEntry: (() -> Unit)?,
    onOpenEntry: ((entryId: String) -> Unit)?,
    onChoosePhoto: (babyNumber: Int, assetId: String?) -> Unit,
    onReopen: (() -> Unit)?,
    cards: @Composable ColumnScope.(PregnancyProfile) -> Unit,
    end: @Composable (PregnancyProfile) -> Unit,
) {
    val profile = state.profile
    val resources = LocalResources.current
    val pictures = remember(state.entries, resources) { picturesOf(state.entries, resources) }
    LazyColumn(
        // Room for the button, so that it never covers the last row.
        contentPadding = PaddingValues(bottom = if (isTab) 24.dp else 96.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "header") {
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth()) {
                    PregnancyHeader(profile, pictures, onChoosePhoto, onReopen, hasName = !isTab)
                    // The form for the due date and the names; a page with a top bar has it there.
                    if (isTab) Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { edit() }
                }
                cards(profile)
            }
        }
        if (pictures.isNotEmpty()) {
            item(key = "pictures") { AllPictures(pictures) }
        }
        if (state.entries.isEmpty()) {
            item(key = "empty") { NoEntries(profile.isOngoing, onAddEntry) }
        } else {
            item(key = "title") { PregnancySectionTitle(stringResource(R.string.pregnancy_entries)) }
            // The latest on top, like the other histories of the app.
            items(state.entries.asReversed(), key = { it.id }) { entry ->
                EntryRow(entry, profile, onOpen = onOpenEntry?.let { open -> { open(entry.id) } })
            }
            if (!profile.isOngoing && onAddEntry != null) {
                item(key = "add") {
                    OutlinedButton(
                        onClick = onAddEntry,
                        modifier = Modifier
                            .padding(16.dp)
                            .heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.pregnancy_entry_add))
                    }
                }
            }
        }
        item(key = "end") { end(profile) }
        item(key = "disclaimer") { PregnancyDisclaimer(Modifier.padding(16.dp)) }
    }
}

/**
 * The photo of each baby, the names, how far the pregnancy is and the due date.
 *
 * @param hasName false where the header of the app says it already.
 */
@Composable
private fun PregnancyHeader(
    profile: PregnancyProfile,
    pictures: List<GalleryItem>,
    onChoosePhoto: (babyNumber: Int, assetId: String?) -> Unit,
    onReopen: (() -> Unit)?,
    hasName: Boolean,
) {
    val pregnancy = profile.pregnancy
    val dueDate = pregnancy.dueDate
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        BabyPhotos(profile, pictures, onChoosePhoto)
        if (hasName) {
            Text(
                text = pregnancyLabel(profile),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .semantics { heading() },
            )
        }
        if (profile.isOngoing) {
            val age = gestationalAgeText(dueDate, rememberToday())
            if (age != null) EstimateText(age, style = MaterialTheme.typography.titleMedium)
        }
        val status = statusText(LocalResources.current, pregnancy)
        if (status != null) HeaderLine(status)
        // After closing, the app does not remind of it.
        if (dueDate != null && pregnancy.status != PregnancyStatus.CLOSED) {
            HeaderLine(stringResource(R.string.pregnancy_due, formatDate(dueDate)))
        }
        val note = pregnancy.note
        if (!note.isNullOrBlank()) {
            Text(
                text = note,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (pregnancy.status == PregnancyStatus.CLOSED && onReopen != null) {
            OutlinedButton(
                onClick = onReopen,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.pregnancy_reopen))
            }
        }
    }
}

@Composable
private fun HeaderLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

/** Every picture and video of the pregnancy from the first to the latest, never a report (PREG-04). */
private fun picturesOf(entries: List<PregnancyEntry>, resources: Resources): List<GalleryItem> =
    entries.flatMap { entry ->
        val date = formatDate(entry.details.date)
        entry.media.filter { it.role == MediaRole.PICTURE }.map { media ->
            val caption = media.caption
            val text = if (caption.isNullOrBlank()) {
                date
            } else {
                resources.getString(R.string.pregnancy_with_date, caption, date)
            }
            GalleryItem(media.asset, text, media.role, media.linkId)
        }
    }

@Composable
private fun AllPictures(pictures: List<GalleryItem>) {
    Column {
        PregnancySectionTitle(stringResource(R.string.pregnancy_pictures))
        MediaGallery(pictures, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp))
    }
}

/** @param onAddEntry null on a phone with viewing only: there is no button then. */
@Composable
private fun NoEntries(isOngoing: Boolean, onAddEntry: (() -> Unit)?) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.pregnancy_empty_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        if (isOngoing) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.pregnancy_empty_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (onAddEntry != null) {
            Spacer(Modifier.height(16.dp))
            if (isOngoing) {
                Button(onClick = onAddEntry, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.pregnancy_entry_add))
                }
            } else {
                OutlinedButton(onClick = onAddEntry, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.pregnancy_entry_add))
                }
            }
        }
    }
}

/**
 * Only what was filled in, as it was entered; the gestational age is the app's estimate.
 *
 * @param onOpen opens the form; null on a phone with viewing only, where the row shows everything already.
 */
@Composable
private fun EntryRow(entry: PregnancyEntry, profile: PregnancyProfile, onOpen: (() -> Unit)?) {
    val details = entry.details
    val colors = MaterialTheme.colorScheme
    val kind = stringResource(details.kind.label)
    val date = formatDate(details.date)
    val open = if (onOpen == null) {
        Modifier
    } else {
        Modifier.clickable(onClickLabel = stringResource(R.string.pregnancy_open), role = Role.Button, onClick = onOpen)
    }
    Column {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .then(open)
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(details.title ?: kind, style = MaterialTheme.typography.titleMedium)
            Text(
                text = if (details.title == null) {
                    date
                } else {
                    stringResource(R.string.pregnancy_with_date, kind, date)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            val age = gestationalAgeText(profile.pregnancy.dueDate, details.date)
            if (age != null) EstimateText(age)
            if (details.provider != null) {
                Text(
                    text = details.provider,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            if (details.notes != null) {
                Text(
                    text = details.notes,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            valueLines(LocalResources.current, details, profile).forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        Box(Modifier.padding(bottom = 8.dp)) {
            MediaGallery(
                items = entry.media.map { it.asGalleryItem() },
                thumbnailSize = 72.dp,
                contentPadding = PaddingValues(horizontal = 16.dp),
            )
        }
    }
}
