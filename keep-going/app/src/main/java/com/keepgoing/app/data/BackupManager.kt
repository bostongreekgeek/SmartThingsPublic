package com.keepgoing.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Exports / imports notes, checklists, labels and saved places as a portable JSON file.
 * Images are not included (they stay on the device).
 */
class BackupManager(
    private val context: Context,
    private val db: AppDatabase,
    private val repository: NotesRepository,
) {

    suspend fun export(uri: Uri): Int = withContext(Dispatchers.IO) {
        val all = db.notes().allNotNotTrashed()
        val root = JSONObject()
        root.put("app", "Keep going")
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("labels", JSONArray().apply { db.labels().all().forEach { put(it.name) } })
        root.put("places", JSONArray().apply {
            db.places().all().forEach { p ->
                put(JSONObject().apply {
                    put("name", p.name); put("address", p.address)
                    put("lat", p.lat); put("lng", p.lng); put("kind", p.kind)
                })
            }
        })
        root.put("notes", JSONArray().apply {
            all.forEach { nd ->
                val n = nd.note
                put(JSONObject().apply {
                    put("title", n.title)
                    put("content", n.content)
                    put("isChecklist", n.isChecklist)
                    put("color", n.color)
                    put("isPinned", n.isPinned)
                    put("isArchived", n.isArchived)
                    put("createdAt", n.createdAt)
                    put("updatedAt", n.updatedAt)
                    n.reminderAt?.let { put("reminderAt", it) }
                    put("reminderRepeat", n.reminderRepeat)
                    if (n.hasPlaceReminder) {
                        put("place", JSONObject().apply {
                            put("name", n.placeName.orEmpty()); put("address", n.placeAddress.orEmpty())
                            put("lat", n.placeLat); put("lng", n.placeLng)
                            put("radius", n.placeRadius.toDouble()); put("trigger", n.placeTrigger)
                            put("everyTime", n.placeEveryTime)
                        })
                    }
                    put("reminderFired", n.reminderFired)
                    put("labels", JSONArray().apply { nd.labels.forEach { put(it.name) } })
                    put("items", JSONArray().apply {
                        nd.sortedItems.forEach { i ->
                            put(JSONObject().apply { put("text", i.text); put("checked", i.checked) })
                        }
                    })
                })
            }
        })
        context.contentResolver.openOutputStream(uri, "wt")!!.use {
            it.write(root.toString(2).toByteArray())
        }
        all.size
    }

    suspend fun import(uri: Uri): Int = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
        val root = JSONObject(text)
        var count = 0
        db.withTransaction {
            root.optJSONArray("labels")?.let { arr ->
                for (i in 0 until arr.length()) repository.createLabel(arr.getString(i))
            }
            root.optJSONArray("places")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val p = arr.getJSONObject(i)
                    db.places().upsert(
                        SavedPlaceEntity(
                            name = p.getString("name"), address = p.optString("address"),
                            lat = p.getDouble("lat"), lng = p.getDouble("lng"),
                            kind = p.optString("kind", PlaceKind.Other.name),
                        )
                    )
                }
            }
            val notesArr = root.optJSONArray("notes") ?: JSONArray()
            for (i in 0 until notesArr.length()) {
                val o = notesArr.getJSONObject(i)
                val place = o.optJSONObject("place")
                val note = NoteEntity(
                    title = o.optString("title"),
                    content = o.optString("content"),
                    isChecklist = o.optBoolean("isChecklist"),
                    color = o.optString("color", "Default"),
                    isPinned = o.optBoolean("isPinned"),
                    isArchived = o.optBoolean("isArchived"),
                    reminderAt = if (o.has("reminderAt")) o.getLong("reminderAt") else null,
                    reminderRepeat = o.optString("reminderRepeat", RepeatMode.None.name),
                    placeName = place?.optString("name"),
                    placeAddress = place?.optString("address"),
                    placeLat = place?.getDouble("lat"),
                    placeLng = place?.getDouble("lng"),
                    placeRadius = place?.optDouble("radius", 150.0)?.toFloat() ?: 150f,
                    placeTrigger = place?.optString("trigger", PlaceTrigger.Arrive.name) ?: PlaceTrigger.Arrive.name,
                    placeEveryTime = place?.optBoolean("everyTime") ?: false,
                    reminderFired = o.optBoolean("reminderFired"),
                )
                val items = mutableListOf<ChecklistItemEntity>()
                o.optJSONArray("items")?.let { arr ->
                    for (j in 0 until arr.length()) {
                        val it = arr.getJSONObject(j)
                        items += ChecklistItemEntity(noteId = 0, text = it.optString("text"), checked = it.optBoolean("checked"), position = j)
                    }
                }
                val labelIds = mutableListOf<Long>()
                o.optJSONArray("labels")?.let { arr ->
                    for (j in 0 until arr.length()) labelIds += repository.createLabel(arr.getString(j))
                }
                repository.createNote(note, items, labelIds.filter { it > 0 })
                count++
            }
        }
        repository.rescheduleAll()
        count
    }
}
