package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "lessons")
data class LessonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val subject: String = "",
    val sourceText: String,
    val cramMode: Boolean,
    val simplifiedExplanation: String,
    val outsideConnections: String,
    val importantQuestionsRadar: String,
    val mustMemorize: String,
    val isUnderstood: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "mistakes")
data class MistakeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subject: String,
    val question: String,
    val studentAnswer: String,
    val correctAnswer: String,
    val explanation: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "flashcards")
data class FlashcardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deckTitle: String,
    val front: String,
    val back: String,
    val isMastered: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "curriculum_cache")
data class CurriculumCacheEntity(
    @PrimaryKey val cacheKey: String, // "${gradeKey}_${schoolTypeKey}"
    val subjectsJson: String,
    val examDatesSummary: String,
    val verifiedOverview: String,
    val dailyNote: String,
    val sourcesText: String,
    val lastSyncedAt: Long
)

@Entity(tableName = "memory_turns")
data class MemoryTurnEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scope: String, // "TEACHER", "HOMEWORK", "EXAM"
    val subject: String,
    val role: String, // "USER" or "TUTOR"
    val content: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "homework_history")
data class HomeworkHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subject: String,
    val mode: String, // "QUICK_ANSWERS" or "DETAILED_EXPLANATION"
    val promptSummary: String,
    val answersOnly: String,
    val detailedExplanation: String,
    val createdAt: Long = System.currentTimeMillis()
)
