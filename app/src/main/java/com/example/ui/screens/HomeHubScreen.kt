package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.SoundEngine
import com.example.core.DateUtils
import com.example.data.local.CurriculumCacheEntity
import com.example.data.local.CurriculumCatalog
import com.example.data.local.UserPreferences
import com.example.i18n.AppStrings
import com.example.i18n.MainSection
import com.example.ui.components.GoldHairlineDivider
import com.example.ui.components.LuxuryPressableBox
import com.example.ui.theme.LocalNabraawyColors

@Composable
fun HomeHubScreen(
    prefs: UserPreferences,
    curriculumCache: CurriculumCacheEntity?,
    isSyncingCurriculum: Boolean,
    strings: AppStrings,
    soundEngine: SoundEngine,
    onSelectSection: (MainSection) -> Unit,
    onRefreshCurriculum: () -> Unit
) {
    val palette = LocalNabraawyColors.current
    val dualDate = remember(prefs.language) { DateUtils.currentDualDate(prefs.language) }
    val gradeLabel = remember(prefs.gradeKey, prefs.language) {
        CurriculumCatalog.gradeLabel(prefs.gradeKey, prefs.language)
    }
    val trackLabel = remember(prefs.schoolTypeKey, prefs.language) {
        CurriculumCatalog.schoolTypeLabel(prefs.schoolTypeKey, prefs.language)
    }
    val fallbackTip = remember(prefs.language) {
        CurriculumCatalog.dailyStudyTip(prefs.language)
    }
    val dailyTip = curriculumCache?.dailyNote?.takeIf { it.isNotBlank() } ?: fallbackTip
    val examSummary = curriculumCache?.examDatesSummary?.takeIf { it.isNotBlank() }
        ?: DateUtils.currentTermHint(prefs.language)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.screenBg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Welcome Card with Boy-Holding-Book artwork + Hijri & Gregorian dates
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = palette.cardBg,
                border = BorderStroke(1.2.dp, palette.goldBorder),
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(palette.elevatedCardBg, palette.cardBg)
                            )
                        )
                        .padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .border(2.dp, palette.gold, CircleShape)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_nabraawy_logo),
                                contentDescription = strings.appTitle,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${strings.homeGreetingPrefix} ${prefs.studentName.ifBlank { strings.appTitle }}",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 21.sp
                                ),
                                color = palette.gold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "$gradeLabel • $trackLabel",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    GoldHairlineDivider(color = palette.gold)
                    Spacer(modifier = Modifier.height(10.dp))

                    // Hijri & Gregorian Dates Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CalendarToday,
                            contentDescription = null,
                            tint = palette.gold,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${dualDate.dayName} • ${dualDate.gregorian}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.primaryText
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = dualDate.hijri,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.gold,
                        modifier = Modifier.padding(start = 24.dp)
                    )
                }
            }
        }

        // 2. Vertical Main Section Choices (Icon on Right/Start, Arabic Text on Left/End in RTL)
        item {
            Text(
                text = strings.homeChoosePrompt,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = palette.gold,
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            )
        }

        item {
            VerticalHubOptionCard(
                title = strings.tabTeacher,
                subtitle = strings.tabTeacherSub,
                icon = Icons.Filled.School,
                soundEngine = soundEngine,
                onClick = { onSelectSection(MainSection.TEACHER_LESSON) },
                testTagName = "home_teacher_card"
            )
        }

        item {
            VerticalHubOptionCard(
                title = strings.tabExam,
                subtitle = strings.tabExamSub,
                icon = Icons.Filled.Quiz,
                soundEngine = soundEngine,
                onClick = { onSelectSection(MainSection.EXAM_RECITATION) },
                testTagName = "home_exam_card"
            )
        }

        item {
            VerticalHubOptionCard(
                title = strings.tabHomework,
                subtitle = strings.tabHomeworkSub,
                icon = Icons.Filled.EditNote,
                soundEngine = soundEngine,
                onClick = { onSelectSection(MainSection.HOMEWORK_SOLVER) },
                testTagName = "home_homework_card"
            )
        }

        // 3. Daily Study Goal / Tip Banner
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.contrastWhiteCardBg,
                border = BorderStroke(1.2.dp, palette.gold),
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(palette.gold.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = strings.dailyTipTitle,
                            tint = palette.goldDeep,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.dailyTipTitle,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = palette.goldDeep
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = dailyTip,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.contrastWhiteText
                        )
                    }
                }
            }
        }

        // 4. 24-Hour Curriculum & Exact Exam Dates Radar (At the very bottom)
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.cardBg,
                border = BorderStroke(1.3.dp, palette.goldBorder),
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EventAvailable,
                                contentDescription = strings.examDatesCardTitle,
                                tint = palette.gold,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = strings.examDatesCardTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = palette.gold
                                )
                                Text(
                                    text = strings.lastSyncedLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.secondaryText
                                )
                            }
                        }

                        if (isSyncingCurriculum) {
                            CircularProgressIndicator(
                                color = palette.gold,
                                strokeWidth = 2.dp,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(20.dp)
                            )
                        } else {
                            IconButton(
                                onClick = {
                                    soundEngine.playClick()
                                    onRefreshCurriculum()
                                },
                                modifier = Modifier.testTag("refresh_curriculum_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = strings.refreshCurriculumBtn,
                                    tint = palette.gold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    GoldHairlineDivider(color = palette.gold.copy(alpha = 0.45f))
                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = if (isSyncingCurriculum && curriculumCache == null) {
                            strings.syncingCurriculum
                        } else {
                            examSummary
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = palette.primaryText
                    )
                    if (!curriculumCache?.verifiedOverview.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = curriculumCache?.verifiedOverview.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.secondaryText
                        )
                    }
                    if (!curriculumCache?.sourcesText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = curriculumCache?.sourcesText.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.gold.copy(alpha = 0.85f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun VerticalHubOptionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    soundEngine: SoundEngine,
    onClick: () -> Unit,
    testTagName: String
) {
    val palette = LocalNabraawyColors.current
    LuxuryPressableBox(
        onClick = onClick,
        soundEngine = soundEngine,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxWidth()
            .testTag(testTagName)
            .background(
                Brush.horizontalGradient(
                    listOf(palette.cardBg, palette.elevatedCardBg)
                ),
                RoundedCornerShape(22.dp)
            )
            .border(1.3.dp, palette.goldBorder, RoundedCornerShape(22.dp))
            .padding(horizontal = 18.dp, vertical = 18.dp)
    ) {
        // In RTL Arabic layout: first child (icon) renders on the RIGHT, second child (text) renders on the LEFT.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.gold.copy(alpha = 0.16f))
                    .border(1.2.dp, palette.gold, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = palette.gold,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    ),
                    color = palette.primaryText
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.secondaryText
                )
            }
        }
    }
}
