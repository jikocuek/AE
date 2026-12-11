package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AiCatalog
import com.example.domain.model.AppThemeMode
import com.example.domain.model.PersonaCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "aether_prefs")

data class UserPreferences(
    val selectedModelId: String = AiCatalog.models.first().id,
    val selectedPersonaId: String = PersonaCatalog.personas.first().id,
    val autoSpeakEnabled: Boolean = false,
    val voiceLanguageTag: String = "id-ID",
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val temperature: Float = 0.7f
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val SELECTED_MODEL = stringPreferencesKey("selected_model_id")
        val SELECTED_PERSONA = stringPreferencesKey("selected_persona_id")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak_enabled")
        val VOICE_LANG = stringPreferencesKey("voice_language_tag")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val TEMPERATURE = floatPreferencesKey("temperature")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val themeName = prefs[Keys.THEME_MODE] ?: AppThemeMode.DARK.name
        val themeMode = AppThemeMode.entries.firstOrNull { it.name == themeName } ?: AppThemeMode.DARK
        UserPreferences(
            selectedModelId = prefs[Keys.SELECTED_MODEL] ?: AiCatalog.models.first().id,
            selectedPersonaId = prefs[Keys.SELECTED_PERSONA] ?: PersonaCatalog.personas.first().id,
            autoSpeakEnabled = prefs[Keys.AUTO_SPEAK] ?: false,
            voiceLanguageTag = prefs[Keys.VOICE_LANG] ?: "id-ID",
            themeMode = themeMode,
            temperature = prefs[Keys.TEMPERATURE] ?: 0.7f
        )
    }

    suspend fun setSelectedModel(modelId: String) {
        context.dataStore.edit { it[Keys.SELECTED_MODEL] = modelId }
    }

    suspend fun setSelectedPersona(personaId: String) {
        context.dataStore.edit { it[Keys.SELECTED_PERSONA] = personaId }
    }

    suspend fun setAutoSpeak(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setVoiceLanguage(languageTag: String) {
        context.dataStore.edit { it[Keys.VOICE_LANG] = languageTag }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setTemperature(temp: Float) {
        context.dataStore.edit { it[Keys.TEMPERATURE] = temp.coerceIn(0f, 1.5f) }
    }
}
