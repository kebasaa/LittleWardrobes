package io.github.kebasaa.littlewardrobes.ui.inventory.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.reference.CatalogueNames
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSize
import io.github.kebasaa.littlewardrobes.reference.sizes.InventorySize
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlot

@Composable
fun rememberCatalogueNames(): CatalogueNames {
    val context = LocalContext.current
    return remember(context) { CatalogueNames(context) }
}

/** The name the parents gave the item, else the one from the catalogue (INV-08). */
@Composable
fun itemName(line: InventoryLineDetails): String =
    shownName(line.itemCustomName, line.itemBuiltInKey, CatalogueNames::item)

/** As [itemName], for the category of [line]. */
@Composable
fun categoryName(line: InventoryLineDetails): String =
    shownName(line.categoryCustomName, line.categoryBuiltInKey, CatalogueNames::category)

/**
 * The other parent's phone may have a newer version of the app and send an item whose key this
 * version does not know yet. That must not stop the wardrobe from opening.
 */
@Composable
private fun shownName(
    customName: String?,
    builtInKey: String?,
    nameOf: (CatalogueNames, String) -> String,
): String {
    val names = rememberCatalogueNames()
    val unknown = stringResource(R.string.inventory_unknown_name)
    return remember(customName, builtInKey, names, unknown) {
        when {
            !customName.isNullOrBlank() -> customName
            builtInKey == null -> unknown
            else -> {
                try {
                    nameOf(names, builtInKey)
                } catch (_: IllegalArgumentException) {
                    unknown
                }
            }
        }
    }
}

/** A size in both systems (SIZE-03): [primary] in the one the parents chose for the child. */
data class SizeLabel(val primary: String, val secondary: String)

@Composable
fun sizeLabel(slot: SizeSlot, system: SizeSystem): SizeLabel {
    val names = rememberCatalogueNames()
    return remember(slot, system, names) {
        val eu = slot.euSize.toString()
        val age = names.ageLabel(slot.key)
        when (system) {
            SizeSystem.EU -> SizeLabel(eu, age)
            SizeSystem.AGE -> SizeLabel(age, eu)
        }
    }
}

/** A shoe size: [SizeLabel.primary] "EU 24", [SizeLabel.secondary] "UK 7 · US 7.5C". */
@Composable
fun shoeSizeLabel(size: ShoeSize): SizeLabel = SizeLabel(
    primary = stringResource(R.string.shoes_size_eu, size.euSize),
    secondary = stringResource(R.string.shoes_size_other, size.uk, size.us),
)

/** A clothing size as [sizeLabel], or a shoe size as [shoeSizeLabel]. */
@Composable
fun inventorySizeLabel(size: InventorySize, system: SizeSystem): SizeLabel = when (size) {
    is ShoeSize -> shoeSizeLabel(size)
    is SizeSlot -> sizeLabel(size, system)
    else -> SizeLabel(size.key, "")
}

/** "Size 68 · 3–6 months", or "Shoe size EU 24 · UK 7 · US 7.5C". */
@Composable
fun sizeHeading(size: InventorySize, system: SizeSystem): String {
    val label = inventorySizeLabel(size, system)
    val heading = if (size is ShoeSize) R.string.shoes_size_heading else R.string.inventory_size_heading
    return stringResource(heading, label.primary, label.secondary)
}

@get:StringRes
val Season.labelRes: Int
    get() = when (this) {
        Season.YEAR_ROUND -> R.string.inventory_season_year_round
        Season.SUMMER -> R.string.inventory_season_summer
        Season.WINTER -> R.string.inventory_season_winter
        Season.SPRING -> R.string.inventory_season_spring
        Season.AUTUMN -> R.string.inventory_season_autumn
    }
