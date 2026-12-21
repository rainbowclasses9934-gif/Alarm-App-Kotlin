package com.example.voice

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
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
    val source: ParseSource
)

object VoiceAlarmParser {

    private const val GEMINI_ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"

    suspend fun parse(context: Context, transcript: String): ParsedVoiceAlarm? {
        val cleaned = transcript.trim()
        if (cleaned.isEmpty()) return null

        val apiKey = VoiceApiKeyStore.getApiKey(context)
        if (apiKey.isNotBlank() && isNetworkAvailable(context)) {
            val onlineResult = runCatching { callGemini(apiKey, cleaned) }.getOrNull()
            if (onlineResult != null) return onlineResult
        }

        return parseOffline(cleaned)
    }

    fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private suspend fun callGemini(apiKey: String, transcript: String): ParsedVoiceAlarm? =
        withContext(Dispatchers.IO) {
            val now = Date()
            val currentDateTime = SimpleDateFormat("yyyy-MM-dd HH:mm EEE", Locale.US).format(now)
            val isHindiScript = containsDevanagari(transcript)

            val systemPrompt = """
                You are an alarm clock command parser for an Android app.
                Current device date/time: $currentDateTime (24-hour format).
                Parse natural Hindi, English, or Hinglish voice commands into a strict JSON object with:
                - "hour": integer 0..23
                - "minute": integer 0..59
                - "label": short descriptive alarm label in the same language (e.g. "Morning Alarm", "Gym", "दवाई", "सुबह का अलार्म")
                - "lang": "hi" if the user spoke Hindi (Devanagari), otherwise "en"
                Support both absolute times (e.g., "सुबह 6 बजे", "6:30 PM", "subah 7 baje") AND relative durations calculated from current device date/time (e.g., "20 मिनट बाद जगा देना", "in 1 hour", "aadhe ghante baad").
                Return ONLY valid JSON. No markdown, no explanation.
            """.trimIndent()

            val payload = JSONObject().apply {
                put("system_instruction", JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
                })
                put("contents", JSONArray().put(JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", "Command: $transcript")))
                }))
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.0)
                    put("responseMimeType", "application/json")
                })
            }

            val conn = (URL("$GEMINI_ENDPOINT?key=$apiKey").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 5000
                readTimeout = 6000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }

            try {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(payload.toString())
                }
                if (conn.responseCode !in 200..299) return@withContext null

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
                    ?: return@withContext null

                val jsonClean = text.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
                val parsed = JSONObject(jsonClean)
                if (!parsed.has("hour") || !parsed.has("minute")) return@withContext null
                val hour = parsed.getInt("hour").coerceIn(0, 23)
                val minute = parsed.getInt("minute").coerceIn(0, 59)
                val lang = parsed.optString("lang", if (isHindiScript) "hi" else "en").let {
                    if (it == "hi" || isHindiScript) "hi" else "en"
                }
                val label = parsed.optString("label", "").ifBlank {
                    if (lang == "hi") "वॉयस अलार्म" else "Voice Alarm"
                }
                ParsedVoiceAlarm(hour = hour, minute = minute, label = label, language = lang, source = ParseSource.GEMINI)
            } finally {
                conn.disconnect()
            }
        }

    /**
     * Offline regex fallback supporting English + common Hindi/Hinglish absolute times
     * and relative durations calculated from current device time.
     */
    fun parseOffline(raw: String, nowMillis: Long = System.currentTimeMillis()): ParsedVoiceAlarm? {
        val text = convertDevanagariDigits(raw.trim())
        val lower = text.lowercase(Locale.ROOT)
        val lang = if (containsDevanagari(raw)) "hi" else "en"
        val defaultLabel = if (lang == "hi") "वॉयस अलार्म" else "Voice Alarm"

        // 1. Half-hour relative ("half an hour", "aadha ghanta", "आधे घंटे बाद", "आधा घंटा")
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
            lower.contains("baad") || text.contains("बाद") || lower.contains("later")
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

        // Also match "<N> minutes later / baad" even without leading keyword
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

        // 3. Determine AM/PM hints from English, Hindi, or Hinglish keywords
        val isMorningHint = lower.contains("am") || lower.contains("a.m") ||
            lower.contains("morning") || lower.contains("subah") || lower.contains("savere") ||
            text.contains("सुबह") || text.contains("सवेरे") || text.contains("प्रातः")
        val isEveningHint = lower.contains("pm") || lower.contains("p.m") ||
            lower.contains("evening") || lower.contains("night") || lower.contains("afternoon") ||
            lower.contains("shaam") || lower.contains("sham") || lower.contains("raat") || lower.contains("dopahar") ||
            text.contains("शाम") || text.contains("रात") || text.contains("दोपहर")

        // 4. Absolute HH:MM or HH.MM or HH (with optional AM/PM or baje/बजे)
        val timeWithMinutes = Regex("""\b(\d{1,2})[:.](\d{2})\s*(am|pm|a\.m\.?|p\.m\.?)?\b""", RegexOption.IGNORE_CASE)
        timeWithMinutes.find(lower)?.let { match ->
            var hour = match.groupValues[1].toIntOrNull() ?: return@let
            val minute = match.groupValues[2].toIntOrNull() ?: return@let
            if (minute !in 0..59 || hour !in 0..23) return@let
            val period = match.groupValues[3].lowercase(Locale.ROOT)
            hour = applyMeridiem(hour, period, isMorningHint, isEveningHint)
            return ParsedVoiceAlarm(hour, minute, defaultLabel, lang, ParseSource.OFFLINE_REGEX)
        }

        val simpleHour = Regex("""\b(\d{1,2})\s*(am|pm|a\.m\.?|p\.m\.?|o'clock|baje|बजे)\b""", RegexOption.IGNORE_CASE)
        simpleHour.find(lower)?.let { match ->
            var hour = match.groupValues[1].toIntOrNull() ?: return@let
            if (hour !in 0..23) return@let
            val suffix = match.groupValues[2].lowercase(Locale.ROOT)
            hour = applyMeridiem(hour, suffix, isMorningHint, isEveningHint)
            return ParsedVoiceAlarm(hour, 0, defaultLabel, lang, ParseSource.OFFLINE_REGEX)
        }

        // Hindi bare phrase with बजे (Devanagari word boundary fallback)
        Regex("""(\d{1,2})(?:\s+(\d{1,2}))?\s*बजे""").find(text)?.let { match ->
            var hour = match.groupValues[1].toIntOrNull() ?: return@let
            val minute = match.groupValues.getOrNull(2)?.toIntOrNull()?.takeIf { it in 0..59 } ?: 0
            if (hour in 0..23) {
                hour = applyMeridiem(hour, "", isMorningHint, isEveningHint)
                return ParsedVoiceAlarm(hour, minute, defaultLabel, lang, ParseSource.OFFLINE_REGEX)
            }
        }

        return null
    }

    private fun applyMeridiem(hourInput: Int, suffix: String, morning: Boolean, evening: Boolean): Int {
        var h = hourInput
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
}
