package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val content: String,
    val folderId: String = "",
    val category: String = "General",
    val colorKey: String = "default",
    val tagsCsv: String = "",
    val checklistJson: String = "[]",
    val attachmentsJson: String = "[]",
    val calculatedTotal: Double? = null,
    val autoCalcEnabled: Boolean = true,
    val pinned: Boolean = false,
    val favorite: Boolean = false,
    val trashed: Boolean = false,
    val trashedAtMillis: Long? = null,
    val reminderAtMillis: Long? = null,
    val versionNumber: Int = 1,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val pendingSync: Boolean = true,
    val lastSyncedAtMillis: Long? = null
) {
    fun tagList(): List<String> =
        tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(20)
}

@Entity(tableName = "note_versions")
data class NoteVersionEntity(
    @PrimaryKey val versionId: String,
    val noteId: String,
    val userId: String,
    val title: String,
    val content: String,
    val checklistJson: String = "[]",
    val calculatedTotal: Double? = null,
    val versionNumber: Int,
    val changeSummary: String,
    val createdAtMillis: Long,
    val pendingSync: Boolean = true
)

@Entity(tableName = "deletion_logs")
data class DeletionLogEntity(
    @PrimaryKey val logId: String,
    val noteId: String,
    val userId: String,
    val noteTitle: String,
    val notePreview: String,
    val actionType: String,
    val timestampMillis: Long,
    val pendingSync: Boolean = true
)

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val colorKey: String = "jade",
    val iconKey: String = "folder",
    val deleted: Boolean = false,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val pendingSync: Boolean = true,
    val lastSyncedAtMillis: Long? = null
)

@Entity(tableName = "pending_remote_deletes")
data class PendingRemoteDeleteEntity(
    @PrimaryKey val key: String,
    val userId: String,
    val collectionName: String,
    val documentId: String,
    val queuedAtMillis: Long
)
