package io.github.kebasaa.littlewardrobes.ui.inventory.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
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
    number: @Composable () -> Unit,
) {
    if (!LocalCanChange.current) {
        Box(modifier.heightIn(min = 48.dp).widthIn(min = 44.dp), contentAlignment = Alignment.Center) { number() }
        return
    }
    val colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        // An IconButton takes 48 dp, although its circle is smaller.
        IconButton(onClick = { onChange(-1) }, enabled = count > range.first, colors = colors) {
            Icon(painterResource(R.drawable.ic_remove), contentDescription = lessDescription)
        }
        // Wide enough for "10/12", so that the buttons do not move under the finger.
        Box(Modifier.widthIn(min = 44.dp), contentAlignment = Alignment.Center) { number() }
        IconButton(onClick = { onChange(1) }, enabled = count < range.last, colors = colors) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = moreDescription)
        }
    }
}
