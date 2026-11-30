package com.keepgoing.app.ui.reminder

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

@Stable
class LocationPermissionState(
    fine: Boolean,
    background: Boolean,
) {
    var fine by mutableStateOf(fine)
    var background by mutableStateOf(background)
    val allGranted: Boolean get() = fine && background
}

fun Context.hasFineLocation() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

fun Context.hasBackgroundLocation() =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

@Composable
fun rememberLocationPermissionState(): LocationPermissionState {
    val context = LocalContext.current
    val state = remember { LocationPermissionState(context.hasFineLocation(), context.hasBackgroundLocation()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        state.fine = context.hasFineLocation()
        state.background = context.hasBackgroundLocation()
    }
    return state
}

/**
 * Walks the user through the two-step location permission flow that geofencing needs:
 * 1. precise location while using the app, 2. "Allow all the time".
 */
@Composable
fun LocationPermissionCard(state: LocationPermissionState, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var deniedOnce by remember { mutableStateOf(false) }

    val foreground = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        state.fine = context.hasFineLocation()
        if (res.values.none { it }) deniedOnce = true
    }
    val background = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        state.background = context.hasBackgroundLocation()
        if (!it) deniedOnce = true
    }

    fun openAppSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.LocationOn, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (!state.fine) "Allow location access" else "One more step: allow all the time",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
            Text(
                if (!state.fine) {
                    "Place reminders use your location to notify you when you arrive at or leave a place. " +
                        "Your location never leaves your phone."
                } else {
                    "To remind you even when the app is closed, choose \"Allow all the time\" on the next screen."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val activity = context.findActivity()
                    if (!state.fine) {
                        val permanentlyDenied = deniedOnce && activity != null &&
                            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION)
                        if (permanentlyDenied) openAppSettings()
                        else foreground.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                        )
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        if (deniedOnce) openAppSettings()
                        else background.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    }
                }) {
                    Text(if (!state.fine) "Allow location" else "Allow all the time")
                }
                if (deniedOnce) {
                    TextButton(onClick = { openAppSettings() }) { Text("Open settings") }
                }
            }
        }
    }
}
