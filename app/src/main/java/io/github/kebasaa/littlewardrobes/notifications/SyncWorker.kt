package io.github.kebasaa.littlewardrobes.notifications

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.kebasaa.littlewardrobes.AppContainer
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * "Sync once a day" (SYNC-09, work_plan.md B8 "Triggers and status"): only if the parents turned it on for this
 * phone (`SyncSettings`, off by default), about once a day on an unmetered network (the home Wi-Fi). It syncs with
 * the phones of the household that it finds then, and listens a little longer so that a phone looking at the same
 * time can call.
 *
 * If the sync left something new to review, a quiet notification says so, without saying what.
 */
class SyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as LittleWardrobesApp).container
        if (!container.syncSettings.isDaily.first() || container.peers.trusted.first().isEmpty()) {
            return Result.success()
        }
        val before = toReview(container)
        container.sync.whileListening {
            container.sync.syncNow()
            delay(LISTEN_MILLIS)
        }
        // A sync that another phone started meanwhile goes on after the listener has stopped: until it ends.
        withTimeoutOrNull(FINISH_MILLIS) { container.sync.state.first { it.running.isEmpty() } }
        if (toReview(container) > before) SyncNotification.show(applicationContext)
        return Result.success()
    }

    /** None on a phone with viewing only (SYNC-15). */
    private suspend fun toReview(container: AppContainer): Int = if (container.access.isViewer()) {
        0
    } else {
        container.syncConflicts.open.first().size + container.deletionQuestions.open.first().size
    }

    companion object {
        private const val NAME = "household_sync"
        private const val DAYS = 1L
        private const val LISTEN_MILLIS = 45_000L

        /** WorkManager stops a worker after 10 minutes. */
        private const val FINISH_MILLIS = 5 * 60_000L

        /**
         * Plans the daily runs while the setting is on and takes them back when it is turned off, from the start of
         * the app on. Does nothing in tests, see `MediaCleanupWorker.schedule`. Without a paired phone a run ends at
         * once.
         */
        fun followSetting(context: Context, container: AppContainer) {
            if (!WorkManager.isInitialized()) return
            val workManager = WorkManager.getInstance(context)
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                container.syncSettings.isDaily.collect { isOn ->
                    if (isOn) {
                        val request = PeriodicWorkRequestBuilder<SyncWorker>(DAYS, TimeUnit.DAYS)
                            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                            .build()
                        workManager.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
                    } else {
                        workManager.cancelUniqueWork(NAME)
                    }
                }
            }
        }
    }
}

/** "Something to review after syncing". Says nothing about the household: it can be read on a locked phone. */
object SyncNotification {
    private const val ACTION = "io.github.kebasaa.littlewardrobes.REVIEW_SYNC"
    private const val ID = 3

    /** Shows nothing if the parents have not allowed the app's notifications. */
    fun show(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val notification = Notification.Builder(context, NotificationChannels.SYNC)
            .setSmallIcon(R.drawable.ic_sync_problem)
            .setContentTitle(context.getString(R.string.sync_notification_title))
            .setContentText(context.getString(R.string.sync_notification_text))
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    ID,
                    intent(context),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build()
        manager.notify(ID, notification)
    }

    /** Opens the app on what there is to review, see [isReview]. */
    fun intent(context: Context): Intent = Intent(context, MainActivity::class.java)
        .setAction(ACTION)
        // To the app as it is, if it is open, instead of a second one on top of it.
        .addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
        )

    /** Whether [intent] asks for the review; false if the app was opened in another way. */
    fun isReview(intent: Intent?): Boolean = intent?.action == ACTION
}
