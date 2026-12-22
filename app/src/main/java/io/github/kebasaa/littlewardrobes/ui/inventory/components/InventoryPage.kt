package io.github.kebasaa.littlewardrobes.ui.inventory.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.repo.missingCount
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.ui.common.ActionMenu
import io.github.kebasaa.littlewardrobes.ui.common.MenuAction
import io.github.kebasaa.littlewardrobes.ui.common.TextTabs
import io.github.kebasaa.littlewardrobes.ui.theme.look

/** The order of the tabs. */
internal val SHOWN_KINDS = listOf(InventoryKind.CLOTHING, InventoryKind.SHOES, InventoryKind.ESSENTIAL)

@get:StringRes
internal val InventoryKind.labelRes: Int
    get() = when (this) {
        InventoryKind.CLOTHING -> R.string.inventory_clothing
        InventoryKind.ESSENTIAL -> R.string.inventory_essentials
        InventoryKind.SHOES -> R.string.shoes_kind
    }

/**
 * What the pages with clothes, shoes and essentials have in common.
 *
 * @property neededCount how many pieces the "still needed" view lists, for all sizes and kinds.
 * @property hasAddButton there is no bottom bar with a "+" below: a button over the list adds items.
 */
@Stable
internal class InventoryFrame(
    val kind: InventoryKind,
    val onKindChange: (InventoryKind) -> Unit,
    val neededCount: Int,
    val onStillNeeded: () -> Unit,
    val hasAddButton: Boolean,
)

/**
 * The page with the clothes, the shoes or the essentials (work_plan.md B2 "Inventory screens"): [top] with the sizes,
 * the tabs, which stay in view, and then every season with its categories and lines, one thin row under the other.
 *
 * "… to get" beside the tabs leaves only what is missing here. From there a row leads to everything that is still
 * needed; without that filter it is at the end of the list.
 *
 * @param openedFor the size that is shown: with another one all lines are back.
 * @param place where the lines of a season are, for the sheet of an item.
 * @param neededDetail below the row that leads to everything that is still needed.
 * @param onAddItems opens the catalogue; null where nothing can be added.
 * @param empty in place of the lines while there are none.
 */
@Composable
internal fun InventoryPage(
    frame: InventoryFrame,
    sections: List<SeasonLines>,
    openedFor: String,
    handler: InventoryLineHandler,
    place: @Composable (Season?) -> String?,
    onAddItems: (() -> Unit)?,
    modifier: Modifier = Modifier,
    neededDetail: String? = null,
    seasonActions: (Season) -> List<MenuAction> = { emptyList() },
    categoryActions: (inCategory: List<InventoryLineDetails>) -> List<MenuAction> = { emptyList() },
    empty: @Composable () -> Unit,
    top: LazyListScope.() -> Unit,
) {
    // Those that were incomplete when the parents asked for them: one that is completed now stays in the list until
    // they leave it, or the next of several quick taps would count for the line below.
    var toGet by rememberSaveable(openedFor) { mutableStateOf<List<String>?>(null) }
    val lines = remember(sections) { sections.flatMap { it.lines } }
    val missingCount = sections.sumOf { it.missingCount }
    val shown = remember(sections, toGet) { toGet?.let { ids -> sections.only(ids) } ?: sections }
    val hasAddButton = frame.hasAddButton && onAddItems != null && lines.isNotEmpty()

    WithItemSheet(lines, handler, place = { place(it.line.season) }) { onOpen ->
        Box(modifier.fillMaxSize()) {
            LazyColumn(
                // Room for the button, so that it never covers a stepper at the end of the list.
                contentPadding = PaddingValues(bottom = if (hasAddButton) 96.dp else 24.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                top()
                stickyHeader(key = "kinds", contentType = "kinds") { _ ->
                    Tabs(frame.kind, frame.onKindChange) {
                        when {
                            lines.isEmpty() -> Unit
                            toGet != null -> ShowAllButton(onClick = { toGet = null })
                            missingCount > 0 -> ToGetButton(missingCount) {
                                toGet = lines.filter { it.line.missingCount > 0 }.map { it.line.id }
                            }
                            else -> AllThere()
                        }
                    }
                }
                if (toGet != null) stillNeededRow(frame, neededDetail)
                shown.forEach { section ->
                    val season = section.season
                    if (season != null) {
                        item(key = "season-$season", contentType = "season") {
                            SeasonHeading(season, section.missingCount, seasonActions(season))
                        }
                    }
                    inventoryCategories(
                        lines = section.lines,
                        handler = handler,
                        onOpen = onOpen,
                        keyPrefix = season?.name.orEmpty(),
                        // Always with all lines of the category, also if only some are shown.
                        categoryActions = { inCategory ->
                            val id = inCategory.first().categoryId
                            categoryActions(lines.filter { it.categoryId == id && it.line.season == season })
                        },
                    )
                }
                if (lines.isEmpty()) item(key = "empty") { empty() }
                if (toGet == null) stillNeededRow(frame, neededDetail)
            }
            if (hasAddButton && onAddItems != null) {
                AddItemsButton(
                    onClick = onAddItems,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp),
                )
            }
        }
    }
}

/** Only the lines with one of [ids], and those that have become incomplete since. */
private fun List<SeasonLines>.only(ids: List<String>): List<SeasonLines> = mapNotNull { section ->
    val left = section.lines.filter { it.line.missingCount > 0 || it.line.id in ids }
    if (left.isEmpty()) null else section.copy(lines = left)
}

/** The way to everything that is still needed (INV-06), if there is anything. */
private fun LazyListScope.stillNeededRow(frame: InventoryFrame, detail: String?) {
    if (frame.neededCount == 0) return
    item(key = "still-needed") { StillNeededRow(frame.neededCount, detail, frame.onStillNeeded) }
}

@Composable
private fun StillNeededRow(count: Int, detail: String?, onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.primary
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = pluralStringResource(R.plurals.inventory_needed_button, count, count),
                style = MaterialTheme.typography.titleSmall,
                color = color,
            )
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = color)
    }
}

@Composable
private fun Tabs(kind: InventoryKind, onKindChange: (InventoryKind) -> Unit, end: @Composable () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            // The lines scroll away below it.
            .background(MaterialTheme.colorScheme.background)
            .padding(top = 2.dp, end = 12.dp),
    ) {
        TextTabs(
            options = SHOWN_KINDS,
            selected = kind,
            onSelect = onKindChange,
            modifier = Modifier.weight(1f),
        ) { stringResource(it.labelRes) }
        end()
    }
}

@Composable
private fun ToGetButton(count: Int, onClick: () -> Unit) {
    val mustard = MaterialTheme.look.profile(0)
    Pill(toGetText(count), mustard.container, mustard.content, onClick)
}

@Composable
private fun ShowAllButton(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Pill(stringResource(R.string.inventory_show_all), colors.primary, colors.onPrimary, onClick)
}

@Composable
private fun AllThere() {
    Pill(stringResource(R.string.inventory_all_there), MaterialTheme.look.done, MaterialTheme.look.onDone, null)
}

@Composable
private fun Pill(text: String, color: Color, contentColor: Color, onClick: (() -> Unit)?) {
    val content: @Composable () -> Unit = {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .heightIn(min = 34.dp)
                .padding(horizontal = 14.dp),
        ) {
            Text(text = text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
    if (onClick == null) {
        Surface(shape = CircleShape, color = color, contentColor = contentColor, content = content)
    } else {
        // It reacts to a tap on 48 dp, as every surface with a click does.
        Surface(onClick = onClick, shape = CircleShape, color = color, contentColor = contentColor, content = content)
    }
}

/** "For winter", with what is still to get in it and its menu (SEA-01). */
@Composable
private fun SeasonHeading(season: Season, missingCount: Int, actions: List<MenuAction>) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(start = 16.dp, top = 12.dp, end = if (actions.isEmpty()) 16.dp else 4.dp),
    ) {
        Text(
            text = stringResource(season.headingRes),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        Text(
            text = if (missingCount > 0) toGetText(missingCount) else stringResource(R.string.inventory_all_there),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )
        ActionMenu(actions, stringResource(R.string.inventory_season_actions, stringResource(season.labelRes)))
    }
}

@Composable
private fun toGetText(count: Int): String = pluralStringResource(R.plurals.inventory_to_get, count, count)

/** Above the lines of a season, e.g. "For winter". */
@get:StringRes
internal val Season.headingRes: Int
    get() = when (this) {
        Season.YEAR_ROUND -> R.string.inventory_for_year_round
        Season.SUMMER -> R.string.inventory_for_summer
        Season.WINTER -> R.string.inventory_for_winter
        Season.SPRING -> R.string.inventory_for_spring
        Season.AUTUMN -> R.string.inventory_for_autumn
    }

/**
 * Below the sizes: which one is shown, in both systems (SIZE-03), and [detail] about it, e.g. when the next one is
 * needed.
 *
 * @param onOpen a tap shows more about it; null if there is no more.
 * @param openLabel what TalkBack says about that tap.
 */
@Composable
internal fun SizeNote(
    heading: String,
    onOpen: (() -> Unit)? = null,
    openLabel: String? = null,
    detail: @Composable () -> Unit = {},
) {
    val open = if (onOpen == null) Modifier else Modifier.clickable(onClickLabel = openLabel, onClick = onOpen)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(open)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = heading, style = MaterialTheme.typography.bodyMedium)
            detail()
        }
        if (onOpen != null) {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
