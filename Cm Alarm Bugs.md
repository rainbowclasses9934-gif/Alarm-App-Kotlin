# CM Alarm — बग्स और कोड ऑडिट रिपोर्ट

> **स्थिति:** यह रिपोर्ट पूरे प्रोजेक्ट की सभी फ़ाइलों के Read-Only निरीक्षण पर आधारित है। इस ऑडिट के दौरान किसी भी कोड फ़ाइल में कोई बदलाव नहीं किया गया है।
>
> **बिल्ड स्थिति:** ऐप बिना किसी कंपाइल एरर के बिल्ड हो रहा है, लेकिन नीचे दिए गए बग्स कुछ परिस्थितियों में फ़ीचर्स को खराब या अप्रत्याशित बना सकते हैं।

---

## सारांश तालिका

| श्रेणी | संख्या | गंभीरता |
| :--- | :---: | :--- |
| गंभीर / असली बग्स (Critical / High) | 7 | फ़ीचर सीधे खराब हो सकता है |
| मध्यम / सावधानी वाले मुद्दे (Medium / Minor) | 8 | खास स्थितियों, सुरक्षा या परफ़ॉर्मेंस पर असर |
| फ़ालतू / अप्रयुक्त कोड (Unused / Dead Code) | 3 | कोई क्रैश नहीं, पर सफ़ाई बेहतर होगी |

---

## 🔴 गंभीर / असली बग्स (Critical / High Priority)

### 1. Light Mode में Math और Typing चैलेंज का टेक्स्ट लगभग अदृश्य होना
- **फ़ाइलें:**
  - `app/src/main/java/com/example/ui/components/MissionWidgets.kt` (लाइन `103`, `130–143`, `261`, `279–293`)
  - `app/src/main/java/com/example/alarm/AlarmRingingActivity.kt` (लाइन `137`)
- **समस्या:** अलार्म बजने वाली स्क्रीन हमेशा डार्क बैकग्राउंड (`Color(0xCC12192D)`) पर खुलती है, लेकिन `AlarmRingingActivity` यूज़र की चुनी हुई थीम (`prefsState.themeMode`) लगाती है। अगर यूज़र **Light Mode** इस्तेमाल कर रहा हो, तो `OutlinedTextField` का टेक्स्ट और लेबल डिफ़ॉल्ट डार्क रंग का हो जाता है।
- **असर:** Light Mode में गणित का उत्तर या टाइपिंग वाक्य लिखते समय डार्क कार्ड पर डार्क टेक्स्ट होने के कारण यूज़र को लिखा हुआ साफ़ नहीं दिखता।
- **सुझाया गया सुधार:** `AlarmRingingActivity` में `PrabhatTheme(themeMode = ThemeMode.DARK)` पास करें या दोनों `OutlinedTextField` में साफ़ सफ़ेद/हल्के टेक्स्ट और लेबल रंग सेट करें।

---

### 2. ऑफलाइन हिंदी वॉइस में `"दोपहर"` वाला समय AM बन जाना
- **फ़ाइल:** `app/src/main/java/com/example/voice/VoiceAlarmParser.kt` (लाइन `338–341`, `502–515`)
- **समस्या:** `normalizeHindiNumbers()` बिना शब्द-सीमा (word boundary) के सीधे `.replace(hi, num)` चलाता है। `"दो"` को `"2"` से बदलने पर `"दोपहर"` शब्द **`"2पहर"`** में बदल जाता है। इसके बाद `text.contains("दोपहर")` वाली जाँच फेल हो जाती है।
- **अतिरिक्त ऑफलाइन कमियाँ (इसी फ़ाइल में):**
  - `"पौने"` (जैसे `"पौने 7 बजे"` = `6:45`) ऑफलाइन मोड में सपोर्टेड नहीं है।
  - `"X before Y"` वाला पैटर्न (लाइन `346`) केवल `HH:MM` समय (`7:15`) पकड़ता है, बिना कोलन के `"7 बजे से 30 मिनट पहले"` नहीं।
- **असर:** ऑफलाइन मोड में `"दोपहर 2 बजे"` बोलने पर PM का संकेत खो जाता है और सुबह **2:00 AM** का अलार्म सेट हो सकता है।
- **सुझाया गया सुधार:** हिंदी संख्या-शब्दों का रिप्लेसमेंट केवल पूरे शब्द (word boundary / regex lookaround) पर करें, और `"पौने"` व `"बजे से N मिनट पहले"` पैटर्न जोड़ें।

---

### 3. Notification से Snooze करने पर Snooze लिमिट (`maxSnoozeCount`) बायपास होना
- **फ़ाइल:** `app/src/main/java/com/example/alarm/NotificationHelper.kt` (लाइन `126–140`, `257`)
- **समस्या:** नोटिफिकेशन के **स्नूज़** बटन (`snoozeIntent`) में `AlarmConstants.EXTRA_SNOOZE_COUNT` नहीं जोड़ा जा रहा है (जबकि `AlarmRingingActivity` और `AlarmService` इसे आगे भेजते हैं)।
- **असर:** जब भी यूज़र नोटिफिकेशन से स्नूज़ करता है, `snoozeCount` हर बार `0` से शुरू होता है और `maxSnoozeCount` की अधिकतम सीमा कभी पूरी नहीं होती (अनगिनत स्नूज़ संभव)।
- **सुझाया गया सुधार:** `buildRingingNotification()` में `snoozeCount` पैरामीटर लेकर उसे `snoozeIntent.putExtra(AlarmConstants.EXTRA_SNOOZE_COUNT, snoozeCount)` में भेजें।

---

### 4. पहली बार इंस्टॉल पर 6:00 AM वाला सैंपल अलार्म `AlarmManager` में शेड्यूल न होना
- **फ़ाइल:** `app/src/main/java/com/example/data/AlarmDatabase.kt` (लाइन `35–65`)
- **समस्या:** `SeedCallback.onCreate()` में 3 सैंपल अलार्म Room डेटाबेस में डाले जाते हैं। इनमें पहला अलार्म (`सुबह उठना और योग`, 6:00 AM) `isEnabled = true` है, लेकिन इसे डालने के बाद `AlarmScheduler.scheduleAlarm(...)` कॉल नहीं किया जाता।
- **असर:** ऐप पहली बार खोलने पर 6:00 AM का अलार्म ON दिखता है, लेकिन यूज़र के उसे बंद-चालू करने या फ़ोन रीबूट करने तक वह वास्तव में बजेगा नहीं।
- **सुझाया गया सुधार:** सैंपल अलार्म डालते समय हर `isEnabled = true` अलार्म के लिए `AlarmScheduler.scheduleAlarm(...)` कॉल करें (या सैंपल अलार्म को डिफ़ॉल्ट रूप से `isEnabled = false` रखें)।

---

### 5. `DatePicker` से चुनी गई खास तारीख़ नेगेटिव टाइमज़ोन में 1 दिन पीछे खिसकना
- **फ़ाइलें:**
  - `app/src/main/java/com/example/data/TimeUtils.kt` (लाइन `33–41`, `50–61`, `134–142`)
  - `app/src/main/java/com/example/ui/screens/AlarmEditorScreen.kt` (लाइन `687–695`)
- **समस्या:** Material 3 `DatePicker` हमेशा **UTC midnight** की मिलीसेकंड वैल्यू लौटाता है, जबकि `TimeUtils` उसे लोकल टाइमज़ोन (`Calendar.getInstance()`) में पढ़ता और फ़ॉर्मेट करता है।
- **असर:** नेगेटिव UTC ऑफ़सेट वाले टाइमज़ोन (जैसे अमेरिका `-08:00`) में चुनी गई तारीख़ 1 दिन पहले की बन जाती है और गलत दिन अलार्म बज सकता है।
- **सुझाया गया सुधार:** `specificDateMillis` के साल/महीने/दिन UTC टाइमज़ोन से निकालकर लोकल `Calendar` में सेट करें, और फ़ॉर्मेट करते समय भी UTC टाइमज़ोन का ध्यान रखें।

---

### 6. Voice Alarm ओवरले में बाहर टच करने पर पीछे वाला ऐप टच न होना
- **फ़ाइल:** `app/src/main/java/com/example/voice/VoiceAlarmActivity.kt` (लाइन `188` और रूट `Box(fillMaxSize)`)
- **समस्या:** CM ऑर्ब के ऊपर-नीचे झटके (vertical jitter) रोकने के लिए विंडो को `MATCH_PARENT × MATCH_PARENT` किया गया है। Android में `FLAG_NOT_TOUCH_MODAL` सिर्फ़ विंडो की **सीमा के बाहर** के टच आगे भेजता है।
- **असर:** जब Voice Alarm ओवरले खुला रहता है, तो खाली पारदर्शी जगह पर टच करने से वह टच पीछे वाले ऐप/स्क्रीन तक नहीं पहुँचता।
- **सुझाया गया सुधार:** `WRAP_CONTENT` की फिक्स्ड-हाइट बॉटम शीट विंडो (fixed height ताकि ऑर्ब न हिले) इस्तेमाल करें या सही टच पास-थ्रू रणनीति अपनाएँ।

---

### 7. `autoDismissMinutes` से बंद होने पर One-Time अलार्म DB में `ON` रह जाना
- **फ़ाइल:** `app/src/main/java/com/example/alarm/AlarmService.kt` (लाइन `118–124`)
- **समस्या:** जब अलार्म को यूज़र खुद बंद नहीं करता और वह `autoDismissMinutes` पूरा होने पर अपने-आप रुकता है, तो सिर्फ़ `stopAlarmAndSelf()` कॉल होता है। एक बार वाले (one-time) अलार्म को Room DB में `isEnabled = false` नहीं किया जाता (और न ही missed alarm नोटिफिकेशन दिखता है)।
- **असर:** वह one-time अलार्म लिस्ट में ON दिखता रहता है और फ़ोन रीबूट या रिफ्रेश पर अगले दिन के लिए अपने-आप फिर शेड्यूल हो सकता है।
- **सुझाया गया सुधार:** ऑटो-डिस्मिस होने पर `!alarm.isRepeating && !isPreview` होने की स्थिति में DB में `isEnabled = false` (या `autoDeleteAfterDismiss`) अपडेट करें और वैकल्पिक रूप से missed-alarm नोटिफिकेशन दिखाएँ।

---

## 🟡 मध्यम / सावधानी वाले मुद्दे (Medium / Minor Issues)

### 8. Google Cloud Backup में Gemini API Key जाने का जोखिम
- **फ़ाइलें:**
  - `app/src/main/AndroidManifest.xml` (लाइन `21`: `android:allowBackup="true"`)
  - `app/src/main/res/xml/backup_rules.xml` (केवल खाली कमेंट टेम्पलेट)
  - `app/src/main/res/xml/data_extraction_rules.xml` (केवल खाली कमेंट टेम्पलेट)
- **समस्या:** दोनों बैकअप XML फ़ाइलों में कोई `<exclude>` नियम नहीं है।
- **असर:** `cm_alarm_voice_prefs.xml` (जिसमें यूज़र की निजी Gemini API Key सेव होती है) Android Cloud Backup / डिवाइस ट्रांसफ़र में शामिल हो सकती है।
- **सुझाया गया सुधार:** दोनों XML फ़ाइलों में `<exclude domain="sharedpref" path="cm_alarm_voice_prefs.xml"/>` जोड़ें (या Android Keystore एन्क्रिप्शन का उपयोग करें)।

---

### 9. `AlarmService` में `startForeground()` DB पढ़ने के बाद कॉल होना
- **फ़ाइल:** `app/src/main/java/com/example/alarm/AlarmService.kt` (लाइन `67–98`)
- **समस्या:** `onStartCommand` में `serviceScope.launch` के अंदर पहले DataStore और Room DB पढ़ा जाता है, उसके **बाद** `startForeground(...)` कॉल होता है।
- **असर:** Android 8–15 पर धीमे कोल्ड-बूट या हाई लोड के दौरान समय सीमा पार होने से `ForegroundServiceDidNotStartInTimeException` क्रैश का जोखिम रहता है।
- **सुझाया गया सुधार:** `onStartCommand()` में तुरंत एक बेसिक फ़ोरग्राउंड नोटिफिकेशन के साथ `startForeground()` कॉल करें, फिर DB/DataStore लोड होने पर `NotificationManager.notify(...)` से उसे अपडेट कर दें।

---

### 10. `AlarmService` की छोटी थ्रेड/क्लीनअप कमियाँ
- **फ़ाइल:** `app/src/main/java/com/example/alarm/AlarmService.kt` (लाइन `213–224`, `236–247`, `258–293`)
- **समस्याएँ:**
  - `stopAlarmAndSelf()` के अंदर `stopSelf()` कॉल होता है, जो फिर `onDestroy()` ट्रिगर करता है — जहाँ `stopAlarmAndSelf()` दूसरी बार कॉल होता है।
  - `isTorchOn` को `Dispatchers.IO` और Main दोनों थ्रेड एक्सेस करते हैं, लेकिन यह `@Volatile` / `AtomicBoolean` नहीं है (माइनर रेस कंडीशन)।
  - Preview मोड (`alarmId <= 0`) में नोटिफिकेशन ID `9999` इस्तेमाल होती है जबकि `currentAlarmId` `-1` रहता है, इसलिए `NotificationHelper.cancel` स्किप हो जाता है (हालाँकि `stopForeground(STOP_FOREGROUND_REMOVE)` ज़्यादातर मामलों में उसे हटा देता है)।
  - अलार्म बजते समय `speakAnnouncement()` में मेल वॉइस सेलेक्टर नहीं है और TTS तेज़ अलार्म ऑडियो के साथ अलग स्ट्रीम पर चलता है।

---

### 11. Ringtone Picker में Cursor लीक और प्रीव्यू आइकन स्टक होना
- **फ़ाइल:** `app/src/main/java/com/example/ui/screens/AlarmEditorScreen.kt` (लाइन `757` पर `loadSystemAlarmTones` तथा प्रीव्यू प्लेयर बटन)
- **समस्याएँ:**
  - `RingtoneManager` का `cursor` `.use {}` ब्लॉक में बंद नहीं किया गया है, जिससे हर बार डायलॉग खोलने पर हल्का मेमोरी/कर्सर लीक होता है।
  - रिंगटोन प्रीव्यू अपने-आप खत्म हो जाने पर भी प्ले/स्टॉप बटन का आइकन Stop पर ही अटका रहता है।

---

### 12. हर छोटी सेटिंग बदलने पर सभी अलार्म दोबारा शेड्यूल होना
- **फ़ाइल:** `app/src/main/java/com/example/ui/AlarmViewModel.kt` (लाइन `264` पर `updatePreferences`)
- **समस्या:** थीम (Dark/Light) या कोई भी UI प्रेफ़रेंस बदलने पर भी सभी चालू अलार्म `AlarmManager` में री-शेड्यूल होते हैं और हर अलार्म के लिए टाइल अपडेट कॉल होती है।
- **असर:** अनावश्यक सिस्टम कॉल/बैटरी और परफ़ॉर्मेंस खर्च; तेज़ लगातार बदलाव पर पुराना `preferences.value` पढ़ने का छोटा चांस।

---

### 13. धीमे फ़ोन पर लंबा हिंदी TTS कटने का जोखिम
- **फ़ाइल:** `app/src/main/java/com/example/voice/VoiceAlarmActivity.kt` (लाइन `469`)
- **समस्या:** TTS कन्फ़र्मेशन के लिए `scheduleAutoClose(5200L)` (5.2 सेकंड) का फ़िक्स्ड टाइमर है।
- **असर:** धीमे डिवाइस या धीमे TTS इंजन पर `"जी बिल्कुल, सुबह ... बजे का अलार्म सेट कर दिया गया है।"` का आख़िरी शब्द पूरा होने से पहले ही ओवरले बंद हो सकता है।

---

### 14. Timer / Stopwatch का स्टेट केवल मेमोरी में रहना
- **फ़ाइल:** `app/src/main/java/com/example/ui/AlarmViewModel.kt`
- **समस्या:** चलता हुआ टाइमर और स्टॉपवॉच केवल ViewModel की मेमोरी (RAM) में रहते हैं।
- **असर:** अगर Android बैकग्राउंड में ऐप प्रोसेस किल कर दे, तो `AlarmManager` से टाइमर पूरा होने का नोटिफिकेशन तो आ जाएगा, लेकिन ऐप दोबारा खोलने पर चलता हुआ काउंटडाउन स्क्रीन पर नहीं दिखेगा।

---

### 15. कनेक्टिविटी जाँच में `NET_CAPABILITY_VALIDATED` की कमी
- **फ़ाइल:** `app/src/main/java/com/example/voice/VoiceAlarmParser.kt` (लाइन `99–104`)
- **समस्या:** `isNetworkAvailable()` केवल `NET_CAPABILITY_INTERNET` जाँचता है, `NET_CAPABILITY_VALIDATED` नहीं।
- **असर:** बिना वास्तविक इंटरनेट वाले Wi-Fi या कैप्टिव पोर्टल पर ऑफलाइन फ़ॉलबैक पर जाने से पहले करीब 7 सेकंड तक नेटवर्क टाइमआउट का इंतज़ार हो सकता है।

---

## ⚪ फ़ालतू / अप्रयुक्त कोड (Unused / Dead Code)

ये कोई क्रैश या कार्यक्षमता बग नहीं हैं, पर साफ़-सफ़ाई के लिए इन्हें हटाया जा सकता है:

1. **`app/src/main/java/com/example/data/TimeUtils.kt` (लाइन `153`)** — `formatZoneTime(...)` (हटाए गए World Clock टैब का बचा हुआ फ़ंक्शन)।
2. **`app/src/main/java/com/example/data/TimeUtils.kt` (लाइन `174`)** — `calculateBedtimesForWake(...)` (हटाए गए Bedtime टैब का बचा हुआ फ़ंक्शन)।
3. **`app/src/main/java/com/example/ui/components/PremiumUi.kt` (लाइन `196`)** — `Modifier.backdropBlurIf(...)` (कहीं उपयोग नहीं; `AlarmEditorScreen.kt` लाइन `103` और `SettingsScreen.kt` लाइन `76` में केवल unused import है)।

---

## सुधार प्राथमिकता (Recommended Fix Order)

- [ ] **Phase 1 (सबसे ज़रूरी):** बग #1 (Light Mode चैलेंज टेक्स्ट), #2 (`"दोपहर"` ऑफलाइन बग), #3 (Notification Snooze लिमिट), #4 (सैंपल अलार्म शेड्यूल), #5 (`DatePicker` UTC बग)
- [ ] **Phase 2 (स्थिरता और सुरक्षा):** बग #6 (ओवरले टच पास-थ्रू), #7 (Auto-dismiss one-time DB अपडेट), #8 (API Key बैकअप exclude), #9 (`AlarmService` तुरंत `startForeground`)
- [ ] **Phase 3 (पॉलिश और सफ़ाई):** बग #10–#15 और सभी 3 Unused/Dead Code आइटम
