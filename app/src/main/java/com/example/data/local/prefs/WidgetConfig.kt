package com.example.data.local.prefs

enum class WidgetLanguageMode(val key: String, val labelBn: String) {
    ARABIC_BENGALI("ar_bn", "আরবি + বাংলা"),
    ARABIC_BENGALI_ENGLISH("ar_bn_en", "আরবি + বাংলা + ইংরেজি"),
    ARABIC_ONLY("ar", "শুধু আরবি"),
    BENGALI_ENGLISH("bn_en", "বাংলা + ইংরেজি");

    companion object {
        fun fromKey(key: String?): WidgetLanguageMode =
            entries.firstOrNull { it.key == key } ?: ARABIC_BENGALI_ENGLISH
    }
}

enum class WidgetFontWeight(val key: String, val labelBn: String) {
    NORMAL("normal", "স্বাভাবিক"),
    MEDIUM("medium", "মাঝারি"),
    BOLD("bold", "বোল্ড");

    companion object {
        fun fromKey(key: String?): WidgetFontWeight =
            entries.firstOrNull { it.key == key } ?: MEDIUM
    }
}

enum class WidgetTextAlign(val key: String, val labelBn: String) {
    START("start", "বাম"),
    CENTER("center", "মাঝে"),
    END("end", "ডান");

    companion object {
        fun fromKey(key: String?): WidgetTextAlign =
            entries.firstOrNull { it.key == key } ?: CENTER
    }
}

enum class WidgetSizePreset(val key: String, val labelBn: String) {
    SMALL("small", "ছোট"),
    MEDIUM("medium", "মাঝারি"),
    LARGE("large", "বড়");

    companion object {
        fun fromKey(key: String?): WidgetSizePreset =
            entries.firstOrNull { it.key == key } ?: MEDIUM
    }
}

enum class WidgetBackgroundType(val key: String, val labelBn: String) {
    SCENIC_TWILIGHT("scenic_twilight", "রাতের পাহাড়"),
    SCENIC_DAWN("scenic_dawn", "ভোরের মসজিদ"),
    GRADIENT("gradient", "গ্রেডিয়েন্ট"),
    SOLID("solid", "এক রঙ"),
    CUSTOM_IMAGE("custom_image", "কাস্টম ছবি");

    companion object {
        fun fromKey(key: String?): WidgetBackgroundType =
            entries.firstOrNull { it.key == key } ?: SCENIC_TWILIGHT
    }
}

enum class BackgroundUpdateMode(val key: String, val labelBn: String, val descriptionBn: String) {
    AI_RECOMMENDED("ai_recommended", "এআই সুপারিশ", "সময়, অভ্যাস ও পছন্দ অনুযায়ী এআই/লোকাল বাছাই"),
    RANDOM("random", "র‍্যান্ডম", "নির্ধারিত বিরতিতে স্বয়ংক্রিয় পরিবর্তন"),
    CATEGORY_BASED("category_based", "ক্যাটাগরি ভিত্তিক", "নির্দিষ্ট ক্যাটাগরির দোয়া থেকে বাছাই"),
    MANUAL("manual", "ম্যানুয়াল", "ব্যবহারকারীর নির্বাচিত দোয়া স্থির থাকবে");

    companion object {
        fun fromKey(key: String?): BackgroundUpdateMode =
            entries.firstOrNull { it.key == key } ?: AI_RECOMMENDED
    }
}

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
    val textAlign: WidgetTextAlign = WidgetTextAlign.CENTER,
    val textColorHex: Long = 0xFFFFFFFFL,
    val backgroundType: WidgetBackgroundType = WidgetBackgroundType.SCENIC_TWILIGHT,
    val gradientStartHex: Long = 0xFF123B59L,
    val gradientEndHex: Long = 0xFF55536EL,
    val solidColorHex: Long = 0xFF244B68L,
    val customImagePath: String? = null,
    val backgroundAlpha: Float = 0.94f,
    val cornerRadiusDp: Float = 22f,
    val sizePreset: WidgetSizePreset = WidgetSizePreset.MEDIUM,
    val backgroundMode: BackgroundUpdateMode = BackgroundUpdateMode.AI_RECOMMENDED,
    val manualCategory: String = "Morning",
    val refreshIntervalMinutes: Int = 60,
) {
    fun effectiveShowArabic(): Boolean =
        showArabic && languageMode != WidgetLanguageMode.BENGALI_ENGLISH

    fun effectiveShowBengali(): Boolean =
        (showBengaliMeaning || showBengaliPronunciation) && languageMode != WidgetLanguageMode.ARABIC_ONLY

    fun effectiveShowEnglish(): Boolean =
        showEnglishTranslation &&
            (languageMode == WidgetLanguageMode.ARABIC_BENGALI_ENGLISH ||
                languageMode == WidgetLanguageMode.BENGALI_ENGLISH)
}

data class PersonalContextConfig(
    val routineNote: String = "",
    val preferredSleepHour: Int = 22,
    val preferredWakeHour: Int = 5,
    val focusKeywords: String = "",
)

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
