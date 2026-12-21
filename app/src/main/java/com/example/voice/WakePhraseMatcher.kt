package com.example.voice

import java.util.Locale

/**
 * Matches spoken transcripts flexibly across English (Latin) and Hindi (Devanagari)
 * scripts and phonetic transliterations (e.g. "Hello CM Alarm" == "हेलो सीएम अलार्म").
 */
object WakePhraseMatcher {

    private val punctuationRegex = Regex("""[^\p{L}\p{N}\s]""")
    private val whitespaceRegex = Regex("""\s+""")

    // High-frequency phrase aliases mapped to canonical phonetic tokens
    private val phraseAliases = listOf(
        "सी एम अलार्म" to "cm alarm",
        "सीएम अलार्म" to "cm alarm",
        "see em alarm" to "cm alarm",
        "c m alarm" to "cm alarm",
        "सिम अलार्म" to "cm alarm",
        "सेम अलार्म" to "cm alarm",
        "अलार्म" to "alarm",
        "अलाम" to "alarm",
        "आलार्म" to "alarm",
        "सी एम" to "cm",
        "सीएम" to "cm",
        "हेलो" to "hello",
        "हैलो" to "hello",
        "हेल्लो" to "hello",
        "हाय" to "hi",
        "हे " to "hey ",
        "ओके" to "ok",
        "जागो" to "jago",
        "सुनो" to "suno",
        "उठो" to "utho",
        "बजे" to "baje",
        "सेट" to "set"
    )

    // Lightweight Devanagari-to-Latin transliteration map for custom user phrases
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
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v",
        'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
        'ॉ' to "o", 'ऑ' to "o", '\u093C' to ""
    )

    fun matches(spoken: String, savedPhrase: String): Boolean {
        val rawSpoken = spoken.trim()
        val rawTarget = savedPhrase.trim()
        if (rawSpoken.isEmpty() || rawTarget.isEmpty()) return false

        // 1. Direct normalized containment check
        val directSpoken = normalizeRaw(rawSpoken)
        val directTarget = normalizeRaw(rawTarget)
        if (directTarget.isNotEmpty() && directSpoken.contains(directTarget)) return true

        // 2. Canonical phonetic comparison across scripts
        val canonSpoken = canonicalize(rawSpoken)
        val canonTarget = canonicalize(rawTarget)
        if (canonTarget.isEmpty() || canonSpoken.isEmpty()) return false

        val compactSpoken = canonSpoken.replace(" ", "")
        val compactTarget = canonTarget.replace(" ", "")
        if (compactSpoken.contains(compactTarget)) return true

        // 3. Token-level fuzzy overlap (handles minor ASR variations like "hey cm alarm" vs "hello cm alarm")
        val targetTokens = canonTarget.split(" ").filter { it.isNotEmpty() }
        val spokenTokens = canonSpoken.split(" ").filter { it.isNotEmpty() }
        if (targetTokens.isEmpty() || spokenTokens.isEmpty()) return false

        val matchedCount = targetTokens.count { t ->
            spokenTokens.any { s ->
                s == t || (t.length >= 3 && s.length >= 3 && levenshtein(s, t) <= 1)
            }
        }

        // For 1-2 word phrases require all tokens; for 3+ word phrases allow strong match (all or all-but-1 if >= 2 matched)
        return when {
            targetTokens.size <= 2 -> matchedCount == targetTokens.size
            else -> matchedCount >= targetTokens.size - 1 && matchedCount >= 2 &&
                // Ensure core anchor matches when target contains "cm" or "alarm"
                (if ("cm" in targetTokens) ("cm" in spokenTokens || compactSpoken.contains("cm") || compactSpoken.contains("siem")) else true)
        }
    }

    private fun normalizeRaw(input: String): String = input
        .lowercase(Locale.ROOT)
        .replace(punctuationRegex, " ")
        .replace(whitespaceRegex, " ")
        .trim()

    private fun canonicalize(input: String): String {
        var text = input.lowercase(Locale.ROOT)
            .replace(punctuationRegex, " ")
            .replace(whitespaceRegex, " ")
            .trim()

        // Apply known Hindi/English alias replacements first
        phraseAliases.forEach { (from, to) ->
            text = text.replace(from, to)
        }

        // Transliterate any remaining Devanagari characters to Latin phonetics
        val transliterated = buildString(text.length * 2) {
            for (ch in text) {
                val mapped = devanagariMap[ch]
                if (mapped != null) append(mapped) else append(ch)
            }
        }

        // Collapse common phonetic variations (e.g. "c m" -> "cm", "hlo" -> "hello", "alaram" -> "alarm")
        return transliterated
            .replace(Regex("""\b(c\s*m|see\s*em|si\s*em|siem)\b"""), "cm")
            .replace(Regex("""\b(hlo|helo|halo|hallo)\b"""), "hello")
            .replace(Regex("""\b(alaram|alrm|elarm)\b"""), "alarm")
            .replace(whitespaceRegex, " ")
            .trim()
    }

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
