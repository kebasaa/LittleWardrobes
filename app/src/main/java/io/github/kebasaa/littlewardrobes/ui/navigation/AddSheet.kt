package io.github.kebasaa.littlewardrobes.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.repo.ChildProfile
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.data.repo.Profile
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.ui.children.profileLabel
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.AddPlace
import io.github.kebasaa.littlewardrobes.ui.common.AppSheet
import io.github.kebasaa.littlewardrobes.ui.common.EntrySymbol
import io.github.kebasaa.littlewardrobes.ui.common.PlainSizeTag
import io.github.kebasaa.littlewardrobes.ui.common.RoundIcon
import io.github.kebasaa.littlewardrobes.ui.common.SheetChoice
import io.github.kebasaa.littlewardrobes.ui.growth.MeasurementFormRoute
import io.github.kebasaa.littlewardrobes.ui.growth.SizeFormRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.AddItemsRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.components.ItemIllustration
import io.github.kebasaa.littlewardrobes.ui.inventory.components.sizeLabel
import io.github.kebasaa.littlewardrobes.ui.inventory.shoes.ShoeSizeFormRoute
import io.github.kebasaa.littlewardrobes.ui.milestones.OwnMilestoneRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyEntryRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.babyLabel
import io.github.kebasaa.littlewardrobes.ui.pregnancy.entry.label
import io.github.kebasaa.littlewardrobes.ui.timeline.ChildPhotoFormRoute
import io.github.kebasaa.littlewardrobes.ui.timeline.EventFormRoute
import kotlinx.coroutines.launch

/**
 * What the "+" can add for the child or pregnancy that is open (work_plan.md B2 "Main navigation"): the same from
 * every tab, with what fits the open one first and larger. Each choice opens the form that there is for it.
 *
 * @param place what the open page is about: the size that is open in the wardrobe, its shoes or essentials, or the
 *   area of the milestones. Only the first choice goes there.
 * @param onOpen shows the screen of a route.
 * @param onOpenMilestones shows the Milestones tab, where a tap on a milestone records it.
 */
@Composable
internal fun AddSheet(
    profile: Profile,
    tab: TopLevelDestination,
    place: AddPlace?,
    onOpen: (route: Any) -> Unit,
    onOpenMilestones: () -> Unit,
    onClose: () -> Unit,
) {
    // "New size" first asks: of clothes or of shoes?
    var choosingSize by rememberSaveable { mutableStateOf(false) }
    val title = if (choosingSize) {
        stringResource(R.string.add_size)
    } else {
        stringResource(R.string.add_title, profileLabel(profile))
    }
    AppSheet(title = title, onClose = onClose) { closeAnd ->
        val open: (Any) -> Unit = { route -> closeAnd { onOpen(route) } }
        when {
            choosingSize -> {
                SheetChoice(stringResource(R.string.growth_size_form_new)) { open(SizeFormRoute(profile.key.id)) }
                SheetChoice(stringResource(R.string.shoes_size_form_new)) { open(ShoeSizeFormRoute(profile.key.id)) }
            }
            profile is ChildProfile -> ChildChoices(
                profile = profile,
                tab = tab,
                place = place,
                onOpen = open,
                onOpenMilestones = { closeAnd(onOpenMilestones) },
                onChooseSize = { choosingSize = true },
            )
            profile is PregnancyProfile -> PregnancyChoices(profile, tab, place, onOpen = open)
        }
    }
}

@Composable
private fun ChildChoices(
    profile: ChildProfile,
    tab: TopLevelDestination,
    place: AddPlace?,
    onOpen: (route: Any) -> Unit,
    onOpenMilestones: () -> Unit,
    onChooseSize: () -> Unit,
) {
    val childId = profile.child.id
    val container = (LocalContext.current.applicationContext as LittleWardrobesApp).container
    val today = rememberToday()
    val status by remember(container, childId, today) { container.sizeStatus.status(childId, today) }
        .collectAsStateWithLifecycle(initialValue = null)
    val nextSize = (status?.next ?: status?.current)?.let { sizeLabel(it, profile.child.sizeSystem).primary }
    AddTiles(childAddChoices(tab)) { choice, isFirst, modifier ->
        when (choice) {
            ChildAddChoice.CLOTHES -> ClothesTile(
                place = place.takeIf { isFirst },
                childId = childId,
                detail = status?.current
                    ?.let { stringResource(R.string.add_clothes_size, sizeLabel(it, profile.child.sizeSystem).primary) }
                    .orEmpty(),
                isFirst = isFirst,
                onOpen = onOpen,
                modifier = modifier,
            )
            ChildAddChoice.PHOTO -> AddTile(
                title = stringResource(R.string.add_photo),
                detail = stringResource(R.string.add_photo_detail),
                isFirst = isFirst,
                onClick = { onOpen(ChildPhotoFormRoute(childId)) },
                modifier = modifier,
            ) { RoundIcon(EntrySymbol.PHOTO, size = 48.dp) }
            ChildAddChoice.MEASUREMENT -> AddTile(
                title = stringResource(R.string.add_measurement),
                detail = stringResource(R.string.add_measurement_detail),
                isFirst = isFirst,
                onClick = { onOpen(MeasurementFormRoute(childId)) },
                modifier = modifier,
            ) { RoundIcon(EntrySymbol.MEASUREMENT, size = 48.dp) }
            // On the Milestones tab the list is there already: the "+" adds one that is not in it.
            ChildAddChoice.MILESTONE -> AddTile(
                title = stringResource(if (isFirst) R.string.add_milestone_own else R.string.add_milestone),
                detail = stringResource(
                    if (isFirst) R.string.add_milestone_own_detail else R.string.add_milestone_detail,
                ),
                isFirst = isFirst,
                onClick = {
                    if (isFirst) onOpen(place?.route ?: OwnMilestoneRoute(childId)) else onOpenMilestones()
                },
                modifier = modifier,
            ) { RoundIcon(EntrySymbol.MILESTONE, size = 48.dp) }
            ChildAddChoice.SIZE -> AddTile(
                title = stringResource(R.string.add_size),
                detail = stringResource(R.string.add_size_detail),
                isFirst = isFirst,
                onClick = onChooseSize,
                modifier = modifier,
            ) {
                if (nextSize == null) RoundIcon(EntrySymbol.SIZE, size = 48.dp) else PlainSizeTag(nextSize)
            }
            ChildAddChoice.OTHER -> AddTile(
                title = stringResource(R.string.add_other),
                detail = stringResource(R.string.add_other_detail),
                isFirst = isFirst,
                onClick = { onOpen(EventFormRoute(childId)) },
                modifier = modifier,
            ) { RoundIcon(EntrySymbol.OTHER, size = 48.dp) }
        }
    }
}

@Composable
private fun PregnancyChoices(
    profile: PregnancyProfile,
    tab: TopLevelDestination,
    place: AddPlace?,
    onOpen: (route: Any) -> Unit,
) {
    val pregnancyId = profile.pregnancy.id
    val firstBaby = profile.babyNumbers.first()
    val babyName = babyLabel(LocalResources.current, profile, firstBaby)
    AddTiles(pregnancyAddChoices(tab)) { choice, isFirst, modifier ->
        if (choice == PregnancyAddChoice.CLOTHES) {
            // From another tab for the first baby; the wardrobe has one for each.
            ClothesTile(
                place = place.takeIf { isFirst },
                childId = FixedIds.expectedBaby(pregnancyId, firstBaby),
                detail = babyName,
                isFirst = isFirst,
                onOpen = onOpen,
                modifier = modifier,
            )
        } else {
            val kind = when (choice) {
                PregnancyAddChoice.ULTRASOUND -> PregnancyEntryKind.ULTRASOUND
                PregnancyAddChoice.CHECKUP -> PregnancyEntryKind.CHECKUP
                PregnancyAddChoice.TEST -> PregnancyEntryKind.TEST
                PregnancyAddChoice.OTHER, PregnancyAddChoice.CLOTHES -> PregnancyEntryKind.OTHER
            }
            AddTile(
                title = stringResource(kind.label),
                detail = stringResource(detailOf(kind)),
                isFirst = isFirst,
                onClick = { onOpen(PregnancyEntryRoute(pregnancyId, kind = kind.name)) },
                modifier = modifier,
            ) {
                RoundIcon(
                    symbol = when (kind) {
                        PregnancyEntryKind.ULTRASOUND -> EntrySymbol.PHOTO
                        PregnancyEntryKind.CHECKUP -> EntrySymbol.MEASUREMENT
                        PregnancyEntryKind.TEST -> EntrySymbol.PREGNANCY
                        PregnancyEntryKind.OTHER -> EntrySymbol.OTHER
                    },
                    size = 48.dp,
                )
            }
        }
    }
}

@StringRes
private fun detailOf(kind: PregnancyEntryKind): Int = when (kind) {
    PregnancyEntryKind.ULTRASOUND -> R.string.add_ultrasound_detail
    PregnancyEntryKind.CHECKUP -> R.string.add_checkup_detail
    PregnancyEntryKind.TEST -> R.string.add_test_detail
    PregnancyEntryKind.OTHER -> R.string.add_moment_detail
}

/**
 * Leads to the catalogue: for the size that is open in the wardrobe, its shoes or its essentials, and from the other
 * tabs for the size in use now. Another size, season or kind can be chosen there.
 */
@Composable
private fun ClothesTile(
    place: AddPlace?,
    childId: String,
    detail: String,
    isFirst: Boolean,
    onOpen: (route: Any) -> Unit,
    modifier: Modifier,
) {
    val container = (LocalContext.current.applicationContext as LittleWardrobesApp).container
    val today = rememberToday()
    val scope = rememberCoroutineScope()
    AddTile(
        title = stringResource(place?.clothes?.title ?: R.string.inventory_clothing),
        detail = place?.clothes?.detail ?: detail,
        isFirst = isFirst,
        onClick = {
            if (place != null) {
                onOpen(place.route)
            } else {
                scope.launch {
                    val size = container.sizeStatus.startingSize(childId, today)
                    onOpen(AddItemsRoute(childId, size.key, Season.YEAR_ROUND.name))
                }
            }
        },
        modifier = modifier,
    ) { ItemIllustration(place?.clothes?.illustration ?: "ill_t_shirt", size = 52.dp) }
}

/** The first choice over the whole width, the others in two columns, or in one with large text. */
@Composable
private fun <T> AddTiles(choices: List<T>, tile: @Composable (choice: T, isFirst: Boolean, Modifier) -> Unit) {
    val columns = if (LocalDensity.current.fontScale > LARGEST_FONT_IN_COLUMNS) 1 else 2
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tile(choices.first(), true, Modifier.fillMaxWidth())
        choices.drop(1).chunked(columns).forEach { inRow ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.height(IntrinsicSize.Min),
            ) {
                inRow.forEach { choice ->
                    tile(
                        choice,
                        false,
                        Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
                if (inRow.size < columns) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private const val LARGEST_FONT_IN_COLUMNS = 1.4f

/** @param symbol decorative: the title says the same. */
@Composable
private fun AddTile(
    title: String,
    detail: String,
    isFirst: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    symbol: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (isFirst) colors.primaryContainer else colors.surfaceContainer,
        contentColor = if (isFirst) colors.onPrimaryContainer else colors.onSurface,
        modifier = modifier,
    ) {
        if (isFirst) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .heightIn(min = 96.dp)
                    .padding(16.dp),
            ) {
                symbol()
                TileText(title, detail, isFirst = true)
            }
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(14.dp),
            ) {
                Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.heightIn(min = 52.dp)) { symbol() }
                TileText(title, detail, isFirst = false)
            }
        }
    }
}

@Composable
private fun TileText(title: String, detail: String, isFirst: Boolean) {
    val typography = MaterialTheme.typography
    Column {
        Text(title, style = if (isFirst) typography.titleLarge else typography.titleMedium)
        if (detail.isNotEmpty()) Text(detail, style = typography.bodyMedium)
    }
}
