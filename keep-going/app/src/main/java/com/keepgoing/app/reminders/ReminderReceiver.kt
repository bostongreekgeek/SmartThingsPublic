package com.keepgoing.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.keepgoing.app.container
import com.keepgoing.app.data.RepeatMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val noteId = intent.getLongExtra(EXTRA_NOTE_ID, -1)
        if (noteId < 0) return
        val pending = goAsync()
        val container = context.container
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val repo = container.repository
                when (intent.action) {
                    ACTION_FIRE -> {
                        val nd = repo.getNote(noteId) ?: return@launch
                        val n = nd.note
                        if (n.isTrashed || n.reminderAt == null || n.reminderFired) return@launch
                        val settings = container.settings.current()
                        NotificationHelper.showTimeReminder(context, nd, settings.snoozeMinutes)
                        if (n.repeat != RepeatMode.None) {
                            repo.advanceRepeating(noteId, nextOccurrence(n.reminderAt, n.repeat))
                        } else {
                            repo.markReminderFired(noteId)
                        }
                    }
                    ACTION_DONE -> {
                        NotificationHelper.cancel(context, noteId)
                        val n = repo.getNote(noteId)?.note ?: return@launch
                        // Repeating time reminders keep going; everything else is marked done.
                        if (!(n.hasTimeReminder && n.repeat != RepeatMode.None) && !n.placeEveryTime) {
                            repo.markReminderFired(noteId)
                        }
                    }
                    ACTION_SNOOZE -> {
                        NotificationHelper.cancel(context, noteId)
                        repo.snooze(noteId, container.settings.current().snoozeMinutes)
                    }
                    ACTION_REARM -> {
                        NotificationHelper.cancel(context, noteId)
                        repo.rearmPlace(noteId)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "com.keepgoing.app.action.REMINDER_FIRE"
        const val ACTION_DONE = "com.keepgoing.app.action.REMINDER_DONE"
        const val ACTION_SNOOZE = "com.keepgoing.app.action.REMINDER_SNOOZE"
        const val ACTION_REARM = "com.keepgoing.app.action.REMINDER_REARM"
        const val EXTRA_NOTE_ID = "note_id"

        /** Next occurrence strictly in the future. */
        fun nextOccurrence(from: Long, repeat: RepeatMode): Long {
            val cal = Calendar.getInstance().apply { timeInMillis = from }
            val now = System.currentTimeMillis()
            do {
                when (repeat) {
                    RepeatMode.Daily -> cal.add(Calendar.DAY_OF_YEAR, 1)
                    RepeatMode.Weekly -> cal.add(Calendar.WEEK_OF_YEAR, 1)
                    RepeatMode.Monthly -> cal.add(Calendar.MONTH, 1)
                    RepeatMode.Yearly -> cal.add(Calendar.YEAR, 1)
                    RepeatMode.None -> return from
                }
            } while (cal.timeInMillis <= now)
            return cal.timeInMillis
        }
    }
}
