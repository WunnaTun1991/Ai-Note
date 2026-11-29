package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.CloudSyncStatus
import com.example.data.local.NoteEntity
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferences
import com.example.util.AppLanguage
import com.example.util.AppLocale
import com.example.util.AppStrings
import com.example.util.ExportFormat
import com.example.util.NoteExporter
import com.example.util.SecurityUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreScreen(
    strings: AppStrings,
    userEmail: String,
    userDisplayName: String,
    userPhotoUrl: String?,
    totalActiveNotes: Int,
    trashedCount: Int,
    versionsCount: Int,
    pendingSyncCount: Int,
    lastBackupMillis: Long,
    syncStatus: CloudSyncStatus,
    syncErrorMessage: String?,
    onBackupNow: () -> Unit,
    onRestoreNow: () -> Unit,
    onOpenTrash: () -> Unit,
    onNavigateBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.backupDashboard) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Connected Google Account Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!userPhotoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = userPhotoUrl,
                            contentDescription = "Google Avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Icon(
                            Icons.Filled.AccountCircle,
                            contentDescription = "Account",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(52.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(strings.connectedAccount, style = MaterialTheme.typography.labelMedium)
                        Text(userDisplayName.ifBlank { "Google User" }, style = MaterialTheme.typography.titleMedium)
                        Text(userEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Stats Grid
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                BackupStatTile(strings.totalNotesLabel, totalActiveNotes.toString(), Modifier.weight(1f))
                BackupStatTile(strings.pendingBackupLabel, pendingSyncCount.toString(), Modifier.weight(1f))
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                BackupStatTile(strings.trashTab, trashedCount.toString(), Modifier.weight(1f))
                BackupStatTile(strings.versionHistory, versionsCount.toString(), Modifier.weight(1f))
            }

            // Sync Status & Last Backup Time
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(strings.syncStatusLabel, style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = when (syncStatus) {
                                CloudSyncStatus.SYNCED -> strings.statusSynced
                                CloudSyncStatus.SYNCING -> strings.statusSyncing
                                CloudSyncStatus.PENDING -> strings.statusPending
                                CloudSyncStatus.OFFLINE -> strings.statusOffline
                                CloudSyncStatus.ERROR -> strings.statusError
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (syncStatus == CloudSyncStatus.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(strings.lastBackupLabel, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = if (lastBackupMillis > 0L) AppLocale.formatDateTime(lastBackupMillis) else strings.neverBackedUp,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (!syncErrorMessage.isNullOrBlank()) {
                        Text(
                            text = syncErrorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Action Buttons
            Button(
                onClick = onBackupNow,
                enabled = syncStatus != CloudSyncStatus.SYNCING,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("backup_now_btn")
            ) {
                Icon(Icons.Filled.Backup, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.backupNow, style = MaterialTheme.typography.titleMedium)
            }

            FilledTonalButton(
                onClick = onRestoreNow,
                enabled = syncStatus != CloudSyncStatus.SYNCING,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("restore_now_btn")
            ) {
                Icon(Icons.Filled.CloudDownload, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.restoreNow, style = MaterialTheme.typography.titleMedium)
            }

            OutlinedButton(
                onClick = onOpenTrash,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Icon(Icons.Filled.DeleteSweep, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.trashAndRecovery)
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun BackupStatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    strings: AppStrings,
    prefs: UserPreferences,
    userEmail: String,
    userDisplayName: String,
    allActiveNotes: List<NoteEntity>,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onAutoCalcDefaultChange: (Boolean) -> Unit,
    onEnableAppLock: (String, Boolean) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onDisableAppLock: () -> Unit,
    onOpenBackupDashboard: () -> Unit,
    onOpenFolders: () -> Unit,
    onOpenTrash: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showSetPinDialog by remember { mutableStateOf(false) }
    var newPin by remember { mutableStateOf("") }
    var useBiometricOnEnable by remember { mutableStateOf(SecurityUtils.canUseBiometric(context)) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        Text(strings.navSettings, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)

        // Account Banner
        Surface(
            onClick = onOpenBackupDashboard,
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.CloudSync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(userDisplayName.ifBlank { "Google Account" }, style = MaterialTheme.typography.titleMedium)
                    Text(userEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(strings.backupDashboard, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }

        // Language Selection
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(strings.languageLabel, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = prefs.language == AppLanguage.MYANMAR,
                        onClick = { onLanguageChange(AppLanguage.MYANMAR) },
                        label = { Text("မြန်မာ (Burmese)") },
                        modifier = Modifier.testTag("lang_myanmar_chip")
                    )
                    FilterChip(
                        selected = prefs.language == AppLanguage.ENGLISH,
                        onClick = { onLanguageChange(AppLanguage.ENGLISH) },
                        label = { Text("English") },
                        modifier = Modifier.testTag("lang_english_chip")
                    )
                }
            }
        }

        // Theme Selection
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(strings.themeLabel, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = prefs.themeMode == ThemeMode.SYSTEM,
                        onClick = { onThemeChange(ThemeMode.SYSTEM) },
                        label = { Text(strings.themeSystem) }
                    )
                    FilterChip(
                        selected = prefs.themeMode == ThemeMode.LIGHT,
                        onClick = { onThemeChange(ThemeMode.LIGHT) },
                        label = { Text(strings.themeLight) }
                    )
                    FilterChip(
                        selected = prefs.themeMode == ThemeMode.DARK,
                        onClick = { onThemeChange(ThemeMode.DARK) },
                        label = { Text(strings.themeDark) }
                    )
                }
            }
        }

        // Auto-Calculator & Security App Lock
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.autoCalcOn, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Switch(
                        checked = prefs.autoCalcDefault,
                        onCheckedChange = onAutoCalcDefaultChange
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.appLockTitle, style = MaterialTheme.typography.titleMedium)
                        Text(strings.appLockSubtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = prefs.appLockEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                newPin = ""
                                showSetPinDialog = true
                            } else {
                                onDisableAppLock()
                            }
                        },
                        modifier = Modifier.testTag("settings_applock_switch")
                    )
                }

                if (prefs.appLockEnabled && SecurityUtils.canUseBiometric(context)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.biometricUnlock, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(
                            checked = prefs.biometricEnabled,
                            onCheckedChange = onToggleBiometric
                        )
                    }
                }
            }
        }

        // Quick Navigation Links
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(onClick = onOpenFolders, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.folders)
            }
            FilledTonalButton(onClick = onOpenTrash, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.trashTab)
            }
        }

        // Export All Notes
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(strings.exportAllNotes, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { NoteExporter.exportAndShare(context, allActiveNotes, ExportFormat.TXT, "ai_note_backup") },
                        enabled = allActiveNotes.isNotEmpty()
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.exportTxt)
                    }
                    OutlinedButton(
                        onClick = { NoteExporter.exportAndShare(context, allActiveNotes, ExportFormat.PDF, "ai_note_backup") },
                        enabled = allActiveNotes.isNotEmpty()
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.exportPdf)
                    }
                    OutlinedButton(
                        onClick = { NoteExporter.exportAndShare(context, allActiveNotes, ExportFormat.CSV, "ai_note_backup") },
                        enabled = allActiveNotes.isNotEmpty()
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.exportCsv)
                    }
                }
            }
        }

        // Sign Out
        OutlinedButton(
            onClick = onSignOut,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("settings_sign_out_btn")
        ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(strings.signOut)
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showSetPinDialog) {
        AlertDialog(
            onDismissRequest = { showSetPinDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Lock, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.setPinTitle)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 4 && it.all { ch -> ch.isDigit() }) newPin = it },
                        label = { Text("4-digit PIN") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("set_pin_input")
                    )
                    if (SecurityUtils.canUseBiometric(context)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(strings.biometricUnlock, style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = useBiometricOnEnable, onCheckedChange = { useBiometricOnEnable = it })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPin.length == 4) {
                            onEnableAppLock(newPin, useBiometricOnEnable)
                            showSetPinDialog = false
                        }
                    },
                    enabled = newPin.length == 4,
                    modifier = Modifier.testTag("confirm_set_pin_btn")
                ) {
                    Text(strings.confirm)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSetPinDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}
