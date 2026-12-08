package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class DetectionEngineMode(val storageValue: String) {
    ON_DEVICE_HYBRID("on_device_hybrid"), // On-device ASR + Gemini Nano (AICore) semantic verification
    ON_DEVICE_FAST("on_device_fast"),     // Lightweight on-device ASR + phonetic fuzzy matching
    GEMINI_CLOUD("gemini_cloud");         // Streaming audio analysis via Gemini 4 Hydrogen / 3.5 Flash-Lite

    companion object {
        fun fromStorage(value: String?, legacyGeminiMode: Boolean): DetectionEngineMode {
            return entries.firstOrNull { it.storageValue == value }
                ?: if (legacyGeminiMode) GEMINI_CLOUD else ON_DEVICE_HYBRID
        }
    }
}

data class ChantSettings(
    val targetCount: Int = SettingsRepository.DEFAULT_TARGET_COUNT,
    val minRequiredMatches: Int = SettingsRepository.DEFAULT_MIN_MATCHES,
    val cooldownSeconds: Int = SettingsRepository.DEFAULT_COOLDOWN_SECONDS,
    val recognitionLanguage: String = SettingsRepository.DEFAULT_LANGUAGE,
    val detectionEngine: DetectionEngineMode = DetectionEngineMode.ON_DEVICE_HYBRID
)

private val Context.chantSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "chant_settings_datastore",
    produceMigrations = { context ->
        listOf(
            SharedPreferencesMigration(
                context = context,
                sharedPreferencesName = "chant_settings",
                keysToMigrate = setOf(
                    "min_required_matches",
                    "cooldown_seconds",
                    "recognition_language",
                    "is_gemini_mode"
                )
            )
        )
    }
)

class SettingsRepository(private val context: Context) {

    companion object {
        const val DEFAULT_TARGET_COUNT = 1048
        const val MIN_TARGET_COUNT = 1
        const val MAX_TARGET_COUNT = 100_000
        const val DEFAULT_MIN_MATCHES = 5
        const val DEFAULT_COOLDOWN_SECONDS = 6
        const val DEFAULT_LANGUAGE = "si-LK"

        // Fresh key ensures the new 1048 default takes effect while user changes persist cleanly
        private val KEY_TARGET_COUNT = intPreferencesKey("target_count_v2")
        private val KEY_MIN_REQUIRED_MATCHES = intPreferencesKey("min_required_matches")
        private val KEY_COOLDOWN_SECONDS = intPreferencesKey("cooldown_seconds")
        private val KEY_RECOGNITION_LANGUAGE = stringPreferencesKey("recognition_language")
        private val KEY_DETECTION_ENGINE = stringPreferencesKey("detection_engine_mode")
        private val KEY_LEGACY_GEMINI_MODE = booleanPreferencesKey("is_gemini_mode")
    }

    val settingsFlow: Flow<ChantSettings> = context.chantSettingsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val target = (prefs[KEY_TARGET_COUNT] ?: DEFAULT_TARGET_COUNT)
                .coerceIn(MIN_TARGET_COUNT, MAX_TARGET_COUNT)
            val minMatches = (prefs[KEY_MIN_REQUIRED_MATCHES] ?: DEFAULT_MIN_MATCHES).coerceIn(2, 7)
            val cooldown = (prefs[KEY_COOLDOWN_SECONDS] ?: DEFAULT_COOLDOWN_SECONDS).coerceIn(4, 30)
            val language = prefs[KEY_RECOGNITION_LANGUAGE]?.takeIf { it == "en-US" || it == "si-LK" }
                ?: DEFAULT_LANGUAGE
            val engine = DetectionEngineMode.fromStorage(
                value = prefs[KEY_DETECTION_ENGINE],
                legacyGeminiMode = prefs[KEY_LEGACY_GEMINI_MODE] ?: false
            )
            ChantSettings(
                targetCount = target,
                minRequiredMatches = minMatches,
                cooldownSeconds = cooldown,
                recognitionLanguage = language,
                detectionEngine = engine
            )
        }

    suspend fun updateTargetCount(targetCount: Int) {
        val sanitized = targetCount.coerceIn(MIN_TARGET_COUNT, MAX_TARGET_COUNT)
        context.chantSettingsDataStore.edit { prefs ->
            prefs[KEY_TARGET_COUNT] = sanitized
        }
    }

    suspend fun updateCalibration(minRequiredMatches: Int, cooldownSeconds: Int) {
        context.chantSettingsDataStore.edit { prefs ->
            prefs[KEY_MIN_REQUIRED_MATCHES] = minRequiredMatches.coerceIn(2, 7)
            prefs[KEY_COOLDOWN_SECONDS] = cooldownSeconds.coerceIn(4, 30)
        }
    }

    suspend fun updateRecognitionLanguage(language: String) {
        if (language == "en-US" || language == "si-LK") {
            context.chantSettingsDataStore.edit { prefs ->
                prefs[KEY_RECOGNITION_LANGUAGE] = language
            }
        }
    }

    suspend fun updateDetectionEngine(engine: DetectionEngineMode) {
        context.chantSettingsDataStore.edit { prefs ->
            prefs[KEY_DETECTION_ENGINE] = engine.storageValue
            prefs[KEY_LEGACY_GEMINI_MODE] = (engine == DetectionEngineMode.GEMINI_CLOUD)
        }
    }
}
