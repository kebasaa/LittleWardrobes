package io.github.kebasaa.littlewardrobes.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.ui.children.ChildPhoto

/**
 * The round picture of a child or a pregnancy, used everywhere one is shown (CHD-08). [picture] is
 * `Profile.picture`: the photo the parents chose, else the newest picture. Without one, or while
 * its file is not on this phone yet, a neutral symbol is shown.
 *
 * It has no content description, because the name is always next to it or on the button around it.
 */
@Composable
fun ChildAvatar(
    picture: MediaAssetEntity?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_child_placeholder),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(size * 0.6f),
        )
        if (picture != null) ChildPhoto(picture, Modifier.matchParentSize())
    }
}
