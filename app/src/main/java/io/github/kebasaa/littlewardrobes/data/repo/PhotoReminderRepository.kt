package io.github.kebasaa.littlewardrobes.data.repo

import androidx.room.withTransaction
import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.PhotoReminderEntity
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The photo reminder of a child on this phone.
 *
 * @param interval the one chosen last, also while the reminder is off.
 * @param nextDue null while it is off.
 */
data class PhotoReminderState(val interval: PhotoInterval, val nextDue: LocalDate?) {
    val isOn: Boolean get() = nextDue != null
}

/**
 * The photo reminders (TL-07). Each phone decides for itself, so they are not synced; the photos that
 * count for them are, whichever parent added them.
 *
 * This only knows the days. `PhotoReminderWorker` asks for the due ones and shows the notifications.
 */
class PhotoReminderRepository(private val database: AppDatabase) {
    private val reminders get() = database.photoReminderDao()

    /** Off and monthly until the parents choose something else. */
    fun reminder(childId: String, today: LocalDate): Flow<PhotoReminderState> = combine(
        reminders.observeByChild(childId),
        database.childDao().observeById(childId),
        database.timelineEventDao().observeLastPhotoDay(childId, today),
    ) { reminder, child, lastPhotoDay ->
        val interval = reminder?.let { PhotoInterval.ofDays(it.intervalDays) } ?: PhotoInterval.MONTH
        val birthDate = child?.birthDate
        PhotoReminderState(
            interval = interval,
            nextDue = if (reminder == null || !reminder.enabled || birthDate == null) {
                null
            } else {
                interval.dueDate(reminder.nextDue, birthDate, lastPhotoDay)
            },
        )
    }.distinctUntilChanged()

    /** Turns the reminder on, or changes its interval. Does nothing for a child that is not born yet. */
    suspend fun turnOn(childId: String, interval: PhotoInterval, today: LocalDate) = database.withTransaction {
        val birthDate = database.childDao().findById(childId)?.birthDate
        if (birthDate != null) {
            val lastPhotoDay = database.timelineEventDao().findLastPhotoDay(childId, today)
            reminders.save(
                PhotoReminderEntity(
                    childId = childId,
                    intervalDays = interval.days,
                    nextDue = interval.firstDue(birthDate, lastPhotoDay, today),
                    enabled = true,
                ),
            )
        }
    }

    suspend fun turnOff(childId: String) = database.withTransaction {
        val reminder = reminders.findByChild(childId)
        if (reminder != null) reminders.save(reminder.copy(enabled = false))
    }

    /** Whether there is anything to wait for. Not for archived children. */
    suspend fun isAnyOn(today: LocalDate): Boolean = reminders.findActive(today).isNotEmpty()

    /**
     * The IDs of the children whose reminder is due on [today]. Each is returned once: the next reminder is
     * then an interval later, also if no photo is added.
     */
    suspend fun takeDue(today: LocalDate): List<String> = database.withTransaction {
        reminders.findActive(today).mapNotNull { active ->
            val reminder = active.reminder
            val interval = PhotoInterval.ofDays(reminder.intervalDays)
            if (interval.dueDate(reminder.nextDue, active.birthDate, active.lastPhotoDay).isAfter(today)) {
                null
            } else {
                reminders.save(reminder.copy(nextDue = interval.dueAfter(today, active.birthDate)))
                reminder.childId
            }
        }
    }
}
