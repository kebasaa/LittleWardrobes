package io.github.kebasaa.littlewardrobes.data.media

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import java.util.concurrent.TimeUnit

/**
 * Removes unused photos and videos once a day (see [MediaStore.deleteUnused]), and what an import has left during which
 * the app was ended.
 */
class MediaCleanupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as LittleWardrobesApp).container
        container.imports.clearUp()
        container.mediaStore.deleteUnused()
        return Result.success()
    }

    companion object {
        private const val NAME = "media_cleanup"

        /**
         * Called on every app start; keeps the schedule that is there.
         *
         * WorkManager initialises itself before the app's `onCreate` on a phone, but not in
         * Robolectric tests, which do not start the content providers of the manifest. Nothing is
         * scheduled there.
         */
        fun schedule(context: Context) {
            if (!WorkManager.isInitialized()) return
            val request = PeriodicWorkRequestBuilder<MediaCleanupWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
