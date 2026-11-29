package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.CloudSyncStatus
import com.example.data.local.DeletionLogEntity
import com.example.data.local.FolderEntity
import com.example.data.local.NoteEntity
import com.example.data.local.NoteVersionEntity
import com.example.data.local.SortOrder
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.AiRepository
import com.example.data.remote.FirestoreSyncDataSource
import com.example.data.remote.SmartOrganizeResult
import com.example.data.remote.SmartSearchHit
import com.example.data.repo.NoteRepository
import com.example.util.AppLanguage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class SummaryResult(val text: String) : AiUiState
    data class ProofreadResult(val correctedText: String) : AiUiState
    data class OrganizeResult(val result: SmartOrganizeResult) : AiUiState
    data class Error(val message: String) : AiUiState
}

sealed interface SmartSearchUiState {
    data object Idle : SmartSearchUiState
    data object Loading : SmartSearchUiState
    data class Results(val hits: List<SmartSearchHit>) : SmartSearchUiState
    data class Error(val message: String) : SmartSearchUiState
}

class MainViewModel(
    private val repository: NoteRepository,
    private val remote: FirestoreSyncDataSource,
    private val prefsRepo: UserPreferencesRepository,
    private val aiRepository: AiRepository,
    val currentUserId: String,
    val userEmail: String,
    val userDisplayName: String,
    val userPhotoUrl: String?
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UserPreferences())

    private val _selectedFolderId = MutableStateFlow<String?>(null)
    val selectedFolderId: StateFlow<String?> = _selectedFolderId.asStateFlow()

    val activeNotes: StateFlow<List<NoteEntity>> = combine(
        repository.observeActiveNotes(currentUserId),
        preferences,
        _selectedFolderId
    ) { notes, prefs, folderId ->
        val filtered = if (folderId.isNullOrBlank()) notes else notes.filter { it.folderId == folderId }
        val sorted = when (prefs.sortOrder) {
            SortOrder.MODIFIED_DESC -> filtered.sortedWith(
                compareByDescending<NoteEntity> { it.pinned }.thenByDescending { it.updatedAtMillis }
            )
            SortOrder.CREATED_DESC -> filtered.sortedWith(
                compareByDescending<NoteEntity> { it.pinned }.thenByDescending { it.createdAtMillis }
            )
            SortOrder.TITLE_ASC -> filtered.sortedWith(
                compareByDescending<NoteEntity> { it.pinned }.thenBy { it.title.lowercase() }
            )
        }
        sorted
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val trashedNotes: StateFlow<List<NoteEntity>> = repository.observeTrashedNotes(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val favoriteNotes: StateFlow<List<NoteEntity>> = repository.observeFavoriteNotes(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val folders: StateFlow<List<FolderEntity>> = repository.observeActiveFolders(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val deletionLogs: StateFlow<List<DeletionLogEntity>> = repository.observeDeletionLogs(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val allVersions: StateFlow<List<NoteVersionEntity>> = repository.observeAllVersions(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val pendingSyncCount: StateFlow<Int> = repository.observePendingSyncCount(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    private val _syncStatus = MutableStateFlow(CloudSyncStatus.SYNCED)
    val syncStatus: StateFlow<CloudSyncStatus> = _syncStatus.asStateFlow()

    private val _syncErrorMessage = MutableStateFlow<String?>(null)
    val syncErrorMessage: StateFlow<String?> = _syncErrorMessage.asStateFlow()

    private val _aiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiState: StateFlow<AiUiState> = _aiState.asStateFlow()

    private val _smartSearchState = MutableStateFlow<SmartSearchUiState>(SmartSearchUiState.Idle)
    val smartSearchState: StateFlow<SmartSearchUiState> = _smartSearchState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        startCloudSyncListeners()
        bootstrapSyncAndRestore()
    }

    private fun bootstrapSyncAndRestore() {
        viewModelScope.launch {
            val localNotes = repository.observeActiveNotes(currentUserId).first()
            val localTrash = repository.observeTrashedNotes(currentUserId).first()
            if (localNotes.isEmpty() && localTrash.isEmpty()) {
                // Fresh install or new device: restore cloud backup automatically
                _syncStatus.value = CloudSyncStatus.SYNCING
                val res = repository.restoreFromCloudNow(currentUserId)
                _syncStatus.value = if (res.isSuccess) CloudSyncStatus.SYNCED else CloudSyncStatus.OFFLINE
            } else {
                repository.syncPendingChanges(currentUserId)
            }
        }
    }

    private fun startCloudSyncListeners() {
        viewModelScope.launch {
            remote.observeRemoteNotes(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Remote notes listener warning", rootError)
                    _syncStatus.value = CloudSyncStatus.OFFLINE
                    _syncErrorMessage.value = rootError.localizedMessage
                }
                .collect { remoteNotes ->
                    val now = System.currentTimeMillis()
                    repository.mergeRemoteNotes(currentUserId, remoteNotes.map { it.toEntity(now) })
                    if (pendingSyncCount.value == 0) {
                        _syncStatus.value = CloudSyncStatus.SYNCED
                        _syncErrorMessage.value = null
                    }
                }
        }

        viewModelScope.launch {
            remote.observeRemoteFolders(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Remote folders listener warning", firestoreError ?: error)
                }
                .collect { remoteFolders ->
                    val now = System.currentTimeMillis()
                    repository.mergeRemoteFolders(currentUserId, remoteFolders.map { it.toEntity(now) })
                }
        }
    }

    fun selectFolderFilter(folderId: String?) {
        _selectedFolderId.value = folderId
    }

    fun observeNote(noteId: String): Flow<NoteEntity?> = repository.observeNoteById(noteId)

    fun observeVersionsForNote(noteId: String): Flow<List<NoteVersionEntity>> =
        repository.observeVersionsForNote(currentUserId, noteId)

    suspend fun getNoteById(noteId: String): NoteEntity? = repository.getNoteById(noteId)

    fun saveNote(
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
        changeSummary: String = "Edited",
        onSaved: (NoteEntity) -> Unit = {}
    ) {
        viewModelScope.launch {
            _syncStatus.value = CloudSyncStatus.SYNCING
            val res = repository.saveNote(
                userId = currentUserId,
                existingId = existingId,
                title = title,
                content = content,
                folderId = folderId,
                category = category,
                colorKey = colorKey,
                tags = tags,
                checklistJson = checklistJson,
                attachmentsJson = attachmentsJson,
                autoCalcEnabled = autoCalcEnabled,
                pinned = pinned,
                favorite = favorite,
                reminderAtMillis = reminderAtMillis,
                createVersionSnapshot = true,
                changeSummary = changeSummary
            )
            res.onSuccess { saved ->
                if (reminderAtMillis != null && reminderAtMillis > System.currentTimeMillis()) {
                    repository.scheduleNoteReminder(
                        noteId = saved.id,
                        title = saved.title.ifBlank { "AI Note" },
                        preview = saved.content.take(140),
                        triggerAtMillis = reminderAtMillis
                    )
                }
                _syncStatus.value = if (pendingSyncCount.value == 0) CloudSyncStatus.SYNCED else CloudSyncStatus.PENDING
                onSaved(saved)
            }.onFailure { err ->
                _syncStatus.value = CloudSyncStatus.ERROR
                _messages.tryEmit(err.localizedMessage ?: "Failed to save note")
            }
        }
    }

    fun togglePin(note: NoteEntity) {
        viewModelScope.launch {
            repository.togglePin(note)
        }
    }

    fun toggleFavorite(note: NoteEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(note)
        }
    }

    fun moveNoteToTrash(noteId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.moveNoteToTrash(noteId)
            res.onSuccess {
                onDone()
                _messages.tryEmit("Moved to Trash")
            }.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "Failed to move note to trash")
            }
        }
    }

    fun restoreFromTrash(noteId: String) {
        viewModelScope.launch {
            repository.restoreNoteFromTrash(noteId).onSuccess {
                _messages.tryEmit("Note restored")
            }
        }
    }

    fun recoverAllTrash() {
        viewModelScope.launch {
            repository.recoverAllTrashedNotes(currentUserId).onSuccess {
                _messages.tryEmit("All trashed notes restored")
            }
        }
    }

    fun permanentlyDelete(noteId: String) {
        viewModelScope.launch {
            repository.permanentlyDeleteNote(noteId).onSuccess {
                _messages.tryEmit("Note permanently deleted")
            }
        }
    }

    fun restoreVersion(version: NoteVersionEntity, onRestored: (NoteEntity) -> Unit = {}) {
        viewModelScope.launch {
            repository.restoreVersion(version).onSuccess { restored ->
                _messages.tryEmit("Restored version v${version.versionNumber}")
                onRestored(restored)
            }.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "Failed to restore version")
            }
        }
    }

    fun saveFolder(name: String, colorKey: String = "jade", iconKey: String = "folder", existingId: String? = null) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.saveFolder(currentUserId, existingId, name, colorKey, iconKey).onFailure {
                _messages.tryEmit(it.localizedMessage ?: "Failed to save folder")
            }
        }
    }

    fun deleteFolder(folder: FolderEntity) {
        viewModelScope.launch {
            if (_selectedFolderId.value == folder.id) _selectedFolderId.value = null
            repository.deleteFolder(folder)
        }
    }

    fun backupNow() {
        viewModelScope.launch {
            _syncStatus.value = CloudSyncStatus.SYNCING
            _syncErrorMessage.value = null
            val res = repository.backupAllNow(currentUserId)
            res.onSuccess { count ->
                _syncStatus.value = CloudSyncStatus.SYNCED
                _messages.tryEmit("Backed up $count notes to Google Cloud")
            }.onFailure { err ->
                _syncStatus.value = CloudSyncStatus.ERROR
                _syncErrorMessage.value = err.localizedMessage
                _messages.tryEmit(err.localizedMessage ?: "Backup failed")
            }
        }
    }

    fun restoreNow() {
        viewModelScope.launch {
            _syncStatus.value = CloudSyncStatus.SYNCING
            _syncErrorMessage.value = null
            val res = repository.restoreFromCloudNow(currentUserId)
            res.onSuccess { count ->
                _syncStatus.value = CloudSyncStatus.SYNCED
                _messages.tryEmit("Restored $count notes from Google Cloud")
            }.onFailure { err ->
                _syncStatus.value = CloudSyncStatus.ERROR
                _syncErrorMessage.value = err.localizedMessage
                _messages.tryEmit(err.localizedMessage ?: "Restore failed")
            }
        }
    }

    // AI Operations (Firebase AI Logic)
    fun runAiSummarize(title: String, content: String) {
        if (content.isBlank()) return
        viewModelScope.launch {
            _aiState.value = AiUiState.Loading
            val res = aiRepository.summarizeNote(title, content, preferences.value.language)
            _aiState.value = res.fold(
                onSuccess = { AiUiState.SummaryResult(it) },
                onFailure = { AiUiState.Error(it.localizedMessage ?: "AI summary failed") }
            )
        }
    }

    fun runAiProofread(content: String) {
        if (content.isBlank()) return
        viewModelScope.launch {
            _aiState.value = AiUiState.Loading
            val res = aiRepository.proofreadAndFixSpelling(content, preferences.value.language)
            _aiState.value = res.fold(
                onSuccess = { AiUiState.ProofreadResult(it) },
                onFailure = { AiUiState.Error(it.localizedMessage ?: "AI proofread failed") }
            )
        }
    }

    fun runAiOrganize(title: String, content: String) {
        if (content.isBlank() && title.isBlank()) return
        viewModelScope.launch {
            _aiState.value = AiUiState.Loading
            val folderNames = folders.value.map { it.name }
            val res = aiRepository.smartOrganizeNote(title, content, folderNames)
            _aiState.value = res.fold(
                onSuccess = { AiUiState.OrganizeResult(it) },
                onFailure = { AiUiState.Error(it.localizedMessage ?: "AI organize failed") }
            )
        }
    }

    fun resetAiState() {
        _aiState.value = AiUiState.Idle
    }

    fun runAiSmartSearch(query: String) {
        if (query.isBlank()) {
            _smartSearchState.value = SmartSearchUiState.Idle
            return
        }
        viewModelScope.launch {
            _smartSearchState.value = SmartSearchUiState.Loading
            val candidates = activeNotes.value.map { Triple(it.id, it.title, it.content) }
            val res = aiRepository.smartSearchNotes(query, candidates)
            _smartSearchState.value = res.fold(
                onSuccess = { SmartSearchUiState.Results(it) },
                onFailure = { SmartSearchUiState.Error(it.localizedMessage ?: "AI search failed") }
            )
        }
    }

    fun clearAiSmartSearch() {
        _smartSearchState.value = SmartSearchUiState.Idle
    }

    // Preferences
    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { prefsRepo.setLanguage(language) }
    }

    fun setThemeMode(themeMode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(themeMode) }
    }

    fun setSortOrder(sortOrder: SortOrder) {
        viewModelScope.launch { prefsRepo.setSortOrder(sortOrder) }
    }

    fun setAutoCalcDefault(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoCalcDefault(enabled) }
    }

    fun enableAppLock(pin: String, biometric: Boolean) {
        viewModelScope.launch { prefsRepo.enableAppLockWithPin(pin, biometric) }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setBiometricEnabled(enabled) }
    }

    fun disableAppLock() {
        viewModelScope.launch { prefsRepo.disableAppLock() }
    }

    fun showMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    private companion object {
        const val TAG = "MainViewModel"
    }
}
