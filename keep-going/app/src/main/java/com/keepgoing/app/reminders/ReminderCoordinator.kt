package com.keepgoing.app.reminders

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofenceStatusCodes
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.keepgoing.app.data.NoteEntity
import com.keepgoing.app.data.PlaceTrigger
import kotlinx.coroutines.tasks.await

enum class GeofenceResult { Ok, NotNeeded, NoPermission, LocationOff, TooMany, Error }

/** Keeps alarms and geofences in sync with what is stored on each note. */
class ReminderCoordinator(private val context: Context) {

    private val alarmManager = context.getSystemService(AlarmManager::class.java)
    private val geofencing = LocationServices.getGeofencingClient(context)

    suspend fun sync(note: NoteEntity): GeofenceResult {
        cancel(note.id)
        if (note.isTrashed || note.reminderFired) return GeofenceResult.NotNeeded
        note.reminderAt?.let { scheduleAlarm(note.id, it) }
        return if (note.hasPlaceReminder) addGeofence(note) else GeofenceResult.NotNeeded
    }

    suspend fun cancel(noteId: Long) {
        alarmManager.cancel(alarmIntent(noteId))
        runCatching { geofencing.removeGeofences(listOf(noteId.toString())).await() }
    }

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    private fun scheduleAlarm(noteId: Long, at: Long) {
        val pi = alarmIntent(noteId)
        val time = maxOf(at, System.currentTimeMillis() + 1000)
        try {
            if (canScheduleExact()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
            }
        } catch (e: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        }
    }

    private fun alarmIntent(noteId: Long): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_FIRE)
            .putExtra(ReminderReceiver.EXTRA_NOTE_ID, noteId)
        return PendingIntent.getBroadcast(
            context, noteId.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private val geofenceIntent: PendingIntent by lazy {
        val intent = Intent(context, GeofenceReceiver::class.java).setAction(GeofenceReceiver.ACTION_GEOFENCE)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        PendingIntent.getBroadcast(context, 0, intent, flags)
    }

    fun hasLocationPermissions(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val background = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return fine && background
    }

    @SuppressLint("MissingPermission")
    private suspend fun addGeofence(note: NoteEntity): GeofenceResult {
        if (!hasLocationPermissions()) return GeofenceResult.NoPermission
        val transition = when (note.trigger) {
            PlaceTrigger.Arrive -> Geofence.GEOFENCE_TRANSITION_ENTER
            PlaceTrigger.Leave -> Geofence.GEOFENCE_TRANSITION_EXIT
        }
        val fence = Geofence.Builder()
            .setRequestId(note.id.toString())
            .setCircularRegion(note.placeLat!!, note.placeLng!!, note.placeRadius.coerceAtLeast(75f))
            .setExpirationDuration(Geofence.NEVER_EXPIRE)
            .setTransitionTypes(transition)
            .setNotificationResponsiveness(60_000)
            .build()
        val request = GeofencingRequest.Builder()
            .setInitialTrigger(0) // only fire on real transitions, never immediately on creation
            .addGeofence(fence)
            .build()
        return try {
            geofencing.addGeofences(request, geofenceIntent).await()
            GeofenceResult.Ok
        } catch (e: ApiException) {
            when (e.statusCode) {
                GeofenceStatusCodes.GEOFENCE_NOT_AVAILABLE -> GeofenceResult.LocationOff
                GeofenceStatusCodes.GEOFENCE_TOO_MANY_GEOFENCES,
                GeofenceStatusCodes.GEOFENCE_TOO_MANY_PENDING_INTENTS -> GeofenceResult.TooMany
                GeofenceStatusCodes.GEOFENCE_INSUFFICIENT_LOCATION_PERMISSION -> GeofenceResult.NoPermission
                else -> GeofenceResult.Error
            }
        } catch (e: SecurityException) {
            GeofenceResult.NoPermission
        } catch (e: Exception) {
            GeofenceResult.Error
        }
    }
}
