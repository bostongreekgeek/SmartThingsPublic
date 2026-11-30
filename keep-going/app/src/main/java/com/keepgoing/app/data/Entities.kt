package com.keepgoing.app.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class RepeatMode { None, Daily, Weekly, Monthly, Yearly }

enum class PlaceTrigger { Arrive, Leave }

@Entity(
    tableName = "notes",
    indices = [Index("isArchived"), Index("isTrashed"), Index("isPinned")],
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "",
    val content: String = "",
    val isChecklist: Boolean = false,
    val color: String = "Default",
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val isTrashed: Boolean = false,
    val trashedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val sortOrder: Long = System.currentTimeMillis(),
    // Time reminder
    val reminderAt: Long? = null,
    val reminderRepeat: String = RepeatMode.None.name,
    // Location reminder
    val placeName: String? = null,
    val placeAddress: String? = null,
    val placeLat: Double? = null,
    val placeLng: Double? = null,
    val placeRadius: Float = 150f,
    val placeTrigger: String = PlaceTrigger.Arrive.name,
    val placeEveryTime: Boolean = false,
    /** A one-shot reminder (time or place) has already been delivered. */
    val reminderFired: Boolean = false,
) {
    val hasTimeReminder: Boolean get() = reminderAt != null
    val hasPlaceReminder: Boolean get() = placeLat != null && placeLng != null
    val hasReminder: Boolean get() = hasTimeReminder || hasPlaceReminder
    val repeat: RepeatMode get() = runCatching { RepeatMode.valueOf(reminderRepeat) }.getOrDefault(RepeatMode.None)
    val trigger: PlaceTrigger get() = runCatching { PlaceTrigger.valueOf(placeTrigger) }.getOrDefault(PlaceTrigger.Arrive)

    fun withoutReminder() = copy(
        reminderAt = null, reminderRepeat = RepeatMode.None.name,
        placeName = null, placeAddress = null, placeLat = null, placeLng = null,
        placeEveryTime = false, reminderFired = false,
    )
}

@Entity(
    tableName = "checklist_items",
    foreignKeys = [ForeignKey(
        entity = NoteEntity::class, parentColumns = ["id"], childColumns = ["noteId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("noteId")],
)
data class ChecklistItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: Long,
    val text: String,
    val checked: Boolean = false,
    val position: Int = 0,
)

@Entity(
    tableName = "images",
    foreignKeys = [ForeignKey(
        entity = NoteEntity::class, parentColumns = ["id"], childColumns = ["noteId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("noteId")],
)
data class ImageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: Long,
    val path: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "labels", indices = [Index(value = ["name"], unique = true)])
data class LabelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

@Entity(
    tableName = "note_labels",
    primaryKeys = ["noteId", "labelId"],
    foreignKeys = [
        ForeignKey(entity = NoteEntity::class, parentColumns = ["id"], childColumns = ["noteId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = LabelEntity::class, parentColumns = ["id"], childColumns = ["labelId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("labelId")],
)
data class NoteLabelCrossRef(
    val noteId: Long,
    val labelId: Long,
)

enum class PlaceKind { Home, Work, Other }

@Entity(tableName = "saved_places")
data class SavedPlaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val address: String,
    val lat: Double,
    val lng: Double,
    val kind: String = PlaceKind.Other.name,
) {
    val placeKind: PlaceKind get() = runCatching { PlaceKind.valueOf(kind) }.getOrDefault(PlaceKind.Other)
}

data class NoteWithDetails(
    @Embedded val note: NoteEntity,
    @Relation(parentColumn = "id", entityColumn = "noteId")
    val items: List<ChecklistItemEntity>,
    @Relation(parentColumn = "id", entityColumn = "noteId")
    val images: List<ImageEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(NoteLabelCrossRef::class, parentColumn = "noteId", entityColumn = "labelId"),
    )
    val labels: List<LabelEntity>,
) {
    val sortedItems: List<ChecklistItemEntity> get() = items.sortedBy { it.position }

    fun isEmpty(): Boolean = note.title.isBlank() && note.content.isBlank() &&
        items.none { it.text.isNotBlank() } && images.isEmpty() && !note.hasReminder
}

/** A place chosen for a location reminder (not necessarily saved). */
data class Place(
    val name: String,
    val address: String,
    val lat: Double,
    val lng: Double,
)
