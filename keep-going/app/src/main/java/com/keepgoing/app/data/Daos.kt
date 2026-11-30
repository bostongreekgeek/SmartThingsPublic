package com.keepgoing.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
abstract class NoteDao {

    @Transaction
    @Query("SELECT * FROM notes WHERE isTrashed = 0 AND isArchived = 0 ORDER BY isPinned DESC, sortOrder DESC")
    abstract fun observeActive(): Flow<List<NoteWithDetails>>

    @Transaction
    @Query("SELECT * FROM notes WHERE isTrashed = 0 AND isArchived = 1 ORDER BY isPinned DESC, sortOrder DESC")
    abstract fun observeArchived(): Flow<List<NoteWithDetails>>

    @Transaction
    @Query("SELECT * FROM notes WHERE isTrashed = 1 ORDER BY trashedAt DESC")
    abstract fun observeTrashed(): Flow<List<NoteWithDetails>>

    @Transaction
    @Query(
        "SELECT * FROM notes WHERE isTrashed = 0 AND (reminderAt IS NOT NULL OR placeLat IS NOT NULL) " +
            "ORDER BY reminderFired ASC, CASE WHEN reminderAt IS NULL THEN 1 ELSE 0 END, reminderAt ASC, sortOrder DESC"
    )
    abstract fun observeReminders(): Flow<List<NoteWithDetails>>

    @Transaction
    @Query(
        "SELECT notes.* FROM notes INNER JOIN note_labels ON notes.id = note_labels.noteId " +
            "WHERE note_labels.labelId = :labelId AND notes.isTrashed = 0 ORDER BY notes.isPinned DESC, notes.sortOrder DESC"
    )
    abstract fun observeByLabel(labelId: Long): Flow<List<NoteWithDetails>>

    @Transaction
    @Query("SELECT * FROM notes WHERE isTrashed = 0 ORDER BY isArchived ASC, updatedAt DESC")
    abstract fun observeSearchable(): Flow<List<NoteWithDetails>>

    @Transaction
    @Query("SELECT * FROM notes WHERE id = :id")
    abstract fun observeNote(id: Long): Flow<NoteWithDetails?>

    @Transaction
    @Query("SELECT * FROM notes WHERE id = :id")
    abstract suspend fun getNote(id: Long): NoteWithDetails?

    @Transaction
    @Query("SELECT * FROM notes WHERE isTrashed = 0")
    abstract suspend fun allNotNotTrashed(): List<NoteWithDetails>

    @Query("SELECT * FROM notes WHERE id = :id")
    abstract suspend fun getEntity(id: Long): NoteEntity?

    @Query("SELECT * FROM notes WHERE id IN (:ids)")
    abstract suspend fun getEntities(ids: List<Long>): List<NoteEntity>

    @Insert
    abstract suspend fun insert(note: NoteEntity): Long

    @Update
    abstract suspend fun update(note: NoteEntity)

    @Query("UPDATE notes SET isPinned = :pinned, isArchived = CASE WHEN :pinned THEN 0 ELSE isArchived END, updatedAt = :now WHERE id IN (:ids)")
    abstract suspend fun setPinned(ids: List<Long>, pinned: Boolean, now: Long)

    @Query("UPDATE notes SET isArchived = :archived, isPinned = CASE WHEN :archived THEN 0 ELSE isPinned END, updatedAt = :now WHERE id IN (:ids)")
    abstract suspend fun setArchived(ids: List<Long>, archived: Boolean, now: Long)

    @Query("UPDATE notes SET isTrashed = :trashed, trashedAt = CASE WHEN :trashed THEN :now ELSE NULL END WHERE id IN (:ids)")
    abstract suspend fun setTrashed(ids: List<Long>, trashed: Boolean, now: Long)

    @Query("UPDATE notes SET color = :color, updatedAt = :now WHERE id IN (:ids)")
    abstract suspend fun setColor(ids: List<Long>, color: String, now: Long)

    @Query("DELETE FROM notes WHERE id IN (:ids)")
    abstract suspend fun deleteForever(ids: List<Long>)

    @Query("SELECT id FROM notes WHERE isTrashed = 1")
    abstract suspend fun trashedIds(): List<Long>

    @Query("SELECT id FROM notes WHERE isTrashed = 1 AND trashedAt < :before")
    abstract suspend fun trashedBefore(before: Long): List<Long>

    @Query("SELECT * FROM notes WHERE isTrashed = 0 AND reminderFired = 0 AND (reminderAt IS NOT NULL OR placeLat IS NOT NULL)")
    abstract suspend fun pendingReminders(): List<NoteEntity>

    @Query("SELECT MAX(sortOrder) FROM notes")
    abstract suspend fun maxSortOrder(): Long?

    // ---- Checklist items ----

    @Query("DELETE FROM checklist_items WHERE noteId = :noteId")
    abstract suspend fun clearItems(noteId: Long)

    @Insert
    abstract suspend fun insertItems(items: List<ChecklistItemEntity>)

    @Query("UPDATE checklist_items SET checked = :checked WHERE id = :itemId")
    abstract suspend fun setItemChecked(itemId: Long, checked: Boolean)

    @Transaction
    open suspend fun replaceItems(noteId: Long, items: List<ChecklistItemEntity>) {
        clearItems(noteId)
        if (items.isNotEmpty()) insertItems(items.map { it.copy(id = 0, noteId = noteId) })
    }

    // ---- Images ----

    @Insert
    abstract suspend fun insertImage(image: ImageEntity): Long

    @Query("DELETE FROM images WHERE id = :id")
    abstract suspend fun deleteImage(id: Long)

    @Query("SELECT * FROM images WHERE noteId IN (:noteIds)")
    abstract suspend fun imagesFor(noteIds: List<Long>): List<ImageEntity>

    // ---- Labels on notes ----

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun addLabels(refs: List<NoteLabelCrossRef>)

    @Query("DELETE FROM note_labels WHERE noteId = :noteId")
    abstract suspend fun clearLabels(noteId: Long)

    @Query("DELETE FROM note_labels WHERE noteId IN (:noteIds) AND labelId = :labelId")
    abstract suspend fun removeLabel(noteIds: List<Long>, labelId: Long)

    @Transaction
    open suspend fun replaceLabels(noteId: Long, labelIds: List<Long>) {
        clearLabels(noteId)
        if (labelIds.isNotEmpty()) addLabels(labelIds.map { NoteLabelCrossRef(noteId, it) })
    }
}

@Dao
abstract class LabelDao {
    @Query("SELECT * FROM labels ORDER BY name COLLATE NOCASE")
    abstract fun observeAll(): Flow<List<LabelEntity>>

    @Query("SELECT * FROM labels ORDER BY name COLLATE NOCASE")
    abstract suspend fun all(): List<LabelEntity>

    @Query("SELECT * FROM labels WHERE name = :name COLLATE NOCASE LIMIT 1")
    abstract suspend fun findByName(name: String): LabelEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insert(label: LabelEntity): Long

    @Query("UPDATE labels SET name = :name WHERE id = :id")
    abstract suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM labels WHERE id = :id")
    abstract suspend fun delete(id: Long)
}

@Dao
abstract class PlaceDao {
    @Query("SELECT * FROM saved_places ORDER BY CASE kind WHEN 'Home' THEN 0 WHEN 'Work' THEN 1 ELSE 2 END, name COLLATE NOCASE")
    abstract fun observeAll(): Flow<List<SavedPlaceEntity>>

    @Query("SELECT * FROM saved_places")
    abstract suspend fun all(): List<SavedPlaceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(place: SavedPlaceEntity): Long

    @Query("DELETE FROM saved_places WHERE id = :id")
    abstract suspend fun delete(id: Long)
}
