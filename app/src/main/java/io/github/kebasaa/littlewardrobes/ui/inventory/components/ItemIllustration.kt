package io.github.kebasaa.littlewardrobes.ui.inventory.components

import android.annotation.SuppressLint
import android.content.res.Resources
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R

/**
 * The drawing of an item or a category (work_plan.md B10), in its own colours. It stands next to
 * the name, so TalkBack does not read it out.
 *
 * @param name of the drawable, e.g. `InventoryItem.illustrationKey`.
 */
@Composable
fun ItemIllustration(name: String, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val resources = LocalResources.current
    val id = remember(name, resources) { illustrationId(resources, name) }
    Image(painter = painterResource(id), contentDescription = null, modifier = modifier.size(size))
}

/** The neutral drawing if there is none of this name, e.g. for an item from a newer version. */
@DrawableRes
@SuppressLint("DiscouragedApi") // The names are data; res/raw/keep.xml keeps the drawables.
internal fun illustrationId(resources: Resources, name: String): Int {
    // The package the resources are really in, without the debug build's suffix.
    val resourcePackage = resources.getResourcePackageName(R.string.app_name)
    val id = resources.getIdentifier(name, "drawable", resourcePackage)
    return if (id == 0) R.drawable.ill_custom else id
}
