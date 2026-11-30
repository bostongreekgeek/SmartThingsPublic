package com.keepgoing.app.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keepgoing.app.R
import com.keepgoing.app.data.LabelEntity
import com.keepgoing.app.data.NoteWithDetails
import com.keepgoing.app.ui.common.ColorSheet
import com.keepgoing.app.ui.common.ColorSwatchRow
import com.keepgoing.app.ui.common.ConfirmDialog
import com.keepgoing.app.ui.common.EmptyState
import com.keepgoing.app.ui.common.LabelSheet
import com.keepgoing.app.ui.common.SectionHeader
import com.keepgoing.app.ui.common.appViewModel
import com.keepgoing.app.ui.theme.NoteColor
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenNote: (Long) -> Unit,
    onNewNote: (type: String, labelId: Long) -> Unit,
    onOpenSettings: () -> Unit,
    onEditLabels: () -> Unit,
    onOpenPlaces: () -> Unit,
) {
    val vm = appViewModel { c, _ -> HomeViewModel(c) }
    val section by vm.section.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val labels by vm.labels.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()
    val searchActive by vm.searchActive.collectAsStateWithLifecycle()
    val search by vm.search.collectAsStateWithLifecycle()
    val results by vm.searchResults.collectAsStateWithLifecycle()

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var showColorSheet by remember { mutableStateOf(false) }
    var showLabelSheet by remember { mutableStateOf(false) }
    var confirmDeleteForever by remember { mutableStateOf(false) }
    var confirmEmptyTrash by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        merge(vm.messages, vm.externalMessages).collect { msg ->
            launch {
                snackbar.currentSnackbarData?.dismiss()
                val r = snackbar.showSnackbar(
                    msg.text, actionLabel = msg.actionLabel,
                    duration = if (msg.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
                )
                if (r == SnackbarResult.ActionPerformed) msg.action?.let { vm.runAction(it) }
            }
        }
    }

    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }
    BackHandler(enabled = selection.isNotEmpty()) { vm.clearSelection() }
    BackHandler(enabled = searchActive && selection.isEmpty()) { vm.closeSearch() }
    BackHandler(enabled = !searchActive && selection.isEmpty() && section != Section.Notes && !drawerState.isOpen) {
        vm.setSection(Section.Notes)
    }

    val visible = if (searchActive) results else notes.orEmpty()
    val selectedNotes = visible.filter { it.note.id in selection }
    val labelIdForNew = (section as? Section.Label)?.id ?: -1L

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = selection.isEmpty() && !searchActive,
        drawerContent = {
            AppDrawer(
                section = section,
                labels = labels,
                onSelect = {
                    vm.setSection(it)
                    scope.launch { drawerState.close() }
                },
                onEditLabels = { scope.launch { drawerState.close() }; onEditLabels() },
                onOpenPlaces = { scope.launch { drawerState.close() }; onOpenPlaces() },
                onOpenSettings = { scope.launch { drawerState.close() }; onOpenSettings() },
            )
        },
    ) {
        Scaffold(
            topBar = {
                when {
                    selection.isNotEmpty() -> SelectionTopBar(
                        count = selection.size,
                        section = section,
                        allPinned = selectedNotes.isNotEmpty() && selectedNotes.all { it.note.isPinned },
                        anyReminder = selectedNotes.any { it.note.hasReminder },
                        onClose = vm::clearSelection,
                        onPin = { vm.pinSelected(it) },
                        onColor = { showColorSheet = true },
                        onLabel = { showLabelSheet = true },
                        onArchive = { vm.archiveSelected(section != Section.Archive) },
                        onDelete = vm::trashSelected,
                        onCopy = vm::copySelected,
                        onRemoveReminder = vm::removeReminderSelected,
                        onSelectAll = { vm.selectAll(visible.map { it.note.id }) },
                        onRestore = vm::restoreSelected,
                        onDeleteForever = { confirmDeleteForever = true },
                    )
                    searchActive -> SearchTopBar(
                        query = search.query,
                        onQuery = vm::setQuery,
                        onBack = vm::closeSearch,
                    )
                    section == Section.Notes -> SearchPillBar(
                        grid = settings.gridLayout,
                        onMenu = { scope.launch { drawerState.open() } },
                        onSearch = vm::openSearch,
                        onToggleLayout = vm::toggleLayout,
                        onSettings = onOpenSettings,
                    )
                    else -> SectionTopBar(
                        title = sectionTitle(section),
                        grid = settings.gridLayout,
                        isTrash = section == Section.Trash,
                        onMenu = { scope.launch { drawerState.open() } },
                        onSearch = vm::openSearch,
                        onToggleLayout = vm::toggleLayout,
                        onEmptyTrash = { confirmEmptyTrash = true },
                    )
                }
            },
            bottomBar = {
                val show = selection.isEmpty() && !searchActive &&
                    (section == Section.Notes || section is Section.Label || section == Section.Reminders)
                AnimatedVisibility(
                    visible = show,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                ) {
                    BottomAppBar(
                        actions = {
                            IconButton(onClick = { onNewNote("list", labelIdForNew) }) {
                                Icon(Icons.Outlined.CheckBox, "New list")
                            }
                            IconButton(onClick = { onNewNote("image", labelIdForNew) }) {
                                Icon(Icons.Outlined.Image, "New note with image")
                            }
                            IconButton(onClick = { onNewNote("place", labelIdForNew) }) {
                                Icon(Icons.Outlined.AddLocationAlt, "New location reminder")
                            }
                        },
                        floatingActionButton = {
                            FloatingActionButton(
                                onClick = { onNewNote("text", labelIdForNew) },
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                elevation = FloatingActionButtonDefaults.bottomAppBarFabElevation(),
                            ) { Icon(Icons.Outlined.Add, "New note") }
                        },
                    )
                }
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                if (searchActive) {
                    SearchContent(
                        search = search,
                        results = results,
                        labels = labels,
                        grid = settings.gridLayout,
                        selection = selection,
                        moveChecked = settings.moveCheckedToBottom,
                        onToggleType = vm::toggleType,
                        onColor = vm::setColorFilter,
                        onLabel = vm::setLabelFilter,
                        onClick = { id -> if (selection.isNotEmpty()) vm.toggleSelect(id) else onOpenNote(id) },
                        onLongClick = vm::toggleSelect,
                    )
                } else {
                    Crossfade(targetState = section, label = "section") { s ->
                        val list = notes
                        when {
                            list == null -> Unit
                            list.isEmpty() -> EmptyForSection(s)
                            else -> NotesGrid(
                                notes = list,
                                section = s,
                                grid = settings.gridLayout,
                                selection = selection,
                                moveChecked = settings.moveCheckedToBottom,
                                onClick = { id -> if (selection.isNotEmpty()) vm.toggleSelect(id) else onOpenNote(id) },
                                onLongClick = vm::toggleSelect,
                                onToggleItem = vm::toggleItem,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showColorSheet) {
        val current = selectedNotes.map { it.note.color }.distinct().singleOrNull()
        ColorSheet(selected = current, onSelect = { vm.colorSelected(it.name) }, onDismiss = { showColorSheet = false })
    }
    if (showLabelSheet) {
        LabelSheet(
            labels = labels,
            stateOf = { labelId ->
                val count = selectedNotes.count { nd -> nd.labels.any { it.id == labelId } }
                when {
                    count == 0 -> ToggleableState.Off
                    count == selectedNotes.size -> ToggleableState.On
                    else -> ToggleableState.Indeterminate
                }
            },
            onToggle = { id, add -> vm.setLabelOnSelection(id, add) },
            onCreate = vm::createLabelForSelection,
            onDismiss = { showLabelSheet = false },
        )
    }
    if (confirmDeleteForever) {
        ConfirmDialog(
            title = "Delete forever?",
            text = if (selection.size == 1) "This note will be permanently deleted." else "${selection.size} notes will be permanently deleted.",
            confirm = "Delete",
            onConfirm = vm::deleteSelectedForever,
            onDismiss = { confirmDeleteForever = false },
        )
    }
    if (confirmEmptyTrash) {
        ConfirmDialog(
            title = "Empty Trash?",
            text = "All notes in Trash will be permanently deleted.",
            confirm = "Empty Trash",
            onConfirm = vm::emptyTrash,
            onDismiss = { confirmEmptyTrash = false },
        )
    }
}

private fun sectionTitle(s: Section) = when (s) {
    Section.Notes -> "Notes"
    Section.Reminders -> "Reminders"
    is Section.Label -> s.name
    Section.Archive -> "Archive"
    Section.Trash -> "Trash"
}

@Composable
private fun EmptyForSection(s: Section) = when (s) {
    Section.Notes -> EmptyState(Icons.Outlined.Lightbulb, "Notes you add appear here.\nTap + to keep going.")
    Section.Reminders -> EmptyState(Icons.Outlined.NotificationsNone, "Notes with time or place reminders appear here")
    is Section.Label -> EmptyState(Icons.Outlined.Label, "No notes with this label yet")
    Section.Archive -> EmptyState(Icons.Outlined.Archive, "Your archived notes appear here")
    Section.Trash -> EmptyState(Icons.Outlined.Delete, "No notes in Trash")
}

@Composable
private fun NotesGrid(
    notes: List<NoteWithDetails>,
    section: Section,
    grid: Boolean,
    selection: Set<Long>,
    moveChecked: Boolean,
    onClick: (Long) -> Unit,
    onLongClick: (Long) -> Unit,
    onToggleItem: (Long, Boolean) -> Unit,
) {
    LazyVerticalStaggeredGrid(
        columns = if (grid) StaggeredGridCells.Adaptive(160.dp) else StaggeredGridCells.Fixed(1),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
        verticalItemSpacing = 10.dp,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        fun group(key: String, title: String?, list: List<NoteWithDetails>) {
            if (list.isEmpty()) return
            if (title != null) {
                item(key = "h-$key", span = StaggeredGridItemSpan.FullLine) { SectionHeader(title) }
            }
            items(list, key = { it.note.id }) { nd ->
                NoteCard(
                    nd = nd,
                    selected = nd.note.id in selection,
                    moveCheckedToBottom = moveChecked,
                    onClick = { onClick(nd.note.id) },
                    onLongClick = { onLongClick(nd.note.id) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        when (section) {
            Section.Notes, is Section.Label -> {
                val pinned = notes.filter { it.note.isPinned && !it.note.isArchived }
                val others = notes - pinned.toSet()
                if (pinned.isEmpty()) group("all", null, others)
                else {
                    group("pinned", "Pinned", pinned)
                    group("others", "Others", others)
                }
            }
            Section.Reminders -> {
                group("upcoming", "Upcoming", notes.filter { !it.note.reminderFired })
                group("past", "Done", notes.filter { it.note.reminderFired })
            }
            Section.Trash -> {
                item(key = "trash-info", span = StaggeredGridItemSpan.FullLine) {
                    Text(
                        "Notes in Trash are deleted after 7 days.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp),
                    )
                }
                group("trash", null, notes)
            }
            Section.Archive -> group("archive", null, notes)
        }
    }
}

@Composable
private fun SearchPillBar(
    grid: Boolean,
    onMenu: () -> Unit,
    onSearch: () -> Unit,
    onToggleLayout: () -> Unit,
    onSettings: () -> Unit,
) {
    Box(Modifier.statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) {
        Surface(
            onClick = onSearch,
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().height(54.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                IconButton(onClick = onMenu) { Icon(Icons.Outlined.Menu, "Open menu") }
                Text(
                    "Search your notes",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onToggleLayout) {
                    Icon(if (grid) Icons.Outlined.ViewAgenda else Icons.Outlined.GridView, if (grid) "List view" else "Grid view")
                }
                IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, "Settings") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SectionTopBar(
    title: String,
    grid: Boolean,
    isTrash: Boolean,
    onMenu: () -> Unit,
    onSearch: () -> Unit,
    onToggleLayout: () -> Unit,
    onEmptyTrash: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    TopAppBar(
        title = { Text(title) },
        navigationIcon = { IconButton(onClick = onMenu) { Icon(Icons.Outlined.Menu, "Open menu") } },
        actions = {
            IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, "Search") }
            IconButton(onClick = onToggleLayout) {
                Icon(if (grid) Icons.Outlined.ViewAgenda else Icons.Outlined.GridView, if (grid) "List view" else "Grid view")
            }
            if (isTrash) {
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Empty Trash") },
                            leadingIcon = { Icon(Icons.Outlined.DeleteForever, null) },
                            onClick = { menu = false; onEmptyTrash() },
                        )
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionTopBar(
    count: Int,
    section: Section,
    allPinned: Boolean,
    anyReminder: Boolean,
    onClose: () -> Unit,
    onPin: (Boolean) -> Unit,
    onColor: () -> Unit,
    onLabel: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    onCopy: () -> Unit,
    onRemoveReminder: () -> Unit,
    onSelectAll: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Clear selection") } },
        title = { Text("$count") },
        actions = {
            if (section == Section.Trash) {
                IconButton(onClick = onRestore) { Icon(Icons.Outlined.RestoreFromTrash, "Restore") }
                IconButton(onClick = onDeleteForever) { Icon(Icons.Outlined.DeleteForever, "Delete forever") }
                IconButton(onClick = onSelectAll) { Icon(Icons.Outlined.SelectAll, "Select all") }
            } else {
            IconButton(onClick = { onPin(!allPinned) }) {
                Icon(if (allPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, if (allPinned) "Unpin" else "Pin")
            }
            IconButton(onClick = onColor) { Icon(Icons.Outlined.Palette, "Color") }
            IconButton(onClick = onLabel) { Icon(Icons.Outlined.Label, "Labels") }
            IconButton(onClick = onArchive) {
                if (section == Section.Archive) Icon(Icons.Outlined.Unarchive, "Unarchive")
                else Icon(Icons.Outlined.Archive, "Archive")
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Delete") }, leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                        onClick = { menu = false; onDelete() },
                    )
                    DropdownMenuItem(
                        text = { Text(if (count == 1) "Make a copy" else "Make copies") },
                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                        onClick = { menu = false; onCopy() },
                    )
                    if (anyReminder) {
                        DropdownMenuItem(
                            text = { Text("Remove reminder") },
                            leadingIcon = { Icon(Icons.Outlined.NotificationsOff, null) },
                            onClick = { menu = false; onRemoveReminder() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Select all") }, leadingIcon = { Icon(Icons.Outlined.SelectAll, null) },
                        onClick = { menu = false; onSelectAll() },
                    )
                }
            }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchTopBar(query: String, onQuery: (String) -> Unit, onBack: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TopAppBar(
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Close search") } },
        title = {
            Box(contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        "Search your notes",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
        },
        actions = {
            if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Outlined.Close, "Clear") }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun SearchContent(
    search: SearchState,
    results: List<NoteWithDetails>,
    labels: List<LabelEntity>,
    grid: Boolean,
    selection: Set<Long>,
    moveChecked: Boolean,
    onToggleType: (TypeFilter) -> Unit,
    onColor: (String?) -> Unit,
    onLabel: (Long?) -> Unit,
    onClick: (Long) -> Unit,
    onLongClick: (Long) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        // Filter chips are always visible so filters can be combined with text.
        FlowRow(
            Modifier.padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TypeFilter.entries.forEach { t ->
                FilterChip(
                    selected = t in search.types,
                    onClick = { onToggleType(t) },
                    label = { Text(t.label) },
                    leadingIcon = {
                        Icon(
                            when (t) {
                                TypeFilter.Reminders -> Icons.Outlined.Alarm
                                TypeFilter.Places -> Icons.Outlined.LocationOn
                                TypeFilter.Lists -> Icons.Outlined.CheckBox
                                TypeFilter.Images -> Icons.Outlined.Image
                            },
                            null, Modifier.size(18.dp),
                        )
                    },
                )
            }
            search.labelId?.let { id ->
                labels.firstOrNull { it.id == id }?.let { l ->
                    InputChip(
                        selected = true, onClick = { onLabel(null) }, label = { Text(l.name) },
                        trailingIcon = { Icon(Icons.Outlined.Close, "Remove", Modifier.size(InputChipDefaults.IconSize)) },
                    )
                }
            }
            search.color?.let { c ->
                InputChip(
                    selected = true, onClick = { onColor(null) }, label = { Text(NoteColor.of(c).displayName) },
                    trailingIcon = { Icon(Icons.Outlined.Close, "Remove", Modifier.size(InputChipDefaults.IconSize)) },
                )
            }
        }
        if (search.isIdle) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
                if (labels.isNotEmpty()) {
                    Text(
                        "Labels", style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        labels.forEach { l ->
                            FilterChip(
                                selected = false, onClick = { onLabel(l.id) }, label = { Text(l.name) },
                                leadingIcon = { Icon(Icons.Outlined.Label, null, Modifier.size(18.dp)) },
                            )
                        }
                    }
                }
                Text(
                    "Colors", style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                ColorSwatchRow(selected = null, onSelect = { onColor(it.name) }, includeDefault = true)
            }
        } else if (results.isEmpty()) {
            EmptyState(Icons.Outlined.SearchOff, "No matching notes")
        } else {
            NotesGrid(
                notes = results,
                section = Section.Archive, // plain, ungrouped
                grid = grid,
                selection = selection,
                moveChecked = moveChecked,
                onClick = onClick,
                onLongClick = onLongClick,
                onToggleItem = { _, _ -> },
            )
        }
    }
}

@Composable
private fun AppDrawer(
    section: Section,
    labels: List<LabelEntity>,
    onSelect: (Section) -> Unit,
    onEditLabels: () -> Unit,
    onOpenPlaces: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    ModalDrawerSheet(drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            Row(
                Modifier.padding(start = 16.dp, top = 20.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painterResource(R.drawable.ic_logo), contentDescription = null,
                    tint = androidx.compose.ui.graphics.Color.Unspecified,
                    modifier = Modifier.size(32.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "Keep going", style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface,
                )
            }
            val colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = androidx.compose.ui.graphics.Color.Transparent)
            NavigationDrawerItem(
                label = { Text("Notes") }, icon = { Icon(Icons.Outlined.Lightbulb, null) },
                selected = section == Section.Notes, onClick = { onSelect(Section.Notes) }, colors = colors,
            )
            NavigationDrawerItem(
                label = { Text("Reminders") }, icon = { Icon(Icons.Outlined.NotificationsNone, null) },
                selected = section == Section.Reminders, onClick = { onSelect(Section.Reminders) }, colors = colors,
            )
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Labels", style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onEditLabels) { Text("Edit") }
            }
            labels.forEach { l ->
                NavigationDrawerItem(
                    label = { Text(l.name) }, icon = { Icon(Icons.Outlined.Label, null) },
                    selected = (section as? Section.Label)?.id == l.id,
                    onClick = { onSelect(Section.Label(l.id, l.name)) }, colors = colors,
                )
            }
            NavigationDrawerItem(
                label = { Text(if (labels.isEmpty()) "Create new label" else "Edit labels") },
                icon = { Icon(if (labels.isEmpty()) Icons.Outlined.Add else Icons.Outlined.Edit, null) },
                selected = false, onClick = onEditLabels, colors = colors,
            )
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            NavigationDrawerItem(
                label = { Text("Archive") }, icon = { Icon(Icons.Outlined.Archive, null) },
                selected = section == Section.Archive, onClick = { onSelect(Section.Archive) }, colors = colors,
            )
            NavigationDrawerItem(
                label = { Text("Trash") }, icon = { Icon(Icons.Outlined.Delete, null) },
                selected = section == Section.Trash, onClick = { onSelect(Section.Trash) }, colors = colors,
            )
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            NavigationDrawerItem(
                label = { Text("Saved places") }, icon = { Icon(Icons.Outlined.Place, null) },
                selected = false, onClick = onOpenPlaces, colors = colors,
            )
            NavigationDrawerItem(
                label = { Text("Settings") }, icon = { Icon(Icons.Outlined.Settings, null) },
                selected = false, onClick = onOpenSettings, colors = colors,
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}
