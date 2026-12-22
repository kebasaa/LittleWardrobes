package io.github.kebasaa.littlewardrobes.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.ui.theme.profileColors

/**
 * The header of the four tabs of a child or a pregnancy, in its colour (work_plan.md B2 "Main navigation"): who it
 * is ([switcher], which leads to the others) and the buttons at the end. The colour goes up behind the status bar.
 *
 * On the wardrobe the rail with the sizes follows below in the same colour ([ProfileColorBlock]).
 */
@Composable
internal fun ProfileHeader(switcher: @Composable () -> Unit, actions: @Composable RowScope.() -> Unit) {
    val insets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
    ProfileColorBlock {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .windowInsetsPadding(insets)
                .padding(start = 12.dp, top = 8.dp, end = 4.dp, bottom = 8.dp),
        ) {
            Box(Modifier.weight(1f)) { switcher() }
            actions()
        }
    }
}

/** Something in the colour of the child or pregnancy whose screen this is, over the whole width. */
@Composable
internal fun ProfileColorBlock(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val colors = MaterialTheme.profileColors
    Surface(
        color = colors.container,
        contentColor = colors.content,
        modifier = modifier.fillMaxWidth(),
        content = content,
    )
}
