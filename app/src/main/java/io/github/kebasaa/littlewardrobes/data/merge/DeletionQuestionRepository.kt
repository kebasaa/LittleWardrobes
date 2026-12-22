package io.github.kebasaa.littlewardrobes.data.merge

import androidx.room.withTransaction
import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.ChangeLogEntity
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.db.SyncConflictEntity
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.repo.ErasureRepository
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

/**
 * "Anna was deleted on the other phone. Delete Anna here too?"
 *
 * @property deletedBy the ID of the phone on which it was deleted.
 */
data class DeletionQuestion(val profile: ProfileKey, val deletedBy: String)

/**
 * The children and pregnancies that were deleted for good on another phone (CHD-10, work_plan.md B8 "Merge").
 * Nothing is deleted here before the user agrees: [MergeRepository] only notes the deletion in `SyncConflict`
 * ([SyncConflictEntity.ERASED]), so the question is still there after a restart.
 *
 * Whatever the answer is, the profile never goes back to the phone that deleted it, because that one refuses it.
 *
 * A phone with viewing only is not asked: it follows ([followAll]). It shows what the household has.
 */
class DeletionQuestionRepository(
    private val database: AppDatabase,
    private val erasure: ErasureRepository,
) {
    private val conflicts = database.syncConflictDao()

    /** The open questions, one for each profile. */
    val open: Flow<List<DeletionQuestion>> = combine(
        conflicts.observeErasures(),
        database.childDao().observeErasedElsewhere(),
        database.pregnancyDao().observeErasedElsewhere(),
    ) { marks, children, pregnancies -> openQuestions(marks, children, pregnancies) }.distinctUntilChanged()

    /** Yes: deletes the profile here too, with everything in it. Does nothing if the question is no longer open. */
    suspend fun delete(profile: ProfileKey) {
        database.withTransaction {
            val marks = openMarks(profile)
            if (marks.isEmpty()) return@withTransaction
            when (profile.kind) {
                ProfileKind.CHILD -> erasure.eraseChild(profile.id)
                ProfileKind.PREGNANCY -> erasure.erasePregnancy(profile.id)
            }
            // It is still the deletion of the other phone. So a third one, where the user has answered "no" to
            // it, does not ask again when it hears of it from here.
            for (mark in marks.sortedBy { it.otherHlc }) {
                if (exists(mark)) continue
                database.changeLogDao().insert(
                    ChangeLogEntity(
                        tableName = mark.tableName,
                        rowId = mark.rowId,
                        originDevice = mark.otherDevice,
                        hlc = mark.otherHlc,
                    ),
                )
            }
        }
    }

    /**
     * On a phone with viewing only, after a sync: deletes what the phones with full access deleted (SYNC-15). Only
     * those are noted, never a deletion by another viewer ([MergeRepository.apply]). What was kept with [keep], while
     * this phone had full access itself, stays.
     *
     * One deletion can bring up the next: that of a pregnancy counts once its only born child is gone.
     */
    suspend fun followAll() {
        var before = emptyList<DeletionQuestion>()
        var questions = open.first()
        while (questions.isNotEmpty() && questions != before) {
            questions.forEach { delete(it.profile) }
            before = questions
            questions = open.first()
        }
    }

    /** No: keeps the profile on this phone. The same deletion is not asked about again. */
    suspend fun keep(profile: ProfileKey) {
        // Whole milliseconds, as they are stored.
        val now = Instant.ofEpochMilli(System.currentTimeMillis())
        database.withTransaction {
            openMarks(profile).forEach { conflicts.resolve(it.id, now) }
        }
    }

    /**
     * Those that the question about [profile] stands for. For a child also its pregnancy and the babies that are
     * not born, which cannot be asked about by themselves; for a pregnancy all its babies.
     */
    private suspend fun openMarks(profile: ProfileKey): List<SyncConflictEntity> {
        val erasures = database.erasureDao()
        val keys = when (profile.kind) {
            ProfileKind.CHILD -> {
                val pregnancyId = database.childDao().findById(profile.id)?.pregnancyId
                val unborn = pregnancyId?.let { erasures.childrenOf(it) }.orEmpty().filter { it.birthDate == null }
                listOf(Tables.CHILD to profile.id) +
                    listOfNotNull(pregnancyId?.let { Tables.PREGNANCY to it }) + unborn.map { Tables.CHILD to it.id }
            }
            ProfileKind.PREGNANCY ->
                listOf(Tables.PREGNANCY to profile.id) + erasures.childrenOf(profile.id).map { Tables.CHILD to it.id }
        }
        return conflicts.findErasures().filter { it.resolvedAt == null && (it.tableName to it.rowId) in keys }
    }

    private suspend fun exists(mark: SyncConflictEntity): Boolean = when (mark.tableName) {
        Tables.CHILD -> database.childDao().findById(mark.rowId) != null
        else -> database.pregnancyDao().findById(mark.rowId) != null
    }
}

/**
 * One question for each profile, as this phone shows them: a child that is born, or a pregnancy with its babies.
 * Deleting an only child also deletes its pregnancy, and the other way round, which is not asked twice.
 *
 * @param children those that another phone deleted. The same for [pregnancies].
 */
internal fun openQuestions(
    marks: List<SyncConflictEntity>,
    children: List<ChildEntity>,
    pregnancies: List<PregnancyEntity>,
): List<DeletionQuestion> {
    fun question(kind: ProfileKind, table: String, id: String): DeletionQuestion? = marks
        .filter { it.tableName == table && it.rowId == id && it.resolvedAt == null }
        .maxByOrNull { it.otherHlc }
        ?.let { DeletionQuestion(ProfileKey(kind, id), it.otherDevice) }

    val pregnancyIds = pregnancies.map { it.id }
    return children.filter { it.birthDate != null || it.pregnancyId !in pregnancyIds }
        .mapNotNull { question(ProfileKind.CHILD, Tables.CHILD, it.id) } +
        pregnancies.filter { it.status != PregnancyStatus.BORN }
            .mapNotNull { question(ProfileKind.PREGNANCY, Tables.PREGNANCY, it.id) }
}
