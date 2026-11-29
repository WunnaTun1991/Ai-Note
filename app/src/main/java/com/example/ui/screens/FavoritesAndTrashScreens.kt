package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.calc.SmartCalculatorEngine
import com.example.data.local.DeletionActionType
import com.example.data.local.DeletionLogEntity
import com.example.data.local.NoteEntity
import com.example.data.local.NoteVersionEntity
import com.example.data.local.ThemeMode
import com.example.ui.components.NoteCard
import com.example.ui.theme.AppMonoFont
import com.example.util.AppLocale
import com.example.util.AppStrings
import java.math.BigDecimal

@Composable
fun FavoritesScreen(
    strings: AppStrings,
    favoriteNotes: List<NoteEntity>,
    themeMode: ThemeMode,
    onOpenNote: (String) -> Unit,
    onTogglePin: (NoteEntity) -> Unit,
    onToggleFavorite: (NoteEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val totalFavCalc = remember(favoriteNotes) {
        val values = favoriteNotes.mapNotNull { it.calculatedTotal }
        if (values.isEmpty()) null else BigDecimal.valueOf(values.sum())
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        Text(strings.navFavorites, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(10.dp))

        if (totalFavCalc != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.calculatedTotal, style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = SmartCalculatorEngine.formatNumber(totalFavCalc),
                        fontFamily = AppMonoFont,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        if (favoriteNotes.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(strings.noFavoritesTitle, style = MaterialTheme.typography.titleMedium)
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(favoriteNotes, key = { it.id }) { note ->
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashRecoveryScreen(
    strings: AppStrings,
    trashedNotes: List<NoteEntity>,
    deletionLogs: List<DeletionLogEntity>,
    allVersions: List<NoteVersionEntity>,
    onRestoreNote: (String) -> Unit,
    onRecoverAll: () -> Unit,
    onPermanentDelete: (String) -> Unit,
    onRestoreVersion: (NoteVersionEntity) -> Unit,
    onNavigateBack: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var pendingDeleteNoteId by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.trashAndRecovery) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (selectedTab == 0 && trashedNotes.isNotEmpty()) {
                        TextButton(
                            onClick = onRecoverAll,
                            modifier = Modifier.testTag("recover_all_btn")
                        ) {
                            Text(strings.recoverAll)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("${strings.trashTab} (${trashedNotes.size})") },
                    modifier = Modifier.testTag("trash_tab")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("${strings.recoveryLogTab} (${deletionLogs.size + allVersions.size})") },
                    modifier = Modifier.testTag("recovery_log_tab")
                )
            }

            if (selectedTab == 0) {
                if (trashedNotes.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Filled.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(strings.noTrashTitle, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(trashedNotes, key = { it.id }) { note ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        text = note.title.ifBlank { "Untitled" },
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    if (note.content.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = note.content.take(180),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = AppLocale.formatDateTime(note.trashedAtMillis ?: note.updatedAtMillis),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        FilledTonalButton(
                                            onClick = { onRestoreNote(note.id) },
                                            modifier = Modifier.testTag("restore_note_${note.id}")
                                        ) {
                                            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.restore)
                                        }
                                        OutlinedButton(
                                            onClick = { pendingDeleteNoteId = note.id },
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = MaterialTheme.colorScheme.error
                                            ),
                                            modifier = Modifier.testTag("perm_delete_${note.id}")
                                        ) {
                                            Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.deleteForever)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (deletionLogs.isEmpty() && allVersions.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(strings.noHistoryTitle, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (deletionLogs.isNotEmpty()) {
                            item {
                                Text(
                                    text = strings.recoveryLogTab,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            items(deletionLogs, key = { it.logId }) { log ->
                                val badgeColor = when (DeletionActionType.safeParse(log.actionType)) {
                                    DeletionActionType.RESTORED, DeletionActionType.VERSION_RESTORED -> MaterialTheme.colorScheme.primaryContainer
                                    DeletionActionType.PERMANENTLY_DELETED -> MaterialTheme.colorScheme.errorContainer
                                    DeletionActionType.TRASHED -> MaterialTheme.colorScheme.secondaryContainer
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = badgeColor.copy(alpha = 0.6f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(log.actionType, style = MaterialTheme.typography.labelLarge)
                                            Text(AppLocale.formatShortDate(log.timestampMillis), style = MaterialTheme.typography.labelSmall)
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(log.noteTitle, style = MaterialTheme.typography.titleMedium)
                                        if (log.notePreview.isNotBlank()) {
                                            Text(log.notePreview, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                        }
                                    }
                                }
                            }
                        }

                        if (allVersions.isNotEmpty()) {
                            item {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = strings.versionHistory,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            items(allVersions.take(40), key = { it.versionId }) { ver ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${ver.title.ifBlank { "Untitled" }} (v${ver.versionNumber})",
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Text(
                                                text = "${ver.changeSummary} • ${AppLocale.formatShortDate(ver.createdAtMillis)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = ver.content.take(120),
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 2
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        FilledTonalButton(onClick = { onRestoreVersion(ver) }) {
                                            Text(strings.restore)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val confirmTarget = pendingDeleteNoteId
    if (confirmTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteNoteId = null },
            title = { Text(strings.confirmPermanentDeleteTitle) },
            text = { Text(strings.confirmPermanentDeleteMsg) },
            confirmButton = {
                Button(
                    onClick = {
                        onPermanentDelete(confirmTarget)
                        pendingDeleteNoteId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_permanent_delete_btn")
                ) {
                    Text(strings.confirm)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteNoteId = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}
