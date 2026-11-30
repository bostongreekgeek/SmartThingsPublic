package com.keepgoing.app.ui.places

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keepgoing.app.container
import com.keepgoing.app.data.Place
import com.keepgoing.app.data.PlaceKind
import com.keepgoing.app.data.SavedPlaceEntity
import com.keepgoing.app.ui.common.ConfirmDialog
import com.keepgoing.app.ui.common.EmptyState
import com.keepgoing.app.ui.reminder.LocationPickerDialog
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlacesScreen(onBack: () -> Unit) {
    val repo = LocalContext.current.container.repository
    val places by remember { repo.observePlaces() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    var picking by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SavedPlaceEntity?>(null) }
    var toDelete by remember { mutableStateOf<SavedPlaceEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Saved places") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { picking = true },
                icon = { Icon(Icons.Outlined.AddLocationAlt, null) },
                text = { Text("Add place") },
            )
        },
    ) { padding ->
        if (places.isEmpty()) {
            EmptyState(
                Icons.Outlined.Place,
                "Save Home, Work and favourite spots to set location reminders in one tap",
                Modifier.padding(padding),
            )
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 96.dp)) {
                items(places, key = { it.id }) { p ->
                    ListItem(
                        headlineContent = { Text(p.name) },
                        supportingContent = { Text(p.address, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        leadingContent = {
                            Icon(
                                when (p.placeKind) {
                                    PlaceKind.Home -> Icons.Outlined.Home
                                    PlaceKind.Work -> Icons.Outlined.Work
                                    PlaceKind.Other -> Icons.Outlined.Place
                                },
                                null,
                            )
                        },
                        trailingContent = {
                            IconButton(onClick = { toDelete = p }) { Icon(Icons.Outlined.Delete, "Delete place") }
                        },
                        modifier = Modifier.clickable { editing = p },
                    )
                }
            }
        }
    }

    if (picking) {
        LocationPickerDialog(
            initial = null,
            radius = 150f,
            onDismiss = { picking = false },
            onPicked = { picked: Place ->
                picking = false
                editing = SavedPlaceEntity(
                    name = picked.name, address = picked.address, lat = picked.lat, lng = picked.lng,
                    kind = if (places.none { it.placeKind == PlaceKind.Home }) PlaceKind.Home.name else PlaceKind.Other.name,
                )
            },
        )
    }
    editing?.let { e ->
        var name by remember(e) { mutableStateOf(if (e.id == 0L && e.placeKind != PlaceKind.Other) e.placeKind.name else e.name) }
        var kind by remember(e) { mutableStateOf(e.placeKind) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (e.id == 0L) "Save place" else "Edit place") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(e.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlaceKind.entries.forEach { k ->
                            FilterChip(
                                selected = kind == k,
                                onClick = {
                                    if (name.isBlank() || name == kind.name || name == e.name) {
                                        name = if (k == PlaceKind.Other) e.name else k.name
                                    }
                                    kind = k
                                },
                                label = { Text(k.name) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    scope.launch { repo.savePlace(e.copy(name = name.trim(), kind = kind.name)) }
                    editing = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }
    toDelete?.let { p ->
        ConfirmDialog(
            title = "Remove place?",
            text = "\"${p.name}\" will be removed from your saved places. Existing reminders aren't affected.",
            confirm = "Remove",
            onConfirm = { scope.launch { repo.deletePlace(p.id) } },
            onDismiss = { toDelete = null },
        )
    }
}
