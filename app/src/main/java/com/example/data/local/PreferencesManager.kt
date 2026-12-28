package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.i18n.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "nabraawy_prefs")

data class UserPreferences(
    val language: AppLanguage = AppLanguage.AR,
    val isMusicEnabled: Boolean = true,
    val isDarkTheme: Boolean = true,
    val isOnboarded: Boolean = false,
    val studentName: String = "",
    val studentAge: Int = 14,
    val gradeKey: String = "prep_2",
    val schoolTypeKey: String = "gov",
    val lastCurriculumSyncMs: Long = 0L
)

class PreferencesManager(private val context: Context) {
    private val keyLanguage = stringPreferencesKey("language")
    private val keyMusicEnabled = booleanPreferencesKey("music_enabled")
    private val keyDarkTheme = booleanPreferencesKey("dark_theme")
    private val keyOnboarded = booleanPreferencesKey("is_onboarded")
    private val keyStudentName = stringPreferencesKey("student_name")
    private val keyStudentAge = intPreferencesKey("student_age")
    private val keyGradeKey = stringPreferencesKey("grade_key")
    private val keySchoolTypeKey = stringPreferencesKey("school_type_key")
    private val keyLastSyncMs = longPreferencesKey("last_curriculum_sync_ms")

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val langCode = prefs[keyLanguage] ?: AppLanguage.AR.code
        UserPreferences(
            language = if (langCode == AppLanguage.EN.code) AppLanguage.EN else AppLanguage.AR,
            isMusicEnabled = prefs[keyMusicEnabled] ?: true,
            isDarkTheme = prefs[keyDarkTheme] ?: true,
            isOnboarded = prefs[keyOnboarded] ?: false,
            studentName = prefs[keyStudentName].orEmpty(),
            studentAge = prefs[keyStudentAge] ?: 14,
            gradeKey = prefs[keyGradeKey] ?: "prep_2",
            schoolTypeKey = prefs[keySchoolTypeKey] ?: "gov",
            lastCurriculumSyncMs = prefs[keyLastSyncMs] ?: 0L
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[keyLanguage] = language.code }
    }

    suspend fun setMusicEnabled(enabled: Boolean) {
        context.dataStore.edit { it[keyMusicEnabled] = enabled }
    }

    suspend fun setDarkTheme(dark: Boolean) {
        context.dataStore.edit { it[keyDarkTheme] = dark }
    }

    suspend fun saveStudentProfile(
        name: String,
        age: Int,
        gradeKey: String,
        schoolTypeKey: String
    ) {
        context.dataStore.edit {
            it[keyStudentName] = name.trim()
            it[keyStudentAge] = age.coerceIn(6, 35)
            it[keyGradeKey] = gradeKey
            it[keySchoolTypeKey] = schoolTypeKey
            it[keyOnboarded] = true
        }
    }

    suspend fun setLastCurriculumSyncMs(timestampMs: Long) {
        context.dataStore.edit { it[keyLastSyncMs] = timestampMs }
    }
}
