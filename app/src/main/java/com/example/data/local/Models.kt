package com.example.data.local

import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable

@Serializable
data class ChecklistItem(
    val id: String,
    val text: String,
    val checked: Boolean = false
)

@Serializable
data class NoteAttachment(
    val id: String,
    val name: String,
    val uriString: String,
    val mimeType: String,
    val isImage: Boolean
)

enum class NoteColorKey(
    val key: String,
    val lightBg: Color,
    val darkBg: Color,
    val accent: Color
) {
    DEFAULT("default", Color(0xFFFFFDF8), Color(0xFF1A2422), Color(0xFF0F504A)),
    JADE("jade", Color(0xFFE7F6F2), Color(0xFF13312C), Color(0xFF0F766E)),
    AMBER("amber", Color(0xFFFFF5E0), Color(0xFF332610), Color(0xFFD97706)),
    SKY("sky", Color(0xFFEAF5FC), Color(0xFF122836), Color(0xFF0284C7)),
    ROSE("rose", Color(0xFFFDF0F2), Color(0xFF34181F), Color(0xFFE11D48)),
    LAVENDER("lavender", Color(0xFFF3EFFB), Color(0xFF241C38), Color(0xFF7C3AED));

    companion object {
        fun fromKey(key: String): NoteColorKey =
            entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class SortOrder {
    MODIFIED_DESC,
    CREATED_DESC,
    TITLE_ASC
}

enum class CloudSyncStatus {
    SYNCED,
    SYNCING,
    PENDING,
    OFFLINE,
    ERROR
}

enum class DeletionActionType {
    TRASHED,
    RESTORED,
    VERSION_RESTORED,
    PERMANENTLY_DELETED;

    companion object {
        fun safeParse(raw: String): DeletionActionType =
            entries.firstOrNull { it.name == raw } ?: TRASHED
    }
}
