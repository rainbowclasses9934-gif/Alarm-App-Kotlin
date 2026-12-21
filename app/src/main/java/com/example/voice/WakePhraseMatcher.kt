package com.example.voice

import java.util.Locale
import kotlin.math.ceil

/**
 * Matches spoken transcripts flexibly across English (Latin) and Hindi (Devanagari)
 * scripts and phonetic transliterations:
 * - "Hello CM Alarm"  == "हेलो सीएम अलार्म"
 * - "What is your name?" == "व्हाट इज योर नेम"
 */
object WakePhraseMatcher {

    private val punctuationRegex = Regex("""[^\p{L}\p{N}\s]""")
    private val whitespaceRegex = Regex("""\s+""")

    // High-frequency English-in-Devanagari and Hindi phrase aliases
    private val phraseAliases = listOf(
        "सी एम अलार्म" to "cm alarm",
        "सीएम अलार्म" to "cm alarm",
        "see em alarm" to "cm alarm",
        "c m alarm" to "cm alarm",
        "सिम अलार्म" to "cm alarm",
        "सेम अलार्म" to "cm alarm",
        "व्हाट इज योर नेम" to "what is your name",
        "व्हाट्स योर नेम" to "what is your name",
        "वॉट इज योर नेम" to "what is your name",
        "व्हाट" to "what",
        "वॉट" to "what",
        "व्हेर" to "where",
        "व्हेन" to "when",
        "वाय" to "why",
        "हू" to "who",
        "हाउ" to "how",
        "इज़" to "is",
        "इज" to "is",
        "योर" to "your",
        "योअर" to "your",
        "नेम" to "name",
        "माय" to "my",
        "आर" to "are",
        "यू" to "you",
        "मी" to "me",
        "हेलो" to "hello",
        "हैलो" to "hello",
        "हेल्लो" to "hello",
        "हे " to "hey ",
        "हाय" to "hi",
        "ओके" to "ok",
        "सी एम" to "cm",
        "सीएम" to "cm",
        "अलार्म" to "alarm",
        "अलाम" to "alarm",
        "आलार्म" to "alarm",
        "ओपन" to "open",
        "सेट" to "set",
        "स्टार्ट" to "start",
        "गुड" to "good",
        "मॉर्निंग" to "morning",
        "मोरनिंग" to "morning",
        "टाइम" to "time",
        "वेक" to "wake",
        "अप" to "up",
        "कॉल" to "call",
        "प्लीज" to "please",
        "प्लीज़" to "please",
        "बॉस" to "boss",
        "फ्रेंड" to "friend",
        "सुनो" to "suno",
        "जागो" to "jago",
        "उठो" to "utho",
        "बजे" to "baje"
    )

    // Devanagari-to-Latin phonetic mapping for arbitrary custom phrases
    private val devanagariMap = mapOf(
        'अ' to "a", 'आ' to "a", 'इ' to "i", 'ई' to "i", 'उ' to "u", 'ऊ' to "u",
        'ए' to "e", 'ऐ' to "e", 'ओ' to "o", 'औ' to "o", 'ऋ' to "ri",
        'ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u",
        'े' to "e", 'ै' to "e", 'ो' to "o", 'ौ' to "o", 'ं' to "n", 'ँ' to "n", '्' to "",
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "n",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "n",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "f", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "w",
        'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
        'ॉ' to "o", 'ऑ' to "o", 'ॅ' to "e", 'ऍ' to "e", '\u093C' to ""
    )

    fun matches(spoken: String, savedPhrase: String): Boolean {
        val rawSpoken = spoken.trim()
        val rawTarget = savedPhrase.trim()
        if (rawSpoken.isEmpty() || rawTarget.isEmpty()) return false

        // 1. Direct normalized containment check
        val directSpoken = normalizeRaw(rawSpoken)
        val directTarget = normalizeRaw(rawTarget)
        if (directTarget.isNotEmpty() && directSpoken.contains(directTarget)) return true

        // 2. Cross-script canonical phonetic comparison (both sides transliterated to Latin)
        val canonSpoken = canonicalize(rawSpoken)
        val canonTarget = canonicalize(rawTarget)
        if (canonTarget.isEmpty() || canonSpoken.isEmpty()) return false

        val compactSpoken = canonSpoken.replace(" ", "")
        val compactTarget = canonTarget.replace(" ", "")
        if (compactSpoken.contains(compactTarget)) return true

        // 3. Phonetic skeleton containment check (handles "w/v", "i/ee", "u/oo", "j/z", silent e)
        val skelSpoken = phoneticSkeleton(canonSpoken).replace(" ", "")
        val skelTarget = phoneticSkeleton(canonTarget).replace(" ", "")
        if (skelTarget.length >= 3 && skelSpoken.contains(skelTarget)) return true

        // 4. Token-level fuzzy word match (>= 80% of target words matched)
        val targetTokens = canonTarget.split(" ").filter { it.isNotEmpty() }
        val spokenTokens = canonSpoken.split(" ").filter { it.isNotEmpty() }
        if (targetTokens.isEmpty() || spokenTokens.isEmpty()) return false

        val requiredMatches = ceil(targetTokens.size * 0.8).toInt().coerceAtLeast(1)
        val matchedCount = targetTokens.count { t ->
            val tSkel = phoneticSkeleton(t)
            spokenTokens.any { s ->
                val sSkel = phoneticSkeleton(s)
                s == t || sSkel == tSkel ||
                    (t.length >= 3 && s.length >= 3 && levenshtein(s, t) <= 1) ||
                    (tSkel.length >= 3 && sSkel.length >= 3 && levenshtein(sSkel, tSkel) <= 1)
            }
        }
        return matchedCount >= requiredMatches
    }

    private fun normalizeRaw(input: String): String = input
        .lowercase(Locale.ROOT)
        .replace(punctuationRegex, " ")
        .replace(whitespaceRegex, " ")
        .trim()

    private fun canonicalize(input: String): String {
        var text = input
            .replace("\u093C", "") // strip nukta before matching aliases & transliterating
            .lowercase(Locale.ROOT)
            .replace(punctuationRegex, " ")
            .replace(whitespaceRegex, " ")
            .trim()

        phraseAliases.forEach { (from, to) ->
            text = text.replace(from.replace("\u093C", ""), to)
        }

        val transliterated = buildString(text.length * 2) {
            for (ch in text) {
                val mapped = devanagariMap[ch]
                if (mapped != null) append(mapped) else append(ch)
            }
        }

        return transliterated
            .replace(Regex("""\b(c\s*m|see\s*em|si\s*em|siem)\b"""), "cm")
            .replace(Regex("""\b(hlo|helo|halo|hallo)\b"""), "hello")
            .replace(Regex("""\b(alaram|alrm|elarm)\b"""), "alarm")
            .replace(Regex("""\b(whats)\b"""), "what is")
            .replace(Regex("""\b(whot|wat)\b"""), "what")
            .replace(Regex("""\b(yore|yor|yr)\b"""), "your")
            .replace(Regex("""\b(nem|naim)\b"""), "name")
            .replace(whitespaceRegex, " ")
            .trim()
    }

    private fun phoneticSkeleton(word: String): String = word
        .replace("ph", "f")
        .replace("wh", "w")
        .replace("v", "w")
        .replace("z", "j")
        .replace("ee", "i")
        .replace("oo", "u")
        .replace("aa", "a")
        .replace(Regex("""(.)\1+"""), "$1")
        .trim()
        .let { if (it.length > 2 && it.endsWith("e")) it.dropLast(1) else it }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + cost)
                prev = temp
            }
        }
        return dp[b.length]
    }
}
