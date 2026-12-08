package com.example.ui

import android.app.Application
import android.media.AudioManager
import android.media.ToneGenerator
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.LiveChantListener
import com.example.audio.NanoModelStatus
import com.example.data.AppDatabase
import com.example.data.ChantRepository
import com.example.data.ChantSession
import com.example.data.DetectionEngineMode
import com.example.data.SettingsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ChantViewModel(application: Application) : AndroidViewModel(application) {

    private val TAG = "ChantViewModel"

    private val repository: ChantRepository
    private val settingsRepository: SettingsRepository
    private val chantListener: LiveChantListener
    private var toneGenerator: ToneGenerator? = null

    // Timer and session controls
    private val _durationSeconds = MutableStateFlow(0)
    val durationSeconds: StateFlow<Int> = _durationSeconds.asStateFlow()

    private val _targetCount = MutableStateFlow(SettingsRepository.DEFAULT_TARGET_COUNT)
    val targetCount: StateFlow<Int> = _targetCount.asStateFlow()

    private var timerJob: Job? = null

    // Calibration settings synced with Jetpack DataStore
    private val _minRequiredMatches = MutableStateFlow(SettingsRepository.DEFAULT_MIN_MATCHES)
    val minRequiredMatches: StateFlow<Int> = _minRequiredMatches.asStateFlow()

    private val _cooldownSeconds = MutableStateFlow(SettingsRepository.DEFAULT_COOLDOWN_SECONDS)
    val cooldownSeconds: StateFlow<Int> = _cooldownSeconds.asStateFlow()

    private val _recognitionLanguage = MutableStateFlow(SettingsRepository.DEFAULT_LANGUAGE)
    val recognitionLanguage: StateFlow<String> = _recognitionLanguage.asStateFlow()

    private val _detectionEngine = MutableStateFlow(DetectionEngineMode.ON_DEVICE_HYBRID)
    val detectionEngine: StateFlow<DetectionEngineMode> = _detectionEngine.asStateFlow()

    // Repository flows
    val allSessions: StateFlow<List<ChantSession>>

    // Today's stats flow
    val todaySessions: StateFlow<List<ChantSession>>
    val todayTotalCount: StateFlow<Int>

    // Forward listener states to UI
    val isChanting: StateFlow<Boolean>
    val rmsLevel: StateFlow<Float>
    val partialText: StateFlow<String>
    val currentCount: StateFlow<Int>
    val matchedSlots: StateFlow<Set<String>>
    val activeStackLabel: StateFlow<String>
    val nanoModelStatus: StateFlow<NanoModelStatus>

    init {
        val database = AppDatabase.getDatabase(application)
        repository = ChantRepository(database.chantSessionDao())
        settingsRepository = SettingsRepository(application)
        chantListener = LiveChantListener(application)

        // Initialize ToneGenerator for chime sounds
        try {
            toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 85)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize ToneGenerator", e)
        }

        // Setup listener flows
        isChanting = chantListener.isListening
        rmsLevel = chantListener.rmsLevel
        partialText = chantListener.partialText
        currentCount = chantListener.sessionCount
        matchedSlots = chantListener.matchedSlots
        activeStackLabel = chantListener.activeStackLabel
        nanoModelStatus = chantListener.nanoModelStatus

        // Observe Jetpack DataStore settings reactively
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                _targetCount.value = settings.targetCount
                _minRequiredMatches.value = settings.minRequiredMatches
                _cooldownSeconds.value = settings.cooldownSeconds
                _recognitionLanguage.value = settings.recognitionLanguage
                _detectionEngine.value = settings.detectionEngine

                chantListener.minRequiredMatches = settings.minRequiredMatches
                chantListener.cooldownSeconds = settings.cooldownSeconds
                chantListener.updateLanguage(settings.recognitionLanguage)
                chantListener.setEngineMode(settings.detectionEngine)
            }
        }

        // Initialize repository-backed flows
        allSessions = repository.allSessions.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        val todayDate = getTodayDateString()
        todaySessions = repository.getSessionsForDate(todayDate).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        todayTotalCount = todaySessions.map { sessions ->
            sessions.sumOf { it.countCompleted }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

        // Monitor counts to trigger gentle chime feedback on increment
        viewModelScope.launch {
            var lastObservedCount = 0
            currentCount.collect { count ->
                if (count > lastObservedCount) {
                    playCountChime()
                }
                lastObservedCount = count
            }
        }
    }

    private fun getTodayDateString(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    }

    fun startSession() {
        if (isChanting.value) return
        chantListener.startListening()
        startTimer()
    }

    fun pauseSession() {
        if (!isChanting.value) return
        chantListener.stopListening()
        stopTimer()
    }

    fun resetSession() {
        chantListener.resetSession()
        _durationSeconds.value = 0
        stopTimer()
    }

    fun updateTarget(newTarget: Int) {
        val sanitized = newTarget.coerceIn(
            SettingsRepository.MIN_TARGET_COUNT,
            SettingsRepository.MAX_TARGET_COUNT
        )
        _targetCount.value = sanitized
        viewModelScope.launch {
            settingsRepository.updateTargetCount(sanitized)
        }
    }

    fun updateCalibration(requiredMatches: Int, cooldown: Int) {
        val sanitizedMatches = requiredMatches.coerceIn(2, 7)
        val sanitizedCooldown = cooldown.coerceIn(4, 30)
        _minRequiredMatches.value = sanitizedMatches
        _cooldownSeconds.value = sanitizedCooldown
        chantListener.minRequiredMatches = sanitizedMatches
        chantListener.cooldownSeconds = sanitizedCooldown

        viewModelScope.launch {
            settingsRepository.updateCalibration(sanitizedMatches, sanitizedCooldown)
        }
    }

    fun updateRecognitionLanguage(language: String) {
        if (language == "en-US" || language == "si-LK") {
            _recognitionLanguage.value = language
            chantListener.updateLanguage(language)
            viewModelScope.launch {
                settingsRepository.updateRecognitionLanguage(language)
            }
        }
    }

    fun updateDetectionEngine(engine: DetectionEngineMode) {
        _detectionEngine.value = engine
        chantListener.setEngineMode(engine)
        viewModelScope.launch {
            settingsRepository.updateDetectionEngine(engine)
        }
    }

    fun downloadNanoModel() {
        chantListener.triggerNanoDownload()
    }

    fun saveSession(notes: String) {
        val count = currentCount.value
        val duration = _durationSeconds.value
        if (count == 0 && duration < 3) {
            return
        }

        viewModelScope.launch {
            val session = ChantSession(
                dateString = getTodayDateString(),
                durationSeconds = duration,
                countCompleted = count,
                targetCount = _targetCount.value,
                notes = notes
            )
            repository.insertSession(session)
            resetSession()
            playSuccessChime()
        }
    }

    fun deleteSession(session: ChantSession) {
        viewModelScope.launch {
            repository.deleteSession(session)
        }
    }

    fun incrementCountManually() {
        chantListener.incrementCountManually()
    }

    fun decrementCountManually() {
        chantListener.decrementCountManually()
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000)
                _durationSeconds.value += 1
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    fun playCountChime() {
        viewModelScope.launch {
            try {
                toneGenerator?.startTone(ToneGenerator.TONE_CDMA_PIP, 120)
            } catch (e: Exception) {
                Log.e(TAG, "Chime playback failed", e)
            }
        }
    }

    private fun playSuccessChime() {
        viewModelScope.launch {
            try {
                toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 100)
                delay(150)
                toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 100)
            } catch (e: Exception) {
                Log.e(TAG, "Success chime playback failed", e)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        chantListener.destroy()
        toneGenerator?.release()
    }
}
