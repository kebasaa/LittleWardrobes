package io.github.kebasaa.littlewardrobes.reference

import android.annotation.SuppressLint
import android.content.Context
import io.github.kebasaa.littlewardrobes.R

/**
 * The names of the built-in categories, items and sizes, in the language of [context]
 * (work_plan.md B7, B10, GEN-05). They are in `res/values/strings_catalogue.xml` and are found by
 * the key used in assets/reference. `res/raw/keep.xml` keeps them in the release build.
 *
 * Pass the context of the screen, so the names follow a change of language. A name the parents
 * chose themselves is in the database and comes before these.
 */
class CatalogueNames(private val context: Context) {
    // Not context.packageName: this is the package the resources are really in, debug suffix or not.
    private val resourcePackage = context.resources.getResourcePackageName(R.string.app_name)

    /** The name of a category, e.g. `clothing.one_pieces`. */
    fun category(key: String): String = text("catalogue_category_${key.inResourceName()}")

    /** The name of an item, e.g. `clothing.sleepsuit_footed`. */
    fun item(key: String): String = text("catalogue_${key.inResourceName()}")

    /** Other names of an item, for the search. Empty if it has none. */
    fun alsoKnownAs(itemKey: String): List<String> =
        textOrNull("catalogue_aka_${itemKey.inResourceName()}").orEmpty()
            .split(';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    /** The age-based size of a size slot, e.g. "3–6 months" for `eu68`. */
    fun ageLabel(sizeKey: String): String = text("catalogue_size_$sizeKey")

    private fun String.inResourceName(): String = replace('.', '_')

    private fun text(name: String): String =
        requireNotNull(textOrNull(name)) { "strings_catalogue.xml has no $name" }

    @SuppressLint("DiscouragedApi") // The keys are data, so the names cannot be R.string constants.
    private fun textOrNull(name: String): String? {
        val id = context.resources.getIdentifier(name, "string", resourcePackage)
        return if (id == 0) null else context.getString(id)
    }
}
