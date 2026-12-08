package com.example.audio

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.api.GeminiClient
import com.example.data.DetectionEngineMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.LinkedList
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class LiveChantListener(private val context: Context) {

    private val TAG = "LiveChantListener"

    // Engine state flows
    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _sessionCount = MutableStateFlow(0)
    val sessionCount: StateFlow<Int> = _sessionCount.asStateFlow()

    // Key slots matched in current chant cycle
    private val _matchedSlots = MutableStateFlow(setOf<String>())
    val matchedSlots: StateFlow<Set<String>> = _matchedSlots.asStateFlow()

    // Active detection engine mode
    private val _engineMode = MutableStateFlow(DetectionEngineMode.ON_DEVICE_HYBRID)
    val engineMode: StateFlow<DetectionEngineMode> = _engineMode.asStateFlow()

    // Human-readable active stack indicator for the UI
    private val _activeStackLabel = MutableStateFlow("On-Device ASR")
    val activeStackLabel: StateFlow<String> = _activeStackLabel.asStateFlow()

    // On-device Gemini Nano verifier (ML Kit GenAI Prompt API via AICore)
    private val nanoVerifier = OnDeviceGeminiNanoVerifier()
    val nanoModelStatus: StateFlow<NanoModelStatus> = nanoVerifier.status

    // Configurable thresholds
    var minRequiredMatches = 5  // Must match at least 5 out of the 7 lines of the verse
    var cooldownSeconds = 6     // Cooldown to avoid double-counting

    private var speechRecognizer: SpeechRecognizer? = null
    private var usingOnDeviceRecognizer = false
    private var recognizerIntent: Intent? = null
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var lastIncrementTime = 0L
    private var lastMatchedWordTime = 0L
    private var hasIncrementedThisCycle = false

    var recognitionLanguage: String = "si-LK" // Dynamically customizable locale ("en-US" or "si-LK")

    // Gemini Cloud background audio processing properties
    private var audioRecord: AudioRecord? = null
    private var geminiJob: Job? = null

    // Target lines with distinct keywords to prevent overlapping triggers between lines
    private val keywordSlots = mapOf(
        "line1" to listOf(
            "ithipi", "itipi", "itipiso", "ithipiso", "iti pi", "so bhagava", "bhagava", "bhagawa", "bagawa", "bhagavaa",
            "ඉතිපි", "ඉතිපිසෝ", "ඉතිපි සෝ", "ඉති පි", "ඉතිපී", "ඉටිපි", "භගවා", "භගව", "බගවා", "භගවතෝ", "සෝ භගවා"
        ),
        "line2" to listOf(
            "arahan", "araham", "arahang", "sammaa", "samma", "sambudhdhoo", "sambuddho", "samputha", "arahat",
            "අරහං", "සම්මා", "සම්බුද්ධෝ", "සම්බුද්ධ", "අරහන්", "සම්බුද්දෝ", "අරහංසම්මා", "සම්මාසම්බුද්ධෝ", "අරහන් සම්මා", "සම්මා සම්බුද්ධෝ", "සම්බුදු"
        ),
        "line3" to listOf(
            "wijjaacharana", "vijjacarana", "wijja", "vijja", "sampannoo", "sampanno", "vijjaacharanasampanno",
            "විජ්ජාචරණ", "සම්පන්නෝ", "විජ්ජා", "සම්පන්න", "විද්‍යාචරණ", "විද්‍යා", "විජ්ජා චරණ", "චරණ"
        ),
        "line4" to listOf(
            "sugathoo", "sugato", "lookavidhuu", "lookavidhu", "lokavidu", "lokavidhoo",
            "සුගතෝ", "ලෝකවිදූ", "ලෝකවිදු", "ලෝකවිද", "සුගතො", "ලෝක විදූ", "ලෝක විදු", "සුගත"
        ),
        "line5" to listOf(
            "anuththaroo", "anuttaro", "purisadhamma", "purisadamma", "saarathi", "sarathi", "purisadhammasarathi",
            "අනුත්තරෝ", "පුරිසධම්ම", "සාරථි", "සාරතී", "සාරති", "අනුත්තරො", "පුරිස ධම්ම", "පුරිසදම්ම"
        ),
        "line6" to listOf(
            "satta", "saththaa", "dheava", "deva", "manussaanan", "manussanam", "devamanussanam",
            "සත්ථා", "දේව", "මනුස්සානං", "මනුස්සානන්", "දෙව", "සත්තා"
        ),
        "line7" to listOf(
            "bhagawaathi", "bhagavati", "bhagavathi", "bhagavante", "buddhoe", "buddho", "buddo", "bhuddo",
            "භගවාති", "භගවති", "භගවතී", "බුද්ධෝ", "බුද්දෝ", "බුද්දෝ", "බුද්ධො"
        )
    )

    // Canonical anchor tokens used for fuzzy Levenshtein matching on drifted ASR transcripts
    private val fuzzyAnchors = mapOf(
        "line1" to listOf("itipiso", "ithipiso", "bhagava", "ඉතිපිසෝ", "භගවා"),
        "line2" to listOf("araham", "sambuddho", "අරහං", "සම්බුද්ධෝ"),
        "line3" to listOf("vijjacarana", "sampanno", "විජ්ජාචරණ", "සම්පන්නෝ"),
        "line4" to listOf("sugato", "lokavidu", "සුගතෝ", "ලෝකවිදූ"),
        "line5" to listOf("anuttaro", "purisadhamma", "sarathi", "අනුත්තරෝ", "පුරිසධම්ම", "සාරථි"),
        "line6" to listOf("sattha", "manussanam", "සත්ථා", "මනුස්සානං"),
        "line7" to listOf("bhagavati", "bhagawaathi", "භගවාති")
    )

    init {
        mainScope.launch {
            nanoVerifier.checkAvailability()
            refreshStackLabel()
        }
        initializeRecognizer()
    }

    fun setEngineMode(mode: DetectionEngineMode) {
        if (_engineMode.value == mode) return
        val wasListening = _isListening.value
        if (wasListening) {
            stopListening()
        }
        _engineMode.value = mode
        refreshStackLabel()
        if (wasListening) {
            startListening()
        }
    }

    fun triggerNanoDownload() {
        mainScope.launch {
            nanoVerifier.downloadModel()
            refreshStackLabel()
        }
    }

    fun updateLanguage(language: String) {
        if (recognitionLanguage == language) return
        val wasListening = _isListening.value
        if (wasListening) {
            stopListening()
        }
        recognitionLanguage = language
        // Re-check whether the newly selected locale is available on-device
        destroySpeechRecognizerOnly()
        initializeRecognizer()
        if (wasListening) {
            startListening()
        }
    }

    private fun refreshStackLabel() {
        val nanoReady = nanoVerifier.status.value == NanoModelStatus.Available
        _activeStackLabel.value = when (_engineMode.value) {
            DetectionEngineMode.ON_DEVICE_HYBRID -> {
                val asrPart = if (usingOnDeviceRecognizer) "On-Device ASR" else "System ASR"
                if (nanoReady) "$asrPart + Gemini Nano" else "$asrPart + Fuzzy Matcher"
            }
            DetectionEngineMode.ON_DEVICE_FAST -> {
                if (usingOnDeviceRecognizer) "On-Device ASR (Fast)" else "System ASR (Fast)"
            }
            DetectionEngineMode.GEMINI_CLOUD -> "Gemini 4 Hydrogen Cloud"
        }
    }

    private fun buildRecognizerIntent(preferOffline: Boolean): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, recognitionLanguage)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, recognitionLanguage)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            if (preferOffline) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            // Optimize for both quick (~6s) and steady chanting speeds
            putExtra("android.speech.extras.SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS", 2200L)
            putExtra("android.speech.extras.SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS", 2200L)
            putExtra("android.speech.extras.SPEECH_INPUT_MINIMUM_LENGTH_MILLIS", 3000L)
        }
    }

    private fun initializeRecognizer() {
        mainScope.launch {
            try {
                // Prefer Android 12+ (API 31+) On-Device SpeechRecognizer when supported for the chosen locale
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
                ) {
                    val onDeviceCandidate = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val checkIntent = buildRecognizerIntent(preferOffline = true)
                        onDeviceCandidate.checkRecognitionSupport(
                            checkIntent,
                            ContextCompat.getMainExecutor(context),
                            object : RecognitionSupportCallback {
                                override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                                    val installed = recognitionSupport.installedOnDeviceLanguages
                                    val supported = recognitionSupport.supportedOnDeviceLanguages
                                    val targetLang = recognitionLanguage
                                    val targetPrefix = targetLang.substringBefore("-")

                                    val isInstalled = installed.any {
                                        it.equals(targetLang, ignoreCase = true) ||
                                            it.startsWith(targetPrefix, ignoreCase = true)
                                    }
                                    val isDownloadable = supported.any {
                                        it.equals(targetLang, ignoreCase = true) ||
                                            it.startsWith(targetPrefix, ignoreCase = true)
                                    }

                                    if (isInstalled) {
                                        Log.d(TAG, "Using Android On-Device SpeechRecognizer for $targetLang")
                                        attachRecognizer(onDeviceCandidate, isOnDevice = true)
                                    } else {
                                        if (isDownloadable) {
                                            Log.d(TAG, "Triggering on-device speech pack download for $targetLang")
                                            try {
                                                onDeviceCandidate.triggerModelDownload(checkIntent)
                                            } catch (e: Exception) {
                                                Log.w(TAG, "triggerModelDownload failed", e)
                                            }
                                        }
                                        // Use system SpeechRecognizer while pack downloads or if locale is online-only
                                        onDeviceCandidate.destroy()
                                        attachSystemRecognizer()
                                    }
                                }

                                override fun onError(error: Int) {
                                    Log.w(TAG, "On-device checkRecognitionSupport error $error; falling back")
                                    onDeviceCandidate.destroy()
                                    attachSystemRecognizer()
                                }
                            }
                        )
                    } else {
                        attachRecognizer(onDeviceCandidate, isOnDevice = true)
                    }
                } else {
                    attachSystemRecognizer()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize SpeechRecognizer", e)
                attachSystemRecognizer()
            }
        }
    }

    private fun attachSystemRecognizer() {
        try {
            if (SpeechRecognizer.isRecognitionAvailable(context)) {
                val systemRecognizer = SpeechRecognizer.createSpeechRecognizer(context)
                attachRecognizer(systemRecognizer, isOnDevice = false)
            } else {
                Log.e(TAG, "Speech Recognition not available on this device.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create system SpeechRecognizer", e)
        }
    }

    private fun attachRecognizer(recognizer: SpeechRecognizer, isOnDevice: Boolean) {
        speechRecognizer?.destroy()
        speechRecognizer = recognizer.apply {
            setRecognitionListener(ChantRecognitionListener())
        }
        usingOnDeviceRecognizer = isOnDevice
        recognizerIntent = buildRecognizerIntent(preferOffline = isOnDevice)
        refreshStackLabel()
    }

    private fun destroySpeechRecognizerOnly() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            Log.e(TAG, "Error destroying speech recognizer", e)
        }
        speechRecognizer = null
    }

    fun incrementCountManually() {
        _sessionCount.value += 1
        Log.d(TAG, "Manually incremented count to: ${_sessionCount.value}")
    }

    fun decrementCountManually() {
        if (_sessionCount.value > 0) {
            _sessionCount.value -= 1
            Log.d(TAG, "Manually decremented count to: ${_sessionCount.value}")
        }
    }

    fun startListening() {
        mainScope.launch {
            if (_isListening.value) return@launch
            _isListening.value = true
            resetCycle()
            if (_engineMode.value == DetectionEngineMode.GEMINI_CLOUD) {
                startGeminiRecording()
            } else {
                startListeningInternal()
            }
        }
    }

    private fun startListeningInternal() {
        if (speechRecognizer == null) {
            attachSystemRecognizer()
        }
        try {
            recognizerIntent = buildRecognizerIntent(preferOffline = usingOnDeviceRecognizer)
            speechRecognizer?.startListening(recognizerIntent)
            Log.d(TAG, "Started SpeechRecognizer (onDevice=$usingOnDeviceRecognizer, lang=$recognitionLanguage)")
        } catch (e: Exception) {
            Log.e(TAG, "Error starting speech recognizer", e)
        }
    }

    fun stopListening() {
        mainScope.launch {
            _isListening.value = false
            _rmsLevel.value = 0f
            _partialText.value = ""

            geminiJob?.cancel()
            geminiJob = null

            try {
                audioRecord?.let {
                    it.stop()
                    it.release()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error releasing audioRecord", e)
            }
            audioRecord = null

            try {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
            } catch (e: Exception) {
                Log.e(TAG, "Error stopping speech recognizer", e)
            }
        }
    }

    // --- Gemini Cloud AI Audio Recorder & Chanting Detector (Gemini 4 Hydrogen + 3.5 Flash-Lite Failover) ---
    private fun startGeminiRecording() {
        val sampleRate = 16000
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val minBufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)

        // 2 seconds chunk: 16000 samples/sec * 2 bytes/sample * 1 channel * 2 sec = 64000 bytes
        val bufferSize = max(minBufferSize, 64000)

        try {
            if (ContextCompat.checkSelfPermission(
                    context, android.Manifest.permission.RECORD_AUDIO
                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                Log.e(TAG, "RECORD_AUDIO permission not granted")
                _isListening.value = false
                return
            }

            val recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfig,
                audioFormat,
                bufferSize
            )
            audioRecord = recorder

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                Log.e(TAG, "AudioRecord could not be initialized")
                _isListening.value = false
                return
            }

            recorder.startRecording()
            Log.d(TAG, "Started AudioRecord for Gemini Cloud AI mode...")

            geminiJob = mainScope.launch(Dispatchers.IO) {
                val chunkBytes = 64000
                val rollingBuffer = LinkedList<ByteArray>()
                val tempBuffer = ByteArray(chunkBytes)
                var lastSendTime = System.currentTimeMillis()

                while (_isListening.value && _engineMode.value == DetectionEngineMode.GEMINI_CLOUD) {
                    var totalRead = 0
                    while (totalRead < chunkBytes && _isListening.value && _engineMode.value == DetectionEngineMode.GEMINI_CLOUD) {
                        val read = recorder.read(tempBuffer, totalRead, chunkBytes - totalRead)
                        if (read > 0) {
                            totalRead += read
                        } else if (read < 0) {
                            Log.e(TAG, "AudioRecord read error: $read")
                            break
                        }
                        delay(20)
                    }

                    if (totalRead > 0) {
                        val pcmChunk = tempBuffer.copyOf(totalRead)
                        rollingBuffer.add(pcmChunk)
                        if (rollingBuffer.size > 8) { // Keep last 16 seconds
                            rollingBuffer.removeFirst()
                        }

                        // Compute dynamic RMS level for visualizer
                        var sum = 0.0
                        for (i in 0 until totalRead step 2) {
                            if (i + 1 < totalRead) {
                                val sample = ((pcmChunk[i + 1].toInt() shl 8) or (pcmChunk[i].toInt() and 0xff)).toShort()
                                sum += sample * sample
                            }
                        }
                        val rms = sqrt(sum / (totalRead / 2))
                        val scaledRms = (rms / 32767.0 * 100.0).toFloat().coerceIn(0f, 15f)
                        _rmsLevel.value = scaledRms

                        // Send to Gemini API every 6 seconds of recorded audio for faster feedback
                        val now = System.currentTimeMillis()
                        if (now - lastSendTime >= 6000L && rollingBuffer.size >= 3) {
                            lastSendTime = now
                            _partialText.value = "Gemini 4 Hydrogen: Analyzing audio..."

                            var totalSize = 0
                            for (chunk in rollingBuffer) {
                                totalSize += chunk.size
                            }

                            val fullPcm = ByteArray(totalSize)
                            var destPos = 0
                            for (chunk in rollingBuffer) {
                                System.arraycopy(chunk, 0, fullPcm, destPos, chunk.size)
                                destPos += chunk.size
                            }

                            val header = getWavHeader(fullPcm.size, sampleRate, 1, 16)
                            val wavBytes = ByteArray(44 + fullPcm.size)
                            System.arraycopy(header, 0, wavBytes, 0, 44)
                            System.arraycopy(fullPcm, 0, wavBytes, 44, fullPcm.size)

                            launch(Dispatchers.IO) {
                                try {
                                    val analysis = GeminiClient.detectChantFromAudio(wavBytes)
                                    if (analysis != null) {
                                        if (analysis.matchedLines.isNotEmpty()) {
                                            _matchedSlots.value = _matchedSlots.value + analysis.matchedLines
                                        }
                                        if (analysis.detectedLyricsSnippet.isNotBlank()) {
                                            _partialText.value = "${analysis.modelUsed}: \"${analysis.detectedLyricsSnippet}\""
                                        }

                                        val elapsed = System.currentTimeMillis() - lastIncrementTime
                                        if (analysis.completed && analysis.confidence >= 0.55 && elapsed > cooldownSeconds * 1000L) {
                                            lastIncrementTime = System.currentTimeMillis()
                                            _sessionCount.value += 1
                                            _matchedSlots.value = setOf("line1", "line2", "line3", "line4", "line5", "line6", "line7")
                                            _partialText.value = "Gemini Cloud AI: Repetition complete"

                                            rollingBuffer.clear()
                                            delay(3000)
                                            _matchedSlots.value = emptySet()
                                            _partialText.value = ""
                                        }
                                    }
                                } catch (e: Exception) {
                                    Log.e(TAG, "Error in Gemini audio processing", e)
                                }
                            }
                        }
                    }
                }

                try {
                    recorder.stop()
                    recorder.release()
                } catch (e: Exception) {
                    Log.e(TAG, "Error stopping AudioRecord", e)
                }
                audioRecord = null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error starting Gemini recording", e)
            _isListening.value = false
        }
    }

    private fun getWavHeader(pcmAudioSize: Int, sampleRate: Int, channels: Short, bitDepth: Short): ByteArray {
        val totalAudioLen = pcmAudioSize.toLong()
        val totalDataLen = totalAudioLen + 36
        val byteRate = (sampleRate * channels * bitDepth / 8).toLong()

        val header = ByteArray(44)
        header[0] = 'R'.code.toByte()
        header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte()
        header[3] = 'F'.code.toByte()
        header[4] = (totalDataLen and 0xff).toByte()
        header[5] = ((totalDataLen shr 8) and 0xff).toByte()
        header[6] = ((totalDataLen shr 16) and 0xff).toByte()
        header[7] = ((totalDataLen shr 24) and 0xff).toByte()
        header[8] = 'W'.code.toByte()
        header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte()
        header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte()
        header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte()
        header[15] = ' '.code.toByte()
        header[16] = 16
        header[17] = 0
        header[18] = 0
        header[19] = 0
        header[20] = 1
        header[21] = 0
        header[22] = channels.toByte()
        header[23] = 0
        header[24] = (sampleRate and 0xff).toByte()
        header[25] = ((sampleRate shr 8) and 0xff).toByte()
        header[26] = ((sampleRate shr 16) and 0xff).toByte()
        header[27] = ((sampleRate shr 24) and 0xff).toByte()
        header[28] = (byteRate and 0xff).toByte()
        header[29] = ((byteRate shr 8) and 0xff).toByte()
        header[30] = ((byteRate shr 16) and 0xff).toByte()
        header[31] = ((byteRate shr 24) and 0xff).toByte()
        header[32] = (channels * bitDepth / 8).toByte()
        header[33] = 0
        header[34] = bitDepth.toByte()
        header[35] = 0
        header[36] = 'd'.code.toByte()
        header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte()
        header[39] = 'a'.code.toByte()
        header[40] = (totalAudioLen and 0xff).toByte()
        header[41] = ((totalAudioLen shr 8) and 0xff).toByte()
        header[42] = ((totalAudioLen shr 16) and 0xff).toByte()
        header[43] = ((totalAudioLen shr 24) and 0xff).toByte()
        return header
    }

    fun setSessionCount(count: Int) {
        _sessionCount.value = count
    }

    fun resetSession() {
        _sessionCount.value = 0
        resetCycle()
    }

    private fun resetCycle() {
        _matchedSlots.value = emptySet()
        _partialText.value = ""
        hasIncrementedThisCycle = false
    }

    // Process spoken hypotheses to match keywords, fuzzy phonetic anchors, and optional on-device Gemini Nano
    private fun processSpokenHypotheses(hypotheses: List<String>, isFinal: Boolean) {
        if (hypotheses.isEmpty()) return
        val combinedText = hypotheses.joinToString(" ").lowercase(Locale.ROOT).trim()
        if (combinedText.isEmpty()) return

        val currentMatched = _matchedSlots.value.toMutableSet()
        val now = System.currentTimeMillis()

        // Auto-reset current cycle if no matching words for 40 seconds
        if (currentMatched.isNotEmpty() && (now - lastMatchedWordTime > 40_000L)) {
            currentMatched.clear()
            hasIncrementedThisCycle = false
            Log.d(TAG, "Cycle auto-reset due to inactive match gap")
        }

        // If we already incremented this cycle and user paused past cooldown, start a fresh cycle
        if (hasIncrementedThisCycle && (now - lastMatchedWordTime > cooldownSeconds * 1000L)) {
            currentMatched.clear()
            hasIncrementedThisCycle = false
            Log.d(TAG, "Cycle auto-reset for a new repetition")
        }

        var matchedAnyThisTurn = false

        // 1. Exact/substring keyword slot check across all ASR N-best hypotheses
        for ((slotName, variants) in keywordSlots) {
            if (slotName in currentMatched) continue
            val textToSearch = sanitizeForSlot(combinedText, slotName)
            var matchedSlot = variants.any { variant -> textToSearch.contains(variant) }

            // 2. Fuzzy phonetic token matching (Levenshtein similarity) for drifted ASR spellings
            if (!matchedSlot) {
                matchedSlot = matchesFuzzyAnchor(textToSearch, slotName)
            }

            if (matchedSlot) {
                currentMatched.add(slotName)
                matchedAnyThisTurn = true
                Log.d(TAG, "Matched keyword slot: $slotName")
            }
        }

        if (matchedAnyThisTurn) {
            lastMatchedWordTime = now
            _matchedSlots.value = currentMatched
        }

        val triggered = evaluateIncrement(currentMatched, now)

        // 3. On-Device Gemini Nano Semantic Verification (Hybrid Mode)
        // If final ASR transcript had phonetic drift and fell just short of minRequiredMatches,
        // ask Gemini Nano locally on-device (via AICore) to verify the chant lines.
        if (isFinal &&
            !triggered &&
            !hasIncrementedThisCycle &&
            _engineMode.value == DetectionEngineMode.ON_DEVICE_HYBRID &&
            nanoVerifier.status.value == NanoModelStatus.Available &&
            currentMatched.size in 1 until minRequiredMatches
        ) {
            val bestTranscript = hypotheses.first()
            val snapshotMatched = currentMatched.toSet()
            mainScope.launch {
                val nanoResult = nanoVerifier.verifyChantTranscript(bestTranscript, snapshotMatched)
                if (nanoResult != null && _isListening.value) {
                    val merged = _matchedSlots.value + nanoResult.matchedSlots
                    if (merged.size > _matchedSlots.value.size) {
                        lastMatchedWordTime = System.currentTimeMillis()
                        _matchedSlots.value = merged
                    }
                    val didIncrement = evaluateIncrement(merged, System.currentTimeMillis())
                    if (didIncrement) {
                        _matchedSlots.value = emptySet()
                        hasIncrementedThisCycle = false
                    }
                }
            }
        }

        if (isFinal) {
            _partialText.value = ""
            if (hasIncrementedThisCycle) {
                _matchedSlots.value = emptySet()
                hasIncrementedThisCycle = false
                Log.d(TAG, "Cycle auto-reset at isFinal after successful increment")
            }
        }
    }

    private fun evaluateIncrement(currentMatched: Set<String>, now: Long): Boolean {
        val matchesCount = currentMatched.size
        val timeSinceLastIncrement = now - lastIncrementTime
        val globalCooldownMs = cooldownSeconds * 1000L

        return if (matchesCount >= minRequiredMatches && !hasIncrementedThisCycle && timeSinceLastIncrement > globalCooldownMs) {
            _sessionCount.value += 1
            hasIncrementedThisCycle = true
            lastIncrementTime = now
            Log.d(TAG, "SUCCESS: Repetition detected! Total count: ${_sessionCount.value}")
            true
        } else {
            if (matchesCount >= minRequiredMatches && !hasIncrementedThisCycle && timeSinceLastIncrement <= globalCooldownMs) {
                Log.d(TAG, "Matches achieved but blocked by cooldown (${timeSinceLastIncrement}ms / ${globalCooldownMs}ms).")
            }
            false
        }
    }

    private fun sanitizeForSlot(cleanText: String, slotName: String): String {
        return when (slotName) {
            "line1" -> cleanText
                .replace("bhagawaathi", "")
                .replace("bhagavati", "")
                .replace("bhagavathi", "")
                .replace("bhagavante", "")
                .replace("භගවාති", "")
                .replace("භගවති", "")
                .replace("භගවතී", "")
            "line7" -> cleanText
                .replace("sambuddho", "")
                .replace("sambudhdhoo", "")
                .replace("samputha", "")
                .replace("sam buddho", "")
                .replace("samma sambuddho", "")
                .replace("සම්බුද්ධෝ", "")
                .replace("සම්බුද්දෝ", "")
                .replace("සම්බුද්ධ", "")
                .replace("සම් බුද්ධෝ", "")
                .replace("සම් බුද්දෝ", "")
                .replace("සම් බුද්ධ", "")
            else -> cleanText
        }
    }

    private fun matchesFuzzyAnchor(textToSearch: String, slotName: String): Boolean {
        val anchors = fuzzyAnchors[slotName] ?: return false
        val tokens = textToSearch.split(Regex("[\\s,.;:!?\"'()]+")).filter { it.length >= 4 }
        if (tokens.isEmpty()) return false

        for (token in tokens) {
            for (anchor in anchors) {
                val maxLen = max(token.length, anchor.length)
                if (abs(token.length - anchor.length) > 2) continue
                val distance = levenshteinDistance(token, anchor)
                val threshold = if (maxLen >= 7) 2 else 1
                if (distance <= threshold) {
                    return true
                }
            }
        }
        return false
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        val dp = IntArray(n + 1) { it }
        for (i in 1..m) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..n) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return dp[n]
    }

    fun destroy() {
        geminiJob?.cancel()
        geminiJob = null
        try {
            audioRecord?.let {
                it.stop()
                it.release()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing audioRecord", e)
        }
        audioRecord = null

        destroySpeechRecognizerOnly()
        nanoVerifier.close()
        mainScope.cancel()
    }

    // Implementation of RecognitionListener
    private inner class ChantRecognitionListener : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            Log.d(TAG, "onReadyForSpeech")
            _rmsLevel.value = 0f
        }

        override fun onBeginningOfSpeech() {
            Log.d(TAG, "onBeginningOfSpeech")
        }

        override fun onRmsChanged(rmsdB: Float) {
            _rmsLevel.value = rmsdB
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            Log.d(TAG, "onEndOfSpeech")
        }

        override fun onError(error: Int) {
            val errorMessage = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                SpeechRecognizer.ERROR_CLIENT -> "Client side error"
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Insufficient permissions"
                SpeechRecognizer.ERROR_NETWORK -> "Network error"
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout"
                SpeechRecognizer.ERROR_NO_MATCH -> "No match"
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Recognizer busy"
                SpeechRecognizer.ERROR_SERVER -> "Server error"
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Speech timeout"
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "Language not supported on-device"
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "Language pack unavailable on-device"
                else -> "Unknown error"
            }
            Log.d(TAG, "SpeechRecognizer Error: $errorMessage ($error)")

            _rmsLevel.value = 0f

            if (_isListening.value && _engineMode.value != DetectionEngineMode.GEMINI_CLOUD) {
                mainScope.launch {
                    delay(650)
                    if (_isListening.value && _engineMode.value != DetectionEngineMode.GEMINI_CLOUD) {
                        // If on-device recognizer fails due to missing language pack, gracefully fall back to system ASR
                        if (usingOnDeviceRecognizer &&
                            (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                                error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)
                        ) {
                            Log.w(TAG, "Falling back from on-device ASR to system ASR for $recognitionLanguage")
                            attachSystemRecognizer()
                        } else if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                            destroySpeechRecognizerOnly()
                            attachSystemRecognizer()
                        }
                        startListeningInternal()
                    }
                }
            }
        }

        override fun onResults(results: Bundle?) {
            _rmsLevel.value = 0f
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            if (!matches.isNullOrEmpty()) {
                _partialText.value = matches[0]
                Log.d(TAG, "onResults top=${matches[0]} (${matches.size} hypotheses)")
                processSpokenHypotheses(matches, isFinal = true)
            }

            if (_isListening.value && _engineMode.value != DetectionEngineMode.GEMINI_CLOUD) {
                mainScope.launch {
                    delay(250)
                    if (_isListening.value && _engineMode.value != DetectionEngineMode.GEMINI_CLOUD) {
                        startListeningInternal()
                    }
                }
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            if (!matches.isNullOrEmpty()) {
                _partialText.value = matches[0]
                Log.d(TAG, "onPartialResults top=${matches[0]}")
                processSpokenHypotheses(matches, isFinal = false)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}
