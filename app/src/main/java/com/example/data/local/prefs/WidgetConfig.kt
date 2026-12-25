package com.example.data.local.prefs

import kotlinx.serialization.Serializable

@Serializable
enum class WidgetLanguageMode(val key: String, val labelBn: String) {
    ARABIC_BENGALI("ar_bn", "আরবি + বাংলা"),
    ARABIC_ENGLISH("ar_en", "আরবি + ইংরেজি"),
    ARABIC_BENGALI_ENGLISH("ar_bn_en", "আরবি + বাংলা + ইংরেজি"),
    BENGALI_ONLY("bn", "শুধু বাংলা"),
    ENGLISH_ONLY("en", "শুধু ইংরেজি"),
    BENGALI_ENGLISH("bn_en", "বাংলা + ইংরেজি"),
    ARABIC_ONLY("ar", "শুধু আরবি");

    fun includesArabic(): Boolean = when (this) {
        ARABIC_BENGALI, ARABIC_ENGLISH, ARABIC_BENGALI_ENGLISH, ARABIC_ONLY -> true
        BENGALI_ONLY, ENGLISH_ONLY, BENGALI_ENGLISH -> false
    }

    fun includesBengali(): Boolean = when (this) {
        ARABIC_BENGALI, ARABIC_BENGALI_ENGLISH, BENGALI_ONLY, BENGALI_ENGLISH -> true
        ARABIC_ENGLISH, ENGLISH_ONLY, ARABIC_ONLY -> false
    }

    fun includesEnglish(): Boolean = when (this) {
        ARABIC_ENGLISH, ARABIC_BENGALI_ENGLISH, ENGLISH_ONLY, BENGALI_ENGLISH -> true
        ARABIC_BENGALI, BENGALI_ONLY, ARABIC_ONLY -> false
    }

    companion object {
        fun fromKey(key: String?): WidgetLanguageMode =
            entries.firstOrNull { it.key == key } ?: ARABIC_BENGALI_ENGLISH
    }
}

@Serializable
enum class WidgetFontWeight(val key: String, val labelBn: String) {
    NORMAL("normal", "স্বাভাবিক"),
    MEDIUM("medium", "মাঝারি"),
    BOLD("bold", "বোল্ড");

    companion object {
        fun fromKey(key: String?): WidgetFontWeight =
            entries.firstOrNull { it.key == key } ?: MEDIUM
    }
}

@Serializable
enum class WidgetTextAlign(val key: String, val labelBn: String) {
    START("start", "বাম"),
    CENTER("center", "মাঝে"),
    END("end", "ডান");

    companion object {
        fun fromKey(key: String?): WidgetTextAlign =
            entries.firstOrNull { it.key == key } ?: CENTER
    }
}

@Serializable
enum class WidgetBackgroundType(val key: String, val labelBn: String) {
    SCENIC_TWILIGHT("scenic_twilight", "রাতের পাহাড়"),
    SCENIC_DAWN("scenic_dawn", "ভোরের মসজিদ"),
    GRADIENT("gradient", "গ্রেডিয়েন্ট"),
    SOLID("solid", "এক রঙ"),
    CUSTOM_IMAGE("custom_image", "কাস্টম / অনলাইন ছবি");

    companion object {
        fun fromKey(key: String?): WidgetBackgroundType =
            entries.firstOrNull { it.key == key } ?: SCENIC_TWILIGHT
    }
}

@Serializable
enum class BackgroundUpdateMode(val key: String, val labelBn: String, val descriptionBn: String) {
    AI_RECOMMENDED("ai_recommended", "এআই / প্রসঙ্গ ভিত্তিক", "সময়, অভ্যাস, দোয়া ও পছন্দ অনুযায়ী বাছাই"),
    RANDOM("random", "র‍্যান্ডম", "নির্ধারিত বিরতিতে স্বয়ংক্রিয় পরিবর্তন"),
    CATEGORY_BASED("category_based", "ক্যাটাগরি ভিত্তিক", "নির্দিষ্ট ক্যাটাগরি অনুযায়ী বাছাই"),
    MANUAL("manual", "ম্যানুয়াল লক", "ব্যবহারকারীর নির্বাচিত আইটেম স্থির থাকবে");

    companion object {
        fun fromKey(key: String?): BackgroundUpdateMode =
            entries.firstOrNull { it.key == key } ?: AI_RECOMMENDED
    }
}

@Serializable
data class WidgetConfig(
    val showArabic: Boolean = true,
    val showBengaliPronunciation: Boolean = true,
    val showBengaliMeaning: Boolean = true,
    val showEnglishTranslation: Boolean = false,
    val showTitle: Boolean = true,
    val languageMode: WidgetLanguageMode = WidgetLanguageMode.ARABIC_BENGALI_ENGLISH,
    val fontFamily: String = "Noto Sans Bengali",
    val textSizeSp: Float = 14f,
    val arabicTextSizeSp: Float = 22f,
    val fontWeight: WidgetFontWeight = WidgetFontWeight.MEDIUM,
    val isItalic: Boolean = false,
    val lineSpacingMultiplier: Float = 1.32f,
    val textAlign: WidgetTextAlign = WidgetTextAlign.CENTER,
    val textColorHex: Long = 0xFFFFFFFFL,
    val backgroundType: WidgetBackgroundType = WidgetBackgroundType.SCENIC_TWILIGHT,
    val gradientStartHex: Long = 0xFF123B59L,
    val gradientEndHex: Long = 0xFF55536EL,
    val solidColorHex: Long = 0xFF244B68L,
    val customImagePath: String? = null,
    val backgroundAlpha: Float = 0.94f,
    val cornerRadiusDp: Float = 22f,
    val backgroundMode: BackgroundUpdateMode = BackgroundUpdateMode.AI_RECOMMENDED,
    val manualCategory: String = "Morning",
    val refreshIntervalMinutes: Int = 20,
    val showCountdown: Boolean = true,
    val activeBackgroundId: String = "bg_scenic_twilight",
    val dynamicBackgroundMode: BackgroundUpdateMode = BackgroundUpdateMode.AI_RECOMMENDED,
    val autoChangeBackgroundWithDua: Boolean = true,
) {
    fun effectiveShowArabic(): Boolean = showArabic

    fun effectiveShowBengali(): Boolean = showBengaliMeaning || showBengaliPronunciation

    fun effectiveShowBengaliMeaning(): Boolean = showBengaliMeaning

    fun effectiveShowBengaliPronunciation(): Boolean = showBengaliPronunciation

    fun effectiveShowEnglish(): Boolean = showEnglishTranslation

    fun hasAnyContentVisible(): Boolean =
        showArabic || showBengaliMeaning || showBengaliPronunciation || showEnglishTranslation
}

@Serializable
data class SleepScheduleConfig(
    val enabled: Boolean = false,
    val startHHmm: String = "22:30",
    val endHHmm: String = "05:30",
)

@Serializable
data class AiManagedSettingsMeta(
    val intervalSetByAi: Boolean = false,
    val sleepSetByAi: Boolean = false,
)

@Serializable
data class PersonalContextConfig(
    val routineNote: String = "",
    val preferredSleepHour: Int = 22,
    val preferredWakeHour: Int = 5,
    val focusKeywords: String = "",
    val hasUserConfiguredSleepSchedule: Boolean = false,
)

@Serializable
data class AppBehaviorConfig(
    val changeDuaOnAppOpen: Boolean = false,
    val refreshOnDeviceUnlock: Boolean = true,
    val bedtimeProtectionEnabled: Boolean = true,
    val bedtimeStartHour: Int = 22,
    val bedtimeStartMinute: Int = 0,
    val bedtimeEndHour: Int = 5,
    val bedtimeEndMinute: Int = 0,
    val bedtimeOverrideActive: Boolean = false,
    val bedtimeDuaId: String = "bukhari_6324_sleep",
    val lastForegroundSessionId: Long = 0L,
    val bedtimeHasCustomSchedule: Boolean = false,
)

@Serializable
data class AiApiSettings(
    val protocol: String = "OpenAI-Compatible",
    val baseUrl: String = "",
    val modelName: String = "",
    val encryptedApiKey: String = "",
    val aiEnabled: Boolean = false,
    val personalizationEnabled: Boolean = true,
    val lastAiCallTimestamp: Long = 0L,
    val lastAiDuaId: String? = null,
    val lastAiContextSignature: String = "",
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && modelName.isNotBlank() && encryptedApiKey.isNotBlank()
}

@Serializable
data class ReciterOption(
    val editionId: String,
    val labelBn: String,
    val labelEn: String,
) {
    companion object {
        const val DEFAULT_EDITION_ID = "ar.alafasy"

        val AL_QURAN_CLOUD_RECITERS: List<ReciterOption> = listOf(
            ReciterOption("ar.alafasy", "মিশারি রশিদ আল-আফাসি", "Mishary Rashid Alafasy"),
            ReciterOption("ar.husary", "মাহমুদ খলিল আল-হুসারি", "Mahmoud Khalil Al-Husary"),
            ReciterOption("ar.minshawi", "মুহাম্মদ সিদ্দিক আল-মিনশাউই", "Muhammad Siddiq Al-Minshawi"),
            ReciterOption("ar.abdurrahmaansudais", "আব্দুর রহমান আস-সুদাইস", "Abdurrahman As-Sudais"),
            ReciterOption("ar.abdulbasitmurattal", "আব্দুল বাসিত (মুরাত্তাল)", "Abdul Basit (Murattal)"),
            ReciterOption("ar.saoodshuraym", "সাউদ আশ-শুরাইম", "Saud Al-Shuraim"),
            // Additional Quran API (quranapi.pages.dev) reciters — union of available reciters
            ReciterOption("ar.abubakralshatri", "আবু বকর আশ-শাতরি", "Abu Bakr Al Shatri"),
            ReciterOption("ar.nasseralqatami", "নাসের আল-কাতামি", "Nasser Al Qatami"),
            ReciterOption("ar.yasseraldosari", "ইয়াসের আল-দোসারি", "Yasser Al Dosari"),
            ReciterOption("ar.haniarrifai", "হানি আর-রিফাই", "Hani Ar Rifai"),
        )

        fun byId(editionId: String?): ReciterOption =
            AL_QURAN_CLOUD_RECITERS.firstOrNull { it.editionId == editionId }
                ?: AL_QURAN_CLOUD_RECITERS.first()
    }
}

@Serializable
data class BengaliTranslatorOption(
    val id: String,
    val labelBn: String,
    val providerName: String,
    val editionKey: String,
) {
    companion object {
        const val DEFAULT_ID = "bn.bengali"

        val DEFAULTS: List<BengaliTranslatorOption> = listOf(
            BengaliTranslatorOption(
                id = "bn.bengali",
                labelBn = "মুহিউদ্দীন খান",
                providerName = "Al Quran Cloud",
                editionKey = "bn.bengali",
            ),
            BengaliTranslatorOption(
                id = "bn.hoque",
                labelBn = "জহুরুল হক",
                providerName = "Al Quran Cloud",
                editionKey = "bn.hoque",
            ),
            BengaliTranslatorOption(
                id = "qc:161",
                labelBn = "তাইসীরুল কুরআন",
                providerName = "Quran.com",
                editionKey = "161",
            ),
            BengaliTranslatorOption(
                id = "qc:162",
                labelBn = "রাওয়াই আল-বায়ান",
                providerName = "Quran.com",
                editionKey = "162",
            ),
            BengaliTranslatorOption(
                id = "qc:163",
                labelBn = "আবু বকর যাকারিয়া",
                providerName = "Quran.com",
                editionKey = "163",
            ),
            BengaliTranslatorOption(
                id = "fw:ben-muhiuddinkhan",
                labelBn = "মুহিউদ্দীন খান (jsDelivr)",
                providerName = "fawazahmed0",
                editionKey = "ben-muhiuddinkhan",
            ),
            BengaliTranslatorOption(
                id = "fw:ben-zohurulhoque",
                labelBn = "জহুরুল হক (jsDelivr)",
                providerName = "fawazahmed0",
                editionKey = "ben-zohurulhoque",
            ),
            BengaliTranslatorOption(
                id = "qapi:bengali",
                labelBn = "বাংলা অনুবাদ",
                providerName = "Quran API",
                editionKey = "bengali",
            ),
            BengaliTranslatorOption(
                id = "rj:bn-zakaria",
                labelBn = "আবু বকর যাকারিয়া (quran-json)",
                providerName = "quran-json",
                editionKey = "bn-zakaria",
            ),
            BengaliTranslatorOption(
                id = "rj:bn-rwwad",
                labelBn = "রোওয়াদ অনুবাদ (quran-json)",
                providerName = "quran-json",
                editionKey = "bn-rwwad",
            ),
            BengaliTranslatorOption(
                id = "ummah:bengali",
                labelBn = "বাংলা অনুবাদ",
                providerName = "UmmahAPI",
                editionKey = "bengali",
            ),
        )

        fun byId(id: String?): BengaliTranslatorOption =
            DEFAULTS.firstOrNull { it.id == id } ?: DEFAULTS.first()
    }
}

@Serializable
data class BengaliCloudVoiceOption(
    val shortName: String,
    val labelBn: String,
    val gender: String,
) {
    companion object {
        const val DEFAULT_VOICE = "bn-BD-NabanitaNeural"
        val VERIFIED_BN_BD_VOICES: List<BengaliCloudVoiceOption> = listOf(
            BengaliCloudVoiceOption("bn-BD-NabanitaNeural", "নবনিতা (নারী • BD)", "Female"),
            BengaliCloudVoiceOption("bn-BD-PradeepNeural", "প্রদ্বীপ (পুরুষ • BD)", "Male"),
            BengaliCloudVoiceOption("bn-IN-TanishaaNeural", "তানিশা (নারী • IN)", "Female"),
            BengaliCloudVoiceOption("bn-IN-BashkarNeural", "ভাস্কর (পুরুষ • IN)", "Male"),
        )
    }
}

@Serializable
data class BengaliCloudVoiceSettings(
    val encryptedApiKey: String = "",
    val region: String = DEFAULT_REGION,
    val voiceName: String = BengaliCloudVoiceOption.DEFAULT_VOICE,
    val monthlyCharsUsed: Long = 0L,
    val monthlyUsageMonthKey: String = "",
) {
    val isConfigured: Boolean
        get() = encryptedApiKey.isNotBlank() && sanitizeRegion(region).isNotBlank()

    val isNearFreeLimit: Boolean
        get() = monthlyCharsUsed >= (FREE_MONTHLY_CHAR_LIMIT * WARNING_THRESHOLD_FRACTION).toLong()

    val isOverFreeLimit: Boolean
        get() = monthlyCharsUsed >= FREE_MONTHLY_CHAR_LIMIT

    companion object {
        const val DEFAULT_REGION = "southeastasia"
        const val FREE_MONTHLY_CHAR_LIMIT = 500_000L
        const val WARNING_THRESHOLD_FRACTION = 0.80f

        fun sanitizeRegion(raw: String?): String {
            val clean = raw.orEmpty().trim().lowercase()
            return if (clean.matches(Regex("^[a-z0-9-]+$"))) clean else ""
        }
    }
}

@Serializable
data class VoiceSettings(
    val reciterId: String = ReciterOption.DEFAULT_EDITION_ID,
    val playbackSpeed: Float = 1.0f,
    val repeatCount: Int = 1,
    val autoPlay: Boolean = false,
    val readBengaliMeaning: Boolean = false,
    val useAiVoiceFallback: Boolean = true,
    val aiVoiceNoteSeen: Boolean = false,
    // Quran Bengali meaning listening settings (single source of truth for Settings & Mini-Player sheet)
    val quranWithBengali: Boolean = false,
    val quranReciter: String = ReciterOption.DEFAULT_EDITION_ID,
    val bengaliTranslatorId: String = BengaliTranslatorOption.DEFAULT_ID,
    val bengaliVoiceSpeed: Float = 1.0f,
    val gapBetweenArabicAndBengaliMs: Long = DEFAULT_GAP_MS,
    val quranBnTtsHintSeen: Boolean = false,
    // Optional human-voiced Bengali audio server base URL (empty by default; NO hard-coded URL)
    val hostedBengaliAudioBaseUrl: String = "",
    // AI voice last-resort switch for Quran Bengali meaning (default OFF to prefer human voice/text-only)
    val quranAiVoiceEnabled: Boolean = false,
    // Optional MP3Quran full-surah continuous Arabic-only playback mode
    val mp3QuranFullSurahMode: Boolean = false,
    val mp3QuranReciterId: String = "",
) {
    companion object {
        const val DEFAULT_GAP_MS = 400L
        val SPEED_OPTIONS: List<Float> = listOf(0.75f, 1.0f, 1.25f)
        val BN_SPEED_OPTIONS: List<Float> = listOf(0.8f, 1.0f, 1.2f)
        val REPEAT_OPTIONS: List<Int> = listOf(1, 3, 7)

        fun sanitizeSpeed(speed: Float): Float =
            SPEED_OPTIONS.minByOrNull { kotlin.math.abs(it - speed) } ?: 1.0f

        fun sanitizeBengaliSpeed(speed: Float): Float =
            BN_SPEED_OPTIONS.minByOrNull { kotlin.math.abs(it - speed) } ?: 1.0f

        fun sanitizeRepeat(count: Int): Int =
            if (count in REPEAT_OPTIONS) count else 1

        fun sanitizeGapMs(gapMs: Long): Long = gapMs.coerceIn(0L, 5_000L)
    }
}

@Serializable
data class AiBubbleSettings(
    val enabled: Boolean = true,
    val edgeRight: Boolean = true,
    val yFraction: Float = 0.72f,
)

@Serializable
data class PlayerBubbleSettings(
    val edgeRight: Boolean = false,
    val yFraction: Float = 0.72f,
)

@Serializable
enum class QuranRepeatMode(val key: String, val labelBn: String) {
    NONE("none", "একবার"),
    AYAH("ayah", "আয়াত রিপিট"),
    SURAH("surah", "সূরা রিপিট");

    fun next(): QuranRepeatMode = when (this) {
        NONE -> AYAH
        AYAH -> SURAH
        SURAH -> NONE
    }

    companion object {
        fun fromKey(key: String?): QuranRepeatMode =
            entries.firstOrNull { it.key == key } ?: NONE
    }
}

@Serializable
data class QuranReaderSettings(
    val showBengali: Boolean = true,
    val showEnglish: Boolean = false,
    val arabicFontSizeSp: Float = 24f,
    val translationFontSizeSp: Float = 15f,
    val repeatMode: QuranRepeatMode = QuranRepeatMode.NONE,
)

@Serializable
data class QuranLastRead(
    val surahNumber: Int = 0,
    val ayahNumber: Int = 1,
    val surahNameBn: String = "",
    val updatedAt: Long = 0L,
) {
    val hasPosition: Boolean
        get() = surahNumber in 1..114 && ayahNumber >= 1
}

@Serializable
data class SleepTimerPersistedState(
    val optionKey: String = "OFF",
    val endTimeEpochMs: Long = 0L,
    val pausedRemainingMs: Long = 0L,
    val surahsRemaining: Int = 0,
    val targetSurahNumber: Int = 0,
)
