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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * The automatic sync in the background (SYNC-09, work_plan.md B8 "Triggers and status"): about once an hour, only
 * on an unmetered network (the home Wi-Fi). It syncs with the phones of the household that it finds, and listens a
 * little longer so that a phone looking at the same time can call. While the app is open, it syncs by itself
 * (`HouseholdSync.whileOpen`).
 *
 * If the sync left something new to review, a quiet notification says so, without saying what.
 */
class SyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as LittleWardrobesApp).container
        if (container.peers.trusted.first().isEmpty()) return Result.success()
        val before = toReview(container)
        container.sync.whileListening {
            container.sync.syncNow()
            delay(LISTEN_MILLIS)
        }
        if (toReview(container) > before) SyncNotification.show(applicationContext)
        return Result.success()
    }

    private suspend fun toReview(container: AppContainer): Int =
        container.syncConflicts.open.first().size + container.deletionQuestions.open.first().size

    companion object {
        private const val NAME = "household_sync"
        private const val HOURS = 1L
        private const val LISTEN_MILLIS = 45_000L

        /**
         * Plans the runs, once; on every app start. Does nothing in tests, see `MediaCleanupWorker.schedule`. Without
         * a paired phone a run ends at once.
         */
        fun schedule(context: Context) {
            if (!WorkManager.isInitialized()) return
            val request = PeriodicWorkRequestBuilder<SyncWorker>(HOURS, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

/** "Something to review after syncing". Says nothing about the household: it can be read on a locked phone. */
object SyncNotification {
    private const val ID = 3

    /** Shows nothing if the parents have not allowed the app's notifications. */
    fun show(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val notification = Notification.Builder(context, NotificationChannels.SYNC)
            .setSmallIcon(R.drawable.ic_sync_problem)
            .setContentTitle(context.getString(R.string.sync_notification_title))
            .setContentText(context.getString(R.string.sync_notification_text))
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    ID,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build()
        manager.notify(ID, notification)
    }
}
