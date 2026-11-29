package com.example.data.remote

import androidx.annotation.Keep
import com.example.data.local.DeletionActionType
import com.example.data.local.DeletionLogEntity
import com.example.data.local.FolderEntity
import com.example.data.local.NoteEntity
import com.example.data.local.NoteVersionEntity
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class FirestoreNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val content: String = "",
    val folderId: String = "",
    val category: String = "General",
    val colorKey: String = "default",
    val tags: List<String> = emptyList(),
    val checklistJson: String = "[]",
    val attachmentsJson: String = "[]",
    val calculatedTotal: Double? = null,
    val autoCalcEnabled: Boolean = true,
    val pinned: Boolean = false,
    val favorite: Boolean = false,
    val trashed: Boolean = false,
    val trashedAtMillis: Long? = null,
    val reminderAtMillis: Long? = null,
    val versionNumber: Long = 1L,
    val clientUpdatedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(syncedAtMillis: Long): NoteEntity {
        val createdMillis = createdAt?.toDate()?.time ?: clientUpdatedAtMillis.takeIf { it > 0 } ?: syncedAtMillis
        val updatedMillis = clientUpdatedAtMillis.takeIf { it > 0 } ?: updatedAt?.toDate()?.time ?: createdMillis
        return NoteEntity(
            id = id,
            userId = userId,
            title = title,
            content = content,
            folderId = folderId,
            category = category,
            colorKey = colorKey,
            tagsCsv = tags.joinToString(","),
            checklistJson = checklistJson,
            attachmentsJson = attachmentsJson,
            calculatedTotal = calculatedTotal,
            autoCalcEnabled = autoCalcEnabled,
            pinned = pinned,
            favorite = favorite,
            trashed = trashed,
            trashedAtMillis = trashedAtMillis,
            reminderAtMillis = reminderAtMillis,
            versionNumber = versionNumber.toInt().coerceAtLeast(1),
            createdAtMillis = createdMillis,
            updatedAtMillis = updatedMillis,
            pendingSync = false,
            lastSyncedAtMillis = syncedAtMillis
        )
    }

    companion object {
        fun fromEntityToCreateMap(note: NoteEntity): Map<String, Any> {
            val map = mutableMapOf<String, Any?>(
                "userId" to note.userId,
                "title" to note.title.take(300),
                "content" to note.content.take(100000),
                "folderId" to note.folderId.take(128),
                "category" to note.category.take(80),
                "colorKey" to note.colorKey.take(32),
                "tags" to note.tagList().take(20),
                "checklistJson" to note.checklistJson.take(50000),
                "attachmentsJson" to note.attachmentsJson.take(20000),
                "calculatedTotal" to note.calculatedTotal,
                "autoCalcEnabled" to note.autoCalcEnabled,
                "pinned" to note.pinned,
                "favorite" to note.favorite,
                "trashed" to note.trashed,
                "trashedAtMillis" to note.trashedAtMillis,
                "reminderAtMillis" to note.reminderAtMillis,
                "versionNumber" to note.versionNumber.coerceAtLeast(1),
                "clientUpdatedAtMillis" to note.updatedAtMillis.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            return map.filterValues { it != null } as Map<String, Any>
        }

        fun fromEntityToUpdateMap(note: NoteEntity): Map<String, Any> {
            return mapOf(
                "title" to note.title.take(300),
                "content" to note.content.take(100000),
                "folderId" to note.folderId.take(128),
                "category" to note.category.take(80),
                "colorKey" to note.colorKey.take(32),
                "tags" to note.tagList().take(20),
                "checklistJson" to note.checklistJson.take(50000),
                "attachmentsJson" to note.attachmentsJson.take(20000),
                "calculatedTotal" to (note.calculatedTotal ?: FieldValue.delete()),
                "autoCalcEnabled" to note.autoCalcEnabled,
                "pinned" to note.pinned,
                "favorite" to note.favorite,
                "trashed" to note.trashed,
                "trashedAtMillis" to (note.trashedAtMillis ?: FieldValue.delete()),
                "reminderAtMillis" to (note.reminderAtMillis ?: FieldValue.delete()),
                "versionNumber" to note.versionNumber.coerceAtLeast(1),
                "clientUpdatedAtMillis" to note.updatedAtMillis.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class FirestoreNoteVersion(
    @DocumentId val id: String = "",
    val userId: String = "",
    val noteId: String = "",
    val title: String = "",
    val content: String = "",
    val checklistJson: String = "[]",
    val calculatedTotal: Double? = null,
    val versionNumber: Long = 1L,
    val changeSummary: String = "",
    val clientCreatedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toEntity(): NoteVersionEntity {
        val createdMillis = clientCreatedAtMillis.takeIf { it > 0 } ?: createdAt?.toDate()?.time ?: System.currentTimeMillis()
        return NoteVersionEntity(
            versionId = id,
            noteId = noteId,
            userId = userId,
            title = title,
            content = content,
            checklistJson = checklistJson,
            calculatedTotal = calculatedTotal,
            versionNumber = versionNumber.toInt().coerceAtLeast(1),
            changeSummary = changeSummary,
            createdAtMillis = createdMillis,
            pendingSync = false
        )
    }

    companion object {
        fun fromEntityToCreateMap(v: NoteVersionEntity): Map<String, Any> {
            val map = mutableMapOf<String, Any?>(
                "userId" to v.userId,
                "noteId" to v.noteId,
                "title" to v.title.take(300),
                "content" to v.content.take(100000),
                "checklistJson" to v.checklistJson.take(50000),
                "calculatedTotal" to v.calculatedTotal,
                "versionNumber" to v.versionNumber.coerceAtLeast(1),
                "changeSummary" to v.changeSummary.take(120),
                "clientCreatedAtMillis" to v.createdAtMillis.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            return map.filterValues { it != null } as Map<String, Any>
        }
    }
}

@Keep
@IgnoreExtraProperties
data class FirestoreDeletionLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val noteId: String = "",
    val noteTitle: String = "",
    val notePreview: String = "",
    val actionType: String = DeletionActionType.TRASHED.name,
    val clientTimestampMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toEntity(): DeletionLogEntity {
        val ts = clientTimestampMillis.takeIf { it > 0 } ?: createdAt?.toDate()?.time ?: System.currentTimeMillis()
        return DeletionLogEntity(
            logId = id,
            noteId = noteId,
            userId = userId,
            noteTitle = noteTitle,
            notePreview = notePreview,
            actionType = DeletionActionType.safeParse(actionType).name,
            timestampMillis = ts,
            pendingSync = false
        )
    }

    companion object {
        fun fromEntityToCreateMap(log: DeletionLogEntity): Map<String, Any> = mapOf(
            "userId" to log.userId,
            "noteId" to log.noteId,
            "noteTitle" to log.noteTitle.take(300),
            "notePreview" to log.notePreview.take(500),
            "actionType" to DeletionActionType.safeParse(log.actionType).name,
            "clientTimestampMillis" to log.timestampMillis.coerceAtLeast(0L),
            "createdAt" to FieldValue.serverTimestamp()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class FirestoreFolder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val colorKey: String = "jade",
    val iconKey: String = "folder",
    val deleted: Boolean = false,
    val clientUpdatedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(syncedAtMillis: Long): FolderEntity {
        val createdMillis = createdAt?.toDate()?.time ?: clientUpdatedAtMillis.takeIf { it > 0 } ?: syncedAtMillis
        val updatedMillis = clientUpdatedAtMillis.takeIf { it > 0 } ?: updatedAt?.toDate()?.time ?: createdMillis
        return FolderEntity(
            id = id,
            userId = userId,
            name = name,
            colorKey = colorKey,
            iconKey = iconKey,
            deleted = deleted,
            createdAtMillis = createdMillis,
            updatedAtMillis = updatedMillis,
            pendingSync = false,
            lastSyncedAtMillis = syncedAtMillis
        )
    }

    companion object {
        fun fromEntityToCreateMap(folder: FolderEntity): Map<String, Any> = mapOf(
            "userId" to folder.userId,
            "name" to folder.name.take(80).ifBlank { "Folder" },
            "colorKey" to folder.colorKey.take(32),
            "iconKey" to folder.iconKey.take(32),
            "deleted" to folder.deleted,
            "clientUpdatedAtMillis" to folder.updatedAtMillis.coerceAtLeast(0L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        fun fromEntityToUpdateMap(folder: FolderEntity): Map<String, Any> = mapOf(
            "name" to folder.name.take(80).ifBlank { "Folder" },
            "colorKey" to folder.colorKey.take(32),
            "iconKey" to folder.iconKey.take(32),
            "deleted" to folder.deleted,
            "clientUpdatedAtMillis" to folder.updatedAtMillis.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class FirestoreBackupMeta(
    @DocumentId val id: String = "",
    val userId: String = "",
    val totalBackedUpNotes: Long = 0L,
    val deviceName: String = "",
    @ServerTimestamp val lastBackupAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
