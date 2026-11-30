package com.keepgoing.app.ui.reminder

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Weekend
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.keepgoing.app.container
import com.keepgoing.app.data.AppSettings
import com.keepgoing.app.data.NoteEntity
import com.keepgoing.app.data.Place
import com.keepgoing.app.data.PlaceKind
import com.keepgoing.app.data.PlaceTrigger
import com.keepgoing.app.data.RepeatMode
import com.keepgoing.app.data.SavedPlaceEntity
import com.keepgoing.app.ui.common.Format
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderSheet(
    note: NoteEntity?,
    initialTab: String,
    settings: AppSettings,
    savedPlaces: List<SavedPlaceEntity>,
    sharedPlace: Place?,
    onSetTime: (Long, RepeatMode) -> Unit,
    onSetPlace: (Place, PlaceTrigger, Float, Boolean, Boolean) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(if (initialTab == "place") 1 else 0) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.navigationBarsPadding()) {
            PrimaryTabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Time") }, icon = { Icon(Icons.Outlined.Schedule, null) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Place") }, icon = { Icon(Icons.Outlined.LocationOn, null) })
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                if (tab == 0) {
                    TimeTab(note, settings, onSetTime)
                } else {
                    PlaceTab(note, savedPlaces, sharedPlace, onSetPlace)
                }
                if (note?.hasReminder == true) {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    TextButton(onClick = onRemove, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text("Remove reminder", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Time

private class Quick(val label: String, val millis: Long, val icon: ImageVector)

private fun at(date: LocalDate, hour: Int, minute: Int = 0): Long =
    LocalDateTime.of(date, LocalTime.of(hour, minute)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TimeTab(note: NoteEntity?, s: AppSettings, onSetTime: (Long, RepeatMode) -> Unit) {
    val now = LocalDateTime.now()
    val today = now.toLocalDate()
    val existing = note?.reminderAt?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDateTime() }

    var repeat by remember { mutableStateOf(note?.repeat ?: RepeatMode.None) }
    var date by remember { mutableStateOf(existing?.toLocalDate() ?: today.plusDays(1)) }
    var hour by remember { mutableIntStateOf(existing?.hour ?: s.morningHour) }
    var minute by remember { mutableIntStateOf(existing?.minute ?: 0) }
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val quick = buildList {
        if (now.hour < s.afternoonHour - 1) add(Quick("This afternoon", at(today, s.afternoonHour), Icons.Outlined.WbSunny))
        if (now.hour < s.eveningHour - 1) add(Quick("This evening", at(today, s.eveningHour), Icons.Outlined.NightsStay))
        add(Quick("Tomorrow morning", at(today.plusDays(1), s.morningHour), Icons.Outlined.WbSunny))
        val dow = today.dayOfWeek
        if (dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY && dow != DayOfWeek.FRIDAY) {
            add(Quick("This weekend", at(today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY)), s.morningHour), Icons.Outlined.Weekend))
        }
        add(Quick("Next week", at(today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)), s.morningHour), Icons.Outlined.Event))
    }

    Column {
        quick.forEach { q ->
            ListItem(
                headlineContent = { Text(q.label) },
                leadingContent = { Icon(q.icon, null) },
                trailingContent = {
                    Text(
                        Format.dateTime(q.millis),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable { onSetTime(q.millis, repeat) },
            )
        }
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        Text(
            "Pick date & time",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        ListItem(
            headlineContent = { Text(Format.date(date)) },
            leadingContent = { Icon(Icons.Outlined.Event, null) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable { showDate = true },
        )
        ListItem(
            headlineContent = { Text(Format.time(at(date, hour, minute))) },
            leadingContent = { Icon(Icons.Outlined.AccessTime, null) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable { showTime = true },
        )
        FlowRow(
            Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RepeatMode.entries.forEach { r ->
                FilterChip(
                    selected = repeat == r,
                    onClick = { repeat = r },
                    label = { Text(if (r == RepeatMode.None) "Once" else Format.repeat(r)) },
                )
            }
        }
        val chosen = at(date, hour, minute)
        val inPast = chosen <= System.currentTimeMillis()
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (inPast) {
                Text(
                    "Choose a time in the future",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
            } else Spacer(Modifier.weight(1f))
            Button(enabled = !inPast, onClick = { onSetTime(chosen, repeat) }) { Text("Save") }
        }
    }

    if (showDate) {
        val todayUtc = today.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= todayUtc
            },
        )
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
    if (showTime) {
        val state = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = DateFormat.is24HourFormat(context))
        AlertDialog(
            onDismissRequest = { showTime = false },
            confirmButton = {
                TextButton(onClick = { hour = state.hour; minute = state.minute; showTime = false }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text("Cancel") } },
            text = { TimePicker(state = state) },
        )
    }
}

// ------------------------------------------------------------------ Place

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaceTab(
    note: NoteEntity?,
    savedPlaces: List<SavedPlaceEntity>,
    sharedPlace: Place?,
    onSetPlace: (Place, PlaceTrigger, Float, Boolean, Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val perms = rememberLocationPermissionState()
    val existing = note?.takeIf { it.hasPlaceReminder }?.let {
        Place(it.placeName.orEmpty(), it.placeAddress.orEmpty(), it.placeLat!!, it.placeLng!!)
    }
    var place by remember { mutableStateOf(sharedPlace ?: existing) }
    var name by remember { mutableStateOf(place?.name.orEmpty()) }
    var trigger by remember { mutableStateOf(note?.takeIf { it.hasPlaceReminder }?.trigger ?: PlaceTrigger.Arrive) }
    var radius by remember { mutableFloatStateOf(note?.takeIf { it.hasPlaceReminder }?.placeRadius ?: 150f) }
    var everyTime by remember { mutableStateOf(note?.placeEveryTime ?: false) }
    var saveToPlaces by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    var locating by remember { mutableStateOf(false) }

    fun choose(p: Place) { place = p; name = p.name }

    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Spacer(Modifier.height(4.dp))
        if (!perms.allGranted) LocationPermissionCard(perms)

        val p = place
        if (p == null) {
            Text(
                "Get reminded when you arrive at or leave a place — like the grocery store, the office or home.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }

        // Place sources
        savedPlaces.forEach { sp ->
            PlaceRow(
                icon = when (sp.placeKind) {
                    PlaceKind.Home -> Icons.Outlined.Home
                    PlaceKind.Work -> Icons.Outlined.Work
                    PlaceKind.Other -> Icons.Outlined.Place
                },
                title = sp.name, subtitle = sp.address,
                selected = p != null && p.lat == sp.lat && p.lng == sp.lng,
                onClick = { choose(Place(sp.name, sp.address, sp.lat, sp.lng)); saveToPlaces = false },
            )
        }
        PlaceRow(
            icon = Icons.Outlined.MyLocation,
            title = if (locating) "Finding your location…" else "Current location",
            subtitle = "Use where you are right now",
            selected = false,
            onClick = {
                if (!perms.fine || locating) return@PlaceRow
                scope.launch {
                    locating = true
                    val search = context.container.placeSearch
                    search.currentLocation()?.let { (lat, lng) ->
                        choose(search.reverse(lat, lng) ?: Place("Current location", "", lat, lng))
                    }
                    locating = false
                }
            },
            enabled = perms.fine,
        )
        PlaceRow(
            icon = Icons.Outlined.Map,
            title = "Search or choose on map",
            subtitle = "Find a store, an address, or drop a pin",
            selected = false,
            onClick = { showPicker = true },
        )

        if (p != null) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Place name") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (p.address.isNotBlank()) {
                        Text(
                            p.address, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        PlaceTrigger.entries.forEachIndexed { i, t ->
                            SegmentedButton(
                                selected = trigger == t,
                                onClick = { trigger = t },
                                shape = SegmentedButtonDefaults.itemShape(index = i, count = PlaceTrigger.entries.size),
                            ) { Text(if (t == PlaceTrigger.Arrive) "When I arrive" else "When I leave") }
                        }
                    }
                    Text("Trigger distance: ${Format.distance(radius)}", style = MaterialTheme.typography.bodyMedium)
                    Slider(value = radius, onValueChange = { radius = (it / 25f).toInt() * 25f }, valueRange = 75f..1000f)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Remind me every time", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Keep this reminder for future visits",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = everyTime, onCheckedChange = { everyTime = it })
                    }
                    val alreadySaved = savedPlaces.any { it.lat == p.lat && it.lng == p.lng }
                    if (!alreadySaved) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { saveToPlaces = !saveToPlaces },
                        ) {
                            Checkbox(checked = saveToPlaces, onCheckedChange = { saveToPlaces = it })
                            Text("Save to my places", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showPicker = true }) { Text("Adjust on map") }
                        Spacer(Modifier.weight(1f))
                        Button(
                            enabled = perms.allGranted,
                            onClick = {
                                onSetPlace(p.copy(name = name.ifBlank { p.name }), trigger, radius, everyTime, saveToPlaces && !alreadySaved)
                            },
                        ) { Text("Save") }
                    }
                }
            }
        }
    }

    if (showPicker) {
        LocationPickerDialog(
            initial = place,
            radius = radius,
            onDismiss = { showPicker = false },
            onPicked = { choose(it); showPicker = false },
        )
    }
}

@Composable
private fun PlaceRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.clickable(enabled = enabled, onClick = onClick).padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon, null,
                tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.outline,
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
