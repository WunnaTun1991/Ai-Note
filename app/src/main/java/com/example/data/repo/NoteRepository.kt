package com.example.data.repo

import android.content.Context
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.calc.SmartCalculatorEngine
import com.example.data.local.AiNoteDatabase
import com.example.data.local.DeletionActionType
import com.example.data.local.DeletionLogEntity
import com.example.data.local.FolderEntity
import com.example.data.local.NoteEntity
import com.example.data.local.NoteVersionEntity
import com.example.data.local.PendingRemoteDeleteEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.FirestoreSyncDataSource
import com.example.worker.ReminderWorker
import com.example.worker.SyncWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.util.UUID
import java.util.concurrent.TimeUnit

class NoteRepository(
    private val context: Context,
    private val db: AiNoteDatabase,
    private val remote: FirestoreSyncDataSource,
    private val prefs: UserPreferencesRepository
) {
    private val noteDao = db.noteDao()
    private val versionDao = db.noteVersionDao()
    private val deletionLogDao = db.deletionLogDao()
    private val folderDao = db.folderDao()
    private val pendingDeleteDao = db.pendingRemoteDeleteDao()

    fun observeActiveNotes(userId: String): Flow<List<NoteEntity>> =
        noteDao.observeActiveNotes(userId)

    fun observeTrashedNotes(userId: String): Flow<List<NoteEntity>> =
        noteDao.observeTrashedNotes(userId)

    fun observeFavoriteNotes(userId: String): Flow<List<NoteEntity>> =
        noteDao.observeFavoriteNotes(userId)

    fun observeNoteById(noteId: String): Flow<NoteEntity?> =
        noteDao.observeNoteById(noteId)

    fun observeVersionsForNote(userId: String, noteId: String): Flow<List<NoteVersionEntity>> =
        versionDao.observeVersionsForNote(userId, noteId)

    fun observeAllVersions(userId: String): Flow<List<NoteVersionEntity>> =
        versionDao.observeAllVersions(userId)

    fun observeDeletionLogs(userId: String): Flow<List<DeletionLogEntity>> =
        deletionLogDao.observeLogs(userId)

    fun observeActiveFolders(userId: String): Flow<List<FolderEntity>> =
        folderDao.observeActiveFolders(userId)

    fun observePendingSyncCount(userId: String): Flow<Int> =
        combine(
            noteDao.observePendingNotesCount(userId),
            pendingDeleteDao.observePendingDeleteCount(userId)
        ) { notesPending, deletesPending -> notesPending + deletesPending }

    suspend fun getNoteById(noteId: String): NoteEntity? = noteDao.getNoteById(noteId)

    suspend fun saveNote(
        userId: String,
        existingId: String?,
        title: String,
        content: String,
        folderId: String,
        category: String,
        colorKey: String,
        tags: List<String>,
        checklistJson: String,
        attachmentsJson: String,
        autoCalcEnabled: Boolean,
        pinned: Boolean,
        favorite: Boolean,
        reminderAtMillis: Long?,
        createVersionSnapshot: Boolean = true,
        changeSummary: String = "Edited"
    ): Result<NoteEntity> {
        return try {
            val now = System.currentTimeMillis()
            val noteId = existingId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            val previous = existingId?.let { noteDao.getNoteById(it) }

            val calcTotal = if (autoCalcEnabled) {
                SmartCalculatorEngine.evaluateNote(content).grandTotal?.toDouble()
            } else {
                null
            }

            val nextVersion = if (previous == null) 1 else previous.versionNumber + 1
            val entity = NoteEntity(
                id = noteId,
                userId = userId,
                title = title.trim().take(300),
                content = content.take(100000),
                folderId = folderId,
                category = category.ifBlank { "General" }.take(80),
                colorKey = colorKey.ifBlank { "default" },
                tagsCsv = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(20).joinToString(","),
                checklistJson = checklistJson,
                attachmentsJson = attachmentsJson,
                calculatedTotal = calcTotal,
                autoCalcEnabled = autoCalcEnabled,
                pinned = pinned,
                favorite = favorite,
                trashed = previous?.trashed ?: false,
                trashedAtMillis = previous?.trashedAtMillis,
                reminderAtMillis = reminderAtMillis,
                versionNumber = nextVersion,
                createdAtMillis = previous?.createdAtMillis ?: now,
                updatedAtMillis = now,
                pendingSync = true,
                lastSyncedAtMillis = previous?.lastSyncedAtMillis
            )

            noteDao.upsertNote(entity)

            val contentChanged = previous == null ||
                previous.title != entity.title ||
                previous.content != entity.content ||
                previous.checklistJson != entity.checklistJson

            if (createVersionSnapshot && contentChanged) {
                val version = NoteVersionEntity(
                    versionId = UUID.randomUUID().toString(),
                    noteId = entity.id,
                    userId = userId,
                    title = entity.title,
                    content = entity.content,
                    checklistJson = entity.checklistJson,
                    calculatedTotal = entity.calculatedTotal,
                    versionNumber = entity.versionNumber,
                    changeSummary = if (previous == null) "Created" else changeSummary,
                    createdAtMillis = now,
                    pendingSync = true
                )
                versionDao.upsertVersion(version)
            }

            scheduleBackgroundSync(userId)
            // Attempt immediate non-blocking sync; if offline, WorkManager retries automatically
            syncPendingChanges(userId)
            Result.success(entity)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun togglePin(note: NoteEntity): Result<Unit> = updateQuickFlags(
        note.copy(pinned = !note.pinned, updatedAtMillis = System.currentTimeMillis(), pendingSync = true)
    )

    suspend fun toggleFavorite(note: NoteEntity): Result<Unit> = updateQuickFlags(
        note.copy(favorite = !note.favorite, updatedAtMillis = System.currentTimeMillis(), pendingSync = true)
    )

    private suspend fun updateQuickFlags(updated: NoteEntity): Result<Unit> {
        return try {
            noteDao.upsertNote(updated)
            scheduleBackgroundSync(updated.userId)
            syncPendingChanges(updated.userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun moveNoteToTrash(noteId: String): Result<Unit> {
        return try {
            val note = noteDao.getNoteById(noteId) ?: return Result.failure(IllegalArgumentException("Note not found"))
            val now = System.currentTimeMillis()
            // Capture safety version snapshot before moving to trash
            versionDao.upsertVersion(
                NoteVersionEntity(
                    versionId = UUID.randomUUID().toString(),
                    noteId = note.id,
                    userId = note.userId,
                    title = note.title,
                    content = note.content,
                    checklistJson = note.checklistJson,
                    calculatedTotal = note.calculatedTotal,
                    versionNumber = note.versionNumber + 1,
                    changeSummary = "Before Trash",
                    createdAtMillis = now,
                    pendingSync = true
                )
            )
            val trashedNote = note.copy(
                trashed = true,
                trashedAtMillis = now,
                pinned = false,
                updatedAtMillis = now,
                versionNumber = note.versionNumber + 1,
                pendingSync = true
            )
            noteDao.upsertNote(trashedNote)
            deletionLogDao.upsertLog(
                DeletionLogEntity(
                    logId = UUID.randomUUID().toString(),
                    noteId = note.id,
                    userId = note.userId,
                    noteTitle = note.title.ifBlank { "Untitled" },
                    notePreview = note.content.take(200),
                    actionType = DeletionActionType.TRASHED.name,
                    timestampMillis = now,
                    pendingSync = true
                )
            )
            scheduleBackgroundSync(note.userId)
            syncPendingChanges(note.userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun restoreNoteFromTrash(noteId: String): Result<Unit> {
        return try {
            val note = noteDao.getNoteById(noteId) ?: return Result.failure(IllegalArgumentException("Note not found"))
            val now = System.currentTimeMillis()
            val restored = note.copy(
                trashed = false,
                trashedAtMillis = null,
                updatedAtMillis = now,
                pendingSync = true
            )
            noteDao.upsertNote(restored)
            deletionLogDao.upsertLog(
                DeletionLogEntity(
                    logId = UUID.randomUUID().toString(),
                    noteId = note.id,
                    userId = note.userId,
                    noteTitle = note.title.ifBlank { "Untitled" },
                    notePreview = note.content.take(200),
                    actionType = DeletionActionType.RESTORED.name,
                    timestampMillis = now,
                    pendingSync = true
                )
            )
            scheduleBackgroundSync(note.userId)
            syncPendingChanges(note.userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recoverAllTrashedNotes(userId: String): Result<Unit> {
        return try {
            val now = System.currentTimeMillis()
            val trashed = noteDao.getAllNotesForUser(userId).filter { it.trashed }
            noteDao.restoreAllTrashedNotes(userId, now)
            trashed.forEach { note ->
                deletionLogDao.upsertLog(
                    DeletionLogEntity(
                        logId = UUID.randomUUID().toString(),
                        noteId = note.id,
                        userId = userId,
                        noteTitle = note.title.ifBlank { "Untitled" },
                        notePreview = note.content.take(200),
                        actionType = DeletionActionType.RESTORED.name,
                        timestampMillis = now,
                        pendingSync = true
                    )
                )
            }
            scheduleBackgroundSync(userId)
            syncPendingChanges(userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun permanentlyDeleteNote(noteId: String): Result<Unit> {
        return try {
            val note = noteDao.getNoteById(noteId) ?: return Result.success(Unit)
            val now = System.currentTimeMillis()
            deletionLogDao.upsertLog(
                DeletionLogEntity(
                    logId = UUID.randomUUID().toString(),
                    noteId = note.id,
                    userId = note.userId,
                    noteTitle = note.title.ifBlank { "Untitled" },
                    notePreview = note.content.take(200),
                    actionType = DeletionActionType.PERMANENTLY_DELETED.name,
                    timestampMillis = now,
                    pendingSync = true
                )
            )
            noteDao.deleteNoteById(note.id)
            pendingDeleteDao.enqueueDelete(
                PendingRemoteDeleteEntity(
                    key = "notes:${note.id}",
                    userId = note.userId,
                    collectionName = "notes",
                    documentId = note.id,
                    queuedAtMillis = now
                )
            )
            scheduleBackgroundSync(note.userId)
            syncPendingChanges(note.userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun restoreVersion(version: NoteVersionEntity): Result<NoteEntity> {
        return try {
            val existing = noteDao.getNoteById(version.noteId)
            val now = System.currentTimeMillis()
            // Save current state before reverting so the restore itself is reversible
            if (existing != null) {
                versionDao.upsertVersion(
                    NoteVersionEntity(
                        versionId = UUID.randomUUID().toString(),
                        noteId = existing.id,
                        userId = existing.userId,
                        title = existing.title,
                        content = existing.content,
                        checklistJson = existing.checklistJson,
                        calculatedTotal = existing.calculatedTotal,
                        versionNumber = existing.versionNumber + 1,
                        changeSummary = "Before Version Restore",
                        createdAtMillis = now,
                        pendingSync = true
                    )
                )
            }
            val nextVersion = (existing?.versionNumber ?: version.versionNumber) + 2
            val restored = (existing ?: NoteEntity(
                id = version.noteId,
                userId = version.userId,
                title = version.title,
                content = version.content,
                createdAtMillis = version.createdAtMillis,
                updatedAtMillis = now
            )).copy(
                title = version.title,
                content = version.content,
                checklistJson = version.checklistJson,
                calculatedTotal = version.calculatedTotal ?: SmartCalculatorEngine.evaluateNote(version.content).grandTotal?.toDouble(),
                trashed = false,
                trashedAtMillis = null,
                versionNumber = nextVersion,
                updatedAtMillis = now,
                pendingSync = true
            )
            noteDao.upsertNote(restored)
            deletionLogDao.upsertLog(
                DeletionLogEntity(
                    logId = UUID.randomUUID().toString(),
                    noteId = restored.id,
                    userId = restored.userId,
                    noteTitle = restored.title.ifBlank { "Untitled" },
                    notePreview = "Restored v${version.versionNumber}: ${restored.content.take(150)}",
                    actionType = DeletionActionType.VERSION_RESTORED.name,
                    timestampMillis = now,
                    pendingSync = true
                )
            )
            scheduleBackgroundSync(restored.userId)
            syncPendingChanges(restored.userId)
            Result.success(restored)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveFolder(
        userId: String,
        existingId: String? = null,
        name: String,
        colorKey: String = "jade",
        iconKey: String = "folder"
    ): Result<FolderEntity> {
        return try {
            val now = System.currentTimeMillis()
            val folderId = existingId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            val previous = existingId?.let { folderDao.getFolderById(it) }
            val folder = FolderEntity(
                id = folderId,
                userId = userId,
                name = name.trim().take(80),
                colorKey = colorKey,
                iconKey = iconKey,
                deleted = false,
                createdAtMillis = previous?.createdAtMillis ?: now,
                updatedAtMillis = now,
                pendingSync = true,
                lastSyncedAtMillis = previous?.lastSyncedAtMillis
            )
            folderDao.upsertFolder(folder)
            scheduleBackgroundSync(userId)
            syncPendingChanges(userId)
            Result.success(folder)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteFolder(folder: FolderEntity): Result<Unit> {
        return try {
            val now = System.currentTimeMillis()
            folderDao.upsertFolder(folder.copy(deleted = true, updatedAtMillis = now, pendingSync = true))
            scheduleBackgroundSync(folder.userId)
            syncPendingChanges(folder.userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Merges incoming remote Firestore notes into Room without ever overwriting newer local edits
     * and without creating duplicates (deterministic UUID primary key).
     */
    suspend fun mergeRemoteNotes(userId: String, remoteNotes: List<NoteEntity>) {
        val now = System.currentTimeMillis()
        val localById = noteDao.getAllNotesForUser(userId).associateBy { it.id }
        val pendingDeleteIds = pendingDeleteDao.getPendingDeletes(userId)
            .filter { it.collectionName == "notes" }
            .map { it.documentId }
            .toSet()

        val toUpsert = mutableListOf<NoteEntity>()
        remoteNotes.forEach { remoteNote ->
            if (remoteNote.id in pendingDeleteIds) return@forEach
            val local = localById[remoteNote.id]
            if (local == null) {
                toUpsert.add(remoteNote.copy(pendingSync = false, lastSyncedAtMillis = now))
            } else if (!local.pendingSync && remoteNote.updatedAtMillis > local.updatedAtMillis) {
                toUpsert.add(remoteNote.copy(pendingSync = false, lastSyncedAtMillis = now))
            } else if (local.pendingSync && remoteNote.updatedAtMillis > local.updatedAtMillis) {
                // Newer remote wins only if strictly newer
                toUpsert.add(remoteNote.copy(pendingSync = false, lastSyncedAtMillis = now))
            }
        }
        if (toUpsert.isNotEmpty()) {
            noteDao.upsertNotes(toUpsert)
        }
    }

    suspend fun mergeRemoteFolders(userId: String, remoteFolders: List<FolderEntity>) {
        val now = System.currentTimeMillis()
        val localById = folderDao.getAllFoldersForUser(userId).associateBy { it.id }
        val toUpsert = mutableListOf<FolderEntity>()
        remoteFolders.forEach { rf ->
            val local = localById[rf.id]
            if (local == null || (!local.pendingSync && rf.updatedAtMillis > local.updatedAtMillis)) {
                toUpsert.add(rf.copy(pendingSync = false, lastSyncedAtMillis = now))
            }
        }
        if (toUpsert.isNotEmpty()) {
            folderDao.upsertFolders(toUpsert)
        }
    }

    suspend fun syncPendingChanges(userId: String): Result<Int> {
        return try {
            var syncedCount = 0
            val now = System.currentTimeMillis()

            // 1. Process pending permanent deletes
            val pendingDeletes = pendingDeleteDao.getPendingDeletes(userId)
            for (del in pendingDeletes) {
                if (del.collectionName == "notes") {
                    val res = remote.deleteNotePermanently(userId, del.documentId)
                    if (res.isSuccess) {
                        pendingDeleteDao.removeDelete(del.key)
                        syncedCount++
                    }
                }
            }

            // 2. Push pending folders
            val pendingFolders = folderDao.getPendingSyncFolders(userId)
            for (folder in pendingFolders) {
                val res = remote.upsertFolder(folder)
                if (res.isSuccess) {
                    folderDao.upsertFolder(folder.copy(pendingSync = false, lastSyncedAtMillis = now))
                    syncedCount++
                }
            }

            // 3. Push pending notes
            val pendingNotes = noteDao.getPendingSyncNotes(userId)
            for (note in pendingNotes) {
                val res = remote.upsertNote(note)
                if (res.isSuccess) {
                    noteDao.upsertNote(note.copy(pendingSync = false, lastSyncedAtMillis = now))
                    syncedCount++
                }
            }

            // 4. Push pending versions
            val pendingVersions = versionDao.getPendingSyncVersions(userId)
            for (ver in pendingVersions) {
                val res = remote.uploadNoteVersion(ver)
                if (res.isSuccess) {
                    versionDao.upsertVersion(ver.copy(pendingSync = false))
                    syncedCount++
                }
            }

            // 5. Push pending deletion logs
            val pendingLogs = deletionLogDao.getPendingSyncLogs(userId)
            for (log in pendingLogs) {
                val res = remote.uploadDeletionLog(log)
                if (res.isSuccess) {
                    deletionLogDao.upsertLog(log.copy(pendingSync = false))
                    syncedCount++
                }
            }

            val totalActive = noteDao.getAllNotesForUser(userId).count { !it.trashed }
            if (syncedCount > 0) {
                remote.updateBackupMeta(userId, totalActive)
                val device = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
                prefs.updateLastBackup(now, device)
            }

            Result.success(syncedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun backupAllNow(userId: String): Result<Int> {
        return try {
            val now = System.currentTimeMillis()
            var count = 0
            // First push any pending deletions
            syncPendingChanges(userId)

            val allFolders = folderDao.getAllFoldersForUser(userId)
            for (f in allFolders) {
                if (remote.upsertFolder(f).isSuccess) {
                    folderDao.upsertFolder(f.copy(pendingSync = false, lastSyncedAtMillis = now))
                    count++
                }
            }

            val allNotes = noteDao.getAllNotesForUser(userId)
            for (n in allNotes) {
                if (remote.upsertNote(n).isSuccess) {
                    noteDao.upsertNote(n.copy(pendingSync = false, lastSyncedAtMillis = now))
                    count++
                }
            }

            val allVersions = versionDao.getPendingSyncVersions(userId)
            for (v in allVersions) {
                if (remote.uploadNoteVersion(v).isSuccess) {
                    versionDao.upsertVersion(v.copy(pendingSync = false))
                }
            }

            val allLogs = deletionLogDao.getPendingSyncLogs(userId)
            for (l in allLogs) {
                if (remote.uploadDeletionLog(l).isSuccess) {
                    deletionLogDao.upsertLog(l.copy(pendingSync = false))
                }
            }

            val activeCount = allNotes.count { !it.trashed }
            remote.updateBackupMeta(userId, activeCount).getOrThrow()
            val device = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
            prefs.updateLastBackup(now, device)
            Result.success(activeCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun restoreFromCloudNow(userId: String): Result<Int> {
        return try {
            val snapshot = remote.fetchAllCloudBackup(userId).getOrThrow()
            val now = System.currentTimeMillis()

            val remoteNotes = snapshot.notes.map { it.toEntity(now) }
            mergeRemoteNotes(userId, remoteNotes)

            val remoteFolders = snapshot.folders.map { it.toEntity(now) }
            mergeRemoteFolders(userId, remoteFolders)

            if (snapshot.versions.isNotEmpty()) {
                versionDao.upsertVersions(snapshot.versions.map { it.toEntity() })
            }
            if (snapshot.logs.isNotEmpty()) {
                deletionLogDao.upsertLogs(snapshot.logs.map { it.toEntity() })
            }

            val metaBackupMillis = snapshot.meta?.lastBackupAt?.toDate()?.time
            if (metaBackupMillis != null) {
                prefs.updateLastBackup(metaBackupMillis, snapshot.meta.deviceName)
            }
            Result.success(remoteNotes.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun scheduleBackgroundSync(userId: String) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val input = Data.Builder()
            .putString(SyncWorker.KEY_USER_ID, userId)
            .build()
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .setInputData(input)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "ai_note_sync_$userId",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun scheduleNoteReminder(noteId: String, title: String, preview: String, triggerAtMillis: Long) {
        val delayMillis = (triggerAtMillis - System.currentTimeMillis()).coerceAtLeast(5_000L)
        val input = Data.Builder()
            .putString(ReminderWorker.KEY_NOTE_ID, noteId)
            .putString(ReminderWorker.KEY_TITLE, title)
            .putString(ReminderWorker.KEY_PREVIEW, preview)
            .build()
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(input)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "ai_note_reminder_$noteId",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
