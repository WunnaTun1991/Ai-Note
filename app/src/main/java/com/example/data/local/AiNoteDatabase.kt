package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        NoteEntity::class,
        NoteVersionEntity::class,
        DeletionLogEntity::class,
        FolderEntity::class,
        PendingRemoteDeleteEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AiNoteDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun noteVersionDao(): NoteVersionDao
    abstract fun deletionLogDao(): DeletionLogDao
    abstract fun folderDao(): FolderDao
    abstract fun pendingRemoteDeleteDao(): PendingRemoteDeleteDao

    companion object {
        @Volatile
        private var INSTANCE: AiNoteDatabase? = null

        fun getInstance(context: Context): AiNoteDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AiNoteDatabase::class.java,
                    "ai_note_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
