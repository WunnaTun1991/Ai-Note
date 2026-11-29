package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CloudSyncStatus
import com.example.data.local.FolderEntity
import com.example.data.local.NoteEntity
import com.example.data.local.SortOrder
import com.example.data.local.ThemeMode
import com.example.ui.components.NoteCard
import com.example.util.AppStrings

@Composable
fun HomeScreen(
    strings: AppStrings,
    userName: String,
    notes: List<NoteEntity>,
    folders: List<FolderEntity>,
    selectedFolderId: String?,
    trashedCount: Int,
    pendingSyncCount: Int,
    syncStatus: CloudSyncStatus,
    sortOrder: SortOrder,
    themeMode: ThemeMode,
    onSelectFolder: (String?) -> Unit,
    onSortChange: (SortOrder) -> Unit,
    onOpenNote: (String) -> Unit,
    onTogglePin: (NoteEntity) -> Unit,
    onToggleFavorite: (NoteEntity) -> Unit,
    onOpenSmartCalc: () -> Unit,
    onOpenFolders: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val pinnedNotes = remember(notes) { notes.filter { it.pinned } }
    val unpinnedNotes = remember(notes) { notes.filter { !it.pinned } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        // Header row with title & sync badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.appName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (userName.isNotBlank()) {
                    Text(
                        text = userName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = when (syncStatus) {
                    CloudSyncStatus.SYNCED -> MaterialTheme.colorScheme.primaryContainer
                    CloudSyncStatus.ERROR -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.secondaryContainer
                },
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onOpenBackup)
                    .testTag("home_sync_badge")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when (syncStatus) {
                            CloudSyncStatus.SYNCED -> Icons.Filled.CloudDone
                            CloudSyncStatus.OFFLINE -> Icons.Filled.CloudOff
                            else -> Icons.Filled.CloudSync
                        },
                        contentDescription = strings.syncStatusLabel,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            pendingSyncCount > 0 -> "$pendingSyncCount"
                            syncStatus == CloudSyncStatus.SYNCED -> "Cloud"
                            syncStatus == CloudSyncStatus.SYNCING -> "Sync..."
                            else -> "Offline"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { sortMenuExpanded = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_sort_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort notes")
                }
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(strings.sortModified) },
                        onClick = {
                            onSortChange(SortOrder.MODIFIED_DESC)
                            sortMenuExpanded = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(strings.sortCreated) },
                        onClick = {
                            onSortChange(SortOrder.CREATED_DESC)
                            sortMenuExpanded = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(strings.sortTitle) },
                        onClick = {
                            onSortChange(SortOrder.TITLE_ASC)
                            sortMenuExpanded = false
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Quick Tools Strip (Smart Calculator, Folders, Trash, Backup)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                QuickActionPill(
                    icon = Icons.Filled.Calculate,
                    label = strings.smartCalculator,
                    onClick = onOpenSmartCalc,
                    tag = "quick_smart_calc"
                )
            }
            item {
                QuickActionPill(
                    icon = Icons.Filled.Folder,
                    label = "${strings.folders} (${folders.size})",
                    onClick = onOpenFolders,
                    tag = "quick_folders"
                )
            }
            item {
                QuickActionPill(
                    icon = Icons.Filled.DeleteSweep,
                    label = if (trashedCount > 0) "${strings.trashAndRecovery} ($trashedCount)" else strings.trashAndRecovery,
                    onClick = onOpenTrash,
                    tag = "quick_trash"
                )
            }
            item {
                QuickActionPill(
                    icon = Icons.Filled.Backup,
                    label = strings.backupDashboard,
                    onClick = onOpenBackup,
                    tag = "quick_backup"
                )
            }
        }

        if (folders.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    FilterChip(
                        selected = selectedFolderId == null,
                        onClick = { onSelectFolder(null) },
                        label = { Text(strings.allFolders) }
                    )
                }
                items(folders, key = { it.id }) { folder ->
                    FilterChip(
                        selected = selectedFolderId == folder.id,
                        onClick = { onSelectFolder(if (selectedFolderId == folder.id) null else folder.id) },
                        label = { Text(folder.name) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (notes.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_empty_notes_1795946130069),
                        contentDescription = strings.emptyNotesTitle,
                        modifier = Modifier
                            .size(180.dp)
                            .clip(RoundedCornerShape(24.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = strings.emptyNotesTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = strings.emptyNotesSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (pinnedNotes.isNotEmpty()) {
                    item {
                        Text(
                            text = strings.pinnedNotes,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    items(pinnedNotes, key = { "pin_${it.id}" }) { note ->
                        NoteCard(
                            note = note,
                            themeMode = themeMode,
                            onClick = { onOpenNote(note.id) },
                            onTogglePin = { onTogglePin(note) },
                            onToggleFavorite = { onToggleFavorite(note) }
                        )
                    }
                    if (unpinnedNotes.isNotEmpty()) {
                        item {
                            Text(
                                text = strings.otherNotes,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                            )
                        }
                    }
                }

                items(unpinnedNotes, key = { it.id }) { note ->
                    NoteCard(
                        note = note,
                        themeMode = themeMode,
                        onClick = { onOpenNote(note.id) },
                        onTogglePin = { onTogglePin(note) },
                        onToggleFavorite = { onToggleFavorite(note) }
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
