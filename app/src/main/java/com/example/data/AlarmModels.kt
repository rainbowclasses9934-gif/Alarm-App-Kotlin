package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.Calendar

enum class RepeatDay(val calendarDay: Int, val shortHi: String, val fullHi: String, val bit: Int) {
    MONDAY(Calendar.MONDAY, "सो", "सोमवार", 1 shl 0),
    TUESDAY(Calendar.TUESDAY, "मं", "मंगलवार", 1 shl 1),
    WEDNESDAY(Calendar.WEDNESDAY, "बु", "बुधवार", 1 shl 2),
    THURSDAY(Calendar.THURSDAY, "गु", "गुरुवार", 1 shl 3),
    FRIDAY(Calendar.FRIDAY, "शु", "शुक्रवार", 1 shl 4),
    SATURDAY(Calendar.SATURDAY, "श", "शनिवार", 1 shl 5),
    SUNDAY(Calendar.SUNDAY, "र", "रविवार", 1 shl 6);

    companion object {
        const val WEEKDAYS_MASK = (1 shl 0) or (1 shl 1) or (1 shl 2) or (1 shl 3) or (1 shl 4)
        const val WEEKENDS_MASK = (1 shl 5) or (1 shl 6)
        const val EVERYDAY_MASK = WEEKDAYS_MASK or WEEKENDS_MASK

        fun fromCalendarDay(day: Int): RepeatDay = entries.first { it.calendarDay == day }

        fun orderedFrom(startOfWeek: StartOfWeek): List<RepeatDay> = when (startOfWeek) {
            StartOfWeek.MONDAY -> entries
            StartOfWeek.SUNDAY -> listOf(SUNDAY, MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY)
            StartOfWeek.SATURDAY -> listOf(SATURDAY, SUNDAY, MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY)
        }
    }
}

enum class DismissalMission(val labelHi: String, val descHi: String) {
    NONE("कोई नहीं", "सीधे स्वाइप या बटन से बंद करें"),
    MATH("गणित पहेली", "अलार्म बंद करने के लिए सवाल हल करें"),
    SHAKE("फ़ोन हिलाएँ", "फ़ोन को निर्धारित बार हिलाएँ"),
    TYPING("टाइप करें", "प्रेरणादायक हिंदी वाक्य सही टाइप करें"),
    MEMORY("मेमोरी टैप", "चमकते हुए टाइल्स के क्रम को याद करें")
}

enum class MathDifficulty(val labelHi: String) {
    EASY("आसान"),
    MEDIUM("मध्यम"),
    HARD("कठिन")
}

enum class VibrationPattern(val labelHi: String, val timings: LongArray) {
    NORMAL("सामान्य", longArrayOf(0, 500, 400, 500, 400)),
    HEARTBEAT("धड़कन", longArrayOf(0, 180, 120, 220, 600)),
    PULSE("तेज़ पल्स", longArrayOf(0, 200, 150, 200, 150, 200, 500)),
    GENTLE("शांत लहर", longArrayOf(0, 300, 700, 400, 700)),
    CONTINUOUS("निरंतर", longArrayOf(0, 1200, 200))
}

enum class AlarmCategory(val labelHi: String, val colorHex: Long) {
    GENERAL("सामान्य", 0xFFFFB347),
    MORNING("सुबह", 0xFFFF8A65),
    WORK("काम", 0xFF56CCF2),
    HEALTH("स्वास्थ्य", 0xFF34D399),
    STUDY("पढ़ाई", 0xFFA78BFA),
    TRAVEL("यात्रा", 0xFFFB7185)
}

enum class VolumeButtonAction(val labelHi: String) {
    SNOOZE("स्नूज़ करें"),
    DISMISS("बंद करें"),
    VOLUME("वॉल्यूम बदलें"),
    NONE("कुछ नहीं")
}

enum class ThemeMode(val labelHi: String) {
    DARK("डार्क (रात)"),
    LIGHT("लाइट (दिन)"),
    SYSTEM("सिस्टम अनुसार")
}

enum class StartOfWeek(val labelHi: String) {
    MONDAY("सोमवार"),
    SUNDAY("रविवार"),
    SATURDAY("शनिवार")
}

@Entity(tableName = "alarms")
data class AlarmItem(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val hour: Int = 6,
    val minute: Int = 30,
    val label: String = "सुबह का अलार्म",
    val notes: String = "",
    val isEnabled: Boolean = true,
    val repeatDaysMask: Int = 0,
    val specificDateMillis: Long? = null, // Optional one-time future date (midnight UTC/local)
    val categoryName: String = AlarmCategory.MORNING.name,
    val ringtoneUri: String = "", // Empty = system default alarm sound
    val ringtoneTitle: String = "डिफ़ॉल्ट अलार्म ध्वनि",
    val volumePercent: Int = 85,
    val gradualVolumeSeconds: Int = 30, // 0 = off, 15, 30, 60, 120
    val vibrationEnabled: Boolean = true,
    val vibrationPatternName: String = VibrationPattern.NORMAL.name,
    val snoozeEnabled: Boolean = true,
    val snoozeMinutes: Int = 5,
    val maxSnoozeCount: Int = 3, // 0 = unlimited
    val dismissalMissionName: String = DismissalMission.NONE.name,
    val mathDifficultyName: String = MathDifficulty.EASY.name,
    val missionCount: Int = 2, // Problems for Math / Shakes (x5) / Tiles (2+count)
    val autoDismissMinutes: Int = 10, // 0 = never
    val speakTimeTts: Boolean = false,
    val flashlightEnabled: Boolean = false,
    val wakeUpCheckEnabled: Boolean = false,
    val autoDeleteAfterRing: Boolean = false,
    val skipNextOccurrenceMillis: Long = 0L, // If > now, skip this trigger
    val isQuickAlarm: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    val category: AlarmCategory
        get() = runCatching { AlarmCategory.valueOf(categoryName) }.getOrDefault(AlarmCategory.GENERAL)

    val vibrationPattern: VibrationPattern
        get() = runCatching { VibrationPattern.valueOf(vibrationPatternName) }.getOrDefault(VibrationPattern.NORMAL)

    val dismissalMission: DismissalMission
        get() = runCatching { DismissalMission.valueOf(dismissalMissionName) }.getOrDefault(DismissalMission.NONE)

    val mathDifficulty: MathDifficulty
        get() = runCatching { MathDifficulty.valueOf(mathDifficultyName) }.getOrDefault(MathDifficulty.EASY)

    fun isDaySelected(day: RepeatDay): Boolean = (repeatDaysMask and day.bit) != 0

    fun toggleDay(day: RepeatDay): AlarmItem {
        val next = repeatDaysMask xor day.bit
        return copy(repeatDaysMask = next, specificDateMillis = if (next != 0) null else specificDateMillis)
    }

    val isRepeating: Boolean get() = repeatDaysMask != 0
}

data class AlarmPreferences(
    val use24HourFormat: Boolean = false,
    val startOfWeek: StartOfWeek = StartOfWeek.MONDAY,
    val volumeButtonAction: VolumeButtonAction = VolumeButtonAction.SNOOZE,
    val flipToSnooze: Boolean = false,
    val upcomingNotificationMinutes: Int = 60, // 0 = off, 30, 60, 120
    val defaultSnoozeMinutes: Int = 5,
    val defaultVolumePercent: Int = 85,
    val defaultGradualSeconds: Int = 30,
    val defaultMission: DismissalMission = DismissalMission.NONE,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val sortByEnabledFirst: Boolean = false,
    val worldClockZoneIds: List<String> = listOf(
        "Asia/Kolkata",
        "Asia/Dubai",
        "Europe/London",
        "America/New_York",
        "Asia/Tokyo"
    )
)

data class WorldCityOption(
    val zoneId: String,
    val nameHi: String,
    val countryHi: String
)

object WorldCities {
    val all = listOf(
        WorldCityOption("Asia/Kolkata", "नई दिल्ली", "भारत"),
        WorldCityOption("Asia/Dubai", "दुबई", "यूएई"),
        WorldCityOption("Europe/London", "लंदन", "यूके"),
        WorldCityOption("America/New_York", "न्यूयॉर्क", "अमेरिका"),
        WorldCityOption("America/Los_Angeles", "लॉस एंजिल्स", "अमेरिका"),
        WorldCityOption("Asia/Tokyo", "टोक्यो", "जापान"),
        WorldCityOption("Asia/Singapore", "सिंगापुर", "सिंगापुर"),
        WorldCityOption("Australia/Sydney", "सिडनी", "ऑस्ट्रेलिया"),
        WorldCityOption("Europe/Paris", "पेरिस", "फ़्रांस"),
        WorldCityOption("Europe/Berlin", "बर्लिन", "जर्मनी"),
        WorldCityOption("Asia/Bangkok", "बैंकॉक", "थाईलैंड"),
        WorldCityOption("Asia/Riyadh", "रियाद", "सऊदी अरब"),
        WorldCityOption("Asia/Kathmandu", "काठमांडू", "नेपाल"),
        WorldCityOption("America/Toronto", "टोरंटो", "कनाडा")
    )

    fun find(zoneId: String): WorldCityOption? = all.firstOrNull { it.zoneId == zoneId }
}
