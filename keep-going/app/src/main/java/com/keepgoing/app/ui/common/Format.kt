package com.keepgoing.app.ui.common

import com.keepgoing.app.data.NoteEntity
import com.keepgoing.app.data.PlaceTrigger
import com.keepgoing.app.data.RepeatMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

object Format {
    private val zone get() = ZoneId.systemDefault()
    private val timeFmt get() = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    private val dayMonth get() = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    private val weekdayDayMonth get() = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
    private val fullDate get() = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())

    fun time(millis: Long): String = Instant.ofEpochMilli(millis).atZone(zone).format(timeFmt)

    fun date(date: LocalDate): String {
        val today = LocalDate.now()
        return when {
            date == today -> "Today"
            date == today.plusDays(1) -> "Tomorrow"
            date == today.minusDays(1) -> "Yesterday"
            date.year == today.year -> date.format(weekdayDayMonth)
            else -> date.format(fullDate)
        }
    }

    fun dateTime(millis: Long): String {
        val dt = Instant.ofEpochMilli(millis).atZone(zone)
        return "${date(dt.toLocalDate())}, ${dt.format(timeFmt)}"
    }

    fun edited(millis: Long): String {
        val dt = Instant.ofEpochMilli(millis).atZone(zone)
        val today = LocalDate.now()
        val d = dt.toLocalDate()
        return when {
            d == today -> "Edited ${dt.format(timeFmt)}"
            d == today.minusDays(1) -> "Edited yesterday, ${dt.format(timeFmt)}"
            d.year == today.year -> "Edited ${d.format(dayMonth)}"
            else -> "Edited ${d.format(fullDate)}"
        }
    }

    fun repeat(mode: RepeatMode): String = when (mode) {
        RepeatMode.None -> "Does not repeat"
        RepeatMode.Daily -> "Daily"
        RepeatMode.Weekly -> "Weekly"
        RepeatMode.Monthly -> "Monthly"
        RepeatMode.Yearly -> "Yearly"
    }

    /** Short text for a note's reminder chip. */
    fun reminderChip(n: NoteEntity): String? = when {
        n.hasPlaceReminder -> {
            val verb = if (n.trigger == PlaceTrigger.Arrive) "Arrive" else "Leave"
            "$verb: ${n.placeName?.takeIf { it.isNotBlank() } ?: n.placeAddress.orEmpty()}"
        }
        n.reminderAt != null -> dateTime(n.reminderAt) + if (n.repeat != RepeatMode.None) " · ${repeat(n.repeat)}" else ""
        else -> null
    }

    private val imperial: Boolean
        get() = Locale.getDefault().country in setOf("US", "LR", "MM")

    fun distance(meters: Float): String = if (imperial) {
        val feet = meters * 3.28084f
        if (feet < 1000) "${(feet / 10).toInt() * 10} ft" else String.format(Locale.getDefault(), "%.1f mi", meters / 1609.34f)
    } else {
        if (meters < 1000) "${meters.toInt()} m" else String.format(Locale.getDefault(), "%.1f km", meters / 1000f)
    }
}
