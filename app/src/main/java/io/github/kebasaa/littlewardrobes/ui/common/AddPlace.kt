package io.github.kebasaa.littlewardrobes.ui.common

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * What the page that is shown is about, for the "+" in the bottom bar (`ui/navigation/AddSheet.kt`): the wardrobe
 * says which size, or the shoes or essentials, and the milestones which area, so that adding goes there.
 *
 * @property route the form.
 * @property clothes for the wardrobe: how the choice looks. Else it looks as on every other page.
 */
@Immutable
data class AddPlace(val route: Any, val clothes: ClothesLook? = null) {
    /**
     * @property title what is added: "Clothes", "Shoes" or "Essentials".
     * @property detail e.g. "Size 80, or another".
     * @property illustration the drawing beside it.
     */
    @Immutable
    data class ClothesLook(@param:StringRes val title: Int, val detail: String, val illustration: String)
}

/** Where the page that is shown leaves its [AddPlace] for the "+". */
class AddPlaceHolder {
    var place: AddPlace? by mutableStateOf(null)
}

/** Set by the app's shell. On screens without the "+" nobody reads it. */
val LocalAddPlace = staticCompositionLocalOf { AddPlaceHolder() }

/** The "+" adds to [place] while the page that calls this is shown. */
@Composable
fun AddsTo(place: AddPlace?) {
    val holder = LocalAddPlace.current
    DisposableEffect(holder, place) {
        holder.place = place
        onDispose {
            // The next page may have said already what it is about.
            if (holder.place === place) holder.place = null
        }
    }
}
