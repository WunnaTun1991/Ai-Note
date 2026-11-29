package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.calc.SmartCalculatorEngine
import com.example.ui.theme.AppMonoFont
import com.example.ui.viewmodel.MainViewModel
import com.example.util.AppLocale
import com.example.util.AppStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartCalculatorScreen(
    noteId: String?,
    viewModel: MainViewModel,
    strings: AppStrings,
    onNavigateBack: () -> Unit,
    onSavedToNote: (String) -> Unit
) {
    var title by remember { mutableStateOf("စာရင်းတွက်ချက်မှု - ${AppLocale.currentDateTimeStamp()}") }
    var expressionText by remember {
        mutableStateOf("ဟိန်းဇာနည် 29D➡️1000+30D➡️1000+1D➡️2000\nမောင်မောင် 29D➡️(500×4)+250")
    }
    var loadedId by remember(noteId) { mutableStateOf(noteId) }

    LaunchedEffect(noteId) {
        if (noteId != null) {
            val loaded = viewModel.getNoteById(noteId)
            if (loaded != null) {
                title = loaded.title
                expressionText = loaded.content
                loadedId = loaded.id
            }
        }
    }

    val summary = remember(expressionText) {
        SmartCalculatorEngine.evaluateNote(expressionText)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.smartCalculator) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Button(
                        onClick = {
                            viewModel.saveNote(
                                existingId = loadedId,
                                title = title,
                                content = expressionText,
                                folderId = "",
                                category = "Finance",
                                colorKey = "jade",
                                tags = listOf("calculator"),
                                checklistJson = "[]",
                                attachmentsJson = "[]",
                                autoCalcEnabled = true,
                                pinned = false,
                                favorite = false,
                                reminderAtMillis = null,
                                changeSummary = "Smart Calculator"
                            ) { saved ->
                                onSavedToNote(saved.id)
                            }
                        },
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("smart_calc_save_btn")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.saveNote)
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
                .verticalScroll(rememberScrollState())
        ) {
            // Grand Total Hero Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("smart_calc_total_card")
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Calculate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.calculatedTotal,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = summary.formattedGrandTotal ?: "0",
                        fontFamily = AppMonoFont,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(
                        text = "${summary.validExpressionCount} expressions • Date labels (29D➡️) auto-ignored",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(strings.noteTitleHint) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Quick math symbol & day-tag bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    AppLocale.currentDayTag(),
                    "+", "-", "×", "÷", "(", ")"
                ).forEach { sym ->
                    FilledTonalButton(
                        onClick = { expressionText += sym },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(sym, fontFamily = AppMonoFont, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = expressionText,
                onValueChange = { expressionText = it },
                label = { Text(strings.noteContentHint) },
                minLines = 6,
                textStyle = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("smart_calc_input")
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Per-line live calculation breakdown
            if (summary.lineResults.isNotEmpty()) {
                Text(
                    text = "Line Breakdown",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(8.dp))
                summary.lineResults.forEach { res ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = res.rawLine,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Expr: ${res.extractedExpression}",
                                    fontFamily = AppMonoFont,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = when {
                                    res.formattedResult != null -> "= ${res.formattedResult}"
                                    res.isIncomplete -> "..."
                                    else -> res.errorMessage ?: "Err"
                                },
                                fontFamily = AppMonoFont,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (res.errorMessage != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
