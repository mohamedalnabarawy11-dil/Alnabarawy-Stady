package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.SoundEngine
import com.example.data.ai.HomeworkMode
import com.example.data.local.HomeworkHistoryEntity
import com.example.i18n.AppStrings
import com.example.ui.HomeworkUiState
import com.example.ui.components.LuxuryGoldButton
import com.example.ui.components.LuxuryPressableBox
import com.example.ui.components.LuxurySectionCard
import com.example.ui.components.MultiImagePickerBar
import com.example.ui.components.SubjectSelectorRow
import com.example.ui.components.TeacherLoadingCard
import com.example.ui.theme.LocalNabraawyColors

@Composable
fun HomeworkSolverScreen(
    state: HomeworkUiState,
    availableSubjects: List<String>,
    history: List<HomeworkHistoryEntity>,
    strings: AppStrings,
    soundEngine: SoundEngine,
    onSelectSubject: (String) -> Unit,
    onQuestionTextChange: (String) -> Unit,
    onAddBitmaps: (List<Bitmap>) -> Unit,
    onRemoveBitmapAt: (Int) -> Unit,
    onModeChange: (HomeworkMode) -> Unit,
    onSolveHomework: () -> Unit,
    onLoadHistory: (HomeworkHistoryEntity) -> Unit,
    onDeleteHistory: (Long) -> Unit
) {
    val palette = LocalNabraawyColors.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.screenBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Input Card
        item {
            Box(modifier = Modifier.widthIn(max = 760.dp)) {
                LuxurySectionCard(
                    title = strings.homeworkTitle,
                    icon = Icons.Filled.EditNote
                ) {
                    Text(
                        text = strings.homeworkSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.secondaryText
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    SubjectSelectorRow(
                        subjects = availableSubjects,
                        selectedSubject = state.selectedSubject,
                        label = strings.subjectLabel,
                        hint = strings.autoSubjectMatchHint,
                        soundEngine = soundEngine,
                        onSelectSubject = onSelectSubject
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    MultiImagePickerBar(
                        bitmaps = state.attachedBitmaps,
                        strings = strings,
                        soundEngine = soundEngine,
                        onAddBitmaps = onAddBitmaps,
                        onRemoveBitmapAt = onRemoveBitmapAt,
                        testTagPrefix = "homework"
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = state.questionText,
                        onValueChange = onQuestionTextChange,
                        placeholder = {
                            Text(
                                text = strings.homeworkInputHint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.secondaryText
                            )
                        },
                        minLines = 3,
                        maxLines = 7,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.gold,
                            unfocusedBorderColor = palette.cardBorder,
                            focusedTextColor = palette.primaryText,
                            unfocusedTextColor = palette.primaryText,
                            cursorColor = palette.gold
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = strings.homeworkModeLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = palette.gold
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ModeOptionCard(
                            title = strings.homeworkQuickBtn,
                            description = strings.homeworkQuickDesc,
                            icon = Icons.Filled.Bolt,
                            selected = state.mode == HomeworkMode.QUICK_ANSWERS,
                            soundEngine = soundEngine,
                            onClick = { onModeChange(HomeworkMode.QUICK_ANSWERS) },
                            modifier = Modifier.weight(1f)
                        )
                        ModeOptionCard(
                            title = strings.homeworkDetailedBtn,
                            description = strings.homeworkDetailedDesc,
                            icon = Icons.Filled.MenuBook,
                            selected = state.mode == HomeworkMode.DETAILED_EXPLANATION,
                            soundEngine = soundEngine,
                            onClick = { onModeChange(HomeworkMode.DETAILED_EXPLANATION) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (!state.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = state.errorMessage,
                            color = palette.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    LuxuryGoldButton(
                        text = strings.solveHomeworkBtn,
                        icon = Icons.Filled.AutoAwesome,
                        onClick = onSolveHomework,
                        soundEngine = soundEngine,
                        enabled = !state.isSolving,
                        isPrimary = true,
                        testTagName = "solve_homework_button",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // 2. Loading
        if (state.isSolving) {
            item {
                Box(modifier = Modifier.widthIn(max = 760.dp)) {
                    TeacherLoadingCard(
                        message = strings.teacherThinking,
                        retryingMessage = if (state.isRetrying) strings.retryingConnection else null
                    )
                }
            }
        }

        // 3. Solution Display (Answers First, then Detailed Explanation Underneath if requested)
        val solution = state.solution
        if (solution != null && !state.isSolving) {
            item {
                Box(modifier = Modifier.widthIn(max = 760.dp)) {
                    LuxurySectionCard(
                        title = strings.homeworkAnswersHeader,
                        icon = Icons.Filled.Bolt,
                        useIvoryContrast = true
                    ) {
                        Text(
                            text = solution.answersOnly,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.contrastWhiteText
                        )
                    }
                }
            }

            if (solution.mode == HomeworkMode.DETAILED_EXPLANATION && solution.detailedExplanation.isNotBlank()) {
                item {
                    Box(modifier = Modifier.widthIn(max = 760.dp)) {
                        LuxurySectionCard(
                            title = strings.homeworkExplanationHeader,
                            icon = Icons.Filled.MenuBook
                        ) {
                            Text(
                                text = solution.detailedExplanation,
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.primaryText
                            )
                        }
                    }
                }
            }
        }

        // 4. Saved Homework History
        item {
            Box(modifier = Modifier.widthIn(max = 760.dp)) {
                LuxurySectionCard(
                    title = strings.homeworkHistoryTitle,
                    icon = Icons.Filled.History
                ) {
                    if (history.isEmpty()) {
                        Text(
                            text = strings.homeworkEmptyHistory,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.secondaryText
                        )
                    }
                }
            }
        }

        items(history, key = { it.id }) { item ->
            Box(modifier = Modifier.widthIn(max = 760.dp)) {
                LuxuryPressableBox(
                    onClick = { onLoadHistory(item) },
                    soundEngine = soundEngine,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.cardBg, RoundedCornerShape(16.dp))
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(16.dp))
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.promptSummary,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.primaryText,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${item.subject} • ${if (item.mode == HomeworkMode.QUICK_ANSWERS.name) strings.homeworkQuickBtn else strings.homeworkDetailedBtn}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.gold
                            )
                        }
                        IconButton(
                            onClick = {
                                soundEngine.playClick()
                                onDeleteHistory(item.id)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Delete",
                                tint = palette.secondaryText
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun ModeOptionCard(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    soundEngine: SoundEngine,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalNabraawyColors.current
    LuxuryPressableBox(
        onClick = onClick,
        soundEngine = soundEngine,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .background(
                if (selected) palette.gold.copy(alpha = 0.16f) else palette.elevatedCardBg,
                RoundedCornerShape(16.dp)
            )
            .border(
                if (selected) 1.5.dp else 1.dp,
                if (selected) palette.gold else palette.cardBorder,
                RoundedCornerShape(16.dp)
            )
            .padding(12.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = palette.gold,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (selected) palette.gold else palette.primaryText
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.labelSmall,
                color = palette.secondaryText
            )
        }
    }
}
