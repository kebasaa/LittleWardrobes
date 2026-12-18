package io.github.kebasaa.littlewardrobes.reference.milestones

import android.annotation.SuppressLint
import android.content.Context
import io.github.kebasaa.littlewardrobes.R

/**
 * The names and descriptions of the built-in milestones, in the language of [context]
 * (work_plan.md B6, GEN-05). They are in `res/values/strings_milestone_catalogue.xml` and are found
 * by the key used in assets/reference/milestones. `res/raw/keep.xml` keeps them in the release build.
 *
 * Pass the context of the screen, so the names follow a change of language.
 */
class MilestoneNames(private val context: Context) {
    // Not context.packageName: this is the package the resources are really in, debug suffix or not.
    private val resourcePackage = context.resources.getResourcePackageName(R.string.app_name)

    /** The name of a milestone, e.g. "Walking alone" for `gross.walk_alone`. */
    fun name(key: String): String = text("milestone_${key.inResourceName()}")

    /** What the child does. */
    fun description(key: String): String = text("milestone_desc_${key.inResourceName()}")

    /** The short name of a source, e.g. of `cdc_ltsae_2022`. */
    fun source(sourceId: String): String = text("milestone_source_$sourceId")

    /** The credit and the notice a source asks for. Has to be within reach wherever its values are shown. */
    fun sourceNote(sourceId: String): String = text("milestone_source_note_$sourceId")

    private fun String.inResourceName(): String = replace('.', '_')

    @SuppressLint("DiscouragedApi") // The keys are data, so the names cannot be R.string constants.
    private fun text(name: String): String {
        val id = context.resources.getIdentifier(name, "string", resourcePackage)
        require(id != 0) { "strings_milestone_catalogue.xml has no $name" }
        return context.getString(id)
    }
}
