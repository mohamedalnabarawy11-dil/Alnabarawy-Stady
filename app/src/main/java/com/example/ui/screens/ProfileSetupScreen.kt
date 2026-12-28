package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.SoundEngine
import com.example.data.local.CurriculumCatalog
import com.example.i18n.AppLanguage
import com.example.i18n.AppStrings
import com.example.ui.components.GoldHairlineDivider
import com.example.ui.components.LuxuryGoldButton
import com.example.ui.components.LuxuryPressableBox
import com.example.ui.theme.LocalNabraawyColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSetupScreen(
    language: AppLanguage,
    strings: AppStrings,
    soundEngine: SoundEngine,
    initialName: String = "",
    initialAge: Int = 14,
    initialGradeKey: String = "prep_2",
    initialSchoolTypeKey: String = "gov",
    isEditMode: Boolean = false,
    onSave: (name: String, age: Int, gradeKey: String, schoolTypeKey: String) -> Unit,
    onCancelEdit: (() -> Unit)? = null
) {
    val palette = LocalNabraawyColors.current
    var name by remember { mutableStateOf(initialName) }
    var ageText by remember { mutableStateOf(initialAge.toString()) }
    var selectedGrade by remember { mutableStateOf(initialGradeKey) }
    var selectedTrack by remember { mutableStateOf(initialSchoolTypeKey) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(palette.screenBg, palette.cardBg)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(palette.cardBg)
                    .border(1.2.dp, palette.goldBorder, RoundedCornerShape(26.dp))
                    .padding(20.dp)
            ) {
                if (isEditMode && onCancelEdit != null) {
                    IconButton(
                        onClick = {
                            soundEngine.playClick()
                            onCancelEdit()
                        },
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = strings.cancelBtn,
                            tint = palette.gold
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, palette.gold, CircleShape)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_nabraawy_logo),
                            contentDescription = strings.appTitle,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = if (isEditMode) strings.editProfile else strings.onboardingTitle,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 23.sp
                        ),
                        color = palette.gold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = strings.onboardingSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.secondaryText,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    GoldHairlineDivider(color = palette.gold)
                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = {
                                name = it
                                errorMsg = null
                            },
                            label = { Text(strings.nameLabel) },
                            placeholder = { Text(strings.nameHint) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = palette.gold,
                                unfocusedBorderColor = palette.cardBorder,
                                focusedTextColor = palette.primaryText,
                                unfocusedTextColor = palette.primaryText,
                                focusedLabelColor = palette.gold,
                                cursorColor = palette.gold
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("onboarding_name_input")
                        )

                        OutlinedTextField(
                            value = ageText,
                            onValueChange = { input ->
                                ageText = input.filter { it.isDigit() }.take(2)
                            },
                            label = { Text(strings.ageLabel) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = palette.gold,
                                unfocusedBorderColor = palette.cardBorder,
                                focusedTextColor = palette.primaryText,
                                unfocusedTextColor = palette.primaryText,
                                focusedLabelColor = palette.gold,
                                cursorColor = palette.gold
                            ),
                            modifier = Modifier
                                .size(width = 92.dp, height = 64.dp)
                                .testTag("onboarding_age_input")
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = strings.gradeLabel,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = palette.gold,
                        modifier = Modifier.align(Alignment.Start)
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CurriculumCatalog.grades.forEach { grade ->
                            val selected = selectedGrade == grade.key
                            LuxuryPressableBox(
                                onClick = { selectedGrade = grade.key },
                                soundEngine = soundEngine,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .background(
                                        if (selected) palette.gold else palette.elevatedCardBg,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) palette.gold else palette.cardBorder,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = if (language == AppLanguage.AR) grade.labelAr else grade.labelEn,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) palette.screenBg else palette.primaryText
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = strings.schoolTypeLabel,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = palette.gold,
                        modifier = Modifier.align(Alignment.Start)
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CurriculumCatalog.schoolTypes.forEach { track ->
                            val selected = selectedTrack == track.key
                            LuxuryPressableBox(
                                onClick = { selectedTrack = track.key },
                                soundEngine = soundEngine,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .background(
                                        if (selected) palette.gold else palette.elevatedCardBg,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) palette.gold else palette.cardBorder,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = if (language == AppLanguage.AR) track.labelAr else track.labelEn,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) palette.screenBg else palette.primaryText
                                )
                            }
                        }
                    }

                    if (!errorMsg.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = errorMsg.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.error,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    LuxuryGoldButton(
                        text = strings.startJourneyBtn,
                        icon = Icons.Filled.AutoAwesome,
                        onClick = {
                            if (name.trim().isEmpty()) {
                                errorMsg = strings.profileValidationError
                                return@LuxuryGoldButton
                            }
                            val parsedAge = ageText.toIntOrNull()?.coerceIn(6, 35) ?: 14
                            onSave(name.trim(), parsedAge, selectedGrade, selectedTrack)
                        },
                        soundEngine = soundEngine,
                        isPrimary = true,
                        testTagName = "onboarding_save_button",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
