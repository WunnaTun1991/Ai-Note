package com.example.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.navigation.AppRoute
import com.example.ui.viewmodel.MainViewModel
import com.example.util.AppStrings

@Composable
fun MainAppShell(
    viewModel: MainViewModel,
    strings: AppStrings,
    initialNoteId: String?,
    onConsumedInitialNoteId: () -> Unit,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val prefs by viewModel.preferences.collectAsState()
    val activeNotes by viewModel.activeNotes.collectAsState()
    val favoriteNotes by viewModel.favoriteNotes.collectAsState()
    val trashedNotes by viewModel.trashedNotes.collectAsState()
    val folders by viewModel.folders.collectAsState()
    val selectedFolderId by viewModel.selectedFolderId.collectAsState()
    val deletionLogs by viewModel.deletionLogs.collectAsState()
    val allVersions by viewModel.allVersions.collectAsState()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    val syncErrorMessage by viewModel.syncErrorMessage.collectAsState()

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(initialNoteId) {
        if (!initialNoteId.isNullOrBlank()) {
            navController.navigate(AppRoute.EditNote(initialNoteId))
            onConsumedInitialNoteId()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val isHome = currentDestination?.hasRoute<AppRoute.Home>() == true
    val isSearch = currentDestination?.hasRoute<AppRoute.Search>() == true
    val isFavorites = currentDestination?.hasRoute<AppRoute.Favorites>() == true
    val isSettings = currentDestination?.hasRoute<AppRoute.Settings>() == true

    val showTopLevelNav = currentDestination == null || isHome || isSearch || isFavorites || isSettings

    fun navigateToTopLevel(route: AppRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    NavigationBar(
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        NavigationBarItem(
                            selected = isHome,
                            onClick = { navigateToTopLevel(AppRoute.Home) },
                            icon = {
                                Icon(
                                    if (isHome) Icons.Filled.Home else Icons.Outlined.Home,
                                    contentDescription = strings.navHome
                                )
                            },
                            label = {
                                Text(strings.navHome, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            modifier = Modifier.testTag("nav_home")
                        )
                        NavigationBarItem(
                            selected = isSearch,
                            onClick = { navigateToTopLevel(AppRoute.Search) },
                            icon = {
                                Icon(
                                    if (isSearch) Icons.Filled.Search else Icons.Outlined.Search,
                                    contentDescription = strings.navSearch
                                )
                            },
                            label = {
                                Text(strings.navSearch, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            modifier = Modifier.testTag("nav_search")
                        )
                        NavigationBarItem(
                            selected = false,
                            onClick = { navController.navigate(AppRoute.CreateNote) },
                            icon = {
                                Icon(
                                    imageVector = Icons.Filled.AddCircle,
                                    contentDescription = strings.navAdd,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                            },
                            label = {
                                Text(
                                    strings.navAdd,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag("nav_add_note")
                        )
                        NavigationBarItem(
                            selected = isFavorites,
                            onClick = { navigateToTopLevel(AppRoute.Favorites) },
                            icon = {
                                Icon(
                                    if (isFavorites) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                    contentDescription = strings.navFavorites
                                )
                            },
                            label = {
                                Text(strings.navFavorites, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            modifier = Modifier.testTag("nav_favorites")
                        )
                        NavigationBarItem(
                            selected = isSettings,
                            onClick = { navigateToTopLevel(AppRoute.Settings) },
                            icon = {
                                Icon(
                                    if (isSettings) Icons.Filled.Settings else Icons.Outlined.Settings,
                                    contentDescription = strings.navSettings
                                )
                            },
                            label = {
                                Text(strings.navSettings, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            modifier = Modifier.testTag("nav_settings")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .let { mod ->
                        if (showTopLevelNav) mod.windowInsetsPadding(WindowInsets.statusBars) else mod
                    }
            ) {
                if (showTopLevelNav && useRail) {
                    NavigationRail(
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        Spacer(modifier = Modifier.weight(0.15f))
                        NavigationRailItem(
                            selected = isHome,
                            onClick = { navigateToTopLevel(AppRoute.Home) },
                            icon = { Icon(if (isHome) Icons.Filled.Home else Icons.Outlined.Home, contentDescription = strings.navHome) },
                            label = { Text(strings.navHome, maxLines = 1) },
                            modifier = Modifier.testTag("rail_home")
                        )
                        NavigationRailItem(
                            selected = isSearch,
                            onClick = { navigateToTopLevel(AppRoute.Search) },
                            icon = { Icon(if (isSearch) Icons.Filled.Search else Icons.Outlined.Search, contentDescription = strings.navSearch) },
                            label = { Text(strings.navSearch, maxLines = 1) },
                            modifier = Modifier.testTag("rail_search")
                        )
                        NavigationRailItem(
                            selected = false,
                            onClick = { navController.navigate(AppRoute.CreateNote) },
                            icon = {
                                Icon(
                                    Icons.Filled.AddCircle,
                                    contentDescription = strings.navAdd,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(30.dp)
                                )
                            },
                            label = { Text(strings.navAdd, color = MaterialTheme.colorScheme.primary, maxLines = 1) },
                            modifier = Modifier.testTag("rail_add_note")
                        )
                        NavigationRailItem(
                            selected = isFavorites,
                            onClick = { navigateToTopLevel(AppRoute.Favorites) },
                            icon = { Icon(if (isFavorites) Icons.Filled.Star else Icons.Outlined.StarBorder, contentDescription = strings.navFavorites) },
                            label = { Text(strings.navFavorites, maxLines = 1) },
                            modifier = Modifier.testTag("rail_favorites")
                        )
                        NavigationRailItem(
                            selected = isSettings,
                            onClick = { navigateToTopLevel(AppRoute.Settings) },
                            icon = { Icon(if (isSettings) Icons.Filled.Settings else Icons.Outlined.Settings, contentDescription = strings.navSettings) },
                            label = { Text(strings.navSettings, maxLines = 1) },
                            modifier = Modifier.testTag("rail_settings")
                        )
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = AppRoute.Home,
                        modifier = Modifier
                            .fillMaxSize()
                            .let { if (useRail) it.widthIn(max = 840.dp) else it }
                    ) {
                        composable<AppRoute.Home> {
                            HomeScreen(
                                strings = strings,
                                userName = viewModel.userDisplayName,
                                notes = activeNotes,
                                folders = folders,
                                selectedFolderId = selectedFolderId,
                                trashedCount = trashedNotes.size,
                                pendingSyncCount = pendingSyncCount,
                                syncStatus = syncStatus,
                                sortOrder = prefs.sortOrder,
                                themeMode = prefs.themeMode,
                                onSelectFolder = { viewModel.selectFolderFilter(it) },
                                onSortChange = { viewModel.setSortOrder(it) },
                                onOpenNote = { noteId -> navController.navigate(AppRoute.EditNote(noteId)) },
                                onTogglePin = { viewModel.togglePin(it) },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onOpenSmartCalc = { navController.navigate(AppRoute.SmartCalculator()) },
                                onOpenFolders = { navController.navigate(AppRoute.Folders) },
                                onOpenTrash = { navController.navigate(AppRoute.TrashRecovery) },
                                onOpenBackup = { navController.navigate(AppRoute.BackupRestore) }
                            )
                        }

                        composable<AppRoute.Search> {
                            SearchScreen(
                                strings = strings,
                                notes = activeNotes,
                                themeMode = prefs.themeMode,
                                viewModel = viewModel,
                                onOpenNote = { noteId -> navController.navigate(AppRoute.EditNote(noteId)) }
                            )
                        }

                        composable<AppRoute.CreateNote> {
                            NoteEditorScreen(
                                noteId = null,
                                viewModel = viewModel,
                                strings = strings,
                                language = prefs.language,
                                folders = folders,
                                autoCalcDefault = prefs.autoCalcDefault,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable<AppRoute.EditNote> { backStackEntry ->
                            val route = backStackEntry.toRoute<AppRoute.EditNote>()
                            NoteEditorScreen(
                                noteId = route.noteId,
                                viewModel = viewModel,
                                strings = strings,
                                language = prefs.language,
                                folders = folders,
                                autoCalcDefault = prefs.autoCalcDefault,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable<AppRoute.SmartCalculator> { backStackEntry ->
                            val route = backStackEntry.toRoute<AppRoute.SmartCalculator>()
                            SmartCalculatorScreen(
                                noteId = route.noteId,
                                viewModel = viewModel,
                                strings = strings,
                                onNavigateBack = { navController.popBackStack() },
                                onSavedToNote = { savedId ->
                                    navController.popBackStack()
                                    navController.navigate(AppRoute.EditNote(savedId))
                                }
                            )
                        }

                        composable<AppRoute.Folders> {
                            FoldersScreen(
                                strings = strings,
                                folders = folders,
                                notes = activeNotes,
                                onCreateFolder = { name, color -> viewModel.saveFolder(name, color) },
                                onDeleteFolder = { viewModel.deleteFolder(it) },
                                onSelectFolderAndGoHome = { folderId ->
                                    viewModel.selectFolderFilter(folderId)
                                    navController.popBackStack()
                                },
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable<AppRoute.Favorites> {
                            FavoritesScreen(
                                strings = strings,
                                favoriteNotes = favoriteNotes,
                                themeMode = prefs.themeMode,
                                onOpenNote = { noteId -> navController.navigate(AppRoute.EditNote(noteId)) },
                                onTogglePin = { viewModel.togglePin(it) },
                                onToggleFavorite = { viewModel.toggleFavorite(it) }
                            )
                        }

                        composable<AppRoute.TrashRecovery> {
                            TrashRecoveryScreen(
                                strings = strings,
                                trashedNotes = trashedNotes,
                                deletionLogs = deletionLogs,
                                allVersions = allVersions,
                                onRestoreNote = { viewModel.restoreFromTrash(it) },
                                onRecoverAll = { viewModel.recoverAllTrash() },
                                onPermanentDelete = { viewModel.permanentlyDelete(it) },
                                onRestoreVersion = { ver ->
                                    viewModel.restoreVersion(ver) { restored ->
                                        navController.navigate(AppRoute.EditNote(restored.id))
                                    }
                                },
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable<AppRoute.BackupRestore> {
                            BackupRestoreScreen(
                                strings = strings,
                                userEmail = viewModel.userEmail,
                                userDisplayName = viewModel.userDisplayName,
                                userPhotoUrl = viewModel.userPhotoUrl,
                                totalActiveNotes = activeNotes.size,
                                trashedCount = trashedNotes.size,
                                versionsCount = allVersions.size,
                                pendingSyncCount = pendingSyncCount,
                                lastBackupMillis = prefs.lastBackupMillis,
                                syncStatus = syncStatus,
                                syncErrorMessage = syncErrorMessage,
                                onBackupNow = { viewModel.backupNow() },
                                onRestoreNow = { viewModel.restoreNow() },
                                onOpenTrash = { navController.navigate(AppRoute.TrashRecovery) },
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable<AppRoute.Settings> {
                            SettingsScreen(
                                strings = strings,
                                prefs = prefs,
                                userEmail = viewModel.userEmail,
                                userDisplayName = viewModel.userDisplayName,
                                allActiveNotes = activeNotes,
                                onLanguageChange = { viewModel.setLanguage(it) },
                                onThemeChange = { viewModel.setThemeMode(it) },
                                onAutoCalcDefaultChange = { viewModel.setAutoCalcDefault(it) },
                                onEnableAppLock = { pin, bio -> viewModel.enableAppLock(pin, bio) },
                                onToggleBiometric = { viewModel.setBiometricEnabled(it) },
                                onDisableAppLock = { viewModel.disableAppLock() },
                                onOpenBackupDashboard = { navController.navigate(AppRoute.BackupRestore) },
                                onOpenFolders = { navController.navigate(AppRoute.Folders) },
                                onOpenTrash = { navController.navigate(AppRoute.TrashRecovery) },
                                onSignOut = onSignOut
                            )
                        }
                    }
                }
            }
        }
    }
}
