package io.github.kebasaa.littlewardrobes.notifications

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.SizeReminder
import io.github.kebasaa.littlewardrobes.data.repo.untilNextReminderTime
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Looks once a day, in the morning, whether a child will soon need the next clothing size (PRED-05). Each
 * run plans the next one, as long as any reminder is on; without one, nothing is scheduled.
 */
class SizeReminderWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val reminders = (applicationContext as LittleWardrobesApp).container.sizeReminders
        // While Android shows nothing, nothing counts as reported either.
        if (applicationContext.canNotify(NotificationChannels.SIZE_REMINDERS)) {
            reminders.takeDue(LocalDate.now()).forEach { SizeReminderNotification.show(applicationContext, it) }
        }
        if (reminders.active.first().isNotEmpty()) {
            // After this run, which counts as still there: KEEP would do nothing, REPLACE would stop it.
            WorkManager.getInstance(applicationContext)
                .enqueueUniqueWork(NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, nextRun())
        }
        return Result.success()
    }

    companion object {
        private const val NAME = "size_reminders"

        private fun nextRun(): OneTimeWorkRequest = OneTimeWorkRequestBuilder<SizeReminderWorker>()
            .setInitialDelay(untilNextReminderTime(ZonedDateTime.now()).toMillis(), TimeUnit.MILLISECONDS)
            .build()

        /**
         * Called once, when the app's process starts. As long as it runs, the next look is planned or taken
         * away whenever a reminder is turned on or off, see [followSizeReminders]. A run that is planned
         * already stays.
         *
         * Does nothing in tests, see `MediaCleanupWorker.schedule`.
         */
        fun start(context: Context) {
            if (!WorkManager.isInitialized()) return
            val app = context.applicationContext as LittleWardrobesApp
            CoroutineScope(Dispatchers.IO).launch {
                val workManager = WorkManager.getInstance(app)
                followSizeReminders(app, app.container.sizeReminders.active) { isAnyOn ->
                    if (isAnyOn) {
                        workManager.enqueueUniqueWork(NAME, ExistingWorkPolicy.KEEP, nextRun())
                    } else {
                        workManager.cancelUniqueWork(NAME)
                    }
                }
            }
        }
    }
}

/**
 * Takes away the notifications of children that are not to be reminded of any more, whether their reminder was
 * turned off, they were archived or their birth was undone, and tells [plan] whether any reminder is on.
 *
 * @param active as in `SizeReminderRepository`.
 */
internal suspend fun followSizeReminders(
    context: Context,
    active: Flow<Set<String>>,
    plan: (isAnyOn: Boolean) -> Unit,
) {
    active.collect { childIds ->
        SizeReminderNotification.cancelExcept(context, childIds)
        plan(childIds.isNotEmpty())
    }
}

/** What a tapped size reminder asks for: the wardrobe of a child, on a size. */
data class SizeRequest(val childId: String, val sizeKey: String)

/**
 * "Next clothing size". Says nothing about the child, and not which size it is: it can be read on a locked
 * phone.
 */
object SizeReminderNotification {
    private const val ACTION = "io.github.kebasaa.littlewardrobes.SHOW_SIZE"
    private const val CHILD_ID = "childId"
    private const val SIZE_KEY = "sizeKey"

    /** Not the one of [PhotoReminderNotification]. The tag, the ID of the child, tells several children apart. */
    private const val ID = 2

    /** Takes the place of an earlier one about the same child. */
    fun show(context: Context, reminder: SizeReminder) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val request = SizeRequest(reminder.childId, reminder.sizeKey)
        val notification = Notification.Builder(context, NotificationChannels.SIZE_REMINDERS)
            .setSmallIcon(R.drawable.ic_nav_wardrobe)
            .setContentTitle(context.getString(R.string.size_reminders_notification_title))
            .setContentText(text(context, reminder.missing))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    reminder.childId.hashCode(),
                    intent(context, request),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build()
        manager.notify(reminder.childId, ID, notification)
    }

    private fun text(context: Context, missing: Int): String = if (missing == 0) {
        context.getString(R.string.size_reminders_notification_text)
    } else {
        context.resources.getQuantityString(R.plurals.size_reminders_notification_missing, missing, missing)
    }

    /** Takes away the reminders about all other children. */
    fun cancelExcept(context: Context, childIds: Set<String>) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.activeNotifications
            .filter { it.id == ID && it.tag !in childIds }
            .forEach { manager.cancel(it.tag, ID) }
    }

    /** Opens the app with the wardrobe of the child, see [requestOf]. */
    fun intent(context: Context, request: SizeRequest): Intent = Intent(context, MainActivity::class.java)
        .setAction(ACTION)
        .putExtra(CHILD_ID, request.childId)
        .putExtra(SIZE_KEY, request.sizeKey)
        // To the app as it is, if it is open, instead of a second one on top of it.
        .addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
        )

    /** What [intent] asks for; null if the app was opened in another way. */
    fun requestOf(intent: Intent?): SizeRequest? {
        if (intent?.action != ACTION) return null
        val childId = intent.getStringExtra(CHILD_ID) ?: return null
        val sizeKey = intent.getStringExtra(SIZE_KEY) ?: return null
        return SizeRequest(childId, sizeKey)
    }
}
