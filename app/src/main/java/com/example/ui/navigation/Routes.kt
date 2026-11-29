package com.example.ui.navigation

import kotlinx.serialization.Serializable

sealed interface AppRoute {
    @Serializable
    data object Home : AppRoute

    @Serializable
    data object Search : AppRoute

    @Serializable
    data object CreateNote : AppRoute

    @Serializable
    data class EditNote(val noteId: String) : AppRoute

    @Serializable
    data class SmartCalculator(val noteId: String? = null) : AppRoute

    @Serializable
    data object Folders : AppRoute

    @Serializable
    data object Favorites : AppRoute

    @Serializable
    data object TrashRecovery : AppRoute

    @Serializable
    data object BackupRestore : AppRoute

    @Serializable
    data object Settings : AppRoute
}
