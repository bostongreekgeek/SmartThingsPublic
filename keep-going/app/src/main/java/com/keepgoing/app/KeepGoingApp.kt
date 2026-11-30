package com.keepgoing.app

import android.app.Application
import com.keepgoing.app.reminders.NotificationHelper
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import java.io.File

class KeepGoingApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.createChannels(this)

        Configuration.getInstance().apply {
            load(this@KeepGoingApp, getSharedPreferences("osmdroid", MODE_PRIVATE))
            userAgentValue = "KeepGoing/${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})"
            osmdroidBasePath = File(cacheDir, "osmdroid")
            osmdroidTileCache = File(cacheDir, "osmdroid/tiles")
        }

        container.appScope.launch {
            runCatching { container.repository.purgeOldTrash() }
        }
    }
}
