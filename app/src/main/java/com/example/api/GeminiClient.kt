package com.example.api

import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class CloudChantAnalysis(
    val completed: Boolean,
    val confidence: Double,
    val detectedLyricsSnippet: String,
    val matchedLines: Set<String>,
    val modelUsed: String
)

object GeminiClient {
    private const val TAG = "GeminiClient"

    // Latest Gemini models with automatic failover
    private const val PRIMARY_MODEL = "gemini-4-hydrogen"
    private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"

    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private class TransientApiException(message: String) : Exception(message)

    suspend fun detectChantFromAudio(audioData: ByteArray): CloudChantAnalysis? = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            Log.e(TAG, "Gemini API key is not configured.")
            return@withContext null
        }

        val audioBase64 = Base64.encodeToString(audioData, Base64.NO_WRAP)

        // Primary attempt: gemini-4-hydrogen with LOW thinking level
        try {
            return@withContext withTimeout(PRIMARY_TIMEOUT_MS) {
                executeAudioDetectionRequest(
                    apiKey = apiKey,
                    modelName = PRIMARY_MODEL,
                    thinkingLevel = "LOW",
                    audioBase64 = audioBase64
                )
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "$PRIMARY_MODEL timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $FALLBACK_MODEL")
        } catch (e: CancellationException) {
            throw e
        } catch (e: TransientApiException) {
            Log.w(TAG, "$PRIMARY_MODEL hit transient error (${e.message}); failing over to $FALLBACK_MODEL")
        } catch (e: Exception) {
            Log.e(TAG, "Non-transient failure calling $PRIMARY_MODEL", e)
            return@withContext null
        }

        // Automatic fallback: gemini-3.5-flash-lite with MINIMAL thinking level
        return@withContext try {
            withTimeout(FALLBACK_TIMEOUT_MS) {
                executeAudioDetectionRequest(
                    apiKey = apiKey,
                    modelName = FALLBACK_MODEL,
                    thinkingLevel = "MINIMAL",
                    audioBase64 = audioBase64
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Fallback model $FALLBACK_MODEL also failed", e)
            null
        }
    }

    private fun executeAudioDetectionRequest(
        apiKey: String,
        modelName: String,
        thinkingLevel: String,
        audioBase64: String
    ): CloudChantAnalysis? {
        val requestJson = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put(
                            "parts",
                            JSONArray().apply {
                                put(
                                    JSONObject().put(
                                        "text",
                                        "Analyze the attached audio recording of Buddhist chanting (solo or group). " +
                                            "Target verse: Ithipiso Gatha in Pali/Sinhala across 7 lines: " +
                                            "line1 (Itipi so bhagava), line2 (Araham samma sambuddho), " +
                                            "line3 (Vijjacarana sampanno), line4 (Sugato lokavidu), " +
                                            "line5 (Anuttaro purisadhamma sarathi), line6 (Sattha deva manussanam), " +
                                            "line7 (Buddho bhagavati). " +
                                            "Evaluate if the practitioner(s) chanted a full Ithipiso verse (or at least 5 of 7 lines). " +
                                            "Return JSON with completed (boolean), confidence (0.0-1.0), " +
                                            "detectedLyricsSnippet (brief string), and matchedLines (array of line1..line7)."
                                    )
                                )
                                put(
                                    JSONObject().put(
                                        "inlineData",
                                        JSONObject().apply {
                                            put("mimeType", "audio/wav")
                                            put("data", audioBase64)
                                        }
                                    )
                                )
                            }
                        )
                    }
                )
            )

            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseMimeType", "application/json")
                    put("maxOutputTokens", 2048)
                    put(
                        "thinkingConfig",
                        JSONObject().put("thinkingLevel", thinkingLevel)
                    )
                    put(
                        "responseSchema",
                        JSONObject().apply {
                            put("type", "OBJECT")
                            put(
                                "properties",
                                JSONObject().apply {
                                    put("completed", JSONObject().put("type", "BOOLEAN"))
                                    put("confidence", JSONObject().put("type", "NUMBER"))
                                    put("detectedLyricsSnippet", JSONObject().put("type", "STRING"))
                                    put(
                                        "matchedLines",
                                        JSONObject().apply {
                                            put("type", "ARRAY")
                                            put("items", JSONObject().put("type", "STRING"))
                                        }
                                    )
                                }
                            )
                            put(
                                "required",
                                JSONArray().apply {
                                    put("completed")
                                    put("confidence")
                                    put("detectedLyricsSnippet")
                                    put("matchedLines")
                                }
                            )
                        }
                    )
                }
            )
        }

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent?key=$apiKey"
        val requestBody = requestJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url(url)
            .post(requestBody)
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val code = response.code
                val errBody = response.body?.string().orEmpty()
                Log.e(TAG, "Audio detection on $modelName failed ($code): $errBody")
                if (code == 429 || code == 503 || code == 504) {
                    throw TransientApiException("HTTP $code from $modelName")
                }
                return null
            }

            val responseBodyStr = response.body?.string().orEmpty()
            val responseJson = JSONObject(responseBodyStr)
            val candidates = responseJson.optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null

            val parts = candidates.getJSONObject(0)
                .optJSONObject("content")
                ?.optJSONArray("parts") ?: return null
            if (parts.length() == 0) return null

            // Find the non-thought text part
            var textStr = "{}"
            for (i in 0 until parts.length()) {
                val part = parts.getJSONObject(i)
                if (!part.optBoolean("thought", false) && part.has("text")) {
                    textStr = part.optString("text", "{}")
                    break
                }
            }

            val parsed = JSONObject(textStr)
            val matchedSet = mutableSetOf<String>()
            val matchedArr = parsed.optJSONArray("matchedLines")
            if (matchedArr != null) {
                for (i in 0 until matchedArr.length()) {
                    val slot = matchedArr.optString(i)
                    if (slot.startsWith("line")) {
                        matchedSet.add(slot)
                    }
                }
            }

            return CloudChantAnalysis(
                completed = parsed.optBoolean("completed", false),
                confidence = parsed.optDouble("confidence", 0.0),
                detectedLyricsSnippet = parsed.optString("detectedLyricsSnippet", ""),
                matchedLines = matchedSet,
                modelUsed = modelName
            )
        }
    }
}
