package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.SoundEngine
import com.example.data.ai.ExamDifficulty
import com.example.data.ai.ExamGradingReport
import com.example.data.ai.ExamMode
import com.example.data.ai.ExamQuestion
import com.example.data.ai.ExamType
import com.example.data.ai.GeminiStudyRepository
import com.example.data.ai.GradedQuestionResult
import com.example.data.ai.HomeworkMode
import com.example.data.ai.HomeworkSolution
import com.example.data.ai.LessonBreakdown
import com.example.data.ai.StudentEvaluation
import com.example.data.local.AppDatabase
import com.example.data.local.CurriculumCacheEntity
import com.example.data.local.CurriculumCatalog
import com.example.data.local.FlashcardEntity
import com.example.data.local.HomeworkHistoryEntity
import com.example.data.local.LessonEntity
import com.example.data.local.MemoryTurnEntity
import com.example.data.local.MistakeEntity
import com.example.data.local.PreferencesManager
import com.example.data.local.UserPreferences
import com.example.i18n.AppLanguage
import com.example.i18n.MainSection
import com.example.i18n.stringsFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray

private const val TAG = "MainViewModel"
private const val MAX_ATTACHED_IMAGES = 6
private const val CURRICULUM_TTL_MS = 24L * 60L * 60L * 1000L
private const val STEP_DELIMITER = "\n|||\n"

enum class ExamSubTab {
    CREATE_OR_TAKE,
    MISTAKE_BANK,
    FLASHCARDS
}

data class TeacherUiState(
    val selectedSubject: String = "",
    val lessonText: String = "",
    val attachedBitmaps: List<Bitmap> = emptyList(),
    val cramMode: Boolean = false,
    val isLoading: Boolean = false,
    val isRetrying: Boolean = false,
    val errorMessage: String? = null,
    val activeLessonId: Long? = null,
    val breakdown: LessonBreakdown? = null,
    val clarifyQuestion: String = "",
    val clarifyAnswer: String = "",
    val isClarifying: Boolean = false,
    val studentExplanationInput: String = "",
    val isEvaluating: Boolean = false,
    val evaluation: StudentEvaluation? = null,
    val understoodBanner: String? = null,
    val drillQuestion: ExamQuestion? = null,
    val drillAnswer: String = "",
    val drillResult: GradedQuestionResult? = null,
    val isGeneratingDrill: Boolean = false,
    val isCheckingDrill: Boolean = false
)

data class ExamUiState(
    val selectedSubject: String = "",
    val subTab: ExamSubTab = ExamSubTab.CREATE_OR_TAKE,
    val sourceText: String = "",
    val attachedBitmaps: List<Bitmap> = emptyList(),
    val examMode: ExamMode = ExamMode.FULL_EXAM,
    val examType: ExamType = ExamType.MIXED,
    val difficulty: ExamDifficulty = ExamDifficulty.MEDIUM,
    val questionCount: Int = 30,
    val totalGrade: Int = 100,
    val timerMinutes: Int = 0, // 0 = no timer
    val remainingSeconds: Int = 0,
    val isGenerating: Boolean = false,
    val generationProgressText: String? = null,
    val isGrading: Boolean = false,
    val isRetrying: Boolean = false,
    val errorMessage: String? = null,
    val questions: List<ExamQuestion> = emptyList(),
    val studentAnswers: Map<Int, String> = emptyMap(),
    val gradingReport: ExamGradingReport? = null,
    val currentRecitationIndex: Int = 0,
    val currentRecitationResult: GradedQuestionResult? = null,
    val recitationResults: List<GradedQuestionResult> = emptyList(),
    val recitationFinished: Boolean = false,
    val drillMistake: MistakeEntity? = null,
    val drillMistakeAnswer: String = "",
    val drillMistakeResult: GradedQuestionResult? = null,
    val isCheckingMistakeDrill: Boolean = false
)

data class HomeworkUiState(
    val selectedSubject: String = "",
    val questionText: String = "",
    val attachedBitmaps: List<Bitmap> = emptyList(),
    val mode: HomeworkMode = HomeworkMode.DETAILED_EXPLANATION,
    val isSolving: Boolean = false,
    val isRetrying: Boolean = false,
    val errorMessage: String? = null,
    val solution: HomeworkSolution? = null,
    val followUpInput: String = "",
    val followUpAnswer: String = "",
    val isFollowingUp: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getInstance(application).appDao()
    private val prefsManager = PreferencesManager(application)
    private val aiRepo = GeminiStudyRepository()
    val soundEngine = SoundEngine()

    val preferences: StateFlow<UserPreferences> = prefsManager.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    private val _showSplash = MutableStateFlow(true)
    val showSplash: StateFlow<Boolean> = _showSplash.asStateFlow()

    private val _isEditingProfile = MutableStateFlow(false)
    val isEditingProfile: StateFlow<Boolean> = _isEditingProfile.asStateFlow()

    private val _currentSection = MutableStateFlow(MainSection.HOME_HUB)
    val currentSection: StateFlow<MainSection> = _currentSection.asStateFlow()

    private val _isSyncingCurriculum = MutableStateFlow(false)
    val isSyncingCurriculum: StateFlow<Boolean> = _isSyncingCurriculum.asStateFlow()

    val curriculumCache: StateFlow<CurriculumCacheEntity?> = preferences
        .map { "${it.gradeKey}_${it.schoolTypeKey}" }
        .distinctUntilChanged()
        .flatMapLatest { key -> dao.observeCurriculumCache(key) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val availableSubjects: StateFlow<List<String>> = combine(preferences, curriculumCache) { pref, cache ->
        val cachedSubjects = cache?.subjectsJson?.let { json ->
            try {
                val arr = JSONArray(json)
                (0 until arr.length()).map { arr.optString(it).trim() }.filter { it.isNotBlank() }
            } catch (_: Exception) {
                emptyList()
            }
        }.orEmpty()
        if (cachedSubjects.size >= 3) {
            cachedSubjects
        } else {
            CurriculumCatalog.subjectsForGrade(pref.gradeKey, pref.schoolTypeKey)
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        CurriculumCatalog.subjectsForGrade("prep_2", "gov")
    )

    private val _teacherState = MutableStateFlow(TeacherUiState())
    val teacherState: StateFlow<TeacherUiState> = _teacherState.asStateFlow()

    private val _examState = MutableStateFlow(ExamUiState())
    val examState: StateFlow<ExamUiState> = _examState.asStateFlow()

    private val _homeworkState = MutableStateFlow(HomeworkUiState())
    val homeworkState: StateFlow<HomeworkUiState> = _homeworkState.asStateFlow()

    val savedLessons = dao.observeLessons()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mistakes = dao.observeMistakes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val flashcards = dao.observeFlashcards()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val homeworkHistory = dao.observeHomeworkHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var timerJob: Job? = null
    private var clarifyJob: Job? = null
    private var homeworkFollowUpJob: Job? = null
    private var syncJob: Job? = null

    init {
        viewModelScope.launch {
            preferences.collect { pref ->
                soundEngine.setMusicEnabled(pref.isMusicEnabled)
            }
        }
        viewModelScope.launch {
            availableSubjects.collect { subjects ->
                val defaultSubject = subjects.firstOrNull().orEmpty()
                if (defaultSubject.isNotBlank()) {
                    _teacherState.update {
                        if (it.selectedSubject.isBlank() || it.selectedSubject !in subjects) {
                            it.copy(selectedSubject = defaultSubject)
                        } else it
                    }
                    _examState.update {
                        if (it.selectedSubject.isBlank() || it.selectedSubject !in subjects) {
                            it.copy(selectedSubject = defaultSubject)
                        } else it
                    }
                    _homeworkState.update {
                        if (it.selectedSubject.isBlank() || it.selectedSubject !in subjects) {
                            it.copy(selectedSubject = defaultSubject)
                        } else it
                    }
                }
            }
        }
        viewModelScope.launch {
            preferences
                .map { Triple(it.isOnboarded, it.gradeKey, it.schoolTypeKey) }
                .distinctUntilChanged()
                .collect { (onboarded, _, _) ->
                    if (onboarded) {
                        syncCurriculumIfStale(force = false)
                    }
                }
        }
    }

    fun finishSplash() {
        _showSplash.value = false
    }

    fun selectSection(section: MainSection) {
        _currentSection.value = section
    }

    fun openEditProfile() {
        _isEditingProfile.value = true
    }

    fun cancelEditProfile() {
        if (preferences.value.isOnboarded) {
            _isEditingProfile.value = false
        }
    }

    fun saveStudentProfile(
        name: String,
        age: Int,
        gradeKey: String,
        schoolTypeKey: String
    ) {
        viewModelScope.launch {
            val previousKey = "${preferences.value.gradeKey}_${preferences.value.schoolTypeKey}"
            val newKey = "${gradeKey}_${schoolTypeKey}"
            prefsManager.saveStudentProfile(name, age, gradeKey, schoolTypeKey)
            _isEditingProfile.value = false
            _currentSection.value = MainSection.HOME_HUB
            if (previousKey != newKey) {
                val freshSubjects = CurriculumCatalog.subjectsForGrade(gradeKey, schoolTypeKey)
                val first = freshSubjects.firstOrNull().orEmpty()
                _teacherState.update { it.copy(selectedSubject = first) }
                _examState.update { it.copy(selectedSubject = first) }
                _homeworkState.update { it.copy(selectedSubject = first) }
            }
            syncCurriculumIfStale(force = previousKey != newKey)
        }
    }

    fun syncCurriculumIfStale(force: Boolean = false) {
        val pref = preferences.value
        if (!pref.isOnboarded) return
        val cacheKey = "${pref.gradeKey}_${pref.schoolTypeKey}"

        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            val existing = dao.getCurriculumCache(cacheKey)
            val now = System.currentTimeMillis()
            val isStale = existing == null || (now - existing.lastSyncedAt) >= CURRICULUM_TTL_MS
            if (!force && !isStale) return@launch

            _isSyncingCurriculum.value = true
            try {
                val result = aiRepo.syncCurriculum24h(
                    profile = pref,
                    lang = pref.language
                )
                val subjectsJson = JSONArray(result.subjects).toString()
                dao.upsertCurriculumCache(
                    CurriculumCacheEntity(
                        cacheKey = cacheKey,
                        subjectsJson = subjectsJson,
                        examDatesSummary = result.examDatesSummary,
                        verifiedOverview = result.verifiedOverview,
                        dailyNote = result.dailyNote,
                        sourcesText = result.sourcesText,
                        lastSyncedAt = now
                    )
                )
                prefsManager.setLastCurriculumSyncMs(now)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Curriculum 24h sync skipped/failed: ${e.message}")
            } finally {
                _isSyncingCurriculum.value = false
            }
        }
    }

    fun toggleLanguage() {
        viewModelScope.launch {
            val next = if (preferences.value.language == AppLanguage.AR) AppLanguage.EN else AppLanguage.AR
            prefsManager.setLanguage(next)
        }
    }

    fun toggleMusic() {
        viewModelScope.launch {
            val next = !preferences.value.isMusicEnabled
            prefsManager.setMusicEnabled(next)
            soundEngine.setMusicEnabled(next)
        }
    }

    fun toggleThemePolarity() {
        viewModelScope.launch {
            prefsManager.setDarkTheme(!preferences.value.isDarkTheme)
        }
    }

    private suspend fun loadMemoryContext(scope: String, limit: Int = 6): String {
        val recent = dao.getRecentMemory(scope, limit).reversed()
        if (recent.isEmpty()) return ""
        return recent.joinToString("\n") { turn ->
            val tag = if (turn.role == "USER") "Student" else "Tutor"
            "[$tag - ${turn.subject}]: ${turn.content.take(360)}"
        }
    }

    private suspend fun appendMemoryTurn(scope: String, subject: String, role: String, content: String) {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return
        dao.insertMemoryTurn(
            MemoryTurnEntity(
                scope = scope,
                subject = subject,
                role = role,
                content = trimmed.take(900)
            )
        )
    }

    // ==================== SECTION 1: TEACHER & LESSON ====================

    fun setTeacherSubject(subject: String) {
        _teacherState.update { it.copy(selectedSubject = subject, errorMessage = null) }
    }

    fun updateLessonText(text: String) {
        _teacherState.update { it.copy(lessonText = text, errorMessage = null) }
    }

    fun addTeacherBitmaps(newBitmaps: List<Bitmap>) {
        if (newBitmaps.isEmpty()) return
        _teacherState.update { state ->
            state.copy(
                attachedBitmaps = (state.attachedBitmaps + newBitmaps).take(MAX_ATTACHED_IMAGES),
                errorMessage = null
            )
        }
    }

    fun removeTeacherBitmapAt(index: Int) {
        _teacherState.update { state ->
            state.copy(attachedBitmaps = state.attachedBitmaps.filterIndexed { i, _ -> i != index })
        }
    }

    fun clearTeacherBitmaps() {
        _teacherState.update { it.copy(attachedBitmaps = emptyList()) }
    }

    fun setCramMode(enabled: Boolean) {
        _teacherState.update { it.copy(cramMode = enabled) }
    }

    fun clearTeacherMemory() {
        viewModelScope.launch {
            dao.clearMemoryScope("TEACHER")
            _teacherState.update { it.copy(clarifyAnswer = "") }
        }
    }

    fun explainLesson() {
        val state = _teacherState.value
        val pref = preferences.value
        val lang = pref.language
        val strings = stringsFor(lang)
        if (state.lessonText.isBlank() && state.attachedBitmaps.isEmpty()) {
            _teacherState.update { it.copy(errorMessage = strings.lessonContentRequired) }
            return
        }

        val activeSubject = state.selectedSubject.ifBlank { availableSubjects.value.firstOrNull().orEmpty() }

        viewModelScope.launch {
            _teacherState.update {
                it.copy(
                    isLoading = true,
                    isRetrying = false,
                    errorMessage = null,
                    clarifyAnswer = "",
                    evaluation = null,
                    understoodBanner = null,
                    drillQuestion = null,
                    drillAnswer = "",
                    drillResult = null
                )
            }
            try {
                val memoryCtx = loadMemoryContext("TEACHER")
                val result = aiRepo.explainLesson(
                    profile = pref,
                    subjectName = activeSubject,
                    lessonText = state.lessonText,
                    bitmaps = state.attachedBitmaps,
                    cramMode = state.cramMode,
                    memoryContext = memoryCtx,
                    lang = lang,
                    onRetrying = { _teacherState.update { it.copy(isRetrying = true) } }
                )
                val savedId = dao.insertLesson(
                    LessonEntity(
                        title = result.title,
                        subject = activeSubject,
                        sourceText = state.lessonText.ifBlank { "[Image Lesson]" },
                        cramMode = state.cramMode,
                        simplifiedExplanation = result.simplifiedExplanation,
                        outsideConnections = result.outsideConnections,
                        importantQuestionsRadar = result.importantQuestionsRadar,
                        mustMemorize = result.mustMemorize
                    )
                )
                appendMemoryTurn(
                    scope = "TEACHER",
                    subject = activeSubject,
                    role = "USER",
                    content = state.lessonText.ifBlank { "Uploaded ${state.attachedBitmaps.size} lesson page(s)" }
                )
                appendMemoryTurn(
                    scope = "TEACHER",
                    subject = activeSubject,
                    role = "TUTOR",
                    content = "${result.title}: ${result.simplifiedExplanation.take(300)}"
                )
                _teacherState.update {
                    it.copy(
                        isLoading = false,
                        isRetrying = false,
                        activeLessonId = savedId,
                        breakdown = result
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "explainLesson failed", e)
                _teacherState.update {
                    it.copy(
                        isLoading = false,
                        isRetrying = false,
                        errorMessage = aiRepo.friendlyErrorMessage(e, lang)
                    )
                }
            }
        }
    }

    fun loadSavedLesson(lesson: LessonEntity) {
        _teacherState.update {
            it.copy(
                activeLessonId = lesson.id,
                selectedSubject = lesson.subject.ifBlank { it.selectedSubject },
                lessonText = if (lesson.sourceText == "[Image Lesson]") "" else lesson.sourceText,
                cramMode = lesson.cramMode,
                breakdown = LessonBreakdown(
                    title = lesson.title,
                    simplifiedExplanation = lesson.simplifiedExplanation,
                    outsideConnections = lesson.outsideConnections,
                    importantQuestionsRadar = lesson.importantQuestionsRadar,
                    mustMemorize = lesson.mustMemorize
                ),
                clarifyAnswer = "",
                evaluation = null,
                understoodBanner = null,
                drillQuestion = null,
                errorMessage = null
            )
        }
    }

    fun deleteSavedLesson(id: Long) {
        viewModelScope.launch { dao.deleteLesson(id) }
    }

    fun updateClarifyQuestion(text: String) {
        _teacherState.update { it.copy(clarifyQuestion = text) }
    }

    fun askTeacherToClarify(customQuestion: String? = null) {
        val state = _teacherState.value
        val question = (customQuestion ?: state.clarifyQuestion).trim()
        val breakdown = state.breakdown ?: return
        if (question.isBlank()) return
        val pref = preferences.value
        val lang = pref.language
        val activeSubject = state.selectedSubject.ifBlank { availableSubjects.value.firstOrNull().orEmpty() }

        clarifyJob?.cancel()
        clarifyJob = viewModelScope.launch {
            _teacherState.update {
                it.copy(
                    clarifyQuestion = question,
                    isClarifying = true,
                    clarifyAnswer = "",
                    errorMessage = null
                )
            }
            val contextText = buildString {
                appendLine(breakdown.title)
                appendLine(breakdown.simplifiedExplanation)
                appendLine(breakdown.mustMemorize)
            }
            try {
                val memoryCtx = loadMemoryContext("TEACHER")
                var finalAnswer = ""
                aiRepo.clarifyLessonPointStream(
                    profile = pref,
                    subjectName = activeSubject,
                    lessonContext = contextText,
                    studentQuestion = question,
                    memoryContext = memoryCtx,
                    lang = lang
                ).collect { partial ->
                    finalAnswer = partial
                    _teacherState.update { it.copy(clarifyAnswer = partial) }
                }
                appendMemoryTurn("TEACHER", activeSubject, "USER", question)
                appendMemoryTurn("TEACHER", activeSubject, "TUTOR", finalAnswer.take(350))
                _teacherState.update { it.copy(isClarifying = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "clarifyPoint failed", e)
                _teacherState.update {
                    it.copy(
                        isClarifying = false,
                        errorMessage = aiRepo.friendlyErrorMessage(e, lang)
                    )
                }
            }
        }
    }

    fun updateStudentExplanationInput(text: String) {
        _teacherState.update { it.copy(studentExplanationInput = text) }
    }

    fun evaluateStudentExplanation() {
        val state = _teacherState.value
        val breakdown = state.breakdown ?: return
        val input = state.studentExplanationInput.trim()
        if (input.isBlank()) return
        val pref = preferences.value
        val lang = pref.language
        val activeSubject = state.selectedSubject.ifBlank { availableSubjects.value.firstOrNull().orEmpty() }

        viewModelScope.launch {
            _teacherState.update {
                it.copy(
                    isEvaluating = true,
                    isRetrying = false,
                    understoodBanner = null,
                    errorMessage = null
                )
            }
            val contextText = "${breakdown.title}\n${breakdown.simplifiedExplanation}\n${breakdown.mustMemorize}"
            try {
                val eval = aiRepo.evaluateStudentExplanation(
                    profile = pref,
                    subjectName = activeSubject,
                    lessonContext = contextText,
                    studentExplanation = input,
                    lang = lang,
                    onRetrying = { _teacherState.update { it.copy(isRetrying = true) } }
                )
                _teacherState.update {
                    it.copy(
                        isEvaluating = false,
                        isRetrying = false,
                        evaluation = eval
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "evaluateStudentExplanation failed", e)
                _teacherState.update {
                    it.copy(
                        isEvaluating = false,
                        isRetrying = false,
                        errorMessage = aiRepo.friendlyErrorMessage(e, lang)
                    )
                }
            }
        }
    }

    fun requestFollowUpPracticeDrill() {
        val state = _teacherState.value
        val breakdown = state.breakdown ?: return
        val pref = preferences.value
        val lang = pref.language
        val activeSubject = state.selectedSubject.ifBlank { availableSubjects.value.firstOrNull().orEmpty() }

        viewModelScope.launch {
            _teacherState.update {
                it.copy(
                    isGeneratingDrill = true,
                    drillQuestion = null,
                    drillAnswer = "",
                    drillResult = null,
                    understoodBanner = null
                )
            }
            val contextText = "${breakdown.title}\n${breakdown.simplifiedExplanation}\n${breakdown.importantQuestionsRadar}\n${breakdown.mustMemorize}"
            try {
                val q = aiRepo.generateQuickPracticeDrill(
                    profile = pref,
                    subjectName = activeSubject,
                    lessonContext = contextText,
                    lang = lang
                )
                _teacherState.update {
                    it.copy(isGeneratingDrill = false, drillQuestion = q)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "requestFollowUpPracticeDrill failed", e)
                _teacherState.update {
                    it.copy(
                        isGeneratingDrill = false,
                        errorMessage = aiRepo.friendlyErrorMessage(e, lang)
                    )
                }
            }
        }
    }

    fun updateDrillAnswer(ans: String) {
        _teacherState.update { it.copy(drillAnswer = ans) }
    }

    fun checkFollowUpDrill() {
        val state = _teacherState.value
        val q = state.drillQuestion ?: return
        val pref = preferences.value
        val lang = pref.language
        val activeSubject = state.selectedSubject.ifBlank { availableSubjects.value.firstOrNull().orEmpty() }

        viewModelScope.launch {
            _teacherState.update { it.copy(isCheckingDrill = true) }
            try {
                val res = aiRepo.gradeSingleQuestion(
                    profile = pref,
                    subjectName = activeSubject,
                    question = q,
                    studentAnswer = state.drillAnswer,
                    lang = lang
                )
                if (!res.isCorrect) {
                    dao.insertMistakes(
                        listOf(
                            MistakeEntity(
                                subject = activeSubject.ifBlank { state.breakdown?.title ?: "Lesson" },
                                question = q.questionText,
                                studentAnswer = state.drillAnswer,
                                correctAnswer = q.correctAnswer,
                                explanation = res.teacherFeedback
                            )
                        )
                    )
                }
                _teacherState.update { it.copy(isCheckingDrill = false, drillResult = res) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _teacherState.update {
                    it.copy(isCheckingDrill = false, errorMessage = aiRepo.friendlyErrorMessage(e, lang))
                }
            }
        }
    }

    fun markLessonAllGood() {
        val strings = stringsFor(preferences.value.language)
        val id = _teacherState.value.activeLessonId
        viewModelScope.launch {
            if (id != null) {
                dao.updateLessonUnderstood(id, true)
            }
            _teacherState.update {
                it.copy(understoodBanner = strings.understoodCelebration)
            }
        }
    }

    // ==================== SECTION 2: EXAM & RECITATION ====================

    fun setExamSubject(subject: String) {
        _examState.update { it.copy(selectedSubject = subject, errorMessage = null) }
    }

    fun setExamSubTab(tab: ExamSubTab) {
        _examState.update { it.copy(subTab = tab, errorMessage = null) }
    }

    fun updateExamSourceText(text: String) {
        _examState.update { it.copy(sourceText = text, errorMessage = null) }
    }

    fun addExamBitmaps(newBitmaps: List<Bitmap>) {
        if (newBitmaps.isEmpty()) return
        _examState.update { state ->
            state.copy(
                attachedBitmaps = (state.attachedBitmaps + newBitmaps).take(MAX_ATTACHED_IMAGES),
                errorMessage = null
            )
        }
    }

    fun removeExamBitmapAt(index: Int) {
        _examState.update { state ->
            state.copy(attachedBitmaps = state.attachedBitmaps.filterIndexed { i, _ -> i != index })
        }
    }

    fun clearExamBitmaps() {
        _examState.update { it.copy(attachedBitmaps = emptyList()) }
    }

    fun importLastLessonIntoExam() {
        val tState = _teacherState.value
        val combined = buildString {
            tState.breakdown?.let { b ->
                appendLine(b.title)
                appendLine(b.simplifiedExplanation)
                appendLine(b.mustMemorize)
            } ?: append(tState.lessonText)
        }.trim()
        _examState.update {
            it.copy(
                selectedSubject = tState.selectedSubject.ifBlank { it.selectedSubject },
                sourceText = combined.ifBlank { tState.lessonText },
                attachedBitmaps = if (it.attachedBitmaps.isEmpty()) tState.attachedBitmaps else it.attachedBitmaps,
                errorMessage = null
            )
        }
    }

    fun setExamMode(mode: ExamMode) = _examState.update { it.copy(examMode = mode) }
    fun setExamType(type: ExamType) = _examState.update { it.copy(examType = type) }
    fun setExamDifficulty(diff: ExamDifficulty) = _examState.update { it.copy(difficulty = diff) }
    fun setExamCount(count: Int) = _examState.update { it.copy(questionCount = count) }
    fun setExamTotalGrade(grade: Int) = _examState.update { it.copy(totalGrade = grade) }
    fun setExamTimerMinutes(mins: Int) = _examState.update { it.copy(timerMinutes = mins) }

    fun generateExam() {
        val state = _examState.value
        val pref = preferences.value
        val lang = pref.language
        val strings = stringsFor(lang)
        if (state.sourceText.isBlank() && state.attachedBitmaps.isEmpty()) {
            _examState.update { it.copy(errorMessage = strings.examContentRequired) }
            return
        }
        val activeSubject = state.selectedSubject.ifBlank { availableSubjects.value.firstOrNull().orEmpty() }

        timerJob?.cancel()
        viewModelScope.launch {
            _examState.update {
                it.copy(
                    isGenerating = true,
                    generationProgressText = "0 / ${state.questionCount}",
                    isRetrying = false,
                    errorMessage = null,
                    questions = emptyList(),
                    studentAnswers = emptyMap(),
                    gradingReport = null,
                    currentRecitationIndex = 0,
                    currentRecitationResult = null,
                    recitationResults = emptyList(),
                    recitationFinished = false
                )
            }
            try {
                val questions = aiRepo.generateExam(
                    profile = pref,
                    subjectName = activeSubject,
                    sourceText = state.sourceText,
                    bitmaps = state.attachedBitmaps,
                    examType = state.examType,
                    difficulty = state.difficulty,
                    count = state.questionCount,
                    totalGrade = state.totalGrade,
                    lang = lang,
                    onRetrying = { _examState.update { it.copy(isRetrying = true) } },
                    onProgress = { done, total ->
                        _examState.update { it.copy(generationProgressText = "$done / $total") }
                    }
                )
                val timerSec = if (state.examMode == ExamMode.FULL_EXAM && state.timerMinutes > 0) {
                    state.timerMinutes * 60
                } else 0
                _examState.update {
                    it.copy(
                        isGenerating = false,
                        generationProgressText = null,
                        isRetrying = false,
                        questions = questions,
                        remainingSeconds = timerSec
                    )
                }
                if (timerSec > 0) {
                    startExamTimer()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "generateExam failed", e)
                _examState.update {
                    it.copy(
                        isGenerating = false,
                        generationProgressText = null,
                        isRetrying = false,
                        errorMessage = aiRepo.friendlyErrorMessage(e, lang)
                    )
                }
            }
        }
    }

    private fun startExamTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (_examState.value.remainingSeconds > 0 && _examState.value.gradingReport == null) {
                delay(1000L)
                _examState.update { it.copy(remainingSeconds = (it.remainingSeconds - 1).coerceAtLeast(0)) }
            }
            if (_examState.value.remainingSeconds == 0 &&
                _examState.value.questions.isNotEmpty() &&
                _examState.value.gradingReport == null
            ) {
                submitFullExam()
            }
        }
    }

    fun setExamAnswer(index: Int, answer: String) {
        _examState.update { state ->
            // Strict paper lock after submission or recitation check
            if (state.gradingReport != null) return@update state
            if (state.examMode == ExamMode.QUESTION_BY_QUESTION && state.currentRecitationResult != null) {
                return@update state
            }
            val updated = state.studentAnswers.toMutableMap().apply { put(index, answer) }
            state.copy(studentAnswers = updated)
        }
    }

    private fun formatAnswerForGrading(question: ExamQuestion, rawAnswer: String, lang: AppLanguage): String {
        if (question.type != "STEPS" && question.stepPrompts.isEmpty()) return rawAnswer
        val stepWord = if (lang == AppLanguage.AR) "خطوة" else "Step"
        val parts = rawAnswer.split(STEP_DELIMITER)
        return parts.mapIndexedNotNull { idx, value ->
            val v = value.trim()
            if (v.isEmpty()) null else {
                val prompt = question.stepPrompts.getOrNull(idx).orEmpty()
                if (prompt.isNotBlank()) "$stepWord ${idx + 1} ($prompt): $v" else "$stepWord ${idx + 1}: $v"
            }
        }.joinToString("\n")
    }

    fun submitFullExam() {
        val state = _examState.value
        if (state.questions.isEmpty() || state.isGrading || state.gradingReport != null) return
        val pref = preferences.value
        val lang = pref.language
        val activeSubject = state.selectedSubject.ifBlank { availableSubjects.value.firstOrNull().orEmpty() }
        timerJob?.cancel()

        val formattedAnswers = state.questions.associate { q ->
            q.index to formatAnswerForGrading(q, state.studentAnswers[q.index].orEmpty(), lang)
        }

        viewModelScope.launch {
            _examState.update { it.copy(isGrading = true, isRetrying = false, errorMessage = null) }
            try {
                val report = aiRepo.gradeExam(
                    profile = pref,
                    subjectName = activeSubject,
                    questions = state.questions,
                    studentAnswers = formattedAnswers,
                    totalGrade = state.totalGrade,
                    lang = lang,
                    onRetrying = { _examState.update { it.copy(isRetrying = true) } }
                )
                saveMistakesFromResults(state.questions, report.results, activeSubject.ifBlank { state.sourceText })
                _examState.update {
                    it.copy(
                        isGrading = false,
                        isRetrying = false,
                        gradingReport = report
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "submitFullExam failed", e)
                _examState.update {
                    it.copy(
                        isGrading = false,
                        isRetrying = false,
                        errorMessage = aiRepo.friendlyErrorMessage(e, lang)
                    )
                }
            }
        }
    }

    fun checkRecitationAnswer() {
        val state = _examState.value
        val question = state.questions.getOrNull(state.currentRecitationIndex) ?: return
        if (state.currentRecitationResult != null || state.isGrading) return
        val pref = preferences.value
        val lang = pref.language
        val activeSubject = state.selectedSubject.ifBlank { availableSubjects.value.firstOrNull().orEmpty() }
        val ans = formatAnswerForGrading(question, state.studentAnswers[question.index].orEmpty(), lang)

        viewModelScope.launch {
            _examState.update { it.copy(isGrading = true, isRetrying = false, errorMessage = null) }
            try {
                val result = aiRepo.gradeSingleQuestion(
                    profile = pref,
                    subjectName = activeSubject,
                    question = question,
                    studentAnswer = ans,
                    lang = lang,
                    onRetrying = { _examState.update { it.copy(isRetrying = true) } }
                ).copy(index = question.index)

                if (!result.isCorrect) {
                    saveMistakesFromResults(listOf(question), listOf(result), activeSubject.ifBlank { state.sourceText })
                }
                _examState.update {
                    it.copy(
                        isGrading = false,
                        isRetrying = false,
                        currentRecitationResult = result,
                        recitationResults = it.recitationResults + result
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "checkRecitationAnswer failed", e)
                _examState.update {
                    it.copy(
                        isGrading = false,
                        isRetrying = false,
                        errorMessage = aiRepo.friendlyErrorMessage(e, lang)
                    )
                }
            }
        }
    }

    fun nextRecitationQuestion() {
        _examState.update { state ->
            val nextIdx = state.currentRecitationIndex + 1
            if (nextIdx >= state.questions.size) {
                state.copy(recitationFinished = true, currentRecitationResult = null)
            } else {
                state.copy(currentRecitationIndex = nextIdx, currentRecitationResult = null)
            }
        }
    }

    fun resetExam() {
        timerJob?.cancel()
        _examState.update {
            it.copy(
                questions = emptyList(),
                studentAnswers = emptyMap(),
                gradingReport = null,
                currentRecitationIndex = 0,
                currentRecitationResult = null,
                recitationResults = emptyList(),
                recitationFinished = false,
                remainingSeconds = 0,
                errorMessage = null
            )
        }
    }

    private suspend fun saveMistakesFromResults(
        questions: List<ExamQuestion>,
        results: List<GradedQuestionResult>,
        subjectLabel: String
    ) {
        val label = subjectLabel.lineSequence().firstOrNull()?.take(36).orEmpty().ifBlank { "General" }
        val toInsert = results.filter { !it.isCorrect }.mapNotNull { r ->
            val q = questions.firstOrNull { it.index == r.index } ?: return@mapNotNull null
            MistakeEntity(
                subject = label,
                question = q.questionText,
                studentAnswer = r.studentAnswer.ifBlank { "—" },
                correctAnswer = q.correctAnswer,
                explanation = r.teacherFeedback
            )
        }
        if (toInsert.isNotEmpty()) {
            dao.insertMistakes(toInsert)
        }
    }

    fun startMistakeDrill(mistake: MistakeEntity) {
        _examState.update {
            it.copy(
                drillMistake = mistake,
                drillMistakeAnswer = "",
                drillMistakeResult = null
            )
        }
    }

    fun updateMistakeDrillAnswer(ans: String) {
        _examState.update { it.copy(drillMistakeAnswer = ans) }
    }

    fun submitMistakeDrill() {
        val state = _examState.value
        val m = state.drillMistake ?: return
        val pref = preferences.value
        val lang = pref.language
        viewModelScope.launch {
            _examState.update { it.copy(isCheckingMistakeDrill = true) }
            try {
                val q = ExamQuestion(
                    index = 0,
                    type = "SHORT_ESSAY",
                    questionText = m.question,
                    options = emptyList(),
                    correctAnswer = m.correctAnswer,
                    explanation = m.explanation
                )
                val res = aiRepo.gradeSingleQuestion(
                    profile = pref,
                    subjectName = m.subject,
                    question = q,
                    studentAnswer = state.drillMistakeAnswer,
                    lang = lang
                )
                _examState.update { it.copy(isCheckingMistakeDrill = false, drillMistakeResult = res) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _examState.update {
                    it.copy(isCheckingMistakeDrill = false, errorMessage = aiRepo.friendlyErrorMessage(e, lang))
                }
            }
        }
    }

    fun closeMistakeDrill() {
        _examState.update {
            it.copy(drillMistake = null, drillMistakeAnswer = "", drillMistakeResult = null)
        }
    }

    fun deleteMistake(id: Long) {
        viewModelScope.launch { dao.deleteMistake(id) }
    }

    fun generateFlashcards() {
        val state = _examState.value
        val pref = preferences.value
        val lang = pref.language
        val strings = stringsFor(lang)
        if (state.sourceText.isBlank() && state.attachedBitmaps.isEmpty()) {
            _examState.update { it.copy(errorMessage = strings.examContentRequired) }
            return
        }
        val activeSubject = state.selectedSubject.ifBlank { availableSubjects.value.firstOrNull().orEmpty() }

        viewModelScope.launch {
            _examState.update { it.copy(isGenerating = true, isRetrying = false, errorMessage = null) }
            try {
                val cards = aiRepo.generateFlashcards(
                    profile = pref,
                    subjectName = activeSubject,
                    sourceText = state.sourceText,
                    bitmaps = state.attachedBitmaps,
                    count = 8,
                    lang = lang,
                    onRetrying = { _examState.update { it.copy(isRetrying = true) } }
                )
                val title = activeSubject.ifBlank {
                    state.sourceText.lineSequence().firstOrNull()?.take(32).orEmpty().ifBlank { "Flashcards" }
                }
                dao.insertFlashcards(
                    cards.map { c ->
                        FlashcardEntity(deckTitle = title, front = c.front, back = c.back)
                    }
                )
                _examState.update {
                    it.copy(
                        isGenerating = false,
                        isRetrying = false,
                        subTab = ExamSubTab.FLASHCARDS
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "generateFlashcards failed", e)
                _examState.update {
                    it.copy(
                        isGenerating = false,
                        isRetrying = false,
                        errorMessage = aiRepo.friendlyErrorMessage(e, lang)
                    )
                }
            }
        }
    }

    fun toggleFlashcardMastered(card: FlashcardEntity) {
        viewModelScope.launch { dao.updateFlashcardMastered(card.id, !card.isMastered) }
    }

    fun deleteFlashcard(id: Long) {
        viewModelScope.launch { dao.deleteFlashcard(id) }
    }

    // ==================== SECTION 3: HOMEWORK SOLVER ====================

    fun setHomeworkSubject(subject: String) {
        _homeworkState.update { it.copy(selectedSubject = subject, errorMessage = null) }
    }

    fun updateHomeworkText(text: String) {
        _homeworkState.update { it.copy(questionText = text, errorMessage = null) }
    }

    fun addHomeworkBitmaps(newBitmaps: List<Bitmap>) {
        if (newBitmaps.isEmpty()) return
        _homeworkState.update { state ->
            state.copy(
                attachedBitmaps = (state.attachedBitmaps + newBitmaps).take(MAX_ATTACHED_IMAGES),
                errorMessage = null
            )
        }
    }

    fun removeHomeworkBitmapAt(index: Int) {
        _homeworkState.update { state ->
            state.copy(attachedBitmaps = state.attachedBitmaps.filterIndexed { i, _ -> i != index })
        }
    }

    fun clearHomeworkBitmaps() {
        _homeworkState.update { it.copy(attachedBitmaps = emptyList()) }
    }

    fun importLastLessonIntoHomework() {
        val tState = _teacherState.value
        val combined = buildString {
            tState.breakdown?.let { b ->
                appendLine(b.title)
                appendLine(b.mustMemorize)
            } ?: append(tState.lessonText)
        }.trim()
        _homeworkState.update {
            it.copy(
                selectedSubject = tState.selectedSubject.ifBlank { it.selectedSubject },
                questionText = if (it.questionText.isBlank()) combined else "${it.questionText}\n$combined",
                attachedBitmaps = if (it.attachedBitmaps.isEmpty()) tState.attachedBitmaps else it.attachedBitmaps,
                errorMessage = null
            )
        }
    }

    fun updateHomeworkFollowUpInput(text: String) {
        _homeworkState.update { it.copy(followUpInput = text) }
    }

    fun askHomeworkFollowUp() {
        val state = _homeworkState.value
        val sol = state.solution ?: return
        val followUp = state.followUpInput.trim()
        if (followUp.isBlank()) return
        val pref = preferences.value
        val lang = pref.language
        val activeSubject = state.selectedSubject.ifBlank { availableSubjects.value.firstOrNull().orEmpty() }

        homeworkFollowUpJob?.cancel()
        homeworkFollowUpJob = viewModelScope.launch {
            _homeworkState.update {
                it.copy(isFollowingUp = true, followUpAnswer = "", errorMessage = null)
            }
            val contextText = "${sol.answersOnly}\n${sol.detailedExplanation}"
            try {
                val memoryCtx = loadMemoryContext("HOMEWORK", limit = 6)
                var finalReply = ""
                aiRepo.answerHomeworkFollowUpStream(
                    profile = pref,
                    subjectName = activeSubject,
                    homeworkContext = contextText,
                    studentFollowUp = followUp,
                    memoryContext = memoryCtx,
                    lang = lang
                ).collect { partial ->
                    finalReply = partial
                    _homeworkState.update { it.copy(followUpAnswer = partial) }
                }
                appendMemoryTurn("HOMEWORK", activeSubject, "USER", followUp)
                appendMemoryTurn("HOMEWORK", activeSubject, "TUTOR", finalReply.take(350))
                _homeworkState.update { it.copy(isFollowingUp = false, followUpInput = "") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "askHomeworkFollowUp failed", e)
                _homeworkState.update {
                    it.copy(
                        isFollowingUp = false,
                        errorMessage = aiRepo.friendlyErrorMessage(e, lang)
                    )
                }
            }
        }
    }

    fun setHomeworkMode(mode: HomeworkMode) {
        _homeworkState.update { it.copy(mode = mode) }
    }

    fun solveHomework() {
        val state = _homeworkState.value
        val pref = preferences.value
        val lang = pref.language
        val strings = stringsFor(lang)
        if (state.questionText.isBlank() && state.attachedBitmaps.isEmpty()) {
            _homeworkState.update { it.copy(errorMessage = strings.homeworkContentRequired) }
            return
        }
        val activeSubject = state.selectedSubject.ifBlank { availableSubjects.value.firstOrNull().orEmpty() }

        viewModelScope.launch {
            _homeworkState.update {
                it.copy(
                    isSolving = true,
                    isRetrying = false,
                    errorMessage = null,
                    followUpAnswer = ""
                )
            }
            try {
                val memoryCtx = loadMemoryContext("HOMEWORK", limit = 4)
                val solution = aiRepo.solveHomework(
                    profile = pref,
                    subjectName = activeSubject,
                    questionText = state.questionText,
                    bitmaps = state.attachedBitmaps,
                    mode = state.mode,
                    memoryContext = memoryCtx,
                    lang = lang,
                    onRetrying = { _homeworkState.update { it.copy(isRetrying = true) } }
                )
                val summary = state.questionText.lineSequence().firstOrNull()?.take(54).orEmpty()
                    .ifBlank {
                        if (lang == AppLanguage.AR) "واجب بالصور (${state.attachedBitmaps.size})"
                        else "Photo Homework (${state.attachedBitmaps.size})"
                    }
                dao.insertHomework(
                    HomeworkHistoryEntity(
                        subject = activeSubject,
                        mode = state.mode.name,
                        promptSummary = summary,
                        answersOnly = solution.answersOnly,
                        detailedExplanation = solution.detailedExplanation
                    )
                )
                appendMemoryTurn("HOMEWORK", activeSubject, "USER", summary)
                appendMemoryTurn("HOMEWORK", activeSubject, "TUTOR", solution.answersOnly.take(300))
                _homeworkState.update {
                    it.copy(
                        isSolving = false,
                        isRetrying = false,
                        solution = solution
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "solveHomework failed", e)
                _homeworkState.update {
                    it.copy(
                        isSolving = false,
                        isRetrying = false,
                        errorMessage = aiRepo.friendlyErrorMessage(e, lang)
                    )
                }
            }
        }
    }

    fun loadHomeworkHistory(item: HomeworkHistoryEntity) {
        val parsedMode = try {
            HomeworkMode.valueOf(item.mode)
        } catch (_: Exception) {
            HomeworkMode.DETAILED_EXPLANATION
        }
        _homeworkState.update {
            it.copy(
                selectedSubject = item.subject.ifBlank { it.selectedSubject },
                mode = parsedMode,
                errorMessage = null,
                solution = HomeworkSolution(
                    answersOnly = item.answersOnly,
                    detailedExplanation = item.detailedExplanation,
                    subjectUsed = item.subject,
                    mode = parsedMode
                )
            )
        }
    }

    fun deleteHomeworkHistory(id: Long) {
        viewModelScope.launch { dao.deleteHomework(id) }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        clarifyJob?.cancel()
        homeworkFollowUpJob?.cancel()
        syncJob?.cancel()
        soundEngine.release()
    }
}
