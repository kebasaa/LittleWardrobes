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
import io.github.kebasaa.littlewardrobes.data.repo.untilNextReminderTime
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Looks once a day, in the morning, whether a photo reminder is due (TL-07). Each run plans the next
 * one, as long as any reminder is on; without one, nothing is scheduled.
 */
class PhotoReminderWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val reminders = (applicationContext as LittleWardrobesApp).container.photoReminders
        val today = LocalDate.now()
        // While Android shows nothing, no reminder is used up.
        if (applicationContext.canNotify(NotificationChannels.PHOTO_REMINDERS)) {
            reminders.takeDue(today).forEach { PhotoReminderNotification.show(applicationContext, it) }
        }
        if (reminders.isAnyOn(today)) {
            // After this run, which counts as still there: KEEP would do nothing, REPLACE would stop it.
            WorkManager.getInstance(applicationContext)
                .enqueueUniqueWork(NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, nextRun())
        }
        return Result.success()
    }

    companion object {
        private const val NAME = "photo_reminders"

        private fun nextRun(): OneTimeWorkRequest = OneTimeWorkRequestBuilder<PhotoReminderWorker>()
            .setInitialDelay(untilNextReminderTime(ZonedDateTime.now()).toMillis(), TimeUnit.MILLISECONDS)
            .build()

        /**
         * Plans the next run, or takes it away if no reminder is on. Called on every app start and after a reminder
         * was changed or a child archived, restored or removed; a run that is planned already stays. What is shown
         * about a child that is not reminded of any more is taken away.
         *
         * Does nothing in tests, see `MediaCleanupWorker.schedule`.
         */
        fun schedule(context: Context) {
            if (!WorkManager.isInitialized()) return
            val app = context.applicationContext as LittleWardrobesApp
            CoroutineScope(Dispatchers.IO).launch {
                val workManager = WorkManager.getInstance(app)
                val active = app.container.photoReminders.active(LocalDate.now())
                PhotoReminderNotification.cancelExcept(app, active)
                if (active.isNotEmpty()) {
                    workManager.enqueueUniqueWork(NAME, ExistingWorkPolicy.KEEP, nextRun())
                } else {
                    workManager.cancelUniqueWork(NAME)
                }
            }
        }
    }
}

/** "Time for a new photo". Says nothing about the child: it can be read on a locked phone. */
object PhotoReminderNotification {
    private const val ACTION = "io.github.kebasaa.littlewardrobes.ADD_CHILD_PHOTO"
    private const val CHILD_ID = "childId"

    /** The tag, the ID of the child, tells the notifications of several children apart. */
    private const val ID = 1

    /** Shows nothing if the parents have turned the app's notifications off since. */
    fun show(context: Context, childId: String) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val notification = Notification.Builder(context, NotificationChannels.PHOTO_REMINDERS)
            .setSmallIcon(R.drawable.ic_media_camera)
            .setContentTitle(context.getString(R.string.photos_notification_title))
            .setContentText(context.getString(R.string.photos_notification_text))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    childId.hashCode(),
                    intent(context, childId),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build()
        manager.notify(childId, ID, notification)
    }

    /** Takes the reminder of a child away, once there is a new photo. */
    fun cancel(context: Context, childId: String) {
        context.getSystemService(NotificationManager::class.java)?.cancel(childId, ID)
    }

    /** Takes away the reminders about all other children. */
    fun cancelExcept(context: Context, childIds: Set<String>) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.activeNotifications
            .filter { it.id == ID && it.tag !in childIds }
            .forEach { manager.cancel(it.tag, ID) }
    }

    /** Opens the app with an empty photo form for the child, see [childIdOf]. */
    fun intent(context: Context, childId: String): Intent = Intent(context, MainActivity::class.java)
        .setAction(ACTION)
        .putExtra(CHILD_ID, childId)
        // To the app as it is, if it is open, instead of a second one on top of it.
        .addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
        )

    /** The child whose photo form [intent] asks for; null if the app was opened in another way. */
    fun childIdOf(intent: Intent?): String? =
        if (intent?.action == ACTION) intent.getStringExtra(CHILD_ID) else null
}
