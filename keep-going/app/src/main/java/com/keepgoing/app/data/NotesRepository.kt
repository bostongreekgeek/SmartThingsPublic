package com.keepgoing.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.keepgoing.app.reminders.GeofenceResult
import com.keepgoing.app.reminders.ReminderCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

class NotesRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val reminders: ReminderCoordinator,
) {
    private val notes = db.notes()
    private val labels = db.labels()
    private val places = db.places()

    // ---------- Observation ----------
    fun observeActive(): Flow<List<NoteWithDetails>> = notes.observeActive()
    fun observeArchived(): Flow<List<NoteWithDetails>> = notes.observeArchived()
    fun observeTrashed(): Flow<List<NoteWithDetails>> = notes.observeTrashed()
    fun observeReminders(): Flow<List<NoteWithDetails>> = notes.observeReminders()
    fun observeByLabel(labelId: Long): Flow<List<NoteWithDetails>> = notes.observeByLabel(labelId)
    fun observeSearchable(): Flow<List<NoteWithDetails>> = notes.observeSearchable()
    fun observeNote(id: Long): Flow<NoteWithDetails?> = notes.observeNote(id)
    fun observeLabels(): Flow<List<LabelEntity>> = labels.observeAll()
    fun observePlaces(): Flow<List<SavedPlaceEntity>> = places.observeAll()

    suspend fun getNote(id: Long): NoteWithDetails? = notes.getNote(id)

    // ---------- Create / update ----------
    suspend fun createNote(
        note: NoteEntity,
        items: List<ChecklistItemEntity> = emptyList(),
        labelIds: List<Long> = emptyList(),
    ): Long = db.withTransaction {
        val now = System.currentTimeMillis()
        val order = maxOf(now, (notes.maxSortOrder() ?: 0L) + 1)
        val id = notes.insert(note.copy(id = 0, createdAt = now, updatedAt = now, sortOrder = order))
        notes.replaceItems(id, items)
        notes.replaceLabels(id, labelIds)
        id
    }

    /** Saves the editable content of a note without clobbering reminder state written elsewhere. */
    suspend fun updateContent(
        id: Long,
        title: String,
        content: String,
        isChecklist: Boolean,
        items: List<ChecklistItemEntity>,
    ) = db.withTransaction {
        val current = notes.getEntity(id) ?: return@withTransaction
        val existingItems = notes.getNote(id)?.sortedItems.orEmpty()
        val changed = current.title != title || current.content != content ||
            current.isChecklist != isChecklist ||
            existingItems.map { it.text to it.checked } != items.map { it.text to it.checked }
        if (!changed) return@withTransaction
        notes.update(
            current.copy(
                title = title, content = content, isChecklist = isChecklist,
                updatedAt = System.currentTimeMillis(),
            )
        )
        notes.replaceItems(id, items)
    }

    suspend fun setItemChecked(itemId: Long, checked: Boolean) = notes.setItemChecked(itemId, checked)

    suspend fun setPinned(ids: List<Long>, pinned: Boolean) = notes.setPinned(ids, pinned, now())
    suspend fun setArchived(ids: List<Long>, archived: Boolean) = notes.setArchived(ids, archived, now())
    suspend fun setColor(ids: List<Long>, color: String) = notes.setColor(ids, color, now())

    suspend fun trash(ids: List<Long>) {
        notes.setTrashed(ids, true, now())
        ids.forEach { reminders.cancel(it) }
    }

    suspend fun restore(ids: List<Long>) {
        notes.setTrashed(ids, false, now())
        notes.getEntities(ids).forEach { reminders.sync(it) }
    }

    suspend fun deleteForever(ids: List<Long>) {
        if (ids.isEmpty()) return
        val images = notes.imagesFor(ids)
        ids.forEach { reminders.cancel(it) }
        notes.deleteForever(ids)
        withContext(Dispatchers.IO) { images.forEach { File(it.path).delete() } }
    }

    suspend fun emptyTrash() = deleteForever(notes.trashedIds())

    suspend fun purgeOldTrash() = deleteForever(notes.trashedBefore(now() - TimeUnit.DAYS.toMillis(7)))

    suspend fun duplicate(id: Long): Long? {
        val src = notes.getNote(id) ?: return null
        val newId = createNote(
            src.note.copy(id = 0, isPinned = false, isArchived = false, isTrashed = false).withoutReminder(),
            src.sortedItems,
            src.labels.map { it.id },
        )
        // Copy images so the copy is independent of the original.
        withContext(Dispatchers.IO) {
            src.images.forEach { img ->
                val f = File(img.path)
                if (f.exists()) {
                    val dst = newImageFile(f.extension.ifBlank { "jpg" })
                    f.copyTo(dst, overwrite = true)
                    notes.insertImage(ImageEntity(noteId = newId, path = dst.absolutePath))
                }
            }
        }
        return newId
    }

    // ---------- Labels ----------
    suspend fun setLabels(noteId: Long, labelIds: List<Long>) {
        notes.replaceLabels(noteId, labelIds)
        touch(noteId)
    }

    suspend fun addLabelToNotes(noteIds: List<Long>, labelId: Long) =
        notes.addLabels(noteIds.map { NoteLabelCrossRef(it, labelId) })

    suspend fun removeLabelFromNotes(noteIds: List<Long>, labelId: Long) = notes.removeLabel(noteIds, labelId)

    /** Returns the id of the label with this name, creating it if needed. */
    suspend fun createLabel(name: String): Long {
        val clean = name.trim()
        labels.findByName(clean)?.let { return it.id }
        val id = labels.insert(LabelEntity(name = clean))
        return if (id > 0) id else labels.findByName(clean)?.id ?: -1
    }

    suspend fun renameLabel(id: Long, name: String): Boolean {
        val clean = name.trim()
        if (clean.isEmpty()) return false
        val existing = labels.findByName(clean)
        if (existing != null && existing.id != id) return false
        labels.rename(id, clean)
        return true
    }

    suspend fun deleteLabel(id: Long) = labels.delete(id)

    // ---------- Saved places ----------
    suspend fun savePlace(place: SavedPlaceEntity): Long = places.upsert(place)
    suspend fun deletePlace(id: Long) = places.delete(id)

    // ---------- Reminders ----------
    suspend fun setTimeReminder(id: Long, at: Long, repeat: RepeatMode) {
        val n = notes.getEntity(id) ?: return
        val updated = n.withoutReminder().copy(reminderAt = at, reminderRepeat = repeat.name, updatedAt = now())
        notes.update(updated)
        reminders.sync(updated)
    }

    suspend fun setPlaceReminder(
        id: Long,
        place: Place,
        trigger: PlaceTrigger,
        radius: Float,
        everyTime: Boolean,
    ): GeofenceResult {
        val n = notes.getEntity(id) ?: return GeofenceResult.Error
        val updated = n.withoutReminder().copy(
            placeName = place.name, placeAddress = place.address,
            placeLat = place.lat, placeLng = place.lng, placeRadius = radius,
            placeTrigger = trigger.name, placeEveryTime = everyTime, updatedAt = now(),
        )
        notes.update(updated)
        return reminders.sync(updated)
    }

    suspend fun clearReminder(ids: List<Long>) {
        notes.getEntities(ids).forEach { n ->
            reminders.cancel(n.id)
            notes.update(n.withoutReminder().copy(updatedAt = now()))
        }
    }

    suspend fun markReminderFired(id: Long) {
        val n = notes.getEntity(id) ?: return
        notes.update(n.copy(reminderFired = true))
        reminders.cancel(id)
    }

    suspend fun snooze(id: Long, minutes: Int) {
        val n = notes.getEntity(id) ?: return
        val updated = n.copy(
            reminderAt = now() + TimeUnit.MINUTES.toMillis(minutes.toLong()),
            reminderFired = false,
        )
        notes.update(updated)
        reminders.sync(updated)
    }

    /** Re-arm a location reminder after it fired ("Remind me next time"). */
    suspend fun rearmPlace(id: Long): GeofenceResult {
        val n = notes.getEntity(id) ?: return GeofenceResult.Error
        val updated = n.copy(reminderFired = false)
        notes.update(updated)
        return reminders.sync(updated)
    }

    /** Called after a repeating time reminder fires. */
    suspend fun advanceRepeating(id: Long, nextAt: Long) {
        val n = notes.getEntity(id) ?: return
        val updated = n.copy(reminderAt = nextAt, reminderFired = false)
        notes.update(updated)
        reminders.sync(updated)
    }

    suspend fun rescheduleAll() {
        notes.pendingReminders().forEach { reminders.sync(it) }
    }

    // ---------- Images ----------
    suspend fun addImage(noteId: Long, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val type = context.contentResolver.getType(uri).orEmpty()
            val ext = when {
                type.endsWith("png") -> "png"
                type.endsWith("webp") -> "webp"
                type.endsWith("gif") -> "gif"
                else -> "jpg"
            }
            val dst = newImageFile(ext)
            context.contentResolver.openInputStream(uri)!!.use { input ->
                dst.outputStream().use { input.copyTo(it) }
            }
            notes.insertImage(ImageEntity(noteId = noteId, path = dst.absolutePath))
            touch(noteId)
            true
        }.getOrDefault(false)
    }

    suspend fun removeImage(image: ImageEntity) {
        notes.deleteImage(image.id)
        withContext(Dispatchers.IO) { File(image.path).delete() }
    }

    private fun newImageFile(ext: String): File {
        val dir = File(context.filesDir, "images").apply { mkdirs() }
        return File(dir, "${UUID.randomUUID()}.$ext")
    }

    private suspend fun touch(noteId: Long) {
        notes.getEntity(noteId)?.let { notes.update(it.copy(updatedAt = now())) }
    }

    private fun now() = System.currentTimeMillis()
}
