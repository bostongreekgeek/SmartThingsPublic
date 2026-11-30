package com.keepgoing.app.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.selection.selectable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material.icons.outlined.VerticalAlignBottom
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keepgoing.app.BuildConfig
import com.keepgoing.app.container
import com.keepgoing.app.data.AppSettings
import com.keepgoing.app.data.ThemeMode
import com.keepgoing.app.reminders.NotificationHelper
import com.keepgoing.app.ui.reminder.hasBackgroundLocation
import com.keepgoing.app.ui.reminder.hasFineLocation
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenPlaces: () -> Unit) {
    val context = LocalContext.current
    val container = context.container
    val repo = container.settings
    val s by remember { repo.settings }.collectAsStateWithLifecycle(initialValue = AppSettings())
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var themeDialog by remember { mutableStateOf(false) }
    var hourDialog by remember { mutableStateOf<Triple<String, Int, (Int) -> Unit>?>(null) }
    var snoozeDialog by remember { mutableStateOf(false) }

    var notifOk by remember { mutableStateOf(NotificationHelper.canNotify(context)) }
    var exactOk by remember { mutableStateOf(container.reminders.canScheduleExact()) }
    var locationOk by remember { mutableStateOf(context.hasFineLocation() && context.hasBackgroundLocation()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notifOk = NotificationHelper.canNotify(context)
        exactOk = container.reminders.canScheduleExact()
        locationOk = context.hasFineLocation() && context.hasBackgroundLocation()
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val r = runCatching { container.backup.export(uri) }
            snackbar.showSnackbar(r.fold({ "Exported $it notes" }, { "Export failed: ${it.message}" }))
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val r = runCatching { container.backup.import(uri) }
            snackbar.showSnackbar(r.fold({ "Imported $it notes" }, { "Import failed: not a Keep going backup" }))
        }
    }

    fun openAppSettings() = context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Header("Appearance")
            Item(Icons.Outlined.DarkMode, "Theme", themeLabel(s.themeMode)) { themeDialog = true }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SwitchItem(Icons.Outlined.ColorLens, "Dynamic color", "Match colors to your wallpaper", s.dynamicColor) {
                    scope.launch { repo.setDynamicColor(it) }
                }
            }
            SwitchItem(Icons.Outlined.Brightness6, "Grid layout", "Show notes in columns", s.gridLayout) {
                scope.launch { repo.setGridLayout(it) }
            }

            Header("Lists")
            SwitchItem(Icons.Outlined.VerticalAlignBottom, "Add new items to bottom", null, s.newItemsAtBottom) {
                scope.launch { repo.setNewItemsAtBottom(it) }
            }
            SwitchItem(Icons.Outlined.CheckBox, "Move checked items to bottom", null, s.moveCheckedToBottom) {
                scope.launch { repo.setMoveCheckedToBottom(it) }
            }

            Header("Reminders")
            Item(Icons.Outlined.WbSunny, "Morning", hourLabel(s.morningHour)) {
                hourDialog = Triple("Morning", s.morningHour) { h: Int -> scope.launch { repo.setMorningHour(h) }; Unit }
            }
            Item(Icons.Outlined.WbSunny, "Afternoon", hourLabel(s.afternoonHour)) {
                hourDialog = Triple("Afternoon", s.afternoonHour) { h: Int -> scope.launch { repo.setAfternoonHour(h) }; Unit }
            }
            Item(Icons.Outlined.NightsStay, "Evening", hourLabel(s.eveningHour)) {
                hourDialog = Triple("Evening", s.eveningHour) { h: Int -> scope.launch { repo.setEveningHour(h) }; Unit }
            }
            Item(Icons.Outlined.Snooze, "Snooze length", snoozeLabel(s.snoozeMinutes)) { snoozeDialog = true }
            Item(Icons.Outlined.Place, "Saved places", "Home, Work and favourite spots", onClick = onOpenPlaces)

            Header("Permissions")
            Item(
                Icons.Outlined.Notifications, "Notifications",
                if (notifOk) "Allowed" else "Off — reminders can't alert you",
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    )
                } else openAppSettings()
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Item(
                    Icons.Outlined.Alarm, "Alarms & reminders",
                    if (exactOk) "Allowed — reminders fire on time" else "Off — reminders may be a few minutes late",
                ) {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                        )
                    }
                }
            }
            Item(
                Icons.Outlined.LocationOn, "Location",
                if (locationOk) "Allowed all the time — place reminders active" else "Needed for place reminders (\"Allow all the time\")",
            ) { openAppSettings() }

            Header("Backup")
            Item(Icons.Outlined.FileUpload, "Export notes", "Save notes, lists, labels and places to a file") {
                exportLauncher.launch("keep-going-${LocalDate.now().format(DateTimeFormatter.ISO_DATE)}.json")
            }
            Item(Icons.Outlined.FileDownload, "Import notes", "Add notes from a Keep going backup") {
                importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
            }

            Header("About")
            Item(Icons.Outlined.Info, "Keep going", "Version ${BuildConfig.VERSION_NAME} · Maps © OpenStreetMap contributors")
        }
    }

    if (themeDialog) {
        ChoiceDialog(
            title = "Theme",
            options = ThemeMode.entries.map { it to themeLabel(it) },
            selected = s.themeMode,
            onSelect = { scope.launch { repo.setThemeMode(it) } },
            onDismiss = { themeDialog = false },
        )
    }
    hourDialog?.let { (title, current, set) ->
        ChoiceDialog(
            title = "$title reminder time",
            options = (5..22).map { it to hourLabel(it) },
            selected = current,
            onSelect = set,
            onDismiss = { hourDialog = null },
        )
    }
    if (snoozeDialog) {
        ChoiceDialog(
            title = "Snooze length",
            options = listOf(10, 15, 30, 60, 120, 180).map { it to snoozeLabel(it) },
            selected = s.snoozeMinutes,
            onSelect = { scope.launch { repo.setSnoozeMinutes(it) } },
            onDismiss = { snoozeDialog = false },
        )
    }
}

private fun themeLabel(m: ThemeMode) = when (m) {
    ThemeMode.System -> "System default"
    ThemeMode.Light -> "Light"
    ThemeMode.Dark -> "Dark"
}

private fun hourLabel(h: Int): String = java.time.LocalTime.of(h, 0)
    .format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT))

private fun snoozeLabel(m: Int) = if (m >= 60) "${m / 60} hour${if (m >= 120) "s" else ""}" else "$m minutes"

@Composable
private fun Header(text: String) {
    HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 72.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun Item(icon: ImageVector, title: String, subtitle: String? = null, onClick: (() -> Unit)? = null) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        leadingContent = { Icon(icon, null) },
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
    )
}

@Composable
private fun SwitchItem(icon: ImageVector, title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        leadingContent = { Icon(icon, null) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
        modifier = Modifier.clickable { onChange(!checked) },
    )
}

@Composable
private fun <T> ChoiceDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { (value, label) ->
                    androidx.compose.foundation.layout.Row(
                        Modifier
                            .selectable(selected = value == selected, role = Role.RadioButton, onClick = { onSelect(value); onDismiss() })
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = value == selected, onClick = null)
                        Text(label, Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
