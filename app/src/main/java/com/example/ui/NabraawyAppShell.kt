package com.example.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.audio.SoundEngine
import com.example.i18n.AppStrings
import com.example.i18n.MainSection
import com.example.i18n.stringsFor
import com.example.ui.components.GoldHairlineDivider
import com.example.ui.components.LuxuryGoldButton
import com.example.ui.components.LuxuryPressableBox
import com.example.ui.screens.ExamRecitationScreen
import com.example.ui.screens.HomeHubScreen
import com.example.ui.screens.HomeworkSolverScreen
import com.example.ui.screens.ProfileSetupScreen
import com.example.ui.screens.SplashScreenOverlay
import com.example.ui.screens.TeacherLessonScreen
import com.example.ui.theme.LocalNabraawyColors
import com.example.ui.theme.NabraawyStudyTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun NabraawyAppRoot(
    viewModel: MainViewModel,
    onExitApp: () -> Unit = {}
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val showSplash by viewModel.showSplash.collectAsStateWithLifecycle()
    val isEditingProfile by viewModel.isEditingProfile.collectAsStateWithLifecycle()
    val strings = stringsFor(prefs.language)
    val layoutDirection = if (prefs.language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        NabraawyStudyTheme(darkTheme = prefs.isDarkTheme) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (!prefs.isOnboarded || isEditingProfile) {
                    if (prefs.isOnboarded && isEditingProfile) {
                        BackHandler { viewModel.cancelEditProfile() }
                    }
                    ProfileSetupScreen(
                        language = prefs.language,
                        strings = strings,
                        soundEngine = viewModel.soundEngine,
                        initialName = prefs.studentName,
                        initialAge = prefs.studentAge,
                        initialGradeKey = prefs.gradeKey,
                        initialSchoolTypeKey = prefs.schoolTypeKey,
                        isEditMode = prefs.isOnboarded && isEditingProfile,
                        onSave = { name, age, gradeKey, schoolTypeKey ->
                            viewModel.saveStudentProfile(name, age, gradeKey, schoolTypeKey)
                        },
                        onCancelEdit = if (prefs.isOnboarded) {
                            { viewModel.cancelEditProfile() }
                        } else null
                    )
                } else {
                    MainWorkspaceShell(
                        viewModel = viewModel,
                        strings = strings
                    )
                }

                if (showSplash) {
                    SplashScreenOverlay(onFinished = { viewModel.finishSplash() })
                }
            }
        }
    }
}

@Composable
private fun MainWorkspaceShell(
    viewModel: MainViewModel,
    strings: AppStrings
) {
    val palette = LocalNabraawyColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val currentSection by viewModel.currentSection.collectAsStateWithLifecycle()
    val curriculumCache by viewModel.curriculumCache.collectAsStateWithLifecycle()
    val isSyncingCurriculum by viewModel.isSyncingCurriculum.collectAsStateWithLifecycle()
    val availableSubjects by viewModel.availableSubjects.collectAsStateWithLifecycle()

    val teacherState by viewModel.teacherState.collectAsStateWithLifecycle()
    val examState by viewModel.examState.collectAsStateWithLifecycle()
    val homeworkState by viewModel.homeworkState.collectAsStateWithLifecycle()

    val savedLessons by viewModel.savedLessons.collectAsStateWithLifecycle()
    val mistakes by viewModel.mistakes.collectAsStateWithLifecycle()
    val flashcards by viewModel.flashcards.collectAsStateWithLifecycle()
    val homeworkHistory by viewModel.homeworkHistory.collectAsStateWithLifecycle()

    // Smooth black fade curtain transition between screens
    val curtainAlpha = remember { Animatable(0f) }
    val activeTransitionJob = remember { arrayOfNulls<Job>(1) }

    fun navigateWithBlackFade(target: MainSection) {
        if (target == currentSection) return
        activeTransitionJob[0]?.cancel()
        activeTransitionJob[0] = scope.launch {
            curtainAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            )
            viewModel.selectSection(target)
            delay(45L)
            curtainAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
            )
        }
    }

    if (drawerState.isOpen) {
        BackHandler {
            scope.launch { drawerState.close() }
        }
    } else if (currentSection != MainSection.HOME_HUB) {
        BackHandler {
            navigateWithBlackFade(MainSection.HOME_HUB)
        }
    }

    val headerTitle = when (currentSection) {
        MainSection.HOME_HUB -> strings.appTitle
        MainSection.TEACHER_LESSON -> strings.tabTeacher
        MainSection.EXAM_RECITATION -> strings.tabExam
        MainSection.HOMEWORK_SOLVER -> strings.tabHomework
    }
    val headerSubtitle = when (currentSection) {
        MainSection.HOME_HUB -> strings.appSubtitle
        MainSection.TEACHER_LESSON -> strings.tabTeacherSub
        MainSection.EXAM_RECITATION -> strings.tabExamSub
        MainSection.HOMEWORK_SOLVER -> strings.tabHomeworkSub
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            NabraawyDrawerContent(
                strings = strings,
                currentSection = currentSection,
                isMusicEnabled = prefs.isMusicEnabled,
                isDarkTheme = prefs.isDarkTheme,
                soundEngine = viewModel.soundEngine,
                onSelectSection = { section ->
                    scope.launch { drawerState.close() }
                    navigateWithBlackFade(section)
                },
                onEditProfile = {
                    scope.launch { drawerState.close() }
                    viewModel.openEditProfile()
                },
                onToggleMusic = { viewModel.toggleMusic() },
                onToggleLanguage = { viewModel.toggleLanguage() },
                onToggleTheme = { viewModel.toggleThemePolarity() },
                onOpenWhatsApp = {
                    val intent = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://wa.me/201034910183")
                    )
                    try {
                        context.startActivity(intent)
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(context, strings.whatsappNotFound, Toast.LENGTH_LONG).show()
                    }
                }
            )
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.screenBg)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Luxury Top Header
                Surface(
                    color = palette.cardBg,
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, palette.goldBorder),
                    shape = RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(palette.cardBg, palette.elevatedCardBg)
                                )
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (currentSection == MainSection.HOME_HUB) {
                                LuxuryPressableBox(
                                    onClick = { scope.launch { drawerState.open() } },
                                    soundEngine = viewModel.soundEngine,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .background(palette.screenBg.copy(alpha = 0.6f), CircleShape)
                                        .border(1.dp, palette.goldBorder, CircleShape)
                                        .testTag("drawer_menu_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Menu,
                                        contentDescription = "Menu",
                                        tint = palette.gold,
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                }
                            } else {
                                LuxuryPressableBox(
                                    onClick = { navigateWithBlackFade(MainSection.HOME_HUB) },
                                    soundEngine = viewModel.soundEngine,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .background(palette.screenBg.copy(alpha = 0.6f), CircleShape)
                                        .border(1.dp, palette.goldBorder, CircleShape)
                                        .testTag("back_to_home_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = strings.backToHome,
                                        tint = palette.gold,
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            if (currentSection == MainSection.HOME_HUB) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_nabraawy_logo),
                                    contentDescription = strings.appTitle,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .border(1.dp, palette.gold, CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = headerTitle,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = palette.gold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = headerSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (currentSection != MainSection.HOME_HUB) {
                                LuxuryPressableBox(
                                    onClick = { scope.launch { drawerState.open() } },
                                    soundEngine = viewModel.soundEngine,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .background(palette.screenBg.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                        .border(1.dp, palette.goldBorder, RoundedCornerShape(12.dp))
                                        .testTag("drawer_menu_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Menu,
                                        contentDescription = "Menu",
                                        tint = palette.gold,
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .size(20.dp)
                                    )
                                }
                            }

                            LuxuryPressableBox(
                                onClick = { viewModel.toggleMusic() },
                                soundEngine = viewModel.soundEngine,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .background(
                                        if (prefs.isMusicEnabled) palette.gold.copy(alpha = 0.18f) else palette.screenBg.copy(alpha = 0.6f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .border(1.dp, palette.goldBorder, RoundedCornerShape(12.dp))
                                    .testTag("music_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (prefs.isMusicEnabled) Icons.Filled.MusicNote else Icons.Filled.MusicOff,
                                    contentDescription = if (prefs.isMusicEnabled) strings.musicOn else strings.musicOff,
                                    tint = palette.gold,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(18.dp)
                                )
                            }

                            LuxuryPressableBox(
                                onClick = { viewModel.toggleLanguage() },
                                soundEngine = viewModel.soundEngine,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .background(palette.screenBg.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                    .border(1.dp, palette.goldBorder, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 8.dp)
                                    .testTag("language_toggle_button")
                            ) {
                                Text(
                                    text = strings.langToggleLabel,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = palette.gold,
                                    modifier = Modifier.align(Alignment.Center)
                                )
                            }
                        }
                    }
                }

                // Active Section Content
                Box(modifier = Modifier.weight(1f)) {
                    when (currentSection) {
                        MainSection.HOME_HUB -> {
                            HomeHubScreen(
                                prefs = prefs,
                                curriculumCache = curriculumCache,
                                isSyncingCurriculum = isSyncingCurriculum,
                                strings = strings,
                                soundEngine = viewModel.soundEngine,
                                onSelectSection = { target -> navigateWithBlackFade(target) },
                                onRefreshCurriculum = { viewModel.syncCurriculumIfStale(force = true) }
                            )
                        }

                        MainSection.TEACHER_LESSON -> {
                            TeacherLessonScreen(
                                state = teacherState,
                                availableSubjects = availableSubjects,
                                savedLessons = savedLessons,
                                strings = strings,
                                soundEngine = viewModel.soundEngine,
                                onSelectSubject = viewModel::setTeacherSubject,
                                onLessonTextChange = viewModel::updateLessonText,
                                onAddBitmaps = viewModel::addTeacherBitmaps,
                                onRemoveBitmapAt = viewModel::removeTeacherBitmapAt,
                                onClearBitmaps = viewModel::clearTeacherBitmaps,
                                onCramModeChange = viewModel::setCramMode,
                                onClearMemory = viewModel::clearTeacherMemory,
                                onExplainLesson = viewModel::explainLesson,
                                onClarifyQuestionChange = viewModel::updateClarifyQuestion,
                                onAskClarify = viewModel::askTeacherToClarify,
                                onStudentEvalInputChange = viewModel::updateStudentExplanationInput,
                                onEvaluateStudent = viewModel::evaluateStudentExplanation,
                                onRequestMorePractice = viewModel::requestFollowUpPracticeDrill,
                                onDrillAnswerChange = viewModel::updateDrillAnswer,
                                onCheckDrill = viewModel::checkFollowUpDrill,
                                onMarkAllGood = viewModel::markLessonAllGood,
                                onLoadSavedLesson = viewModel::loadSavedLesson,
                                onDeleteSavedLesson = viewModel::deleteSavedLesson
                            )
                        }

                        MainSection.EXAM_RECITATION -> {
                            ExamRecitationScreen(
                                state = examState,
                                availableSubjects = availableSubjects,
                                mistakes = mistakes,
                                flashcards = flashcards,
                                strings = strings,
                                soundEngine = viewModel.soundEngine,
                                onSelectSubject = viewModel::setExamSubject,
                                onSubTabChange = viewModel::setExamSubTab,
                                onSourceTextChange = viewModel::updateExamSourceText,
                                onAddBitmaps = viewModel::addExamBitmaps,
                                onRemoveBitmapAt = viewModel::removeExamBitmapAt,
                                onClearBitmaps = viewModel::clearExamBitmaps,
                                onImportLastLesson = viewModel::importLastLessonIntoExam,
                                onModeChange = viewModel::setExamMode,
                                onTypeChange = viewModel::setExamType,
                                onDifficultyChange = viewModel::setExamDifficulty,
                                onCountChange = viewModel::setExamCount,
                                onTotalGradeChange = viewModel::setExamTotalGrade,
                                onTimerChange = viewModel::setExamTimerMinutes,
                                onGenerateExam = viewModel::generateExam,
                                onGenerateFlashcards = viewModel::generateFlashcards,
                                onAnswerChange = viewModel::setExamAnswer,
                                onSubmitFullExam = viewModel::submitFullExam,
                                onCheckRecitation = viewModel::checkRecitationAnswer,
                                onNextRecitation = viewModel::nextRecitationQuestion,
                                onResetExam = viewModel::resetExam,
                                onStartMistakeDrill = viewModel::startMistakeDrill,
                                onMistakeDrillAnswerChange = viewModel::updateMistakeDrillAnswer,
                                onSubmitMistakeDrill = viewModel::submitMistakeDrill,
                                onCloseMistakeDrill = viewModel::closeMistakeDrill,
                                onDeleteMistake = viewModel::deleteMistake,
                                onToggleFlashcardMastered = viewModel::toggleFlashcardMastered,
                                onDeleteFlashcard = viewModel::deleteFlashcard
                            )
                        }

                        MainSection.HOMEWORK_SOLVER -> {
                            HomeworkSolverScreen(
                                state = homeworkState,
                                availableSubjects = availableSubjects,
                                history = homeworkHistory,
                                strings = strings,
                                soundEngine = viewModel.soundEngine,
                                onSelectSubject = viewModel::setHomeworkSubject,
                                onQuestionTextChange = viewModel::updateHomeworkText,
                                onAddBitmaps = viewModel::addHomeworkBitmaps,
                                onRemoveBitmapAt = viewModel::removeHomeworkBitmapAt,
                                onClearBitmaps = viewModel::clearHomeworkBitmaps,
                                onImportLastLesson = viewModel::importLastLessonIntoHomework,
                                onModeChange = viewModel::setHomeworkMode,
                                onSolveHomework = viewModel::solveHomework,
                                onFollowUpInputChange = viewModel::updateHomeworkFollowUpInput,
                                onSendFollowUp = viewModel::askHomeworkFollowUp,
                                onLoadHistory = viewModel::loadHomeworkHistory,
                                onDeleteHistory = viewModel::deleteHomeworkHistory
                            )
                        }
                    }
                }
            }

            // Smooth Black Curtain Fade Transition Overlay
            if (curtainAlpha.value > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = curtainAlpha.value))
                )
            }
        }
    }
}

@Composable
private fun NabraawyDrawerContent(
    strings: AppStrings,
    currentSection: MainSection,
    isMusicEnabled: Boolean,
    isDarkTheme: Boolean,
    soundEngine: SoundEngine,
    onSelectSection: (MainSection) -> Unit,
    onEditProfile: () -> Unit,
    onToggleMusic: () -> Unit,
    onToggleLanguage: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenWhatsApp: () -> Unit
) {
    val palette = LocalNabraawyColors.current
    ModalDrawerSheet(
        drawerContainerColor = palette.cardBg,
        drawerContentColor = palette.primaryText,
        modifier = Modifier.width(300.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_nabraawy_logo),
                        contentDescription = strings.drawerTitle,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, palette.gold, CircleShape),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = strings.drawerTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.gold
                        )
                        Text(
                            text = strings.appSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.secondaryText
                        )
                    }
                }

                GoldHairlineDivider(color = palette.gold)

                Text(
                    text = strings.drawerSectionsHeader,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.gold
                )

                DrawerActionItem(
                    label = strings.backToHome,
                    icon = Icons.Filled.Home,
                    selected = currentSection == MainSection.HOME_HUB,
                    soundEngine = soundEngine,
                    onClick = { onSelectSection(MainSection.HOME_HUB) }
                )
                DrawerActionItem(
                    label = strings.tabTeacher,
                    icon = Icons.Filled.School,
                    selected = currentSection == MainSection.TEACHER_LESSON,
                    soundEngine = soundEngine,
                    onClick = { onSelectSection(MainSection.TEACHER_LESSON) }
                )
                DrawerActionItem(
                    label = strings.tabExam,
                    icon = Icons.Filled.Quiz,
                    selected = currentSection == MainSection.EXAM_RECITATION,
                    soundEngine = soundEngine,
                    onClick = { onSelectSection(MainSection.EXAM_RECITATION) }
                )
                DrawerActionItem(
                    label = strings.tabHomework,
                    icon = Icons.Filled.EditNote,
                    selected = currentSection == MainSection.HOMEWORK_SOLVER,
                    soundEngine = soundEngine,
                    onClick = { onSelectSection(MainSection.HOMEWORK_SOLVER) }
                )

                DrawerActionItem(
                    label = strings.editProfile,
                    icon = Icons.Filled.Person,
                    selected = false,
                    soundEngine = soundEngine,
                    onClick = onEditProfile
                )

                Spacer(modifier = Modifier.height(4.dp))
                GoldHairlineDivider(color = palette.gold)

                Text(
                    text = strings.drawerAppearanceHeader,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.gold
                )

                DrawerActionItem(
                    label = if (isMusicEnabled) strings.musicOn else strings.musicOff,
                    icon = if (isMusicEnabled) Icons.Filled.MusicNote else Icons.Filled.MusicOff,
                    selected = isMusicEnabled,
                    soundEngine = soundEngine,
                    onClick = onToggleMusic
                )
                DrawerActionItem(
                    label = if (isDarkTheme) strings.themeObsidian else strings.themeIvory,
                    icon = if (isDarkTheme) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                    selected = false,
                    soundEngine = soundEngine,
                    onClick = onToggleTheme
                )
                DrawerActionItem(
                    label = strings.langToggleLabel,
                    icon = Icons.Filled.Language,
                    selected = false,
                    soundEngine = soundEngine,
                    onClick = onToggleLanguage
                )
            }

            Column {
                GoldHairlineDivider(color = palette.gold)
                Spacer(modifier = Modifier.height(12.dp))
                LuxuryGoldButton(
                    text = strings.whatsappSupportTitle,
                    icon = Icons.AutoMirrored.Filled.Chat,
                    onClick = onOpenWhatsApp,
                    soundEngine = soundEngine,
                    isPrimary = true,
                    testTagName = "whatsapp_support_button",
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = strings.whatsappSupportSubtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.secondaryText
                )
            }
        }
    }
}

@Composable
private fun DrawerActionItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    soundEngine: SoundEngine,
    onClick: () -> Unit
) {
    val palette = LocalNabraawyColors.current
    LuxuryPressableBox(
        onClick = onClick,
        soundEngine = soundEngine,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .background(
                if (selected) palette.gold.copy(alpha = 0.16f) else palette.elevatedCardBg,
                RoundedCornerShape(14.dp)
            )
            .border(
                1.dp,
                if (selected) palette.gold else palette.cardBorder,
                RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = palette.gold,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) palette.gold else palette.primaryText
            )
        }
    }
}
