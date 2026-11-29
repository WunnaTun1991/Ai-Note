package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.calc.LineDiffHelper
import com.example.data.local.NoteVersionEntity
import com.example.data.remote.SmartOrganizeResult
import com.example.ui.viewmodel.AiUiState
import com.example.util.AppLocale
import com.example.util.AppStrings
import com.example.util.ExportFormat

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiAssistantBottomSheet(
    strings: AppStrings,
    aiState: AiUiState,
    onSummarize: () -> Unit,
    onProofread: () -> Unit,
    onOrganize: () -> Unit,
    onApplyProofread: (String) -> Unit,
    onApplyOrganize: (SmartOrganizeResult) -> Unit,
    onAppendSummary: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.aiTools, style = MaterialTheme.typography.titleLarge)
            }
            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onSummarize,
                    modifier = Modifier.testTag("ai_summarize_btn")
                ) {
                    Icon(Icons.Filled.Summarize, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.aiSummarize)
                }
                FilledTonalButton(
                    onClick = onProofread,
                    modifier = Modifier.testTag("ai_proofread_btn")
                ) {
                    Icon(Icons.Filled.Spellcheck, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.aiProofread)
                }
                FilledTonalButton(
                    onClick = onOrganize,
                    modifier = Modifier.testTag("ai_organize_btn")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.aiOrganize)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            when (aiState) {
                is AiUiState.Idle -> {
                    Text(
                        text = strings.aiNoticeOffline,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                is AiUiState.Loading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Gemini AI...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                is AiUiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = aiState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                is AiUiState.SummaryResult -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(aiState.text, style = MaterialTheme.typography.bodyMedium)
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(onClick = { onAppendSummary(aiState.text) }) {
                                Icon(Icons.Filled.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.insertLineBack)
                            }
                        }
                    }
                }
                is AiUiState.ProofreadResult -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(aiState.correctedText, style = MaterialTheme.typography.bodyMedium)
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(onClick = { onApplyProofread(aiState.correctedText) }) {
                                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.confirm)
                            }
                        }
                    }
                }
                is AiUiState.OrganizeResult -> {
                    val res = aiState.result
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Category: ${res.suggestedCategory}", fontWeight = FontWeight.SemiBold)
                            if (res.suggestedFolder.isNotBlank()) {
                                Text("Folder: ${res.suggestedFolder}", style = MaterialTheme.typography.bodyMedium)
                            }
                            if (res.tags.isNotEmpty()) {
                                Text("Tags: ${res.tags.joinToString(", ")}", style = MaterialTheme.typography.bodyMedium)
                            }
                            if (res.detectedDates.isNotEmpty()) {
                                Text("Dates: ${res.detectedDates.joinToString(", ")}", style = MaterialTheme.typography.bodyMedium)
                            }
                            if (res.actionItems.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Actions: ${res.actionItems.joinToString(" • ")}", style = MaterialTheme.typography.bodySmall)
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(onClick = { onApplyOrganize(res) }) {
                                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.confirm)
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VersionHistoryBottomSheet(
    strings: AppStrings,
    currentContent: String,
    versions: List<NoteVersionEntity>,
    onRestoreVersion: (NoteVersionEntity) -> Unit,
    onInsertDeletedLine: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Text(strings.versionHistory, style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(10.dp))

            if (versions.isEmpty()) {
                Text(
                    text = strings.noHistoryTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(versions, key = { it.versionId }) { ver ->
                        val deletedLines = LineDiffHelper.findDeletedLines(ver.content, currentContent)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "v${ver.versionNumber} • ${ver.changeSummary}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = AppLocale.formatShortDate(ver.createdAtMillis),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = ver.content.take(220),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (deletedLines.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    HorizontalDivider()
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = strings.deletedLinesRecovery,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    deletedLines.take(3).forEach { line ->
                                        AssistChip(
                                            onClick = { onInsertDeletedLine(line) },
                                            label = { Text("+ ${line.take(48)}") },
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { onRestoreVersion(ver) },
                                    modifier = Modifier.testTag("restore_version_${ver.versionId}")
                                ) {
                                    Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.restoreVersion)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
fun ReminderAndExportDialog(
    strings: AppStrings,
    showReminderDialog: Boolean,
    onDismissReminder: () -> Unit,
    onPickReminderDelayMinutes: (Long) -> Unit,
    showExportDialog: Boolean,
    onDismissExport: () -> Unit,
    onExportFormat: (ExportFormat) -> Unit
) {
    if (showReminderDialog) {
        AlertDialog(
            onDismissRequest = onDismissReminder,
            title = { Text(strings.setReminder) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        15L to "15 min",
                        60L to "1 hour",
                        180L to "3 hours",
                        1440L to "Tomorrow (24h)"
                    ).forEach { (mins, label) ->
                        FilledTonalButton(
                            onClick = { onPickReminderDelayMinutes(mins) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissReminder) { Text(strings.cancel) }
            }
        )
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = onDismissExport,
            title = { Text("Export Note") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { onExportFormat(ExportFormat.TXT) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(strings.exportTxt) }
                    FilledTonalButton(
                        onClick = { onExportFormat(ExportFormat.PDF) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(strings.exportPdf) }
                    FilledTonalButton(
                        onClick = { onExportFormat(ExportFormat.CSV) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(strings.exportCsv) }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissExport) { Text(strings.cancel) }
            }
        )
    }
}
