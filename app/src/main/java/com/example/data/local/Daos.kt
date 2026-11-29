package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes WHERE userId = :userId AND trashed = 0 ORDER BY pinned DESC, updatedAtMillis DESC")
    fun observeActiveNotes(userId: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE userId = :userId AND trashed = 1 ORDER BY trashedAtMillis DESC")
    fun observeTrashedNotes(userId: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE userId = :userId AND trashed = 0 AND favorite = 1 ORDER BY pinned DESC, updatedAtMillis DESC")
    fun observeFavoriteNotes(userId: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE userId = :userId")
    suspend fun getAllNotesForUser(userId: String): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE id = :noteId LIMIT 1")
    suspend fun getNoteById(noteId: String): NoteEntity?

    @Query("SELECT * FROM notes WHERE id = :noteId LIMIT 1")
    fun observeNoteById(noteId: String): Flow<NoteEntity?>

    @Query("SELECT * FROM notes WHERE userId = :userId AND pendingSync = 1")
    suspend fun getPendingSyncNotes(userId: String): List<NoteEntity>

    @Query("SELECT COUNT(*) FROM notes WHERE userId = :userId AND pendingSync = 1")
    fun observePendingNotesCount(userId: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: NoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotes(notes: List<NoteEntity>)

    @Query("DELETE FROM notes WHERE id = :noteId")
    suspend fun deleteNoteById(noteId: String)

    @Query("UPDATE notes SET trashed = 0, trashedAtMillis = NULL, updatedAtMillis = :now, pendingSync = 1 WHERE userId = :userId AND trashed = 1")
    suspend fun restoreAllTrashedNotes(userId: String, now: Long)
}

@Dao
interface NoteVersionDao {
    @Query("SELECT * FROM note_versions WHERE noteId = :noteId AND userId = :userId ORDER BY versionNumber DESC, createdAtMillis DESC")
    fun observeVersionsForNote(userId: String, noteId: String): Flow<List<NoteVersionEntity>>

    @Query("SELECT * FROM note_versions WHERE userId = :userId ORDER BY createdAtMillis DESC")
    fun observeAllVersions(userId: String): Flow<List<NoteVersionEntity>>

    @Query("SELECT * FROM note_versions WHERE versionId = :versionId LIMIT 1")
    suspend fun getVersionById(versionId: String): NoteVersionEntity?

    @Query("SELECT * FROM note_versions WHERE userId = :userId AND pendingSync = 1")
    suspend fun getPendingSyncVersions(userId: String): List<NoteVersionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVersion(version: NoteVersionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVersions(versions: List<NoteVersionEntity>)
}

@Dao
interface DeletionLogDao {
    @Query("SELECT * FROM deletion_logs WHERE userId = :userId ORDER BY timestampMillis DESC")
    fun observeLogs(userId: String): Flow<List<DeletionLogEntity>>

    @Query("SELECT * FROM deletion_logs WHERE userId = :userId AND pendingSync = 1")
    suspend fun getPendingSyncLogs(userId: String): List<DeletionLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLog(log: DeletionLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLogs(logs: List<DeletionLogEntity>)
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders WHERE userId = :userId AND deleted = 0 ORDER BY name ASC")
    fun observeActiveFolders(userId: String): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE userId = :userId")
    suspend fun getAllFoldersForUser(userId: String): List<FolderEntity>

    @Query("SELECT * FROM folders WHERE id = :folderId LIMIT 1")
    suspend fun getFolderById(folderId: String): FolderEntity?

    @Query("SELECT * FROM folders WHERE userId = :userId AND pendingSync = 1")
    suspend fun getPendingSyncFolders(userId: String): List<FolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolder(folder: FolderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolders(folders: List<FolderEntity>)
}

@Dao
interface PendingRemoteDeleteDao {
    @Query("SELECT * FROM pending_remote_deletes WHERE userId = :userId")
    suspend fun getPendingDeletes(userId: String): List<PendingRemoteDeleteEntity>

    @Query("SELECT COUNT(*) FROM pending_remote_deletes WHERE userId = :userId")
    fun observePendingDeleteCount(userId: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueDelete(entry: PendingRemoteDeleteEntity)

    @Query("DELETE FROM pending_remote_deletes WHERE `key` = :key")
    suspend fun removeDelete(key: String)
}
