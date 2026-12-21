package io.github.kebasaa.littlewardrobes

import android.app.Application
import io.github.kebasaa.littlewardrobes.data.media.MediaCleanupWorker
import io.github.kebasaa.littlewardrobes.notifications.NotificationChannels
import io.github.kebasaa.littlewardrobes.notifications.PhotoReminderWorker
import io.github.kebasaa.littlewardrobes.notifications.SizeReminderWorker
import io.github.kebasaa.littlewardrobes.notifications.SyncWorker

/** The Application: creates the [AppContainer] and the notification channels. */
class LittleWardrobesApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationChannels.createAll(this)
        MediaCleanupWorker.schedule(this)
        PhotoReminderWorker.schedule(this)
        SizeReminderWorker.start(this)
        SyncWorker.followSetting(this, container)
    }
}
