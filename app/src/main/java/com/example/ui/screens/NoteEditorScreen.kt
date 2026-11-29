package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.calc.SmartCalculatorEngine
import com.example.data.local.ChecklistItem
import com.example.data.local.FolderEntity
import com.example.data.local.NoteAttachment
import com.example.data.local.NoteColorKey
import com.example.data.local.NoteEntity
import com.example.ui.theme.AppMonoFont
import com.example.ui.viewmodel.MainViewModel
import com.example.util.AppLanguage
import com.example.util.AppLocale
import com.example.util.AppStrings
import com.example.util.NoteExporter
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NoteEditorScreen(
    noteId: String?,
    viewModel: MainViewModel,
    strings: AppStrings,
    language: AppLanguage,
    folders: List<FolderEntity>,
    autoCalcDefault: Boolean,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val existingNote by if (noteId != null) {
        viewModel.observeNote(noteId).collectAsState(initial = null)
    } else {
        remember { mutableStateOf<NoteEntity?>(null) }
    }

    val versions by if (noteId != null) {
        viewModel.observeVersionsForNote(noteId).collectAsState(initial = emptyList())
    } else {
        remember { mutableStateOf(emptyList()) }
    }

    val aiState by viewModel.aiState.collectAsState()

    var initialized by remember(noteId) { mutableStateOf(false) }
    var activeNoteId by remember(noteId) { mutableStateOf(noteId) }
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var folderId by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("General") }
    var colorKey by remember { mutableStateOf("default") }
    var tagsText by remember { mutableStateOf("") }
    var autoCalcEnabled by remember { mutableStateOf(autoCalcDefault) }
    var pinned by remember { mutableStateOf(false) }
    var favorite by remember { mutableStateOf(false) }
    var reminderAtMillis by remember { mutableStateOf<Long?>(null) }
    var checklist by remember { mutableStateOf<List<ChecklistItem>>(emptyList()) }
    var attachments by remember { mutableStateOf<List<NoteAttachment>>(emptyList()) }
    var newChecklistInput by remember { mutableStateOf("") }

    // Undo / Redo stack for content safety
    val undoStack = remember { mutableStateListOf<String>() }
    val redoStack = remember { mutableStateListOf<String>() }

    fun updateContentWithUndo(newText: String) {
        if (newText != content) {
            if (undoStack.size > 40) undoStack.removeAt(0)
            undoStack.add(content)
            redoStack.clear()
            content = newText
        }
    }

    LaunchedEffect(existingNote?.id) {
        val loaded = existingNote
        if (loaded != null && !initialized) {
            activeNoteId = loaded.id
            title = loaded.title
            content = loaded.content
            folderId = loaded.folderId
            category = loaded.category
            colorKey = loaded.colorKey
            tagsText = loaded.tagsCsv
            autoCalcEnabled = loaded.autoCalcEnabled
            pinned = loaded.pinned
            favorite = loaded.favorite
            reminderAtMillis = loaded.reminderAtMillis
            checklist = runCatching { Json.decodeFromString<List<ChecklistItem>>(loaded.checklistJson) }.getOrDefault(emptyList())
            attachments = runCatching { Json.decodeFromString<List<NoteAttachment>>(loaded.attachmentsJson) }.getOrDefault(emptyList())
            initialized = true
        }
    }

    var showAiSheet by remember { mutableStateOf(false) }
    var showVersionSheet by remember { mutableStateOf(false) }
    var showReminderDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var folderMenuExpanded by remember { mutableStateOf(false) }

    val calcSummary = remember(content, autoCalcEnabled) {
        if (autoCalcEnabled) SmartCalculatorEngine.evaluateNote(content) else null
    }

    // Voice-to-text launcher (zero permissions required using RecognizerIntent)
    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                val sep = if (content.isBlank() || content.endsWith("\n") || content.endsWith(" ")) "" else " "
                updateContentWithUndo(content + sep + spoken)
            }
        }
    }

    // Zero-permission Photo Picker
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val item = NoteAttachment(
                id = UUID.randomUUID().toString(),
                name = queryDisplayName(context, uri) ?: "Image",
                uriString = uri.toString(),
                mimeType = context.contentResolver.getType(uri) ?: "image/*",
                isImage = true
            )
            attachments = attachments + item
        }
    }

    // Zero-permission Document Picker (SAF)
    val docPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val item = NoteAttachment(
                id = UUID.randomUUID().toString(),
                name = queryDisplayName(context, uri) ?: "Document",
                uriString = uri.toString(),
                mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream",
                isImage = false
            )
            attachments = attachments + item
        }
    }

    // Runtime notification permission for reminders on Android 13+
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showReminderDialog = true
        } else {
            viewModel.showMessage("Notification permission denied; reminder cannot notify.")
        }
    }

    fun persistAndExit() {
        val hasContent = title.isNotBlank() || content.isNotBlank() || checklist.isNotEmpty() || attachments.isNotEmpty()
        if (!hasContent) {
            onNavigateBack()
            return
        }
        viewModel.saveNote(
            existingId = activeNoteId,
            title = title,
            content = content,
            folderId = folderId,
            category = category,
            colorKey = colorKey,
            tags = tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() },
            checklistJson = Json.encodeToString(checklist),
            attachmentsJson = Json.encodeToString(attachments),
            autoCalcEnabled = autoCalcEnabled,
            pinned = pinned,
            favorite = favorite,
            reminderAtMillis = reminderAtMillis,
            changeSummary = if (activeNoteId == null) "Created" else "Edited"
        ) {
            onNavigateBack()
        }
    }

    BackHandler {
        persistAndExit()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (activeNoteId == null) strings.newNote else strings.editNote,
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = { persistAndExit() },
                        modifier = Modifier.testTag("editor_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (undoStack.isNotEmpty()) {
                                redoStack.add(content)
                                content = undoStack.removeAt(undoStack.lastIndex)
                            }
                        },
                        enabled = undoStack.isNotEmpty(),
                        modifier = Modifier.testTag("editor_undo_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = strings.undo)
                    }
                    IconButton(
                        onClick = {
                            if (redoStack.isNotEmpty()) {
                                undoStack.add(content)
                                content = redoStack.removeAt(redoStack.lastIndex)
                            }
                        },
                        enabled = redoStack.isNotEmpty(),
                        modifier = Modifier.testTag("editor_redo_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = strings.redo)
                    }
                    IconButton(
                        onClick = { pinned = !pinned },
                        modifier = Modifier.testTag("editor_pin_btn")
                    ) {
                        Icon(
                            if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            contentDescription = strings.pinNote,
                            tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = { favorite = !favorite },
                        modifier = Modifier.testTag("editor_fav_btn")
                    ) {
                        Icon(
                            if (favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = strings.favoriteNote,
                            tint = if (favorite) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = { persistAndExit() },
                        modifier = Modifier.testTag("editor_save_btn")
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = strings.saveNote, tint = MaterialTheme.colorScheme.primary)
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
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
            ) {
                // Folder, Color, Auto-Calc Metadata row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        val folderName = folders.firstOrNull { it.id == folderId }?.name ?: category
                        AssistChip(
                            onClick = { folderMenuExpanded = true },
                            label = { Text(folderName) }
                        )
                        DropdownMenu(
                            expanded = folderMenuExpanded,
                            onDismissRequest = { folderMenuExpanded = false }
                        ) {
                            listOf("General", "Finance", "Work", "Study", "Personal").forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(cat) },
                                    onClick = {
                                        category = cat
                                        folderId = ""
                                        folderMenuExpanded = false
                                    }
                                )
                            }
                            folders.forEach { f ->
                                DropdownMenuItem(
                                    text = { Text("📁 ${f.name}") },
                                    onClick = {
                                        folderId = f.id
                                        category = f.name
                                        folderMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    FilterChip(
                        selected = autoCalcEnabled,
                        onClick = { autoCalcEnabled = !autoCalcEnabled },
                        leadingIcon = {
                            Icon(Icons.Filled.Calculate, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(if (autoCalcEnabled) strings.autoCalcOn else strings.autoCalcOff) },
                        modifier = Modifier.testTag("editor_autocalc_toggle")
                    )

                    NoteColorKey.entries.forEach { ck ->
                        val selected = ck.key == colorKey
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(ck.accent.copy(alpha = if (selected) 1f else 0.35f))
                                .clickable { colorKey = ck.key },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = ck.key,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = { Text(strings.noteTitleHint, style = MaterialTheme.typography.headlineSmall) },
                    textStyle = MaterialTheme.typography.headlineSmall,
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_title_input")
                )

                OutlinedTextField(
                    value = content,
                    onValueChange = { updateContentWithUndo(it) },
                    placeholder = { Text(strings.noteContentHint) },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    minLines = 7,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_content_input")
                )

                // Live Smart Calculator Results Panel
                if (calcSummary != null && calcSummary.lineResults.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .testTag("editor_calc_panel")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.calculatedTotal,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                if (calcSummary.formattedGrandTotal != null) {
                                    Text(
                                        text = "= ${calcSummary.formattedGrandTotal}",
                                        fontFamily = AppMonoFont,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            calcSummary.lineResults.forEach { lineRes ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = lineRes.extractedExpression,
                                        fontFamily = AppMonoFont,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (lineRes.formattedResult != null) {
                                        TextButton(
                                            onClick = {
                                                updateContentWithUndo(
                                                    SmartCalculatorEngine.applyLineResultToContent(
                                                        content,
                                                        lineRes.lineIndex,
                                                        lineRes.formattedResult
                                                    )
                                                )
                                            }
                                        ) {
                                            Text(
                                                "= ${lineRes.formattedResult} (${strings.applyResult})",
                                                fontFamily = AppMonoFont,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    } else if (lineRes.isIncomplete) {
                                        Text(
                                            text = "...",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else if (lineRes.errorMessage != null) {
                                        Text(
                                            text = lineRes.errorMessage,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Checklist Section
                if (checklist.isNotEmpty() || newChecklistInput.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = strings.addChecklistItem,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    checklist.forEach { item ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = item.checked,
                                onCheckedChange = { checked ->
                                    checklist = checklist.map {
                                        if (it.id == item.id) it.copy(checked = checked) else it
                                    }
                                }
                            )
                            Text(
                                text = item.text,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { checklist = checklist.filterNot { it.id == item.id } }) {
                                Icon(Icons.Filled.Close, contentDescription = "Remove checklist item", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = newChecklistInput,
                            onValueChange = { newChecklistInput = it },
                            placeholder = { Text(strings.addChecklistItem) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                if (newChecklistInput.isNotBlank()) {
                                    checklist = checklist + ChecklistItem(
                                        id = UUID.randomUUID().toString(),
                                        text = newChecklistInput.trim()
                                    )
                                    newChecklistInput = ""
                                }
                            }
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Add checklist item")
                        }
                    }
                }

                // Attachments Section
                if (attachments.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        attachments.forEach { att ->
                            if (att.isImage) {
                                Box {
                                    AsyncImage(
                                        model = att.uriString,
                                        contentDescription = att.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(88.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                    IconButton(
                                        onClick = { attachments = attachments.filterNot { it.id == att.id } },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(26.dp)
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "Remove image", tint = Color.White)
                                    }
                                }
                            } else {
                                AssistChip(
                                    onClick = {
                                        runCatching {
                                            val openIntent = Intent(Intent.ACTION_VIEW).apply {
                                                setDataAndType(android.net.Uri.parse(att.uriString), att.mimeType)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(openIntent)
                                        }
                                    },
                                    label = { Text(att.name) },
                                    leadingIcon = { Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Remove document",
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { attachments = attachments.filterNot { it.id == att.id } }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                // Tags Input
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text("Tags (comma separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Rich Formatting & Tools Toolbar
            Surface(
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = {
                            val prefix = if (content.isBlank() || content.endsWith("\n") || content.endsWith("+")) "" else "\n"
                            updateContentWithUndo(content + prefix + AppLocale.currentDayTag())
                        },
                        label = { Text(strings.insertDayEntry) },
                        modifier = Modifier.testTag("tool_insert_day")
                    )
                    AssistChip(
                        onClick = {
                            val sep = if (content.isBlank() || content.endsWith("\n")) "" else "\n"
                            updateContentWithUndo(content + sep + AppLocale.currentDateTimeStamp() + " ")
                        },
                        leadingIcon = { Icon(Icons.Filled.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(strings.insertDateTime) }
                    )
                    AssistChip(
                        onClick = {
                            val sep = if (content.isBlank() || content.endsWith("\n")) "" else "\n"
                            updateContentWithUndo(content + sep + "• ")
                        },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(strings.bulletPoint) }
                    )
                    AssistChip(
                        onClick = {
                            checklist = checklist + ChecklistItem(UUID.randomUUID().toString(), "New item")
                        },
                        leadingIcon = { Icon(Icons.Filled.CheckBox, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(strings.addChecklistItem) }
                    )
                    AssistChip(
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(
                                    RecognizerIntent.EXTRA_LANGUAGE,
                                    if (language == AppLanguage.MYANMAR) "my-MM" else "en-US"
                                )
                            }
                            runCatching { voiceLauncher.launch(intent) }.onFailure {
                                viewModel.showMessage("Speech recognizer unavailable on this device.")
                            }
                        },
                        leadingIcon = { Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(strings.voiceInput) }
                    )
                    AssistChip(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(strings.attachImage) }
                    )
                    AssistChip(
                        onClick = { docPicker.launch(arrayOf("*/*")) },
                        leadingIcon = { Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(strings.attachDocument) }
                    )
                    AssistChip(
                        onClick = { showAiSheet = true },
                        leadingIcon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(strings.aiTools) },
                        modifier = Modifier.testTag("tool_ai_btn")
                    )
                    AssistChip(
                        onClick = { showVersionSheet = true },
                        leadingIcon = { Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("${strings.versionHistory} (${versions.size})") },
                        modifier = Modifier.testTag("tool_versions_btn")
                    )
                    AssistChip(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) showReminderDialog = true
                                else notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                showReminderDialog = true
                            }
                        },
                        leadingIcon = { Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(strings.setReminder) }
                    )
                    AssistChip(
                        onClick = { showExportDialog = true },
                        leadingIcon = { Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Export") }
                    )
                    IconButton(
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText(title, "$title\n\n$content"))
                            viewModel.showMessage(strings.copiedToClipboard)
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = strings.copyNote)
                    }
                    IconButton(
                        onClick = { NoteExporter.sharePlainText(context, title, content) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = strings.shareNote)
                    }
                    if (activeNoteId != null) {
                        IconButton(
                            onClick = {
                                viewModel.moveNoteToTrash(activeNoteId!!) {
                                    onNavigateBack()
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("editor_trash_btn")
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = strings.moveToTrash,
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAiSheet) {
        AiAssistantBottomSheet(
            strings = strings,
            aiState = aiState,
            onSummarize = { viewModel.runAiSummarize(title, content) },
            onProofread = { viewModel.runAiProofread(content) },
            onOrganize = { viewModel.runAiOrganize(title, content) },
            onApplyProofread = { corrected ->
                updateContentWithUndo(corrected)
                viewModel.resetAiState()
                showAiSheet = false
            },
            onApplyOrganize = { org ->
                if (org.suggestedCategory.isNotBlank()) category = org.suggestedCategory
                val matchedFolder = folders.firstOrNull { it.name.equals(org.suggestedFolder, ignoreCase = true) }
                if (matchedFolder != null) folderId = matchedFolder.id
                if (org.tags.isNotEmpty()) tagsText = org.tags.joinToString(", ")
                viewModel.resetAiState()
                showAiSheet = false
            },
            onAppendSummary = { summary ->
                val sep = if (content.isBlank()) "" else "\n\n---\n"
                updateContentWithUndo(content + sep + summary)
                viewModel.resetAiState()
                showAiSheet = false
            },
            onDismiss = {
                viewModel.resetAiState()
                showAiSheet = false
            }
        )
    }

    if (showVersionSheet) {
        VersionHistoryBottomSheet(
            strings = strings,
            currentContent = content,
            versions = versions,
            onRestoreVersion = { ver ->
                viewModel.restoreVersion(ver) { restored ->
                    title = restored.title
                    updateContentWithUndo(restored.content)
                    showVersionSheet = false
                }
            },
            onInsertDeletedLine = { line ->
                val sep = if (content.isBlank() || content.endsWith("\n")) "" else "\n"
                updateContentWithUndo(content + sep + line)
                showVersionSheet = false
            },
            onDismiss = { showVersionSheet = false }
        )
    }

    ReminderAndExportDialog(
        strings = strings,
        showReminderDialog = showReminderDialog,
        onDismissReminder = { showReminderDialog = false },
        onPickReminderDelayMinutes = { mins ->
            reminderAtMillis = System.currentTimeMillis() + mins * 60_000L
            showReminderDialog = false
            viewModel.showMessage(strings.reminderScheduled)
        },
        showExportDialog = showExportDialog,
        onDismissExport = { showExportDialog = false },
        onExportFormat = { format ->
            showExportDialog = false
            val previewEntity = NoteEntity(
                id = activeNoteId ?: "draft",
                userId = viewModel.currentUserId,
                title = title,
                content = content,
                category = category,
                calculatedTotal = calcSummary?.grandTotal?.toDouble(),
                createdAtMillis = existingNote?.createdAtMillis ?: System.currentTimeMillis(),
                updatedAtMillis = System.currentTimeMillis()
            )
            NoteExporter.exportAndShare(context, listOf(previewEntity), format, title.ifBlank { "ai_note" })
        }
    )
}

private fun queryDisplayName(context: Context, uri: android.net.Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
}
