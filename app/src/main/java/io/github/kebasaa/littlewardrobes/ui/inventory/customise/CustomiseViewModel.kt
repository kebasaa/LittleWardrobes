package io.github.kebasaa.littlewardrobes.ui.inventory.customise

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.repo.CatalogueRepository
import io.github.kebasaa.littlewardrobes.data.repo.InventoryPlace
import io.github.kebasaa.littlewardrobes.data.repo.InventoryRemoval
import io.github.kebasaa.littlewardrobes.data.repo.neutralMark
import io.github.kebasaa.littlewardrobes.domain.transfer.NeutralMark
import io.github.kebasaa.littlewardrobes.ui.inventory.launchChange

/** The item or category that is renamed, noted or removed. */
data class Subject(
    val level: Level,
    /** Of the child's row. */
    val id: String,
    val customName: String?,
    /** Null for the parents' own ones, which have no standard name. */
    val builtInKey: String?,
) {
    enum class Level { CATEGORY, ITEM }
}

internal val InventoryLineDetails.item: Subject
    get() = Subject(Subject.Level.ITEM, line.itemId, itemCustomName, itemBuiltInKey)

internal val InventoryLineDetails.category: Subject
    get() = Subject(Subject.Level.CATEGORY, categoryId, categoryCustomName, categoryBuiltInKey)

/** What the parents are asked. */
sealed interface CustomiseDialog {
    val subject: Subject

    data class Rename(override val subject: Subject) : CustomiseDialog

    /** @param lineId null for the note of a category. */
    data class Note(
        override val subject: Subject,
        val lineId: String?,
        val note: String?,
        /** A category of clothing has one note for all its sizes. */
        val isForAllSizes: Boolean,
    ) : CustomiseDialog

    /** How many of the pieces are neutral? [neutral] is 0 if they are not marked yet. */
    data class Neutral(
        override val subject: Subject,
        val lineId: String,
        val have: Int,
        val neutral: Int,
        /** Of the child, and so of the pieces that are not neutral. */
        val gender: Gender,
    ) : CustomiseDialog

    /** Only here or everywhere? Asked if [subject] is in other sizes or seasons too. */
    data class Remove(override val subject: Subject, val place: InventoryPlace) : CustomiseDialog
}

/** Something that was just removed. Not a data class: each removal is announced on its own. */
class Removed(val subject: Subject, val removal: InventoryRemoval)

/**
 * Lines that were just marked as neutral, or whose mark was just removed. No data class, as [Removed].
 *
 * @property before the marks they had, by the ID of the line.
 * @property gender of the child: whose clothes they are without the mark.
 */
class Marked(val before: Map<String, NeutralMark>, val isNeutral: Boolean, val gender: Gender)

/**
 * Renaming, notes, the neutral mark and removing with undo (INV-08, INV-10, INV-11, XFER-08). [CustomiseHost] shows the
 * dialogs and the undo message; the menus of the inventory call the `ask…` and `remove…` functions.
 */
class CustomiseViewModel(private val catalogue: CatalogueRepository) : ViewModel() {
    var dialog: CustomiseDialog? by mutableStateOf(null)
        private set

    /** What can still be undone; null after that or after a while. */
    var removed: Removed? by mutableStateOf(null)
        private set

    /** As [removed], for the neutral mark. */
    var marked: Marked? by mutableStateOf(null)
        private set

    fun askName(subject: Subject) {
        dialog = CustomiseDialog.Rename(subject)
    }

    fun askLineNote(line: InventoryLineDetails) {
        dialog = CustomiseDialog.Note(line.item, line.line.id, line.line.note, isForAllSizes = false)
    }

    /** @param line any line of the category. */
    fun askCategoryNote(line: InventoryLineDetails) {
        dialog = CustomiseDialog.Note(
            subject = line.category,
            lineId = null,
            note = line.categoryNote,
            isForAllSizes = line.line.sizeKey != null,
        )
    }

    fun closeDialog() {
        dialog = null
    }

    /** @param name null for the standard name. */
    fun rename(subject: Subject, name: String?) {
        closeDialog()
        launchChange {
            when (subject.level) {
                Subject.Level.ITEM -> catalogue.renameItem(subject.id, name)
                Subject.Level.CATEGORY -> catalogue.renameCategory(subject.id, name)
            }
        }
    }

    fun saveNote(about: CustomiseDialog.Note, note: String) {
        closeDialog()
        launchChange {
            if (about.lineId != null) {
                catalogue.setLineNote(about.lineId, note)
            } else {
                catalogue.setCategoryNote(about.subject.id, note)
            }
        }
    }

    /** @param gender of the child, here and below. */
    fun askNeutral(line: InventoryLineDetails, gender: Gender) {
        val have = line.line.haveCount
        val neutral = line.line.neutralMark.piecesOf(have)
        dialog = CustomiseDialog.Neutral(line.item, line.line.id, have, neutral, gender)
    }

    /** Marks the clothes of these lines as neutral, or removes the mark (XFER-08). */
    fun setNeutral(lineIds: List<String>, isNeutral: Boolean, gender: Gender) {
        launchChange { onMarked(catalogue.setNeutral(lineIds, isNeutral), isNeutral, gender) }
    }

    /** @param pieces how many of them are neutral; 0 removes the mark. */
    fun saveNeutral(about: CustomiseDialog.Neutral, pieces: Int) {
        closeDialog()
        launchChange { onMarked(catalogue.setNeutralPieces(about.lineId, pieces), pieces > 0, about.gender) }
    }

    private fun onMarked(before: Map<String, NeutralMark>, isNeutral: Boolean, gender: Gender) {
        if (before.isNotEmpty()) marked = Marked(before, isNeutral, gender)
    }

    fun undo(what: Marked) {
        forget(what)
        launchChange { catalogue.restoreMarks(what.before) }
    }

    fun forget(what: Marked) {
        if (marked === what) marked = null
    }

    /**
     * Removes [subject] from [place]. If it is in other sizes or seasons too, the parents are asked
     * whether to remove it there as well.
     */
    fun remove(subject: Subject, place: InventoryPlace) {
        launchChange {
            val isElsewhere = when (subject.level) {
                Subject.Level.ITEM -> catalogue.isItemElsewhere(subject.id, place)
                Subject.Level.CATEGORY -> catalogue.isCategoryElsewhere(subject.id, place)
            }
            when {
                isElsewhere -> {
                    dialog = CustomiseDialog.Remove(subject, place)
                }
                // The item itself stays in "Add items" with its name.
                subject.level == Subject.Level.ITEM -> removeNow(subject, place)
                else -> removeNow(subject, place = null)
            }
        }
    }

    /** Removes [subject] without asking, only from [place] or, without one, everywhere. */
    fun removeFrom(subject: Subject, place: InventoryPlace?) {
        closeDialog()
        launchChange { removeNow(subject, place) }
    }

    private suspend fun removeNow(subject: Subject, place: InventoryPlace?) {
        val removal = when (subject.level) {
            Subject.Level.ITEM -> catalogue.removeItem(subject.id, place)
            Subject.Level.CATEGORY -> catalogue.removeCategory(subject.id, place)
        }
        // The second of two quick taps finds nothing left to remove.
        if (!removal.isEmpty) removed = Removed(subject, removal)
    }

    fun undo(what: Removed) {
        forget(what)
        launchChange { catalogue.undo(what.removal) }
    }

    fun forget(what: Removed) {
        if (removed === what) removed = null
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                CustomiseViewModel((this[APPLICATION_KEY] as LittleWardrobesApp).container.catalogue)
            }
        }
    }
}
