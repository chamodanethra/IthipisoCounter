package com.example.audio

import android.util.Log
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

sealed interface NanoModelStatus {
    data object Checking : NanoModelStatus
    data object Available : NanoModelStatus
    data object Downloadable : NanoModelStatus
    data class Downloading(val bytesDownloaded: Long = 0L) : NanoModelStatus
    data class Unavailable(val reason: String) : NanoModelStatus
}

data class NanoVerificationResult(
    val matchedSlots: Set<String>,
    val isCompleteChant: Boolean
)

/**
 * On-device Gemini Nano verifier backed by ML Kit GenAI Prompt API (Android AICore).
 * Runs 100% locally on supported devices (e.g., Pixel 9 / AICore devices) with zero network latency
 * to recover phonetically drifted Pali/Sinhala ASR transcripts of the Ithipiso Gatha.
 */
class OnDeviceGeminiNanoVerifier {

    companion object {
        private const val TAG = "OnDeviceGeminiNano"
        private const val INFERENCE_TIMEOUT_MS = 4_500L
        private val VALID_SLOTS = setOf("line1", "line2", "line3", "line4", "line5", "line6", "line7")
    }

    private var generativeModel: GenerativeModel? = null
    private val inferenceMutex = Mutex()
    private var isWarmedUp = false

    private val _status = MutableStateFlow<NanoModelStatus>(NanoModelStatus.Checking)
    val status: StateFlow<NanoModelStatus> = _status.asStateFlow()

    private fun getOrCreateModel(): GenerativeModel? {
        if (generativeModel != null) return generativeModel
        return try {
            Generation.getClient().also { generativeModel = it }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to initialize ML Kit GenAI Prompt client", e)
            _status.value = NanoModelStatus.Unavailable("AICore not present on this device")
            null
        }
    }

    suspend fun checkAvailability(): NanoModelStatus = withContext(Dispatchers.IO) {
        val model = getOrCreateModel() ?: return@withContext _status.value
        try {
            when (model.checkStatus()) {
                FeatureStatus.AVAILABLE -> {
                    _status.value = NanoModelStatus.Available
                    warmupIfNeeded(model)
                }
                FeatureStatus.DOWNLOADABLE -> {
                    _status.value = NanoModelStatus.Downloadable
                }
                FeatureStatus.DOWNLOADING -> {
                    _status.value = NanoModelStatus.Downloading()
                }
                FeatureStatus.UNAVAILABLE -> {
                    _status.value = NanoModelStatus.Unavailable("Gemini Nano unsupported on this device")
                }
                else -> {
                    _status.value = NanoModelStatus.Unavailable("Gemini Nano status unknown")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Gemini Nano availability check failed", e)
            _status.value = NanoModelStatus.Unavailable(e.localizedMessage ?: "AICore unavailable")
        }
        return@withContext _status.value
    }

    suspend fun downloadModel() = withContext(Dispatchers.IO) {
        val model = getOrCreateModel() ?: return@withContext
        try {
            model.download().collect { downloadStatus ->
                when (downloadStatus) {
                    is DownloadStatus.DownloadStarted -> {
                        _status.value = NanoModelStatus.Downloading(0L)
                        Log.d(TAG, "Started downloading Gemini Nano via AICore")
                    }
                    is DownloadStatus.DownloadProgress -> {
                        _status.value = NanoModelStatus.Downloading(downloadStatus.totalBytesDownloaded)
                    }
                    DownloadStatus.DownloadCompleted -> {
                        _status.value = NanoModelStatus.Available
                        Log.d(TAG, "Gemini Nano download completed")
                        warmupIfNeeded(model)
                    }
                    is DownloadStatus.DownloadFailed -> {
                        Log.e(TAG, "Gemini Nano download failed: ${downloadStatus.e.message}")
                        _status.value = NanoModelStatus.Unavailable(
                            downloadStatus.e.message ?: "Download failed"
                        )
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error while downloading Gemini Nano", e)
            _status.value = NanoModelStatus.Unavailable(e.localizedMessage ?: "Download error")
        }
    }

    private suspend fun warmupIfNeeded(model: GenerativeModel) {
        if (isWarmedUp) return
        try {
            model.warmup()
            isWarmedUp = true
            Log.d(TAG, "Gemini Nano warmed up on-device")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Gemini Nano warmup skipped: ${e.message}")
        }
    }

    suspend fun verifyChantTranscript(
        transcript: String,
        alreadyMatchedSlots: Set<String>
    ): NanoVerificationResult? = withContext(Dispatchers.IO) {
        if (_status.value != NanoModelStatus.Available) return@withContext null
        val cleaned = transcript.trim()
        if (cleaned.length < 6) return@withContext null
        val model = generativeModel ?: return@withContext null

        // Avoid queuing overlapping on-device LLM inferences while user is actively chanting
        if (!inferenceMutex.tryLock()) return@withContext null
        try {
            val prompt = buildString {
                append("Task: Match noisy ASR speech transcript to lines of the Buddhist Ithipiso chant (Sinhala or Pali).\n")
                append("Lines:\n")
                append("line1: Itipi so bhagava / ඉතිපි සෝ භගවා\n")
                append("line2: Araham samma sambuddho / අරහං සම්මා සම්බුද්ධෝ\n")
                append("line3: Vijjacarana sampanno / විජ්ජාචරණ සම්පන්නෝ\n")
                append("line4: Sugato lokavidu / සුගතෝ ලෝකවිදූ\n")
                append("line5: Anuttaro purisadhamma sarathi / අනුත්තරෝ පුරිසධම්ම සාරථි\n")
                append("line6: Sattha deva manussanam / සත්ථා දේව මනුස්සානං\n")
                append("line7: Buddho bhagavati / බුද්ධෝ භගවාති\n")
                append("Reply ONLY with matching line ids separated by commas (e.g. line1,line2) or NONE if unrelated speech.\n")
                append("Transcript: \"")
                append(cleaned.take(280))
                append("\"\nMatches:")
            }

            val response = withTimeoutOrNull(INFERENCE_TIMEOUT_MS) {
                model.generateContent(
                    generateContentRequest(TextPart(prompt)) {
                        temperature = 0.1f
                        topK = 8
                        maxOutputTokens = 48
                    }
                )
            } ?: return@withContext null

            val rawOutput = response.candidates.firstOrNull()?.text?.lowercase().orEmpty()
            Log.d(TAG, "Gemini Nano verification output: $rawOutput")

            if (rawOutput.contains("none") && !rawOutput.contains("line")) {
                return@withContext NanoVerificationResult(alreadyMatchedSlots, false)
            }

            val discovered = VALID_SLOTS.filter { slot -> rawOutput.contains(slot) }.toSet()
            val combined = alreadyMatchedSlots + discovered
            NanoVerificationResult(
                matchedSlots = combined,
                isCompleteChant = combined.size >= 5
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "On-device Gemini Nano inference failed", e)
            null
        } finally {
            inferenceMutex.unlock()
        }
    }

    fun close() {
        try {
            generativeModel?.close()
            generativeModel = null
            isWarmedUp = false
        } catch (e: Exception) {
            Log.e(TAG, "Error closing Gemini Nano client", e)
        }
    }
}
