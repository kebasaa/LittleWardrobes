package io.github.kebasaa.littlewardrobes.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.theme.look

/** What something is, as a coloured circle with an icon: the same on the timeline and in the choices of the "+". */
internal enum class EntrySymbol(@param:DrawableRes val icon: Int) {
    PHOTO(R.drawable.ic_media_image),
    MEASUREMENT(R.drawable.ic_nav_growth),
    MILESTONE(R.drawable.ic_nav_milestones),
    SIZE(R.drawable.ic_nav_wardrobe),
    OTHER(R.drawable.ic_calendar_today),
    PREGNANCY(R.drawable.ic_note),
}

/** Decorative: the words beside it say the same. */
@Composable
internal fun RoundIcon(symbol: EntrySymbol, modifier: Modifier = Modifier, size: Dp = 36.dp) {
    val colors = MaterialTheme.colorScheme
    val look = MaterialTheme.look
    val (container, content) = when (symbol) {
        EntrySymbol.PHOTO -> look.profile(BLUE).let { it.container to it.content }
        EntrySymbol.MEASUREMENT -> look.done to look.onDone
        EntrySymbol.MILESTONE -> look.profile(MUSTARD).let { it.container to it.content }
        EntrySymbol.SIZE, EntrySymbol.OTHER, EntrySymbol.PREGNANCY -> colors.outlineVariant to colors.onSurface
    }
    RoundIcon(symbol.icon, container, content, modifier, size)
}

@Composable
internal fun RoundIcon(
    @DrawableRes icon: Int,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .background(container, CircleShape),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = content, modifier = Modifier.size(size * 0.55f))
    }
}

private const val MUSTARD = 0
private const val BLUE = 1
