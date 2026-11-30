package com.keepgoing.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        NoteEntity::class,
        ChecklistItemEntity::class,
        ImageEntity::class,
        LabelEntity::class,
        NoteLabelCrossRef::class,
        SavedPlaceEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun notes(): NoteDao
    abstract fun labels(): LabelDao
    abstract fun places(): PlaceDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "keepgoing.db").build()
    }
}
