package com.keepgoing.app.ui.editor

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.AddAlert
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.RemoveDone
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.keepgoing.app.data.ImageEntity
import com.keepgoing.app.data.NoteEntity
import com.keepgoing.app.data.RepeatMode
import com.keepgoing.app.reminders.NotificationHelper
import com.keepgoing.app.ui.common.ColorSheet
import com.keepgoing.app.ui.common.ConfirmDialog
import com.keepgoing.app.ui.common.Format
import com.keepgoing.app.ui.common.LabelSheet
import com.keepgoing.app.ui.common.appViewModel
import com.keepgoing.app.ui.reminder.ReminderSheet
import com.keepgoing.app.ui.theme.EditorTitleStyle
import com.keepgoing.app.ui.theme.NoteColor
import com.keepgoing.app.ui.theme.containerColor
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(onBack: () -> Unit) {
    val vm = appViewModel { c, h -> EditorViewModel(c, h) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val nd by vm.note.collectAsStateWithLifecycle()
    val labels by vm.labels.collectAsStateWithLifecycle()
    val places by vm.places.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val n: NoteEntity? = nd?.note
    val readOnly = n?.isTrashed == true

    val noteColor = NoteColor.of(n?.color ?: vm.draftColor)
    val bg by animateColorAsState(noteColor.containerColor(), label = "editor-bg")

    var showColor by remember { mutableStateOf(false) }
    var showLabels by remember { mutableStateOf(false) }
    var reminderTab by rememberSaveable { mutableStateOf<String?>(null) }
    var addMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var viewer by remember { mutableStateOf<ImageEntity?>(null) }
    var confirmDeleteForever by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    val bodyFocus = remember { FocusRequester() }

    // ---- Launchers ----
    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        vm.addImages(uris)
    }
    var cameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) vm.addImages(listOf(Uri.parse(uri)))
    }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !NotificationHelper.canNotify(context)) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun launchCamera() {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "photo_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        cameraUri = uri.toString()
        try { takePicture.launch(uri) } catch (_: ActivityNotFoundException) { }
    }

    fun openMaps(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) { }
    }

    LaunchedEffect(Unit) {
        vm.requestExact = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                    )
                }
            }
        }
        vm.messages.collect { msg ->
            launch {
                snackbar.currentSnackbarData?.dismiss()
                val r = snackbar.showSnackbar(msg.text, msg.actionLabel)
                if (r == SnackbarResult.ActionPerformed) msg.action?.invoke()
            }
        }
    }

    LaunchedEffect(vm.loaded) {
        if (!vm.loaded) return@LaunchedEffect
        if (vm.pickImageOnStart) {
            pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        if (vm.openReminderOnStart.isNotEmpty() && reminderTab == null) reminderTab = vm.openReminderOnStart
        if (vm.autoFocusBody) {
            vm.autoFocusBody = false
            runCatching { bodyFocus.requestFocus() }
        }
    }

    Scaffold(
        containerColor = bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                title = {},
                actions = {
                    if (readOnly) {
                        IconButton(onClick = { vm.restoreFromTrash() }) { Icon(Icons.Outlined.RestoreFromTrash, "Restore") }
                        IconButton(onClick = { confirmDeleteForever = true }) { Icon(Icons.Outlined.DeleteForever, "Delete forever") }
                    } else {
                        val pinned = n?.isPinned == true
                        IconButton(onClick = { vm.togglePin() }) {
                            Icon(if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, if (pinned) "Unpin" else "Pin")
                        }
                        IconButton(onClick = { reminderTab = if (n?.hasPlaceReminder == true) "place" else "time" }) {
                            Icon(Icons.Outlined.AddAlert, "Reminder")
                        }
                        IconButton(onClick = { vm.archive(onBack) }) {
                            if (n?.isArchived == true) Icon(Icons.Outlined.Unarchive, "Unarchive")
                            else Icon(Icons.Outlined.Archive, "Archive")
                        }
                    }
                },
            )
        },
        bottomBar = {
            Surface(color = bg) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().imePadding().height(52.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!readOnly) {
                        Box {
                            IconButton(onClick = { addMenu = true }) { Icon(Icons.Outlined.AddBox, "Add") }
                            DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Take photo") }, leadingIcon = { Icon(Icons.Outlined.PhotoCamera, null) },
                                    onClick = { addMenu = false; launchCamera() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Add image") }, leadingIcon = { Icon(Icons.Outlined.Image, null) },
                                    onClick = {
                                        addMenu = false
                                        pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (vm.isChecklist) "Hide checkboxes" else "Show checkboxes") },
                                    leadingIcon = { Icon(if (vm.isChecklist) Icons.Outlined.Notes else Icons.Outlined.CheckBox, null) },
                                    onClick = { addMenu = false; vm.toggleChecklist() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Location reminder") }, leadingIcon = { Icon(Icons.Outlined.LocationOn, null) },
                                    onClick = { addMenu = false; reminderTab = "place" },
                                )
                            }
                        }
                        IconButton(onClick = { showColor = true }) { Icon(Icons.Outlined.Palette, "Color") }
                    }
                    Text(
                        when {
                            readOnly -> "Can't edit in Trash"
                            n != null -> Format.edited(n.updatedAt)
                            else -> ""
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    if (!readOnly) {
                        Box {
                            IconButton(onClick = { moreMenu = true }) { Icon(Icons.Outlined.MoreVert, "More") }
                            DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Delete") }, leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                                    onClick = { moreMenu = false; vm.delete(onBack) },
                                )
                                DropdownMenuItem(
                                    text = { Text("Make a copy") }, leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                                    onClick = { moreMenu = false; vm.duplicate { } },
                                )
                                DropdownMenuItem(
                                    text = { Text("Send") }, leadingIcon = { Icon(Icons.Outlined.Share, null) },
                                    onClick = {
                                        moreMenu = false
                                        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                                            .putExtra(Intent.EXTRA_TEXT, vm.shareText())
                                            .putExtra(Intent.EXTRA_SUBJECT, vm.title)
                                        context.startActivity(Intent.createChooser(send, "Send note"))
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Labels") }, leadingIcon = { Icon(Icons.Outlined.Label, null) },
                                    onClick = { moreMenu = false; showLabels = true },
                                )
                                if (vm.isChecklist && vm.items.any { it.checked }) {
                                    DropdownMenuItem(
                                        text = { Text("Uncheck all items") }, leadingIcon = { Icon(Icons.Outlined.RemoveDone, null) },
                                        onClick = { moreMenu = false; vm.uncheckAll() },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete checked items") }, leadingIcon = { Icon(Icons.Outlined.DeleteSweep, null) },
                                        onClick = { moreMenu = false; vm.deleteChecked() },
                                    )
                                }
                                if (n?.hasPlaceReminder == true) {
                                    DropdownMenuItem(
                                        text = { Text("Directions in Google Maps") },
                                        leadingIcon = { Icon(Icons.Outlined.Directions, null) },
                                        onClick = {
                                            moreMenu = false
                                            openMaps(NotificationHelper.directionsUrl(n.placeLat!!, n.placeLng!!))
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (vm.missing) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("This note no longer exists", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            val images = nd?.images.orEmpty().sortedBy { it.createdAt }
            if (images.isNotEmpty()) ImagesBlock(images, onOpen = { viewer = it })

            PlainField(
                value = vm.title,
                onValueChange = vm::onTitleChange,
                placeholder = "Title",
                style = EditorTitleStyle,
                readOnly = readOnly,
                imeAction = ImeAction.Next,
                onImeAction = {
                    if (vm.isChecklist) vm.items.firstOrNull()?.let { vm.focusKey = it.key } ?: vm.addItemAtEnd()
                    else runCatching { bodyFocus.requestFocus() }
                },
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
            )

            if (vm.isChecklist) {
                ChecklistEditor(vm = vm, moveCheckedToBottom = settings.moveCheckedToBottom, readOnly = readOnly)
            } else {
                PlainField(
                    value = vm.content,
                    onValueChange = vm::onContentChange,
                    placeholder = "Note",
                    style = MaterialTheme.typography.bodyLarge,
                    readOnly = readOnly,
                    singleLine = false,
                    modifier = Modifier
                        .padding(start = 20.dp, end = 20.dp, top = 12.dp)
                        .heightIn(min = 120.dp)
                        .focusRequester(bodyFocus),
                )
            }

            val chip = n?.let { Format.reminderChip(it) }
            val noteLabels = nd?.labels.orEmpty()
            if (chip != null || noteLabels.isNotEmpty()) {
                FlowRow(
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (chip != null && n != null) {
                        AssistChip(
                            onClick = { if (!readOnly) reminderTab = if (n.hasPlaceReminder) "place" else "time" },
                            label = {
                                Text(chip, textDecoration = if (n.reminderFired) TextDecoration.LineThrough else null)
                            },
                            leadingIcon = {
                                Icon(
                                    when {
                                        n.hasPlaceReminder -> Icons.Outlined.LocationOn
                                        n.repeat != RepeatMode.None -> Icons.Outlined.Repeat
                                        else -> Icons.Outlined.Alarm
                                    },
                                    null, Modifier.size(AssistChipDefaults.IconSize),
                                )
                            },
                        )
                        if (n.hasPlaceReminder) {
                            AssistChip(
                                onClick = { openMaps(NotificationHelper.placeUrl(n.placeLat!!, n.placeLng!!)) },
                                label = { Text("Open in Maps") },
                                leadingIcon = { Icon(Icons.Outlined.Directions, null, Modifier.size(AssistChipDefaults.IconSize)) },
                            )
                        }
                    }
                    noteLabels.forEach { l ->
                        AssistChip(
                            onClick = { if (!readOnly) showLabels = true },
                            label = { Text(l.name) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(64.dp))
        }
    }

    if (showColor) {
        ColorSheet(selected = noteColor.name, onSelect = { vm.setColor(it.name) }, onDismiss = { showColor = false })
    }
    if (showLabels) {
        val current = nd?.labels.orEmpty().map { it.id }.toSet()
        LabelSheet(
            labels = labels,
            stateOf = { if (it in current) ToggleableState.On else ToggleableState.Off },
            onToggle = { id, add -> vm.setLabel(id, add) },
            onCreate = vm::createLabel,
            onDismiss = { showLabels = false },
        )
    }
    reminderTab?.let { tab ->
        ReminderSheet(
            note = n,
            initialTab = tab,
            settings = settings,
            savedPlaces = places,
            sharedPlace = vm.sharedPlace,
            onSetTime = { at, repeat ->
                ensureNotificationPermission()
                vm.setTimeReminder(at, repeat)
                reminderTab = null
            },
            onSetPlace = { place, trigger, radius, everyTime, save ->
                ensureNotificationPermission()
                vm.setPlaceReminder(place, trigger, radius, everyTime, save)
                reminderTab = null
            },
            onRemove = { vm.clearReminder(); reminderTab = null },
            onDismiss = { reminderTab = null },
        )
    }
    viewer?.let { img ->
        ImageViewer(
            image = img,
            readOnly = readOnly,
            onDelete = { vm.removeImage(img); viewer = null },
            onDismiss = { viewer = null },
        )
    }
    if (confirmDeleteForever) {
        ConfirmDialog(
            title = "Delete forever?",
            text = "This note will be permanently deleted.",
            confirm = "Delete",
            onConfirm = { vm.deleteForever(onBack) },
            onDismiss = { confirmDeleteForever = false },
        )
    }
}

@Composable
private fun PlainField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    style: androidx.compose.ui.text.TextStyle,
    readOnly: Boolean,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    imeAction: ImeAction = ImeAction.Default,
    onImeAction: () -> Unit = {},
) {
    val color = MaterialTheme.colorScheme.onSurface
    Box(modifier.fillMaxWidth()) {
        if (value.isEmpty()) {
            Text(placeholder, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
        }
        BasicTextField(
            value = value,
            onValueChange = { v ->
                // Title is single-line in spirit: Enter jumps to the body.
                if (imeAction == ImeAction.Next && v.contains('\n')) {
                    onValueChange(v.replace("\n", ""))
                    onImeAction()
                } else onValueChange(v)
            },
            readOnly = readOnly,
            singleLine = singleLine,
            textStyle = style.copy(color = color),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = imeAction),
            keyboardActions = KeyboardActions(onNext = { onImeAction() }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ChecklistEditor(vm: EditorViewModel, moveCheckedToBottom: Boolean, readOnly: Boolean) {
    val all = vm.items.toList()
    val open = if (moveCheckedToBottom) all.filter { !it.checked } else all
    val done = if (moveCheckedToBottom) all.filter { it.checked } else emptyList()
    var showDone by rememberSaveable { mutableStateOf(true) }

    Column(Modifier.padding(top = 8.dp)) {
        open.forEach { item ->
            androidx.compose.runtime.key(item.key) {
                ChecklistRow(item = item, vm = vm, readOnly = readOnly)
            }
        }
        if (!readOnly) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { vm.addItemAtEnd() }
                    .padding(start = 18.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Add, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(16.dp))
                Text("List item", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (done.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { showDone = !showDone }
                    .padding(start = 18.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (showDone) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(16.dp))
                Text(
                    if (done.size == 1) "1 checked item" else "${done.size} checked items",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AnimatedVisibility(showDone) {
                Column {
                    done.forEach { item ->
                        androidx.compose.runtime.key(item.key) {
                            ChecklistRow(item = item, vm = vm, readOnly = readOnly)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChecklistRow(item: EditorItem, vm: EditorViewModel, readOnly: Boolean) {
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    var tfv by remember { mutableStateOf(TextFieldValue(item.text, TextRange(item.text.length))) }
    if (tfv.text != item.text && !item.text.contains('\n')) {
        // External change (e.g. split on Enter) – keep the field in sync.
        tfv = TextFieldValue(item.text, TextRange(item.text.length))
    }
    LaunchedEffect(vm.focusKey) {
        if (vm.focusKey == item.key) {
            runCatching { focus.requestFocus() }
            vm.focusKey = null
        }
    }
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().padding(start = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = item.checked,
            onCheckedChange = if (readOnly) null else { c -> vm.onItemChecked(item.key, c) },
        )
        BasicTextField(
            value = tfv,
            onValueChange = { v ->
                if (v.text.contains('\n')) {
                    tfv = TextFieldValue(v.text.substringBefore('\n'))
                } else {
                    tfv = v
                }
                vm.onItemTextChange(item.key, v.text)
            },
            readOnly = readOnly,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = if (item.checked) dim else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (item.checked) TextDecoration.LineThrough else null,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { vm.onItemNext(item.key) }),
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 10.dp)
                .focusRequester(focus)
                .onFocusChanged { focused = it.isFocused }
                .onPreviewKeyEvent { e ->
                    if (e.type == KeyEventType.KeyDown && e.key == Key.Backspace && tfv.text.isEmpty() && !readOnly) {
                        vm.removeItem(item.key)
                        true
                    } else false
                },
        )
        if (focused && !readOnly) {
            IconButton(onClick = { vm.removeItem(item.key, focusPrevious = false) }) {
                Icon(Icons.Outlined.Close, "Delete item", tint = dim)
            }
        } else {
            Spacer(Modifier.size(48.dp))
        }
    }
}

@Composable
private fun ImagesBlock(images: List<ImageEntity>, onOpen: (ImageEntity) -> Unit) {
    if (images.size == 1) {
        AsyncImage(
            model = File(images[0].path),
            contentDescription = "Image",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).clickable { onOpen(images[0]) },
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            images.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    row.forEach { img ->
                        AsyncImage(
                            model = File(img.path),
                            contentDescription = "Image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).aspectRatio(1f).clickable { onOpen(img) },
                        )
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun ImageViewer(image: ImageEntity, readOnly: Boolean, onDelete: () -> Unit, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        val state = rememberTransformableState { zoom, pan, _ ->
            scale = (scale * zoom).coerceIn(1f, 5f)
            offset = if (scale > 1f) offset + pan else Offset.Zero
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AsyncImage(
                model = File(image.path),
                contentDescription = "Image",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y)
                    .transformable(state)
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = {
                            if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f
                        })
                    },
            )
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp)) {
                IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Close", tint = Color.White) }
                Spacer(Modifier.weight(1f))
                if (!readOnly) {
                    IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, "Delete image", tint = Color.White) }
                }
            }
        }
    }
}
