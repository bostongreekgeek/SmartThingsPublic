package com.keepgoing.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.keepgoing.app.container
import com.keepgoing.app.data.PlaceTrigger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class GeofenceReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) return
        val transition = when (event.geofenceTransition) {
            Geofence.GEOFENCE_TRANSITION_ENTER -> PlaceTrigger.Arrive
            Geofence.GEOFENCE_TRANSITION_EXIT -> PlaceTrigger.Leave
            else -> return
        }
        val ids = event.triggeringGeofences.orEmpty().mapNotNull { it.requestId.toLongOrNull() }
        if (ids.isEmpty()) return
        val pending = goAsync()
        val container = context.container
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                ids.forEach { id ->
                    val nd = container.repository.getNote(id) ?: return@forEach
                    val n = nd.note
                    if (n.isTrashed || !n.hasPlaceReminder || n.reminderFired || n.trigger != transition) return@forEach
                    NotificationHelper.showPlaceReminder(context, nd, transition)
                    if (!n.placeEveryTime) container.repository.markReminderFired(id)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_GEOFENCE = "com.keepgoing.app.action.GEOFENCE"
    }
}
