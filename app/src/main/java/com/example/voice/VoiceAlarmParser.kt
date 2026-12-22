package com.example.voice

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ParseSource { GEMINI, OFFLINE_REGEX }

data class ParsedVoiceAlarm(
    val hour: Int,
    val minute: Int,
    val label: String,
    val language: String, // "hi" or "en"
    val source: ParseSource,
    val badgeText: String = if (source == ParseSource.GEMINI) "Gemini" else "Offline"
)

data class VoiceParseOutcome(
    val alarm: ParsedVoiceAlarm?,
    val statusBadge: String
)

private data class ModelRef(
    val apiVersion: String, // "v1beta" or "v1"
    val modelId: String     // e.g. "gemini-2.5-flash" (no "models/" prefix)
) {
    val cacheKey: String get() = "$apiVersion|models/$modelId"
    val uniqueKey: String get() = "$apiVersion/$modelId".lowercase(Locale.ROOT)
}

private sealed class GeminiResult {
    data class Success(val alarm: ParsedVoiceAlarm) : GeminiResult()
    data class Failure(
        val code: Int?,
        val shortReason: String,
        val isModelError: Boolean = false,
        val isAuthError: Boolean = false
    ) : GeminiResult()
}

private data class DiscoveryResult(
    val candidates: List<ModelRef>,
    val errorReason: String? = null,
    val isAuthError: Boolean = false
)

object VoiceAlarmParser {

    private val apiHost: String = "generativelanguage" + "." + "googleapis.com"
    private const val MAX_FALLBACK_ATTEMPTS = 6

    private val defaultSeedModels = listOf(
        ModelRef("v1beta", "gemini-flash-latest"),
        ModelRef("v1beta", "gemini-2.5-flash"),
        ModelRef("v1", "gemini-2.5-flash"),
        ModelRef("v1beta", "gemini-2.0-flash")
    )

    suspend fun parse(context: Context, transcript: String): VoiceParseOutcome {
        val cleaned = transcript.trim()
        if (cleaned.isEmpty()) return VoiceParseOutcome(null, "Empty")

        val apiKey = VoiceApiKeyStore.getApiKey(context).trim()
        var failureReason: String? = null

        if (apiKey.isNotBlank()) {
            if (!isNetworkAvailable(context)) {
                failureReason = "No Net"
            } else {
                val tried = mutableSetOf<String>()
                val cachedRef = parseCachedRef(VoiceApiKeyStore.getCachedModelPath(context))
                val firstRef = cachedRef ?: defaultSeedModels.first()

                tried.add(firstRef.uniqueKey)
                val firstAttempt = callGeminiModel(apiKey, cleaned, firstRef)
                when (firstAttempt) {
                    is GeminiResult.Success -> {
                        VoiceApiKeyStore.saveCachedModelPath(context, firstRef.cacheKey)
                        return VoiceParseOutcome(firstAttempt.alarm, "Gemini")
                    }
                    is GeminiResult.Failure -> {
                        failureReason = firstAttempt.shortReason
                        if (firstAttempt.isAuthError) {
                            VoiceApiKeyStore.clearCachedModelPath(context)
                        } else if (firstAttempt.isModelError || firstAttempt.code == 404) {
                            VoiceApiKeyStore.clearCachedModelPath(context)
                            val discovery = discoverActiveModels(apiKey)
                            if (discovery.isAuthError && discovery.errorReason != null) {
                                failureReason = discovery.errorReason
                            } else {
                                val retryQueue = LinkedHashMap<String, ModelRef>()
                                discovery.candidates.forEach { retryQueue.putIfAbsent(it.uniqueKey, it) }
                                defaultSeedModels.forEach { retryQueue.putIfAbsent(it.uniqueKey, it) }

                                var attempts = 0
                                for (candidate in retryQueue.values) {
                                    if (attempts >= MAX_FALLBACK_ATTEMPTS) break
                                    if (!tried.add(candidate.uniqueKey)) continue
                                    attempts++

                                    when (val retry = callGeminiModel(apiKey, cleaned, candidate)) {
                                        is GeminiResult.Success -> {
                                            VoiceApiKeyStore.saveCachedModelPath(context, candidate.cacheKey)
                                            return VoiceParseOutcome(retry.alarm, "Gemini")
                                        }
                                        is GeminiResult.Failure -> {
                                            failureReason = retry.shortReason
                                            if (retry.isAuthError) break
                                        }
                                    }
                                }

                                if (discovery.candidates.isEmpty() && discovery.errorReason != null) {
                                    failureReason = discovery.errorReason
                                }
                            }
                        }
                    }
                }
            }
        }

        val badge = if (failureReason != null) "Offline ($failureReason)" else "Offline"
        val offline = parseOffline(cleaned)?.copy(badgeText = badge)
        return VoiceParseOutcome(offline, badge)
    }

    private fun parseCachedRef(raw: String): ModelRef? {
        val clean = raw.trim()
        if (clean.isEmpty()) return null
        return if (clean.contains("|")) {
            val parts = clean.split("|", limit = 2)
            val version = parts[0].trim().takeIf { it == "v1" || it == "v1beta" } ?: "v1beta"
            val id = normalizeModelId(parts[1])
            if (id.isEmpty()) null else ModelRef(version, id)
        } else {
            val id = normalizeModelId(clean)
            if (id.isEmpty()) null else ModelRef("v1beta", id)
        }
    }

    private fun normalizeModelId(raw: String): String = raw.trim()
        .removePrefix("/")
        .removePrefix("v1beta/")
        .removePrefix("v1/")
        .removePrefix("models/")
        .substringBefore(":")

    fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        return hasInternet && isValidated
    }

    private fun buildGenerateContentUrl(ref: ModelRef, apiKey: String): String {
        val cleanId = normalizeModelId(ref.modelId)
        return Uri.Builder()
            .scheme("https")
            .authority(apiHost)
            .appendPath(ref.apiVersion)
            .appendPath("models")
            .appendEncodedPath("$cleanId:generateContent")
            .appendQueryParameter("key", apiKey.trim())
            .build()
            .toString()
    }

    private fun buildListModelsUrl(apiVersion: String, apiKey: String): String {
        return Uri.Builder()
            .scheme("https")
            .authority(apiHost)
            .appendPath(apiVersion)
            .appendPath("models")
            .appendQueryParameter("pageSize", "100")
            .appendQueryParameter("key", apiKey.trim())
            .build()
            .toString()
    }

    /**
     * Queries both /v1beta/models and /v1/models and ranks active text "flash"
     * models supporting "generateContent" from newest to oldest.
     */
    private suspend fun discoverActiveModels(apiKey: String): DiscoveryResult =
        withContext(Dispatchers.IO) {
            val collected = LinkedHashMap<String, ModelRef>()
            var lastError: String? = null
            var authError = false

            for (version in listOf("v1beta", "v1")) {
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL(buildListModelsUrl(version, apiKey)).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 5000
                        readTimeout = 6000
                    }
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        val errBody = readStreamSafely(conn.errorStream)
                        val info = classifyHttpError(code, errBody)
                        lastError = info.shortReason
                        if (info.isAuthError) {
                            authError = true
                            break
                        }
                        continue
                    }

                    val body = readStreamSafely(conn.inputStream)
                    val models = JSONObject(body).optJSONArray("models") ?: continue
                    for (i in 0 until models.length()) {
                        val obj = models.optJSONObject(i) ?: continue
                        val name = obj.optString("name", "").trim()
                        if (name.isEmpty()) continue
                        val id = normalizeModelId(name)
                        if (id.isEmpty() || isExcludedModel(id)) continue

                        val methods = obj.optJSONArray("supportedGenerationMethods") ?: continue
                        var supportsGenerate = false
                        for (j in 0 until methods.length()) {
                            if (methods.optString(j) == "generateContent") {
                                supportsGenerate = true
                                break
                            }
                        }
                        if (!supportsGenerate) continue

                        val ref = ModelRef(version, id)
                        collected.putIfAbsent(ref.uniqueKey, ref)
                    }
                } catch (_: SocketTimeoutException) {
                    lastError = "Timeout"
                } catch (_: UnknownHostException) {
                    lastError = "No DNS"
                } catch (e: Exception) {
                    lastError = e.javaClass.simpleName.take(12).ifBlank { "List Err" }
                } finally {
                    conn?.disconnect()
                }
            }

            val ranked = collected.values
                .sortedWith(
                    compareByDescending<ModelRef> { modelScore(it) }
                )

            DiscoveryResult(
                candidates = ranked,
                errorReason = if (ranked.isEmpty()) lastError else null,
                isAuthError = authError
            )
        }

    private fun isExcludedModel(modelId: String): Boolean {
        val l = modelId.lowercase(Locale.ROOT)
        val blockedTokens = listOf(
            "tts", "image", "audio", "live", "embedding", "embed",
            "aqa", "imagen", "veo", "learnlm", "robotics",
            "computer-use", "deep-research", "nano-banana", "gemma"
        )
        return blockedTokens.any { l.contains(it) }
    }

    /**
     * Higher score = tried first. Strongly prefers newest active Flash models
     * (and dynamic "-latest" aliases) over older deprecated generations.
     */
    private fun modelScore(ref: ModelRef): Long {
        val l = ref.modelId.lowercase(Locale.ROOT)
        val isFlash = if (l.contains("flash")) 1L else 0L
        val isFlashLatest = if (l == "gemini-flash-latest" || l == "gemini-flash-lite-latest") 1L else 0L
        val isPlainFlash = if (l.contains("flash") && !l.contains("lite") && !l.contains("exp")) 1L else 0L
        val isStable = if (!l.contains("exp") && !l.contains("preview") && !l.contains("thinking")) 1L else 0L
        val isV1Beta = if (ref.apiVersion == "v1beta") 1L else 0L

        val versionMatch = Regex("""gemini-(\d+)(?:\.(\d+))?""").find(l)
        val major = versionMatch?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
        val minor = versionMatch?.groupValues?.getOrNull(2)?.toLongOrNull() ?: 0L
        val versionNum = (major * 100L) + minor // e.g., 3.5 -> 305, 2.5 -> 205, 2.0 -> 200

        // Also treat generic non-versioned "-latest" alias as modern (score ~390)
        val effectiveVersion = if (isFlashLatest == 1L && versionNum == 0L) 390L else versionNum

        return (isFlash * 10_000_000L) +
            (effectiveVersion * 10_000L) +
            (isPlainFlash * 1_000L) +
            (isStable * 100L) +
            (isFlashLatest * 50L) +
            isV1Beta
    }

    private suspend fun callGeminiModel(
        apiKey: String,
        transcript: String,
        ref: ModelRef
    ): GeminiResult = withContext(Dispatchers.IO) {
        val now = Date()
        val fullDate = SimpleDateFormat("EEEE, yyyy-MM-dd", Locale.US).format(now)
        val currentTime24 = SimpleDateFormat("HH:mm", Locale.US).format(now)
        val currentTime12 = SimpleDateFormat("h:mm a", Locale.US).format(now)
        val isHindiScript = containsDevanagari(transcript)

        val promptText = """
            You are an expert alarm clock command parser for an Android app called CM Alarm.
            Current device context:
            - Date/Day: $fullDate
            - Time (24h): $currentTime24
            - Time (12h): $currentTime12

            Task: Parse the user's spoken command in Hindi, English, or Hinglish into a strict JSON object with ONLY these keys:
            - "hour": integer 0..23
            - "minute": integer 0..59
            - "label": short descriptive alarm label in the same language (e.g., "ट्रेन", "दवाई", "Gym", "Meeting", "Morning Alarm")
            - "lang": "hi" if the user spoke Hindi (Devanagari) or mainly Hindi/Hinglish, else "en"

            Rules:
            - Solve complex relative math accurately! Examples:
              * "सुबह 7:15 की ट्रेन से आधे घंटे पहले जगा देना" -> {"hour":6,"minute":45,"label":"ट्रेन","lang":"hi"}
              * "10 baje se 20 minute pehle meeting" -> {"hour":9,"minute":40,"label":"Meeting","lang":"hi"}
              * "20 मिनट बाद जगा देना" -> add 20 minutes to $currentTime24
              * "in 1 hour 15 minutes" -> add 75 minutes to $currentTime24
              * "सुबह 6 बजे" -> {"hour":6,"minute":0,"label":"सुबह का अलार्म","lang":"hi"}
              * "रात 11:30 पर" -> {"hour":23,"minute":30,"label":"रात का अलार्म","lang":"hi"}
            - Return ONLY valid raw JSON matching {"hour":0,"minute":0,"label":"","lang":"hi"}. No markdown.

            User command: "$transcript"
        """.trimIndent()

        val payload = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", promptText)))
            }))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.0)
                if (ref.apiVersion == "v1beta") {
                    put("responseMimeType", "application/json")
                }
            })
        }

        val endpointUrl = buildGenerateContentUrl(ref, apiKey)

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 6000
                readTimeout = 8000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
            }

            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = readStreamSafely(conn.errorStream)
                return@withContext classifyHttpError(code, errBody)
            }

            val responseText = readStreamSafely(conn.inputStream)
            val root = JSONObject(responseText)
            val text = root
                .optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                ?.trim()
                ?: return@withContext GeminiResult.Failure(null, "Empty Resp")

            val jsonClean = extractJsonObject(text)
                ?: return@withContext GeminiResult.Failure(null, "Bad JSON")
            val parsed = JSONObject(jsonClean)
            if (!parsed.has("hour") || !parsed.has("minute")) {
                return@withContext GeminiResult.Failure(null, "Bad JSON")
            }
            val hour = parsed.getInt("hour").coerceIn(0, 23)
            val minute = parsed.getInt("minute").coerceIn(0, 59)
            val lang = parsed.optString("lang", if (isHindiScript) "hi" else "en").let {
                if (it == "hi" || isHindiScript) "hi" else "en"
            }
            val label = parsed.optString("label", "").trim().ifBlank {
                if (lang == "hi") "अलार्म" else "CM Alarm"
            }
            GeminiResult.Success(
                ParsedVoiceAlarm(
                    hour = hour,
                    minute = minute,
                    label = label,
                    language = lang,
                    source = ParseSource.GEMINI,
                    badgeText = "Gemini"
                )
            )
        } catch (_: SocketTimeoutException) {
            GeminiResult.Failure(null, "Timeout")
        } catch (_: UnknownHostException) {
            GeminiResult.Failure(null, "No DNS")
        } catch (e: Exception) {
            GeminiResult.Failure(null, e.javaClass.simpleName.take(12).ifBlank { "API Err" })
        } finally {
            conn?.disconnect()
        }
    }

    private fun classifyHttpError(code: Int, errorBody: String): GeminiResult.Failure {
        val (status, message) = runCatching {
            val errObj = JSONObject(errorBody).optJSONObject("error")
            (errObj?.optString("status").orEmpty()) to (errObj?.optString("message").orEmpty())
        }.getOrDefault("" to "")
        val msgLower = message.lowercase(Locale.ROOT)
        val statusLower = status.lowercase(Locale.ROOT)

        val isInvalidKey = msgLower.contains("api key not valid") ||
            msgLower.contains("api_key_invalid") ||
            msgLower.contains("invalid api key")
        val isModelError = code == 404 ||
            msgLower.contains("not found") ||
            msgLower.contains("deprecated") ||
            msgLower.contains("no longer available") ||
            msgLower.contains("not supported for generatecontent") ||
            statusLower == "not_found"
        val isAuthError = isInvalidKey || code == 401 || (code == 403 && !msgLower.contains("quota"))
        val isQuota = code == 429 || statusLower.contains("resource_exhausted")

        val shortReason = when {
            isInvalidKey -> "Bad Key"
            isQuota -> "Quota 429"
            code == 403 -> "API 403"
            code == 401 -> "API 401"
            code == 404 -> "API 404"
            code == 503 -> "API 503"
            else -> "API $code"
        }

        return GeminiResult.Failure(
            code = code,
            shortReason = shortReason,
            isModelError = isModelError || code == 503,
            isAuthError = isAuthError
        )
    }

    private fun readStreamSafely(stream: java.io.InputStream?): String {
        if (stream == null) return ""
        return runCatching {
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
        }.getOrDefault("")
    }

    private fun extractJsonObject(raw: String): String? {
        val stripped = raw
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = stripped.indexOf('{')
        val end = stripped.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return stripped.substring(start, end + 1)
    }

    /**
     * Offline regex fallback supporting English + Hindi/Hinglish absolute times,
     * word-boundary-safe Hindi number words ("दोपहर" stays intact!), "पौने" / "साढ़े" / "सवा",
     * "before/after" offset math (with or without colon), and relative durations.
     */
    fun parseOffline(raw: String, nowMillis: Long = System.currentTimeMillis()): ParsedVoiceAlarm? {
        val text = normalizeHindiNumbers(convertDevanagariDigits(raw.trim()))
        val lower = text.lowercase(Locale.ROOT)
        val lang = if (containsDevanagari(raw)) "hi" else "en"
        val defaultLabel = if (lang == "hi") "अलार्म" else "CM Alarm"

        val isMorningHint = lower.contains("am") || lower.contains("a.m") ||
            lower.contains("morning") || lower.contains("subah") || lower.contains("savere") ||
            text.contains("सुबह") || text.contains("सवेरे") || text.contains("प्रातः")
        val isNightHint = lower.contains("night") || lower.contains("raat") || lower.contains("midnight") ||
            text.contains("रात") || text.contains("आधी रात")
        val isEveningHint = lower.contains("pm") || lower.contains("p.m") ||
            lower.contains("evening") || lower.contains("afternoon") ||
            lower.contains("shaam") || lower.contains("sham") || lower.contains("dopahar") ||
            isNightHint ||
            text.contains("शाम") || text.contains("दोपहर")

        // 0. Offline "X before Y" (handles both "7:15 से 30 मिनट पहले" AND "7 बजे से 30 मिनट पहले")
        val hasBefore = text.contains("पहले") || lower.contains("pehle") || lower.contains("before")
        if (hasBefore) {
            val anchorColon = Regex("""(\d{1,2})[:.](\d{2})""").find(lower)
            val anchorBaje = if (anchorColon == null) {
                Regex("""(\d{1,2})\s*(?:बजे|baje|am|pm|a\.m\.?|p\.m\.?)""", RegexOption.IGNORE_CASE).find(lower)
            } else null

            val basePair = when {
                anchorColon != null -> (anchorColon.groupValues[1].toIntOrNull() ?: 0) to (anchorColon.groupValues[2].toIntOrNull() ?: 0)
                anchorBaje != null -> (anchorBaje.groupValues[1].toIntOrNull() ?: 0) to 0
                else -> null
            }

            if (basePair != null) {
                var baseHour = applyMeridiem(basePair.first, "", isMorningHint, isEveningHint, isNightHint)
                val baseMin = basePair.second
                val subtractMins = when {
                    text.contains("आधे घंटे") || text.contains("आधा घंटा") ||
                        lower.contains("half an hour") || lower.contains("half hour") ||
                        lower.contains("aadhe ghante") -> 30
                    text.contains("डेढ़ घंट") || lower.contains("dedh ghant") -> 90
                    else -> Regex("""(\d+)\s*(?:minutes?|mins?|मिनट)\s*(?:पहले|pehle|before)""", RegexOption.IGNORE_CASE)
                        .find(lower)?.groupValues?.get(1)?.toIntOrNull()
                        ?: Regex("""(\d+)\s*(?:hours?|hrs?|ghant[ae]|घंटे|घंटा)\s*(?:पहले|pehle|before)""", RegexOption.IGNORE_CASE)
                            .find(lower)?.groupValues?.get(1)?.toIntOrNull()?.times(60)
                        ?: 0
                }
                if (baseHour in 0..23 && baseMin in 0..59 && subtractMins > 0) {
                    val cal = Calendar.getInstance().apply {
                        set(Calendar.HOUR_OF_DAY, baseHour)
                        set(Calendar.MINUTE, baseMin)
                        add(Calendar.MINUTE, -subtractMins)
                    }
                    val inferredLabel = if (text.contains("ट्रेन") || lower.contains("train")) {
                        if (lang == "hi") "ट्रेन" else "Train"
                    } else defaultLabel
                    return ParsedVoiceAlarm(
                        hour = cal.get(Calendar.HOUR_OF_DAY),
                        minute = cal.get(Calendar.MINUTE),
                        label = inferredLabel,
                        language = lang,
                        source = ParseSource.OFFLINE_REGEX
                    )
                }
            }
        }

        // 1. Half-hour / 1.5-hour relative (EN + HI + Hinglish)
        if (text.contains("डेढ़ घंट") || lower.contains("dedh ghant")) {
            return addRelative(nowMillis, 1, 30, defaultLabel, lang)
        }
        if (lower.contains("half an hour") || lower.contains("half hour") ||
            lower.contains("aadha ghanta") || lower.contains("aadhe ghante") ||
            text.contains("आधा घंटा") || text.contains("आधे घंटे")
        ) {
            return addRelative(nowMillis, 0, 30, defaultLabel, lang)
        }

        // 2. Relative hours + optional minutes (EN + HI + Hinglish)
        val relHourMinRegex = Regex(
            """(\d+)\s*(?:hours?|hrs?|ghant[ae]|घंटे|घंटा|घण्टे)(?:\s*(?:and|aur|और)?\s*(\d+)\s*(?:minutes?|mins?|min|मिनट))?""",
            RegexOption.IGNORE_CASE
        )
        val relIndicator = lower.contains("in ") || lower.contains("after ") ||
            lower.contains("baad") || text.contains("बाद") || lower.contains("later") ||
            text.contains("जगा दो") || text.contains("जगा देना")
        if (relIndicator) {
            relHourMinRegex.find(lower)?.let { match ->
                val h = match.groupValues[1].toIntOrNull() ?: 0
                val m = match.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
                if (h > 0 || m > 0) return addRelative(nowMillis, h, m, defaultLabel, lang)
            }
            val relMinRegex = Regex("""(\d+)\s*(?:minutes?|mins?|min|m|मिनट)""", RegexOption.IGNORE_CASE)
            relMinRegex.find(lower)?.let { match ->
                val m = match.groupValues[1].toIntOrNull() ?: 0
                if (m > 0) return addRelative(nowMillis, 0, m, defaultLabel, lang)
            }
        }

        Regex("""(\d+)\s*(?:minutes?|mins?|मिनट)\s*(?:baad|later|बाद)""", RegexOption.IGNORE_CASE)
            .find(lower)?.let { match ->
                val m = match.groupValues[1].toIntOrNull() ?: 0
                if (m > 0) return addRelative(nowMillis, 0, m, defaultLabel, lang)
            }
        Regex("""(\d+)\s*(?:hours?|hrs?|ghant[ae]|घंटे|घंटा)\s*(?:baad|later|बाद)""", RegexOption.IGNORE_CASE)
            .find(lower)?.let { match ->
                val h = match.groupValues[1].toIntOrNull() ?: 0
                if (h > 0) return addRelative(nowMillis, h, 0, defaultLabel, lang)
            }

        // 3. Absolute HH:MM or HH.MM (with optional AM/PM)
        val timeWithMinutes = Regex("""\b(\d{1,2})[:.](\d{2})\s*(am|pm|a\.m\.?|p\.m\.?)?\b""", RegexOption.IGNORE_CASE)
        timeWithMinutes.find(lower)?.let { match ->
            var hour = match.groupValues[1].toIntOrNull() ?: return@let
            val minute = match.groupValues[2].toIntOrNull() ?: return@let
            if (minute !in 0..59 || hour !in 0..23) return@let
            val period = match.groupValues[3].lowercase(Locale.ROOT)
            hour = applyMeridiem(hour, period, isMorningHint, isEveningHint, isNightHint)
            return ParsedVoiceAlarm(hour, minute, defaultLabel, lang, ParseSource.OFFLINE_REGEX)
        }

        // 4. Hindi "बजकर N मिनट" (e.g. "सुबह 6 बजकर 45 मिनट")
        Regex("""(\d{1,2})\s*बजकर\s*(\d{1,2})\s*(?:मिनट)?""").find(text)?.let { match ->
            var hour = match.groupValues[1].toIntOrNull() ?: return@let
            val minute = match.groupValues[2].toIntOrNull() ?: return@let
            if (hour in 0..23 && minute in 0..59) {
                hour = applyMeridiem(hour, "", isMorningHint, isEveningHint, isNightHint)
                return ParsedVoiceAlarm(hour, minute, defaultLabel, lang, ParseSource.OFFLINE_REGEX)
            }
        }

        // 5. "पौने / paune" (e.g., "पौने 7 बजे" -> 6:45, "रात पौने 12" -> 23:45)
        Regex("""(?:पौने|paune)\s*(\d{1,2})""", RegexOption.IGNORE_CASE).find(text)?.let { match ->
            val rawHour = match.groupValues[1].toIntOrNull() ?: return@let
            if (rawHour in 1..23) {
                var hour = applyMeridiem(rawHour, "", isMorningHint, isEveningHint, isNightHint)
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, 0)
                    add(Calendar.MINUTE, -15)
                }
                return ParsedVoiceAlarm(
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE),
                    defaultLabel,
                    lang,
                    ParseSource.OFFLINE_REGEX
                )
            }
        }

        // 6. Simple hour + AM/PM/o'clock/baje/बजे (no broken \b after Devanagari!)
        val simpleHourEn = Regex("""\b(\d{1,2})\s*(am|pm|a\.m\.?|p\.m\.?|o'clock|baje)\b""", RegexOption.IGNORE_CASE)
        simpleHourEn.find(lower)?.let { match ->
            var hour = match.groupValues[1].toIntOrNull() ?: return@let
            if (hour !in 0..23) return@let
            val suffix = match.groupValues[2].lowercase(Locale.ROOT)
            hour = applyMeridiem(hour, suffix, isMorningHint, isEveningHint, isNightHint)
            val minute = when {
                text.contains("साढ़े") || lower.contains("sadhe") || lower.contains("saadhe") -> 30
                text.contains("सवा") || lower.contains("sawa") -> 15
                else -> 0
            }
            return ParsedVoiceAlarm(hour, minute, defaultLabel, lang, ParseSource.OFFLINE_REGEX)
        }

        Regex("""(\d{1,2})(?:\s+(\d{1,2}))?\s*बजे""").find(text)?.let { match ->
            var hour = match.groupValues[1].toIntOrNull() ?: return@let
            val minute = match.groupValues.getOrNull(2)?.toIntOrNull()?.takeIf { it in 0..59 }
                ?: when {
                    text.contains("साढ़े") -> 30
                    text.contains("सवा") -> 15
                    else -> 0
                }
            if (hour in 0..23) {
                hour = applyMeridiem(hour, "", isMorningHint, isEveningHint, isNightHint)
                return ParsedVoiceAlarm(hour, minute, defaultLabel, lang, ParseSource.OFFLINE_REGEX)
            }
        }

        return null
    }

    private fun applyMeridiem(
        hourInput: Int,
        suffix: String,
        morning: Boolean,
        evening: Boolean,
        night: Boolean
    ): Int {
        val h = hourInput
        return when {
            suffix.startsWith("p") -> if (h in 1..11) h + 12 else h
            suffix.startsWith("a") -> if (h == 12) 0 else h
            night && h == 12 -> 0
            evening -> if (h in 1..11) h + 12 else h
            morning -> if (h == 12) 0 else h
            else -> h
        }.coerceIn(0, 23)
    }

    private fun addRelative(
        nowMillis: Long,
        addHours: Int,
        addMinutes: Int,
        label: String,
        lang: String
    ): ParsedVoiceAlarm {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.HOUR_OF_DAY, addHours)
            add(Calendar.MINUTE, addMinutes)
        }
        return ParsedVoiceAlarm(
            hour = cal.get(Calendar.HOUR_OF_DAY),
            minute = cal.get(Calendar.MINUTE),
            label = label,
            language = lang,
            source = ParseSource.OFFLINE_REGEX
        )
    }

    fun containsDevanagari(input: String): Boolean = input.any { it in '\u0900'..'\u097F' }

    private fun convertDevanagariDigits(input: String): String = buildString(input.length) {
        for (ch in input) {
            if (ch in '०'..'९') append(('0' + (ch - '०'))) else append(ch)
        }
    }

    /**
     * Replaces standalone Hindi number words ONLY so compound words like "दोपहर"
     * are never corrupted into "2पहर".
     */
    private fun normalizeHindiNumbers(input: String): String {
        val replacements = listOf(
            "ग्यारह" to "11", "बारह" to "12", "पंद्रह" to "15", "पच्चीस" to "25",
            "बीस" to "20", "तीस" to "30", "दस" to "10",
            "एक" to "1", "दो" to "2", "तीन" to "3", "चार" to "4",
            "पांच" to "5", "पाँच" to "5", "छह" to "6", "छः" to "6",
            "सात" to "7", "आठ" to "8", "नौ" to "9"
        )
        var out = input
        replacements.forEach { (hi, num) ->
            val pattern = Regex("""(?<![\u0900-\u097F])${Regex.escape(hi)}(?![\u0900-\u097F])""")
            out = pattern.replace(out, num)
        }
        return out
    }
}
