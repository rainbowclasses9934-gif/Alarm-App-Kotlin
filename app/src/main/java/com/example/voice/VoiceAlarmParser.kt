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

private sealed class GeminiResult {
    data class Success(val alarm: ParsedVoiceAlarm) : GeminiResult()
    data class Failure(val code: Int?, val shortReason: String) : GeminiResult()
}

object VoiceAlarmParser {

    private val apiHost: String = "generativelanguage" + "." + "googleapis.com"
    private const val DEFAULT_MODEL_NAME = "models/gemini-2.5-flash"

    suspend fun parse(context: Context, transcript: String): VoiceParseOutcome {
        val cleaned = transcript.trim()
        if (cleaned.isEmpty()) return VoiceParseOutcome(null, "Empty")

        val apiKey = VoiceApiKeyStore.getApiKey(context).trim()
        var failureReason: String? = null

        if (apiKey.isNotBlank()) {
            if (!isNetworkAvailable(context)) {
                failureReason = "No Net"
            } else {
                val cachedModel = VoiceApiKeyStore.getCachedModelPath(context)
                val firstModel = cachedModel.ifBlank { DEFAULT_MODEL_NAME }

                when (val primary = callGeminiModel(apiKey, cleaned, firstModel)) {
                    is GeminiResult.Success -> {
                        VoiceApiKeyStore.saveCachedModelPath(context, firstModel)
                        return VoiceParseOutcome(primary.alarm, "Gemini")
                    }
                    is GeminiResult.Failure -> {
                        if (primary.code == 404) {
                            // Cached/default model returned 404 -> query /v1beta/models to auto-discover an active flash model
                            VoiceApiKeyStore.clearCachedModelPath(context)
                            val discovered = discoverActiveModel(apiKey, excludeModel = firstModel)
                            if (discovered != null) {
                                when (val retry = callGeminiModel(apiKey, cleaned, discovered)) {
                                    is GeminiResult.Success -> {
                                        VoiceApiKeyStore.saveCachedModelPath(context, discovered)
                                        return VoiceParseOutcome(retry.alarm, "Gemini")
                                    }
                                    is GeminiResult.Failure -> {
                                        failureReason = retry.shortReason
                                    }
                                }
                            } else {
                                failureReason = primary.shortReason
                            }
                        } else {
                            failureReason = primary.shortReason
                        }
                    }
                }
            }
        }

        val badge = if (failureReason != null) "Offline ($failureReason)" else "Offline"
        val offline = parseOffline(cleaned)?.copy(badgeText = badge)
        return VoiceParseOutcome(offline, badge)
    }

    fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun buildGenerateContentUrl(modelName: String, apiKey: String): String {
        val cleanId = modelName.trim()
            .removePrefix("/")
            .removePrefix("v1beta/")
            .removePrefix("models/")
            .substringBefore(":")
        return Uri.Builder()
            .scheme("https")
            .authority(apiHost)
            .appendPath("v1beta")
            .appendPath("models")
            .appendEncodedPath("$cleanId:generateContent")
            .appendQueryParameter("key", apiKey.trim())
            .build()
            .toString()
    }

    private fun buildListModelsUrl(apiKey: String): String {
        return Uri.Builder()
            .scheme("https")
            .authority(apiHost)
            .appendPath("v1beta")
            .appendPath("models")
            .appendQueryParameter("key", apiKey.trim())
            .build()
            .toString()
    }

    /**
     * GET /v1beta/models?key=<API_KEY> on generativelanguage.googleapis.com to discover
     * the best active model supporting "generateContent" (preferring "flash" models).
     */
    private suspend fun discoverActiveModel(apiKey: String, excludeModel: String): String? =
        withContext(Dispatchers.IO) {
            val excludedId = excludeModel.removePrefix("models/").substringBefore(":")
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(buildListModelsUrl(apiKey)).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6000
                    readTimeout = 7000
                }
                if (conn.responseCode !in 200..299) {
                    runCatching { conn.errorStream?.close() }
                    return@withContext null
                }
                val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use {
                    it.readText()
                }
                val models = JSONObject(body).optJSONArray("models") ?: return@withContext null
                val candidates = mutableListOf<String>()

                for (i in 0 until models.length()) {
                    val obj = models.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim()
                    if (name.isEmpty()) continue
                    val id = name.removePrefix("models/").substringBefore(":")
                    if (id.equals(excludedId, ignoreCase = true)) continue

                    val methods = obj.optJSONArray("supportedGenerationMethods") ?: continue
                    var supportsGenerate = false
                    for (j in 0 until methods.length()) {
                        if (methods.optString(j) == "generateContent") {
                            supportsGenerate = true
                            break
                        }
                    }
                    if (!supportsGenerate) continue
                    candidates.add(name)
                }

                // Prefer clean text "flash" models first, avoiding tts/image/audio/embedding variants
                val lowerFilter = { s: String ->
                    val l = s.lowercase(Locale.ROOT)
                    l.contains("flash") &&
                        !l.contains("tts") &&
                        !l.contains("image") &&
                        !l.contains("audio") &&
                        !l.contains("live") &&
                        !l.contains("embedding")
                }

                candidates.firstOrNull { lowerFilter(it) && it.contains("2.5-flash") }
                    ?: candidates.firstOrNull { lowerFilter(it) && it.contains("2.0-flash") }
                    ?: candidates.firstOrNull { lowerFilter(it) }
                    ?: candidates.firstOrNull { it.contains("flash", ignoreCase = true) }
                    ?: candidates.firstOrNull()
            } catch (_: Exception) {
                null
            } finally {
                conn?.disconnect()
            }
        }

    private suspend fun callGeminiModel(
        apiKey: String,
        transcript: String,
        modelName: String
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
                put("responseMimeType", "application/json")
            })
        }

        val endpointUrl = buildGenerateContentUrl(modelName, apiKey)

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 7000
                readTimeout = 9000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
            }

            val code = conn.responseCode
            if (code !in 200..299) {
                runCatching {
                    conn.errorStream?.let { stream ->
                        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
                    }
                }
                return@withContext GeminiResult.Failure(code, "API $code")
            }

            val responseText = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use {
                it.readText()
            }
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

            val jsonClean = text
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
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

    /**
     * Offline regex fallback supporting English + Hindi/Hinglish absolute times,
     * Hindi number words, "before/after" offset math, and relative durations.
     */
    fun parseOffline(raw: String, nowMillis: Long = System.currentTimeMillis()): ParsedVoiceAlarm? {
        val text = normalizeHindiNumbers(convertDevanagariDigits(raw.trim()))
        val lower = text.lowercase(Locale.ROOT)
        val lang = if (containsDevanagari(raw)) "hi" else "en"
        val defaultLabel = if (lang == "hi") "अलार्म" else "CM Alarm"

        val isMorningHint = lower.contains("am") || lower.contains("a.m") ||
            lower.contains("morning") || lower.contains("subah") || lower.contains("savere") ||
            text.contains("सुबह") || text.contains("सवेरे") || text.contains("प्रातः")
        val isEveningHint = lower.contains("pm") || lower.contains("p.m") ||
            lower.contains("evening") || lower.contains("night") || lower.contains("afternoon") ||
            lower.contains("shaam") || lower.contains("sham") || lower.contains("raat") || lower.contains("dopahar") ||
            text.contains("शाम") || text.contains("रात") || text.contains("दोपहर")

        // 0. Offline "X before Y" (e.g. "सुबह 7:15 की ट्रेन से आधे घंटे पहले", "7:15 se 30 minute pehle")
        val hasBefore = text.contains("पहले") || lower.contains("pehle") || lower.contains("before")
        if (hasBefore) {
            val anchor = Regex("""(\d{1,2})[:.](\d{2})""").find(lower)
            if (anchor != null) {
                var baseHour = anchor.groupValues[1].toIntOrNull() ?: 0
                val baseMin = anchor.groupValues[2].toIntOrNull() ?: 0
                baseHour = applyMeridiem(baseHour, "", isMorningHint, isEveningHint)
                val subtractMins = when {
                    text.contains("आधे घंटे") || text.contains("आधा घंटा") ||
                        lower.contains("half an hour") || lower.contains("half hour") ||
                        lower.contains("aadhe ghante") -> 30
                    else -> Regex("""(\d+)\s*(?:minutes?|mins?|मिनट)\s*(?:पहले|pehle|before)""")
                        .find(lower)?.groupValues?.get(1)?.toIntOrNull() ?: 0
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
            hour = applyMeridiem(hour, period, isMorningHint, isEveningHint)
            return ParsedVoiceAlarm(hour, minute, defaultLabel, lang, ParseSource.OFFLINE_REGEX)
        }

        // 4. Hindi "बजकर N मिनट" (e.g. "सुबह 6 बजकर 45 मिनट")
        Regex("""(\d{1,2})\s*बजकर\s*(\d{1,2})\s*(?:मिनट)?""").find(text)?.let { match ->
            var hour = match.groupValues[1].toIntOrNull() ?: return@let
            val minute = match.groupValues[2].toIntOrNull() ?: return@let
            if (hour in 0..23 && minute in 0..59) {
                hour = applyMeridiem(hour, "", isMorningHint, isEveningHint)
                return ParsedVoiceAlarm(hour, minute, defaultLabel, lang, ParseSource.OFFLINE_REGEX)
            }
        }

        // 5. Simple hour + AM/PM/baje/बजे (including "सुबह 8 बजे का अलार्म")
        val simpleHour = Regex("""\b(\d{1,2})\s*(am|pm|a\.m\.?|p\.m\.?|o'clock|baje|बजे)\b""", RegexOption.IGNORE_CASE)
        simpleHour.find(lower)?.let { match ->
            var hour = match.groupValues[1].toIntOrNull() ?: return@let
            if (hour !in 0..23) return@let
            val suffix = match.groupValues[2].lowercase(Locale.ROOT)
            hour = applyMeridiem(hour, suffix, isMorningHint, isEveningHint)
            val minute = if (text.contains("साढ़े") || lower.contains("sadhe") || lower.contains("saadhe")) 30
            else if (text.contains("सवा") || lower.contains("sawa")) 15
            else 0
            return ParsedVoiceAlarm(hour, minute, defaultLabel, lang, ParseSource.OFFLINE_REGEX)
        }

        Regex("""(\d{1,2})(?:\s+(\d{1,2}))?\s*बजे""").find(text)?.let { match ->
            var hour = match.groupValues[1].toIntOrNull() ?: return@let
            val minute = match.groupValues.getOrNull(2)?.toIntOrNull()?.takeIf { it in 0..59 }
                ?: if (text.contains("साढ़े")) 30 else if (text.contains("सवा")) 15 else 0
            if (hour in 0..23) {
                hour = applyMeridiem(hour, "", isMorningHint, isEveningHint)
                return ParsedVoiceAlarm(hour, minute, defaultLabel, lang, ParseSource.OFFLINE_REGEX)
            }
        }

        return null
    }

    private fun applyMeridiem(hourInput: Int, suffix: String, morning: Boolean, evening: Boolean): Int {
        val h = hourInput
        return when {
            suffix.startsWith("p") -> if (h in 1..11) h + 12 else h
            suffix.startsWith("a") -> if (h == 12) 0 else h
            evening -> if (h in 1..11) h + 12 else h
            morning -> if (h == 12) 0 else h
            else -> h
        }.coerceIn(0, 23)
    }

    private fun addRelative(nowMillis: Long, addHours: Int, addMinutes: Int, label: String, lang: String): ParsedVoiceAlarm {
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

    private fun normalizeHindiNumbers(input: String): String {
        val replacements = listOf(
            "ग्यारह" to "11", "बारह" to "12", "दस" to "10",
            "एक" to "1", "दो" to "2", "तीन" to "3", "चार" to "4",
            "पांच" to "5", "पाँच" to "5", "छह" to "6", "छः" to "6",
            "सात" to "7", "आठ" to "8", "नौ" to "9",
            "बीस" to "20", "पच्चीस" to "25", "तीस" to "30", "पंद्रह" to "15"
        )
        var out = input
        replacements.forEach { (hi, num) ->
            out = out.replace(hi, num)
        }
        return out
    }
}
