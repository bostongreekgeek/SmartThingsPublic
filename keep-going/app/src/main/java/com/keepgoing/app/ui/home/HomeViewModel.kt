package com.keepgoing.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.keepgoing.app.AppContainer
import com.keepgoing.app.data.AppSettings
import com.keepgoing.app.data.LabelEntity
import com.keepgoing.app.data.NoteWithDetails
import com.keepgoing.app.ui.common.UiMessage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface Section {
    data object Notes : Section
    data object Reminders : Section
    data class Label(val id: Long, val name: String) : Section
    data object Archive : Section
    data object Trash : Section
}

enum class TypeFilter(val label: String) { Reminders("Reminders"), Places("Places"), Lists("Lists"), Images("Images") }

data class SearchState(
    val query: String = "",
    val types: Set<TypeFilter> = emptySet(),
    val color: String? = null,
    val labelId: Long? = null,
) {
    val isIdle: Boolean get() = query.isBlank() && types.isEmpty() && color == null && labelId == null
}

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(container: AppContainer) : ViewModel() {
    private val repo = container.repository
    private val settingsRepo = container.settings

    private val _section = MutableStateFlow<Section>(Section.Notes)
    val section: StateFlow<Section> = _section

    val settings: StateFlow<AppSettings> =
        settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val labels: StateFlow<List<LabelEntity>> =
        repo.observeLabels().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** null while loading. */
    val notes: StateFlow<List<NoteWithDetails>?> = _section.flatMapLatest { s ->
        when (s) {
            Section.Notes -> repo.observeActive()
            Section.Reminders -> repo.observeReminders()
            is Section.Label -> repo.observeByLabel(s.id)
            Section.Archive -> repo.observeArchived()
            Section.Trash -> repo.observeTrashed()
        }
    }.map<List<NoteWithDetails>, List<NoteWithDetails>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _searchActive = MutableStateFlow(false)
    val searchActive: StateFlow<Boolean> = _searchActive
    private val _search = MutableStateFlow(SearchState())
    val search: StateFlow<SearchState> = _search

    val searchResults: StateFlow<List<NoteWithDetails>> =
        combine(repo.observeSearchable(), _search) { all, s ->
            if (s.isIdle) emptyList() else all.filter { matches(it, s) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selection = MutableStateFlow<Set<Long>>(emptySet())
    val selection: StateFlow<Set<Long>> = _selection

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()
    val externalMessages = container.messages.receiveAsFlow()

    init {
        // If the label we're viewing is deleted or renamed, keep the section in sync.
        viewModelScope.launch {
            labels.collect { list ->
                val s = _section.value
                if (s is Section.Label) {
                    val l = list.firstOrNull { it.id == s.id }
                    if (l == null) _section.value = Section.Notes
                    else if (l.name != s.name) _section.value = Section.Label(l.id, l.name)
                }
            }
        }
    }

    fun setSection(s: Section) {
        _selection.value = emptySet()
        _section.value = s
    }

    // ----- Search -----
    fun openSearch() { _searchActive.value = true; _selection.value = emptySet() }
    fun closeSearch() { _searchActive.value = false; _search.value = SearchState() }
    fun setQuery(q: String) = _search.update { it.copy(query = q) }
    fun toggleType(t: TypeFilter) = _search.update { it.copy(types = if (t in it.types) it.types - t else it.types + t) }
    fun setColorFilter(c: String?) = _search.update { it.copy(color = c) }
    fun setLabelFilter(id: Long?) = _search.update { it.copy(labelId = id) }

    private fun matches(nd: NoteWithDetails, s: SearchState): Boolean {
        val n = nd.note
        if (TypeFilter.Reminders in s.types && !n.hasTimeReminder) return false
        if (TypeFilter.Places in s.types && !n.hasPlaceReminder) return false
        if (TypeFilter.Lists in s.types && !n.isChecklist) return false
        if (TypeFilter.Images in s.types && nd.images.isEmpty()) return false
        if (s.color != null && n.color != s.color) return false
        if (s.labelId != null && nd.labels.none { it.id == s.labelId }) return false
        val q = s.query.trim()
        if (q.isEmpty()) return true
        return n.title.contains(q, true) || n.content.contains(q, true) ||
            nd.items.any { it.text.contains(q, true) } ||
            nd.labels.any { it.name.contains(q, true) } ||
            (n.placeName?.contains(q, true) == true) || (n.placeAddress?.contains(q, true) == true)
    }

    // ----- Selection -----
    fun toggleSelect(id: Long) = _selection.update { if (id in it) it - id else it + id }
    fun clearSelection() { _selection.value = emptySet() }
    fun selectAll(ids: List<Long>) { _selection.value = ids.toSet() }

    private fun takeSelection(): List<Long> = _selection.value.toList().also { _selection.value = emptySet() }

    fun pinSelected(pinned: Boolean) = viewModelScope.launch { repo.setPinned(takeSelection(), pinned) }

    fun archiveSelected(archive: Boolean) = viewModelScope.launch {
        val ids = takeSelection()
        repo.setArchived(ids, archive)
        val what = if (ids.size == 1) "Note" else "${ids.size} notes"
        _messages.emit(
            UiMessage(if (archive) "$what archived" else "$what unarchived", "Undo") { repo.setArchived(ids, !archive) }
        )
    }

    fun trashSelected() = viewModelScope.launch {
        val ids = takeSelection()
        repo.trash(ids)
        val what = if (ids.size == 1) "Note moved" else "${ids.size} notes moved"
        _messages.emit(UiMessage("$what to Trash", "Undo") { repo.restore(ids) })
    }

    fun restoreSelected() = viewModelScope.launch {
        val ids = takeSelection()
        repo.restore(ids)
        _messages.emit(UiMessage(if (ids.size == 1) "Note restored" else "${ids.size} notes restored"))
    }

    fun deleteSelectedForever() = viewModelScope.launch {
        val ids = takeSelection()
        repo.deleteForever(ids)
        _messages.emit(UiMessage(if (ids.size == 1) "Note deleted" else "${ids.size} notes deleted"))
    }

    fun colorSelected(color: String) = viewModelScope.launch { repo.setColor(_selection.value.toList(), color) }

    fun copySelected() = viewModelScope.launch {
        takeSelection().forEach { repo.duplicate(it) }
        _messages.emit(UiMessage("Copy created"))
    }

    fun setLabelOnSelection(labelId: Long, add: Boolean) = viewModelScope.launch {
        val ids = _selection.value.toList()
        if (add) repo.addLabelToNotes(ids, labelId) else repo.removeLabelFromNotes(ids, labelId)
    }

    fun createLabelForSelection(name: String) = viewModelScope.launch {
        val id = repo.createLabel(name)
        if (id > 0) repo.addLabelToNotes(_selection.value.toList(), id)
    }

    fun removeReminderSelected() = viewModelScope.launch { repo.clearReminder(takeSelection()) }

    fun emptyTrash() = viewModelScope.launch {
        repo.emptyTrash()
        _messages.emit(UiMessage("Trash emptied"))
    }

    fun toggleItem(itemId: Long, checked: Boolean) = viewModelScope.launch { repo.setItemChecked(itemId, checked) }

    fun runAction(action: suspend () -> Unit) = viewModelScope.launch { action() }

    fun toggleLayout() = viewModelScope.launch { settingsRepo.setGridLayout(!settings.value.gridLayout) }

    fun createLabel(name: String, then: (Long) -> Unit = {}) = viewModelScope.launch {
        val id = repo.createLabel(name)
        if (id > 0) then(id)
    }
}
