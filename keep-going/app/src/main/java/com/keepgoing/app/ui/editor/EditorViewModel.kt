package com.keepgoing.app.ui.editor

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.keepgoing.app.AppContainer
import com.keepgoing.app.data.AppSettings
import com.keepgoing.app.data.ChecklistItemEntity
import com.keepgoing.app.data.ImageEntity
import com.keepgoing.app.data.LabelEntity
import com.keepgoing.app.data.NoteEntity
import com.keepgoing.app.data.NoteWithDetails
import com.keepgoing.app.data.Place
import com.keepgoing.app.data.PlaceTrigger
import com.keepgoing.app.data.RepeatMode
import com.keepgoing.app.data.SavedPlaceEntity
import com.keepgoing.app.reminders.GeofenceResult
import com.keepgoing.app.ui.common.UiMessage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong

/** A checklist row being edited. [key] is stable for the lifetime of the editor. */
data class EditorItem(val key: Long, val text: String, val checked: Boolean)

@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModel(
    private val container: AppContainer,
    private val handle: SavedStateHandle,
) : ViewModel() {
    private val repo = container.repository

    var noteId by mutableLongStateOf(handle.get<Long>("id") ?: -1L)
        private set
    private val initialType: String = handle.get<String>("type") ?: "text"
    private val presetLabel: Long = handle.get<Long>("label") ?: -1L

    /** "place" / "time" when the reminder sheet should open immediately. */
    val openReminderOnStart: String = handle.get<String>("reminder").orEmpty()
    val pickImageOnStart: Boolean = initialType == "image" && noteId <= 0

    var title by mutableStateOf("")
        private set
    var content by mutableStateOf("")
        private set
    var isChecklist by mutableStateOf(false)
        private set
    val items = mutableStateListOf<EditorItem>()
    var loaded by mutableStateOf(false)
        private set
    var missing by mutableStateOf(false)
        private set

    /** Key of the checklist row that should take focus (after Enter, add, delete…). */
    var focusKey by mutableStateOf<Long?>(null)
    /** Focus the body of a brand-new text note. */
    var autoFocusBody by mutableStateOf(false)

    private val keys = AtomicLong(1)
    private val saveMutex = Mutex()
    private var saveJob: Job? = null
    private var dirty = false

    val sharedPlace: Place? = container.pendingSharedPlace.also { container.pendingSharedPlace = null }

    val note: StateFlow<NoteWithDetails?> = snapshotFlow { noteId }
        .flatMapLatest { if (it > 0) repo.observeNote(it) else flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val labels: StateFlow<List<LabelEntity>> =
        repo.observeLabels().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val places: StateFlow<List<SavedPlaceEntity>> =
        repo.observePlaces().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val settings: StateFlow<AppSettings> =
        container.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    /** Draft color/pin for a note not yet in the database. */
    var draftColor by mutableStateOf("Default")
        private set

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        if (noteId > 0) {
            val nd = repo.getNote(noteId)
            if (nd == null) {
                missing = true
            } else {
                title = nd.note.title
                content = nd.note.content
                isChecklist = nd.note.isChecklist
                items.clear()
                items.addAll(nd.sortedItems.map { EditorItem(keys.getAndIncrement(), it.text, it.checked) })
                if (isChecklist && items.isEmpty()) addItemAtEnd()
            }
        } else {
            isChecklist = initialType == "list"
            if (isChecklist) {
                addItemAtEnd()
            } else if (!pickImageOnStart && openReminderOnStart.isEmpty()) {
                autoFocusBody = true
            }
        }
        loaded = true
    }

    val isReadOnly: Boolean get() = note.value?.note?.isTrashed == true

    // ---------------- Text editing ----------------

    fun onTitleChange(v: String) { title = v; markDirty() }
    fun onContentChange(v: String) { content = v; markDirty() }

    fun onItemTextChange(key: Long, value: String) {
        val idx = items.indexOfFirst { it.key == key }
        if (idx < 0) return
        if (value.contains('\n')) {
            // Enter pressed or multi-line paste: split into separate rows.
            val parts = value.split('\n')
            items[idx] = items[idx].copy(text = parts.first())
            var insertAt = idx + 1
            var lastKey = key
            parts.drop(1).forEach { p ->
                val item = EditorItem(keys.getAndIncrement(), p, false)
                items.add(insertAt++, item)
                lastKey = item.key
            }
            focusKey = lastKey
        } else {
            items[idx] = items[idx].copy(text = value)
        }
        markDirty()
    }

    fun onItemNext(key: Long) {
        val idx = items.indexOfFirst { it.key == key }
        val item = EditorItem(keys.getAndIncrement(), "", false)
        if (idx < 0) items.add(item) else items.add(idx + 1, item)
        focusKey = item.key
        markDirty()
    }

    fun addItemAtEnd() {
        val item = EditorItem(keys.getAndIncrement(), "", false)
        val newAtBottom = settings.value.newItemsAtBottom
        if (newAtBottom) {
            // Insert after the last unchecked item so it appears at the end of the open list.
            val lastOpen = items.indexOfLast { !it.checked }
            items.add(if (lastOpen < 0) 0 else lastOpen + 1, item)
        } else {
            items.add(0, item)
        }
        focusKey = item.key
        markDirty()
    }

    fun onItemChecked(key: Long, checked: Boolean) {
        val idx = items.indexOfFirst { it.key == key }
        if (idx < 0) return
        items[idx] = items[idx].copy(checked = checked)
        markDirty()
    }

    /** Remove a row; returns focus to the previous visible row. */
    fun removeItem(key: Long, focusPrevious: Boolean = true) {
        val idx = items.indexOfFirst { it.key == key }
        if (idx < 0) return
        val removed = items.removeAt(idx)
        if (focusPrevious) {
            focusKey = items.take(idx).lastOrNull { it.checked == removed.checked }?.key
        }
        markDirty()
    }

    fun moveItem(from: Int, to: Int) {
        if (from == to || from !in items.indices || to !in items.indices) return
        val it = items.removeAt(from)
        items.add(to, it)
        markDirty()
    }

    fun uncheckAll() {
        for (i in items.indices) if (items[i].checked) items[i] = items[i].copy(checked = false)
        markDirty()
    }

    fun deleteChecked() {
        items.removeAll { it.checked }
        markDirty()
    }

    fun toggleChecklist() {
        if (isChecklist) {
            content = items.filter { it.text.isNotBlank() }.joinToString("\n") { it.text }
            items.clear()
            isChecklist = false
        } else {
            items.clear()
            val lines = content.lines().map { it.trim().removePrefix("- ").removePrefix("* ").removePrefix("☐ ") }
                .filter { it.isNotBlank() }
            lines.forEach { items.add(EditorItem(keys.getAndIncrement(), it, false)) }
            if (items.isEmpty()) addItemAtEnd() else focusKey = null
            content = ""
            isChecklist = true
        }
        markDirty()
    }

    // ---------------- Persistence ----------------

    private fun markDirty() {
        if (isReadOnly) return
        dirty = true
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(450)
            persist()
        }
    }

    private fun hasContent(): Boolean =
        title.isNotBlank() || content.isNotBlank() || items.any { it.text.isNotBlank() }

    private fun itemEntities(): List<ChecklistItemEntity> =
        if (!isChecklist) emptyList()
        else items.filter { it.text.isNotBlank() }
            .mapIndexed { i, it -> ChecklistItemEntity(noteId = 0, text = it.text, checked = it.checked, position = i) }

    private suspend fun persist() {
        saveMutex.withLock {
            if (!dirty) return
            dirty = false
            if (noteId <= 0) {
                if (hasContent()) createNow()
            } else {
                repo.updateContent(noteId, title, content, isChecklist, itemEntities())
            }
        }
    }

    private suspend fun createNow(): Long {
        val id = repo.createNote(
            NoteEntity(title = title, content = content, isChecklist = isChecklist, color = draftColor),
            itemEntities(),
            listOfNotNull(presetLabel.takeIf { it > 0 }),
        )
        noteId = id
        handle["id"] = id
        return id
    }

    /** Make sure the note exists in the database (e.g. before adding an image or a reminder). */
    suspend fun ensureCreated(): Long = saveMutex.withLock {
        if (noteId > 0) noteId else createNow()
    }

    override fun onCleared() {
        saveJob?.cancel()
        val t = title
        val c = content
        val list = isChecklist
        val its = itemEntities()
        val empty = !hasContent()
        val nd = note.value
        val readOnly = isReadOnly
        container.appScope.launch {
            if (readOnly) return@launch
            // Take the save lock so an in-flight autosave can't race us into a duplicate note.
            saveMutex.withLock {
                val id = noteId
                if (id > 0) {
                    if (dirty) repo.updateContent(id, t, c, list, its)
                    dirty = false
                    val hasExtras = nd != null && (nd.images.isNotEmpty() || nd.note.hasReminder || nd.labels.isNotEmpty())
                    if (empty && !hasExtras) {
                        repo.deleteForever(listOf(id))
                        container.messages.trySend(UiMessage("Empty note discarded"))
                    }
                } else if (!empty) {
                    repo.createNote(
                        NoteEntity(title = t, content = c, isChecklist = list, color = draftColor), its,
                        listOfNotNull(presetLabel.takeIf { it > 0 }),
                    )
                }
            }
        }
        super.onCleared()
    }

    // ---------------- Note-level actions ----------------

    fun setColor(color: String) = viewModelScope.launch {
        if (noteId <= 0 && !hasContent()) {
            draftColor = color
        } else {
            val id = ensureCreated()
            repo.setColor(listOf(id), color)
        }
        draftColor = color
    }

    fun togglePin() = viewModelScope.launch {
        val id = ensureCreated()
        val pinned = note.value?.note?.isPinned ?: false
        repo.setPinned(listOf(id), !pinned)
    }

    fun archive(onDone: () -> Unit) = viewModelScope.launch {
        val id = ensureCreated()
        persistNow()
        val archived = note.value?.note?.isArchived ?: false
        repo.setArchived(listOf(id), !archived)
        container.messages.trySend(
            UiMessage(if (archived) "Note unarchived" else "Note archived", "Undo") {
                repo.setArchived(listOf(id), archived)
            }
        )
        onDone()
    }

    fun delete(onDone: () -> Unit) = viewModelScope.launch {
        if (noteId <= 0) { onDone(); return@launch }
        persistNow()
        val id = noteId
        repo.trash(listOf(id))
        container.messages.trySend(UiMessage("Note moved to Trash", "Undo") { repo.restore(listOf(id)) })
        onDone()
    }

    fun restoreFromTrash() = viewModelScope.launch {
        if (noteId > 0) repo.restore(listOf(noteId))
    }

    fun deleteForever(onDone: () -> Unit) = viewModelScope.launch {
        if (noteId > 0) repo.deleteForever(listOf(noteId))
        noteId = -1
        title = ""; content = ""; items.clear()
        onDone()
    }

    fun duplicate(onDone: (Long) -> Unit) = viewModelScope.launch {
        val id = ensureCreated()
        persistNow()
        repo.duplicate(id)?.let {
            _messages.emit(UiMessage("Copy created"))
            onDone(it)
        }
    }

    private suspend fun persistNow() {
        saveJob?.cancel()
        dirty = true
        persist()
    }

    fun setLabel(labelId: Long, add: Boolean) = viewModelScope.launch {
        val id = ensureCreated()
        val current = note.value?.labels?.map { it.id }.orEmpty().toMutableSet()
        if (add) current += labelId else current -= labelId
        repo.setLabels(id, current.toList())
    }

    fun createLabel(name: String) = viewModelScope.launch {
        val labelId = repo.createLabel(name)
        if (labelId > 0) setLabel(labelId, true)
    }

    fun addImages(uris: List<Uri>) = viewModelScope.launch {
        if (uris.isEmpty()) return@launch
        val id = ensureCreated()
        var failed = 0
        uris.forEach { if (!repo.addImage(id, it)) failed++ }
        if (failed > 0) _messages.emit(UiMessage("Couldn't add $failed image${if (failed > 1) "s" else ""}"))
    }

    fun removeImage(image: ImageEntity) = viewModelScope.launch { repo.removeImage(image) }

    // ---------------- Reminders ----------------

    fun setTimeReminder(at: Long, repeat: RepeatMode) = viewModelScope.launch {
        val id = ensureCreated()
        repo.setTimeReminder(id, at, repeat)
        if (!container.reminders.canScheduleExact()) {
            _messages.emit(UiMessage("Allow alarms & reminders so this fires right on time", "Allow") { requestExact() })
        }
    }

    /** Set by the screen; opens the exact-alarm settings page. */
    var requestExact: suspend () -> Unit = {}

    fun setPlaceReminder(place: Place, trigger: PlaceTrigger, radius: Float, everyTime: Boolean, savePlace: Boolean) =
        viewModelScope.launch {
            val id = ensureCreated()
            if (savePlace) {
                repo.savePlace(SavedPlaceEntity(name = place.name, address = place.address, lat = place.lat, lng = place.lng))
            }
            val result = repo.setPlaceReminder(id, place, trigger, radius, everyTime)
            val msg = when (result) {
                GeofenceResult.Ok, GeofenceResult.NotNeeded -> null
                GeofenceResult.NoPermission -> "Location permission \"Allow all the time\" is needed for place reminders"
                GeofenceResult.LocationOff -> "Turn on Location (and Google Location Accuracy) so place reminders can work"
                GeofenceResult.TooMany -> "Too many active place reminders. Remove some and try again."
                GeofenceResult.Error -> "Couldn't set the place reminder. Please try again."
            }
            msg?.let { _messages.emit(UiMessage(it)) }
        }

    fun clearReminder() = viewModelScope.launch {
        if (noteId > 0) repo.clearReminder(listOf(noteId))
    }

    fun shareText(): String = buildString {
        if (title.isNotBlank()) appendLine(title)
        if (isChecklist) {
            items.filter { it.text.isNotBlank() }.forEach { appendLine((if (it.checked) "☑ " else "☐ ") + it.text) }
        } else if (content.isNotBlank()) {
            if (title.isNotBlank()) appendLine()
            append(content)
        }
    }.trim()
}
