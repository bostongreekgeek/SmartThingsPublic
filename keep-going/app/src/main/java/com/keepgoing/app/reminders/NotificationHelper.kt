package com.keepgoing.app.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.keepgoing.app.MainActivity
import com.keepgoing.app.R
import com.keepgoing.app.data.NoteWithDetails
import com.keepgoing.app.data.PlaceTrigger

object NotificationHelper {
    const val CHANNEL_TIME = "reminders_time"
    const val CHANNEL_PLACE = "reminders_place"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_TIME, "Time reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Reminders scheduled for a date and time"
                enableVibration(true)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_PLACE, "Location reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Reminders that trigger when you arrive at or leave a place"
                enableVibration(true)
            }
        )
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun cancel(context: Context, noteId: Long) {
        NotificationManagerCompat.from(context).cancel(noteId.toInt())
    }

    fun showTimeReminder(context: Context, nd: NoteWithDetails, snoozeMinutes: Int) {
        val n = nd.note
        val builder = base(context, nd, CHANNEL_TIME)
            .addAction(
                R.drawable.ic_notification, "Done",
                actionIntent(context, ReminderReceiver.ACTION_DONE, n.id),
            )
            .addAction(
                R.drawable.ic_notification, snoozeLabel(snoozeMinutes),
                actionIntent(context, ReminderReceiver.ACTION_SNOOZE, n.id),
            )
        post(context, n.id, builder)
    }

    fun showPlaceReminder(context: Context, nd: NoteWithDetails, transition: PlaceTrigger) {
        val n = nd.note
        val verb = if (transition == PlaceTrigger.Arrive) "You're at" else "You left"
        val place = n.placeName?.takeIf { it.isNotBlank() } ?: n.placeAddress ?: "your place"
        val builder = base(context, nd, CHANNEL_PLACE)
            .setSubText("$verb $place")
            .addAction(
                R.drawable.ic_notification, "Done",
                actionIntent(context, ReminderReceiver.ACTION_DONE, n.id),
            )
        if (n.placeLat != null && n.placeLng != null) {
            val maps = Intent(Intent.ACTION_VIEW, Uri.parse(directionsUrl(n.placeLat, n.placeLng)))
            builder.addAction(
                R.drawable.ic_notification, "Directions",
                PendingIntent.getActivity(
                    context, (n.id * 10 + 7).toInt(), maps,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        }
        if (!n.placeEveryTime) {
            builder.addAction(
                R.drawable.ic_notification, "Next time",
                actionIntent(context, ReminderReceiver.ACTION_REARM, n.id),
            )
        }
        post(context, n.id, builder)
    }

    fun directionsUrl(lat: Double, lng: Double) =
        "https://www.google.com/maps/dir/?api=1&destination=$lat,$lng"

    fun placeUrl(lat: Double, lng: Double) =
        "https://www.google.com/maps/search/?api=1&query=$lat,$lng"

    private fun snoozeLabel(minutes: Int) = when {
        minutes % 60 == 0 && minutes >= 60 -> "Snooze ${minutes / 60} hr"
        else -> "Snooze $minutes min"
    }

    private fun base(context: Context, nd: NoteWithDetails, channel: String): NotificationCompat.Builder {
        val n = nd.note
        val title = n.title.ifBlank { if (n.isChecklist) "Checklist" else "Reminder" }
        val body = if (n.isChecklist) {
            val open = nd.sortedItems.filter { !it.checked && it.text.isNotBlank() }
            if (open.isEmpty()) "All items done" else open.joinToString("\n") { "☐ ${it.text}" }
        } else {
            n.content
        }
        val open = Intent(context, MainActivity::class.java)
            .setAction(MainActivity.ACTION_OPEN_NOTE)
            .putExtra(MainActivity.EXTRA_NOTE_ID, n.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val contentIntent = PendingIntent.getActivity(
            context, n.id.toInt(), open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.brand))
            .setContentTitle(title)
            .setContentText(body.lineSequence().firstOrNull().orEmpty())
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
    }

    private fun actionIntent(context: Context, action: String, noteId: Long): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(action)
            .putExtra(ReminderReceiver.EXTRA_NOTE_ID, noteId)
        val code = (noteId * 10 + action.hashCode() % 7).toInt()
        return PendingIntent.getBroadcast(
            context, code, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun post(context: Context, noteId: Long, builder: NotificationCompat.Builder) {
        if (!canNotify(context)) return
        try {
            NotificationManagerCompat.from(context).notify(noteId.toInt(), builder.build())
        } catch (_: SecurityException) {
        }
    }
}
