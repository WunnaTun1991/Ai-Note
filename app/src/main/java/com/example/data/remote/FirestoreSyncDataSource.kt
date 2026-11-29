package com.example.data.remote

import android.content.Context
import android.os.Build
import com.example.R
import com.example.data.local.DeletionLogEntity
import com.example.data.local.FolderEntity
import com.example.data.local.NoteEntity
import com.example.data.local.NoteVersionEntity
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreSyncDataSource(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeRemoteNotes(userId: String): Flow<List<FirestoreNote>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user listener." }
        val path = "users/$uid/notes"
        emitAll(
            db.collection("users").document(uid).collection("notes")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreNote::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRemoteFolders(userId: String): Flow<List<FirestoreFolder>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user listener." }
        val path = "users/$uid/folders"
        emitAll(
            db.collection("users").document(uid).collection("folders")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreFolder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertNote(note: NoteEntity): Result<Unit> {
        val docPath = "users/${note.userId}/notes/${note.id}"
        return try {
            val uid = requireUserId()
            check(uid == note.userId) { "Cross-user note write denied." }
            require(note.id.isNotBlank()) { "Note ID must not be blank." }
            val docRef = db.collection("users").document(uid).collection("notes").document(note.id)
            val exists = try {
                docRef.get().await().exists()
            } catch (_: Exception) {
                note.lastSyncedAtMillis != null
            }
            if (exists) {
                docRef.update(FirestoreNote.fromEntityToUpdateMap(note)).await()
            } else {
                docRef.set(FirestoreNote.fromEntityToCreateMap(note)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteNotePermanently(userId: String, noteId: String): Result<Unit> {
        val docPath = "users/$userId/notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Cross-user delete denied." }
            db.collection("users").document(uid).collection("notes").document(noteId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun uploadNoteVersion(version: NoteVersionEntity): Result<Unit> {
        val docPath = "users/${version.userId}/noteVersions/${version.versionId}"
        return try {
            val uid = requireUserId()
            check(uid == version.userId) { "Cross-user version write denied." }
            val docRef = db.collection("users").document(uid)
                .collection("noteVersions").document(version.versionId)
            val existing = try {
                docRef.get().await().exists()
            } catch (_: Exception) {
                false
            }
            if (!existing) {
                docRef.set(FirestoreNoteVersion.fromEntityToCreateMap(version)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun uploadDeletionLog(log: DeletionLogEntity): Result<Unit> {
        val docPath = "users/${log.userId}/deletionLogs/${log.logId}"
        return try {
            val uid = requireUserId()
            check(uid == log.userId) { "Cross-user deletion log write denied." }
            val docRef = db.collection("users").document(uid)
                .collection("deletionLogs").document(log.logId)
            val existing = try {
                docRef.get().await().exists()
            } catch (_: Exception) {
                false
            }
            if (!existing) {
                docRef.set(FirestoreDeletionLog.fromEntityToCreateMap(log)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertFolder(folder: FolderEntity): Result<Unit> {
        val docPath = "users/${folder.userId}/folders/${folder.id}"
        return try {
            val uid = requireUserId()
            check(uid == folder.userId) { "Cross-user folder write denied." }
            val docRef = db.collection("users").document(uid).collection("folders").document(folder.id)
            val exists = try {
                docRef.get().await().exists()
            } catch (_: Exception) {
                folder.lastSyncedAtMillis != null
            }
            if (exists) {
                docRef.update(FirestoreFolder.fromEntityToUpdateMap(folder)).await()
            } else {
                docRef.set(FirestoreFolder.fromEntityToCreateMap(folder)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateBackupMeta(userId: String, totalNotes: Int): Result<Unit> {
        val docPath = "users/$userId/meta/backupStatus"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Cross-user meta write denied." }
            val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(120).ifBlank { "Android Device" }
            val docRef = db.collection("users").document(uid).collection("meta").document("backupStatus")
            val exists = try {
                docRef.get().await().exists()
            } catch (_: Exception) {
                false
            }
            if (exists) {
                docRef.update(
                    mapOf(
                        "totalBackedUpNotes" to totalNotes.coerceAtLeast(0),
                        "deviceName" to deviceName,
                        "lastBackupAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "totalBackedUpNotes" to totalNotes.coerceAtLeast(0),
                        "deviceName" to deviceName,
                        "lastBackupAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun fetchAllCloudBackup(userId: String): Result<CloudBackupSnapshot> {
        val basePath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Cross-user restore denied." }
            val userDoc = db.collection("users").document(uid)
            val notes = userDoc.collection("notes").get().await()
                .toObjects(FirestoreNote::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val versions = userDoc.collection("noteVersions").get().await()
                .toObjects(FirestoreNoteVersion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val logs = userDoc.collection("deletionLogs").get().await()
                .toObjects(FirestoreDeletionLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val folders = userDoc.collection("folders").get().await()
                .toObjects(FirestoreFolder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val meta = userDoc.collection("meta").document("backupStatus").get().await()
                .toObject(FirestoreBackupMeta::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(CloudBackupSnapshot(notes, versions, logs, folders, meta))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, basePath)
            Result.failure(e)
        }
    }
}

data class CloudBackupSnapshot(
    val notes: List<FirestoreNote>,
    val versions: List<FirestoreNoteVersion>,
    val logs: List<FirestoreDeletionLog>,
    val folders: List<FirestoreFolder>,
    val meta: FirestoreBackupMeta?
)
