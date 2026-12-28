package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    // Lessons
    @Query("SELECT * FROM lessons ORDER BY createdAt DESC")
    fun observeLessons(): Flow<List<LessonEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLesson(lesson: LessonEntity): Long

    @Query("UPDATE lessons SET isUnderstood = :understood WHERE id = :id")
    suspend fun updateLessonUnderstood(id: Long, understood: Boolean)

    @Query("DELETE FROM lessons WHERE id = :id")
    suspend fun deleteLesson(id: Long)

    // Mistakes Bank
    @Query("SELECT * FROM mistakes ORDER BY createdAt DESC")
    fun observeMistakes(): Flow<List<MistakeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMistakes(mistakes: List<MistakeEntity>)

    @Query("DELETE FROM mistakes WHERE id = :id")
    suspend fun deleteMistake(id: Long)

    // Flashcards
    @Query("SELECT * FROM flashcards ORDER BY createdAt DESC")
    fun observeFlashcards(): Flow<List<FlashcardEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFlashcards(cards: List<FlashcardEntity>)

    @Query("UPDATE flashcards SET isMastered = :mastered WHERE id = :id")
    suspend fun updateFlashcardMastered(id: Long, mastered: Boolean)

    @Query("DELETE FROM flashcards WHERE id = :id")
    suspend fun deleteFlashcard(id: Long)

    // 24h Curriculum Cache
    @Query("SELECT * FROM curriculum_cache WHERE cacheKey = :cacheKey LIMIT 1")
    fun observeCurriculumCache(cacheKey: String): Flow<CurriculumCacheEntity?>

    @Query("SELECT * FROM curriculum_cache WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getCurriculumCache(cacheKey: String): CurriculumCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCurriculumCache(cache: CurriculumCacheEntity)

    // Conversation Memory Cache
    @Query("SELECT * FROM memory_turns WHERE scope = :scope ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getRecentMemory(scope: String, limit: Int = 8): List<MemoryTurnEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemoryTurn(turn: MemoryTurnEntity)

    @Query("DELETE FROM memory_turns WHERE scope = :scope")
    suspend fun clearMemoryScope(scope: String)

    // Homework History
    @Query("SELECT * FROM homework_history ORDER BY createdAt DESC")
    fun observeHomeworkHistory(): Flow<List<HomeworkHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHomework(item: HomeworkHistoryEntity): Long

    @Query("DELETE FROM homework_history WHERE id = :id")
    suspend fun deleteHomework(id: Long)
}
