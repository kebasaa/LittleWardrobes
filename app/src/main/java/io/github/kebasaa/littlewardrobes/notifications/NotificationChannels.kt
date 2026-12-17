package io.github.kebasaa.littlewardrobes.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.annotation.StringRes
import io.github.kebasaa.littlewardrobes.R

/**
 * The app's notification channels, created on every start (idempotent; names follow the
 * language). Local notifications only (work_plan.md GEN-07). The workers that post to them
 * come with their features: WP-6.3 (sizes), WP-5.2 (photos), WP-9.4 (sync). Posting needs
 * POST_NOTIFICATIONS on Android 13+, asked only when the user turns a reminder on.
 */
object NotificationChannels {
    const val SIZE_REMINDERS = "size_reminders"
    const val PHOTO_REMINDERS = "photo_reminders"
    const val SYNC = "sync"

    fun createAll(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannels(
            listOf(
                channel(
                    context, SIZE_REMINDERS, R.string.channel_size_reminders,
                    R.string.channel_size_reminders_description, NotificationManager.IMPORTANCE_DEFAULT,
                ),
                channel(
                    context, PHOTO_REMINDERS, R.string.channel_photo_reminders,
                    R.string.channel_photo_reminders_description, NotificationManager.IMPORTANCE_DEFAULT,
                ),
                // Sync runs in the background and should not make a sound.
                channel(
                    context, SYNC, R.string.channel_sync,
                    R.string.channel_sync_description, NotificationManager.IMPORTANCE_LOW,
                ),
            ),
        )
    }

    private fun channel(
        context: Context,
        id: String,
        @StringRes name: Int,
        @StringRes description: Int,
        importance: Int,
    ) = NotificationChannel(id, context.getString(name), importance).apply {
        this.description = context.getString(description)
    }
}
