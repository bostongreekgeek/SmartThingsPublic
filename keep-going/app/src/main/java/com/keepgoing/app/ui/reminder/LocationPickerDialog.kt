package com.keepgoing.app.ui.reminder

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.keepgoing.app.container
import com.keepgoing.app.data.Place
import com.keepgoing.app.reminders.NotificationHelper
import com.keepgoing.app.ui.theme.LocalDarkTheme
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.TilesOverlay

private val DefaultCenter = GeoPoint(42.3601, -71.0589)

/**
 * Full-screen place picker: search with the platform geocoder, or drag the map under the pin.
 * Uses OpenStreetMap tiles so it needs no API key.
 */
@OptIn(FlowPreview::class)
@Composable
fun LocationPickerDialog(
    initial: Place?,
    radius: Float,
    onDismiss: () -> Unit,
    onPicked: (Place) -> Unit,
) {
    val context = LocalContext.current
    val search = context.container.placeSearch
    val scope = rememberCoroutineScope()
    val dark = LocalDarkTheme.current
    val primary = MaterialTheme.colorScheme.primary
    val focusManager = LocalFocusManager.current

    var center by remember { mutableStateOf(initial?.let { GeoPoint(it.lat, it.lng) } ?: DefaultCenter) }
    var current by remember { mutableStateOf(initial) }
    var resolving by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var skipReverseFor by remember { mutableStateOf<GeoPoint?>(initial?.let { GeoPoint(it.lat, it.lng) }) }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            minZoomLevel = 3.0
            maxZoomLevel = 20.0
            controller.setZoom(if (initial != null) 17.0 else 15.0)
            controller.setCenter(center)
            if (dark) overlayManager.tilesOverlay.setColorFilter(TilesOverlay.INVERTED_COLORS)
        }
    }
    val circle = remember {
        Polygon(mapView).apply {
            fillPaint.color = AndroidColor.argb(48, AndroidColor.red(primary.toArgb()), AndroidColor.green(primary.toArgb()), AndroidColor.blue(primary.toArgb()))
            outlinePaint.color = primary.toArgb()
            outlinePaint.strokeWidth = 4f
            setOnClickListener { _, _, _ -> false }
        }
    }

    fun updateCircle() {
        circle.points = Polygon.pointsAsCircle(center, radius.toDouble())
        mapView.invalidate()
    }

    DisposableEffect(Unit) {
        mapView.overlays.add(circle)
        updateCircle()
        val listener = object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean {
                val c = mapView.mapCenter
                center = GeoPoint(c.latitude, c.longitude)
                updateCircle()
                return false
            }
            override fun onZoom(event: ZoomEvent?): Boolean = false
        }
        mapView.addMapListener(listener)
        mapView.onResume()
        onDispose {
            mapView.removeMapListener(listener)
            mapView.onPause()
            mapView.onDetach()
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    // Start at the user's location when there's no initial place.
    LaunchedEffect(Unit) {
        if (initial == null && context.hasFineLocation()) {
            search.currentLocation()?.let { (lat, lng) ->
                mapView.controller.setZoom(17.0)
                mapView.controller.animateTo(GeoPoint(lat, lng))
            }
        }
    }

    // Reverse-geocode whatever is under the pin once the map settles.
    LaunchedEffect(Unit) {
        snapshotFlow { center }
            .distinctUntilChanged()
            .debounce(550)
            .collect { c ->
                val skip = skipReverseFor
                if (skip != null && skip.distanceToAsDouble(c) < 5.0) return@collect
                skipReverseFor = null
                resolving = true
                current = search.reverse(c.latitude, c.longitude)
                    ?: Place("Dropped pin", "%.5f, %.5f".format(c.latitude, c.longitude), c.latitude, c.longitude)
                resolving = false
            }
    }

    // Live search as the user types.
    LaunchedEffect(Unit) {
        snapshotFlow { query }
            .drop(1)
            .debounce(400)
            .distinctUntilChanged()
            .collect { q ->
                if (q.trim().length < 3) { results = emptyList(); return@collect }
                searching = true
                results = search.search(q, center.latitude, center.longitude)
                searching = false
            }
    }

    fun goTo(p: Place) {
        val gp = GeoPoint(p.lat, p.lng)
        skipReverseFor = gp
        current = p
        results = emptyList()
        focusManager.clearFocus()
        mapView.controller.setZoom(17.0)
        mapView.controller.animateTo(gp)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize()) {
            AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

            // Center pin – the tip of the icon marks the chosen point.
            Icon(
                Icons.Filled.LocationOn,
                contentDescription = null,
                tint = primary,
                modifier = Modifier.align(Alignment.Center).size(48.dp).offset(y = (-22).dp),
            )

            Text(
                "© OpenStreetMap contributors",
                style = MaterialTheme.typography.labelSmall,
                color = if (dark) Color.White.copy(alpha = 0.7f) else Color.Black.copy(alpha = 0.6f),
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp).offset(y = 120.dp),
            )

            // Top: search bar + results
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp)) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    tonalElevation = 3.dp,
                    shadowElevation = 6.dp,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text("Search for a place or address", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                                cursorBrush = SolidColor(primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = {
                                    scope.launch {
                                        searching = true
                                        results = search.search(query, center.latitude, center.longitude)
                                        searching = false
                                        results.singleOrNull()?.let { goTo(it) }
                                    }
                                }),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (searching) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(14.dp))
                        } else if (query.isNotEmpty()) {
                            IconButton(onClick = { query = ""; results = emptyList() }) { Icon(Icons.Outlined.Close, "Clear") }
                        }
                    }
                }
                if (results.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        tonalElevation = 3.dp,
                        shadowElevation = 6.dp,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        LazyColumn(Modifier.heightIn(max = 320.dp)) {
                            items(results) { p ->
                                ListItem(
                                    headlineContent = { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = { Text(p.address, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                    leadingContent = { Icon(Icons.Outlined.Place, null) },
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                    modifier = Modifier.clickable { goTo(p) },
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }

            // Bottom: chosen place card
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(12.dp),
                horizontalAlignment = Alignment.End,
            ) {
                SmallFloatingActionButton(
                    onClick = {
                        scope.launch {
                            search.currentLocation()?.let { (lat, lng) ->
                                mapView.controller.setZoom(17.0)
                                mapView.controller.animateTo(GeoPoint(lat, lng))
                            }
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) { Icon(Icons.Outlined.MyLocation, "My location") }
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    tonalElevation = 3.dp,
                    shadowElevation = 8.dp,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val p = current
                        if (resolving && p == null) {
                            Text("Finding address…", style = MaterialTheme.typography.titleMedium)
                        } else if (p == null) {
                            Text("Move the map to place the pin", style = MaterialTheme.typography.titleMedium)
                        } else {
                            Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (p.address.isNotBlank()) {
                                Text(
                                    p.address, style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = {
                                val c = center
                                try {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(NotificationHelper.placeUrl(c.latitude, c.longitude)))
                                    )
                                } catch (_: ActivityNotFoundException) { }
                            }) {
                                Icon(Icons.Outlined.Map, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Google Maps")
                            }
                            Spacer(Modifier.weight(1f))
                            Button(
                                enabled = p != null && !resolving,
                                onClick = { p?.let { onPicked(it.copy(lat = center.latitude, lng = center.longitude)) } },
                            ) { Text("Choose this place") }
                        }
                    }
                }
            }
        }
    }
}
