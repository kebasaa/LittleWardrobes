package io.github.kebasaa.littlewardrobes.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.theme.look
import io.github.kebasaa.littlewardrobes.ui.theme.profileColors

/**
 * A size as a tag on the clothes rail.
 *
 * @property label on the tag, e.g. "80", "12–18 months" or "24".
 * @property mark the word below it: "now" or "next".
 * @property isEstimate the app worked out that this is the size now or next: the word is in italics (GEN-02).
 * @property description read out by TalkBack in place of all that.
 * @property isIncomplete something is still to get in this size: a dot.
 */
@Immutable
data class RailTag(
    val key: String,
    val label: String,
    val mark: String? = null,
    val isEstimate: Boolean = false,
    val description: String = label,
    val isIncomplete: Boolean = false,
)

/**
 * All sizes as tags that hang from a clothes rail, smallest first (work_plan.md B2 "Inventory screens"). The rail
 * scrolls to the side and starts with the selected size in view, with the next larger ones behind it (PRED-03).
 *
 * @param onPage on the page's own background, as in a form, and not on the colour of the child.
 * @param actions what a long press on a size offers. Without any, a long press does nothing.
 */
@Composable
internal fun SizeRail(
    tags: List<RailTag>,
    selectedKey: String,
    onSelect: (key: String) -> Unit,
    modifier: Modifier = Modifier,
    onPage: Boolean = false,
    actions: (key: String) -> List<MenuAction> = { emptyList() },
) {
    BoxWithConstraints(modifier) {
        val selectedIndex = tags.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0)
        // How many smaller sizes are in view at the start; ages in words take more room than numbers.
        val before = if (maxWidth < 360.dp || tags.any { it.label.isLong() }) 1 else 2
        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = (selectedIndex - before).coerceAtLeast(0),
        )
        // The size can also change by itself, e.g. when the parents have recorded a new one.
        LaunchedEffect(selectedIndex) {
            val visible = listState.layoutInfo.visibleItemsInfo
            if (visible.isNotEmpty() && visible.none { it.index == selectedIndex }) {
                listState.animateScrollToItem((selectedIndex - before).coerceAtLeast(0))
            }
        }
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .rail(MaterialTheme.look.rail, top = 6.dp, height = 7.dp)
                .selectableGroup(),
        ) {
            items(tags, key = { it.key }) { tag ->
                HangingTag(
                    tag = tag,
                    selected = tag.key == selectedKey,
                    onPage = onPage,
                    onClick = { onSelect(tag.key) },
                    actions = actions(tag.key),
                )
            }
        }
    }
}

/** The rail itself, behind the hooks, over the whole width. */
private fun Modifier.rail(color: Color, top: Dp, height: Dp): Modifier = drawBehind {
    drawRect(color, topLeft = Offset(0f, top.toPx()), size = Size(size.width, height.toPx()))
}

/** An age in words, e.g. "12–18 months", which gets smaller letters than a number. */
private fun String.isLong(): Boolean = length > 4

@Composable
private fun HangingTag(
    tag: RailTag,
    selected: Boolean,
    onPage: Boolean,
    onClick: () -> Unit,
    actions: List<MenuAction>,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val (container, content) = when {
        selected && onPage -> colors.primary to colors.onPrimary
        selected -> MaterialTheme.look.selectedTag to MaterialTheme.look.onSelectedTag
        onPage -> colors.surfaceContainerHighest to colors.onSurface
        else -> MaterialTheme.profileColors.tag to MaterialTheme.profileColors.content
    }
    Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.widthIn(min = 64.dp)) {
        Box(
            Modifier
                .padding(top = 20.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(container)
                .combinedClickable(
                    role = Role.RadioButton,
                    onLongClickLabel = stringResource(R.string.inventory_size_actions),
                    onLongClick = if (actions.isEmpty()) null else ({ menuOpen = true }),
                    onClick = onClick,
                )
                .semantics {
                    this.selected = selected
                    contentDescription = tag.description
                },
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .heightIn(min = if (selected) 78.dp else 64.dp)
                    .widthIn(min = if (selected) 64.dp else 56.dp)
                    // Below the hook, which reaches into the tag.
                    .padding(start = 8.dp, top = 14.dp, end = 8.dp, bottom = 6.dp),
            ) {
                TagText(tag, content, size = if (selected) 27 else 21)
            }
            if (tag.isIncomplete) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(6.dp)
                        .background(content, CircleShape),
                )
            }
            ActionsDropdown(actions, expanded = menuOpen, onDismiss = { menuOpen = false })
        }
        Hook(width = 12.dp, height = 32.dp)
    }
}

@Composable
private fun TagText(tag: RailTag, color: Color, size: Int) {
    val number = MaterialTheme.typography.titleLarge
    Text(
        text = tag.label,
        style = if (tag.label.isLong()) {
            MaterialTheme.typography.titleSmall
        } else {
            number.copy(fontSize = size.sp, lineHeight = (size + 3).sp)
        },
        color = color,
        textAlign = TextAlign.Center,
    )
    if (tag.mark != null) {
        Text(
            text = tag.mark,
            style = MaterialTheme.typography.labelMedium,
            fontStyle = if (tag.isEstimate) FontStyle.Italic else null,
            color = color,
        )
    }
}

@Composable
private fun Hook(width: Dp, height: Dp) {
    Box(
        Modifier
            .size(width, height)
            .border(2.dp, MaterialTheme.look.rail, RoundedCornerShape(width / 2)),
    )
}

/**
 * The size now and the next one on a short piece of rail, on the card of a child: only to look at. It is read out as
 * one with the card.
 *
 * @param colorNumber `Profile.colorNumber` of the child, whose card has this colour.
 */
@Composable
internal fun SmallSizeRail(tags: List<RailTag>, colorNumber: Int, modifier: Modifier = Modifier) {
    val look = MaterialTheme.look
    val profile = look.profile(colorNumber)
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .rail(look.rail, top = 3.dp, height = 5.dp)
            .padding(horizontal = 10.dp),
    ) {
        tags.forEachIndexed { index, tag ->
            Box(contentAlignment = Alignment.TopCenter) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .padding(top = 14.dp)
                        .background(if (index == 0) look.selectedTag else profile.tag, RoundedCornerShape(12.dp))
                        .heightIn(min = 60.dp)
                        .widthIn(min = 48.dp, max = 84.dp)
                        .padding(start = 6.dp, top = 12.dp, end = 6.dp, bottom = 4.dp)
                        // The words say which size it is, and that it is an estimate.
                        .clearAndSetSemantics { contentDescription = tag.description },
                ) {
                    TagText(tag, if (index == 0) look.onSelectedTag else profile.content, size = 20)
                }
                Hook(width = 10.dp, height = 26.dp)
            }
        }
    }
}

/** One size as a tag without a rail, e.g. beside "New size". Decorative: the words beside it say the same. */
@Composable
internal fun PlainSizeTag(label: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.profileColors
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .background(colors.tag, RoundedCornerShape(13.dp))
            .heightIn(min = 50.dp)
            .widthIn(min = 50.dp, max = 96.dp)
            .padding(6.dp),
    ) {
        Text(
            text = label,
            style = if (label.isLong()) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleLarge,
            color = colors.content,
            textAlign = TextAlign.Center,
        )
    }
}
