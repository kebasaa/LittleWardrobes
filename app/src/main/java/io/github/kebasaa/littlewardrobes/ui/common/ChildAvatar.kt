package io.github.kebasaa.littlewardrobes.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.ui.children.ChildPhoto
import io.github.kebasaa.littlewardrobes.ui.theme.look

/**
 * The round picture of a child or a pregnancy, used everywhere one is shown (CHD-08). [picture] is
 * the photo the parents chose. Without one, or while its file is not on this phone yet, a baby icon is
 * shown, with another background for a girl, a boy, and if the [gender] is neutral or not known (null).
 *
 * It has no content description, because the name is always next to it or on the button around it.
 */
@Composable
fun ChildAvatar(
    picture: MediaAssetEntity?,
    gender: Gender?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    val colors = MaterialTheme.colorScheme.avatarColors(gender)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.background),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_child_placeholder),
            contentDescription = null,
            tint = colors.icon,
            modifier = Modifier.size(size * 0.6f),
        )
        if (picture != null) ChildPhoto(picture, Modifier.matchParentSize())
    }
}

/** [ChildAvatar] on the colour of a child, with a light ring around it: the icon can have the same colour. */
@Composable
internal fun PictureOnColour(picture: MediaAssetEntity?, gender: Gender?, modifier: Modifier = Modifier, size: Dp) {
    ChildAvatar(
        picture = picture,
        gender = gender,
        size = size,
        modifier = modifier.border(3.dp, MaterialTheme.look.picture, CircleShape),
    )
}

internal data class AvatarColors(val background: Color, val icon: Color)

/** From the theme, so that they fit light, dark and dynamic colours: mustard, blue and sage in the app's own. */
internal fun ColorScheme.avatarColors(gender: Gender?): AvatarColors = when (gender) {
    Gender.GIRL -> AvatarColors(tertiaryContainer, onTertiaryContainer)
    Gender.BOY -> AvatarColors(primaryContainer, onPrimaryContainer)
    Gender.NEUTRAL, null -> AvatarColors(secondaryContainer, onSecondaryContainer)
}
