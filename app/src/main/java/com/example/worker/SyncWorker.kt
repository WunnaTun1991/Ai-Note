package com.example.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.local.AiNoteDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.FirestoreSyncDataSource
import com.example.data.repo.NoteRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val currentUid = Firebase.auth.currentUser?.uid ?: return Result.success()
        val targetUid = inputData.getString(KEY_USER_ID)
        if (!targetUid.isNullOrBlank() && targetUid != currentUid) {
            return Result.success()
        }
        val db = AiNoteDatabase.getInstance(applicationContext)
        val remote = FirestoreSyncDataSource(applicationContext)
        val prefs = UserPreferencesRepository(applicationContext)
        val repo = NoteRepository(applicationContext, db, remote, prefs)

        val syncRes = repo.syncPendingChanges(currentUid)
        return if (syncRes.isSuccess) Result.success() else Result.retry()
    }

    companion object {
        const val KEY_USER_ID = "user_id"
    }
}
