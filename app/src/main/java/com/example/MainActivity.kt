package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.AiNoteDatabase
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.AiRepository
import com.example.data.remote.AuthManager
import com.example.data.remote.FirestoreSyncDataSource
import com.example.data.remote.authStateFlow
import com.example.data.repo.NoteRepository
import com.example.ui.screens.AppLockScreen
import com.example.ui.screens.MainAppShell
import com.example.ui.screens.SignInScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.AiNoteTheme
import com.example.ui.viewmodel.MainViewModel
import com.example.util.AppLocale
import com.example.util.configureAppCheck
import com.example.worker.ReminderWorker
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    private var pendingNoteId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must configure App Check before any Firebase SDK usage or ViewModel creation.
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        pendingNoteId = intent?.getStringExtra(ReminderWorker.EXTRA_NOTE_ID)

        val appContext = applicationContext
        val prefsRepo = UserPreferencesRepository(appContext)
        val database = AiNoteDatabase.getInstance(appContext)
        val remoteDataSource = FirestoreSyncDataSource(appContext)
        val aiRepository = AiRepository()
        val noteRepository = NoteRepository(appContext, database, remoteDataSource, prefsRepo)

        setContent {
            val prefs by prefsRepo.preferencesFlow.collectAsState(initial = UserPreferences())
            val strings = remember(prefs.language) { AppLocale.get(prefs.language) }
            val darkTheme = when (prefs.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            val auth = remember { Firebase.auth }
            val currentUser by auth.authStateFlow().collectAsState(initial = auth.currentUser)
            val scope = rememberCoroutineScope()
            val credentialManager = remember { CredentialManager.create(this) }

            var splashComplete by remember { mutableStateOf(false) }
            var sessionUnlocked by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                val startTime = System.currentTimeMillis()
                var finishedAuthAttempt = false
                AuthManager.attemptAutoSignIn(
                    context = this@MainActivity,
                    credentialManager = credentialManager,
                    scope = scope,
                    onAuthSuccess = { finishedAuthAttempt = true },
                    onUnauthenticated = { finishedAuthAttempt = true }
                )
                while (!finishedAuthAttempt && System.currentTimeMillis() - startTime < 1400L) {
                    delay(80L)
                }
                val elapsed = System.currentTimeMillis() - startTime
                if (elapsed < 500L) {
                    delay(500L - elapsed)
                }
                splashComplete = true
            }

            AiNoteTheme(darkTheme = darkTheme) {
                val user = currentUser
                when {
                    !splashComplete -> {
                        SplashScreen(strings = strings)
                    }
                    user == null -> {
                        sessionUnlocked = false
                        SignInScreen(
                            strings = strings,
                            language = prefs.language,
                            onLanguageChange = { lang ->
                                scope.launch { prefsRepo.setLanguage(lang) }
                            },
                            onAuthSuccess = {
                                // AuthStateListener updates currentUser reactively
                            }
                        )
                    }
                    prefs.appLockEnabled && !sessionUnlocked -> {
                        AppLockScreen(
                            strings = strings,
                            pinHash = prefs.pinHash,
                            pinSalt = prefs.pinSalt,
                            biometricEnabled = prefs.biometricEnabled,
                            onUnlocked = { sessionUnlocked = true }
                        )
                    }
                    else -> {
                        key(user.uid) {
                            val mainViewModel: MainViewModel = viewModel(
                                key = user.uid,
                                factory = viewModelFactory {
                                    initializer {
                                        MainViewModel(
                                            repository = noteRepository,
                                            remote = remoteDataSource,
                                            prefsRepo = prefsRepo,
                                            aiRepository = aiRepository,
                                            currentUserId = user.uid,
                                            userEmail = user.email.orEmpty(),
                                            userDisplayName = user.displayName.orEmpty(),
                                            userPhotoUrl = user.photoUrl?.toString()
                                        )
                                    }
                                }
                            )

                            MainAppShell(
                                viewModel = mainViewModel,
                                strings = strings,
                                initialNoteId = pendingNoteId,
                                onConsumedInitialNoteId = { pendingNoteId = null },
                                onSignOut = {
                                    AuthManager.signOut(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onSignOutComplete = { sessionUnlocked = false }
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val noteId = intent.getStringExtra(ReminderWorker.EXTRA_NOTE_ID)
        if (!noteId.isNullOrBlank()) {
            pendingNoteId = noteId
        }
    }
}
