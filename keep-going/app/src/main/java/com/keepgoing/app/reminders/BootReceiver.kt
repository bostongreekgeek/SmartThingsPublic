package com.keepgoing.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.keepgoing.app.container
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Alarms and geofences are cleared on reboot / app update; restore them. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val container = context.container
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                container.repository.rescheduleAll()
            } finally {
                pending.finish()
            }
        }
    }
}
