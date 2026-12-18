package io.github.kebasaa.littlewardrobes.notifications

import android.app.NotificationManager
import android.content.Context

/** Whether the app may show notifications at all. */
fun Context.areNotificationsOn(): Boolean =
    getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() == true

/**
 * Whether notifications of this channel can be seen. The parents can also turn off a single channel, in
 * the settings of the phone.
 *
 * @param channelId one of [NotificationChannels].
 */
fun Context.canNotify(channelId: String): Boolean {
    val channel = getSystemService(NotificationManager::class.java)?.getNotificationChannel(channelId)
    return areNotificationsOn() && channel?.importance != NotificationManager.IMPORTANCE_NONE
}
