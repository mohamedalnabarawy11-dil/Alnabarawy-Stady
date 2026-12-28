package com.example.data.ai

enum class ExamMode {
    FULL_EXAM,
    QUESTION_BY_QUESTION
}

enum class ExamType {
    MCQ,
    TRUE_FALSE,
    STEPS,
    SHORT_ESSAY,
    MIXED
}

enum class ExamDifficulty {
    EASY,
    MEDIUM,
    HARD
}

enum class HomeworkMode {
    QUICK_ANSWERS,
    DETAILED_EXPLANATION
}

data class LessonBreakdown(
    val title: String,
    val teacherAck: String = "",
    val simplifiedExplanation: String,
    val outsideConnections: String,
    val importantQuestionsRadar: String,
    val mustMemorize: String
)

data class StudentEvaluation(
    val scoreOutOf10: Int,
    val praise: String,
    val corrections: String,
    val closingQuestion: String
)

/**
 * Structured native vector diagram rendered via Jetpack Compose Canvas / Cards inside exams.
 */
data class QuestionDiagram(
    val diagramType: String = "NONE", // NONE, FLOW_STEPS, GEOMETRY_TRIANGLE, GEOMETRY_RECT, CHART_BAR, MAP_COMPASS, LABELED_BOX
    val title: String = "",
    val labels: List<String> = emptyList(),
    val values: List<Double> = emptyList()
)

data class ExamQuestion(
    val index: Int,
    val type: String, // "MCQ", "TRUE_FALSE", "STEPS", "SHORT_ESSAY"
    val questionText: String,
    val options: List<String>,
    val stepPrompts: List<String> = emptyList(),
    val diagram: QuestionDiagram? = null,
    val correctAnswer: String,
    val explanation: String
)

data class GradedQuestionResult(
    val index: Int,
    val isCorrect: Boolean,
    val earnedPoints: Double,
    val maxPoints: Double,
    val studentAnswer: String,
    val correctAnswer: String,
    val teacherFeedback: String,
    val isLenientPass: Boolean = false
)

data class ExamGradingReport(
    val totalEarned: Double,
    val totalMax: Int,
    val overallTeacherNote: String,
    val results: List<GradedQuestionResult>
)

data class GeneratedFlashcard(
    val front: String,
    val back: String
)

data class HomeworkSolution(
    val teacherAck: String = "",
    val answersOnly: String,
    val detailedExplanation: String,
    val subjectUsed: String,
    val mode: HomeworkMode
)

data class CurriculumSyncResult(
    val subjects: List<String>,
    val examDatesSummary: String,
    val verifiedOverview: String,
    val dailyNote: String,
    val sourcesText: String
)
