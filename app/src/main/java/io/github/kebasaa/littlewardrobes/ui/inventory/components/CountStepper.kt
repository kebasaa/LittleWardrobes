package io.github.kebasaa.littlewardrobes.ui.inventory.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange

/**
 * Minus, a number, plus (INV-07). [onChange] gets -1 or 1 for each tap: add it to the stored
 * number, not to [count], which may be a moment behind.
 *
 * @param lessDescription and [moreDescription] are read out by TalkBack. They name the item and
 *   the number, since there are many steppers on the screen.
 * @param range the numbers that can be reached.
 * @param circle the size of the round buttons. They react to a tap on 48 dp, whatever their size.
 * @param buttonColor behind the signs.
 * @param number shows [count]. A phone with viewing only shows only that, without the buttons.
 */
@Composable
fun CountStepper(
    count: Int,
    onChange: (Int) -> Unit,
    lessDescription: String,
    moreDescription: String,
    modifier: Modifier = Modifier,
    range: IntRange = 0..Int.MAX_VALUE,
    circle: Dp = 34.dp,
    buttonColor: Color = MaterialTheme.colorScheme.outlineVariant,
    number: @Composable () -> Unit,
) {
    if (!LocalCanChange.current) {
        Box(modifier.heightIn(min = 48.dp).widthIn(min = 50.dp), contentAlignment = Alignment.Center) { number() }
        return
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        RoundButton(R.drawable.ic_remove, lessDescription, count > range.first, circle, buttonColor) { onChange(-1) }
        Box(Modifier.widthIn(min = 50.dp), contentAlignment = Alignment.Center) { number() }
        RoundButton(R.drawable.ic_add, moreDescription, count < range.last, circle, buttonColor) { onChange(1) }
    }
}

@Composable
private fun RoundButton(
    @DrawableRes icon: Int,
    description: String,
    enabled: Boolean,
    circle: Dp,
    color: Color,
    onClick: () -> Unit,
) {
    // An IconButton takes 48 dp, although its circle is smaller.
    IconButton(onClick = onClick, enabled = enabled) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .alpha(if (enabled) 1f else 0.4f)
                .size(circle)
                .background(color, CircleShape),
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = description,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
