package com.example.domain.recommendation

import com.example.data.local.db.DuaEntity
import com.example.domain.model.ContextTimeSlot
import com.example.domain.model.TimeSceneActionType
import com.example.domain.model.TimeSceneSource
import com.example.domain.model.TimeSceneState
import com.example.domain.model.TimeSceneSuggestion
import java.util.Calendar
import java.util.Locale

/**
 * Deterministic, offline-first time scene engine.
 * Uses the device's local clock to classify MORNING / AFTERNOON / EVENING / NIGHT
 * and builds authentic, actionable Bengali suggestions whenever AI is unavailable.
 */
class LocalTimeSceneEngine {

    fun buildLocalScene(
        verifiedDuas: List<DuaEntity>,
        calendar: Calendar = Calendar.getInstance(),
        fallbackNoteBn: String? = null,
    ): TimeSceneState {
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val minute = calendar.get(Calendar.MINUTE)
        val isFriday = calendar.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
        val scene = ContextTimeSlot.fromHour(hour)
        val formattedTime = formatLocalTimeBn(hour, minute)
        val pool = verifiedDuas.filter { it.isEffectivelyVerified }

        val headlineBn = when (scene) {
            ContextTimeSlot.MORNING -> "শুভ সকাল — জেগে ওঠার সময়"
            ContextTimeSlot.AFTERNOON -> if (isFriday) {
                "জুমাবার — দোয়া ও দরুদের সময়"
            } else {
                "শুভ অপরাহ্ণ — দোয়ার সময়"
            }
            ContextTimeSlot.EVENING -> "শুভ সন্ধ্যা — যিকিরের সময়"
            ContextTimeSlot.NIGHT -> "শুভ রাত্রি — বিশ্রাম ও দোয়ার সময়"
        }

        val summaryBn = when (scene) {
            ContextTimeSlot.MORNING ->
                "নতুন সকাল শুরু হয়েছে। জেগে উঠে আল্লাহর শোকর আদায় করুন ও সকালের দোয়া দিয়ে দিন শুরু করুন।"
            ContextTimeSlot.AFTERNOON -> if (isFriday) {
                "পবিত্র জুমাবারের বরকতময় দুপুর ও বিকেল। আন্তরিক দোয়া, যিকির ও কুরআন পাঠে মনোনিবেশ করুন।"
            } else {
                "দিনের ব্যস্ত সময়ে একটু বিরতি নিন এবং কল্যাণ, বরকত ও প্রশান্তির জন্য দোয়া করুন।"
            }
            ContextTimeSlot.EVENING ->
                "দিন শেষে সন্ধ্যার প্রশান্ত সময়। পরিবার ও নিজের সুরক্ষার জন্য সন্ধ্যার যিকির পড়ুন।"
            ContextTimeSlot.NIGHT ->
                "বিশ্রামের আগে দিনের সব কাজের জন্য কৃতজ্ঞতা জানান, ক্ষমা প্রার্থনা করুন ও ঘুমের দোয়া পড়ুন।"
        }

        val suggestions = buildSuggestionsForScene(scene, isFriday, pool)
        val recommendedDuaId = suggestions.firstOrNull { !it.duaId.isNullOrBlank() }?.duaId
            ?: resolveDuaForScene(pool, scene, isFriday)?.id

        return TimeSceneState(
            scene = scene,
            source = TimeSceneSource.LOCAL,
            headlineBn = headlineBn,
            summaryBn = summaryBn,
            formattedLocalTime = formattedTime,
            suggestions = suggestions,
            updatedAtMs = calendar.timeInMillis,
            fallbackNoteBn = fallbackNoteBn,
            recommendedDuaId = recommendedDuaId,
        )
    }

    private fun buildSuggestionsForScene(
        scene: ContextTimeSlot,
        isFriday: Boolean,
        verifiedDuas: List<DuaEntity>,
    ): List<TimeSceneSuggestion> = when (scene) {
        ContextTimeSlot.MORNING -> {
            val wakeOrMorningDua = findBestDua(
                verifiedDuas,
                preferredTags = listOf("waking", "morning", "fajr", "dhikr"),
                preferredKeywords = listOf("ঘুম থেকে", "সকাল", "waking", "morning"),
            )
            listOf(
                TimeSceneSuggestion(
                    id = "local_morning_wake",
                    titleBn = "জেগে ওঠা ও সকালের দোয়া",
                    subtitleBn = wakeOrMorningDua?.titleBn?.ifBlank { "সকালের বরকতময় দোয়া পড়ুন" }
                        ?: "ঘুম থেকে ওঠার শোকরিয়ার দোয়া পড়ুন",
                    actionType = if (wakeOrMorningDua != null) TimeSceneActionType.OPEN_DUA else TimeSceneActionType.OPEN_LIBRARY,
                    duaId = wakeOrMorningDua?.id,
                    iconKey = "wake",
                ),
                TimeSceneSuggestion(
                    id = "local_morning_quran",
                    titleBn = "সকালের কুরআন তেলাওয়াত",
                    subtitleBn = "বরকতময় দিন শুরু করতে কয়েকটি আয়াত পড়ুন",
                    actionType = TimeSceneActionType.OPEN_QURAN,
                    iconKey = "quran",
                ),
                TimeSceneSuggestion(
                    id = "local_morning_plan",
                    titleBn = "আজকের দোয়া বেছে নিন",
                    subtitleBn = "দৈনন্দিন দোয়ার তালিকা থেকে প্রিয় দোয়া খুলুন",
                    actionType = TimeSceneActionType.OPEN_LIBRARY,
                    iconKey = "library",
                ),
            )
        }

        ContextTimeSlot.AFTERNOON -> {
            val afternoonDua = findBestDua(
                verifiedDuas,
                preferredTags = if (isFriday) {
                    listOf("friday", "afternoon", "dhikr", "gratitude")
                } else {
                    listOf("afternoon", "dhikr", "work", "study", "rizq", "forgiveness")
                },
                preferredKeywords = if (isFriday) {
                    listOf("জুমা", "দরুদ", "friday", "ক্ষমা")
                } else {
                    listOf("রিজিক", "কাজ", "পড়া", "দুপুর", "বিকেল", "afternoon", "dhikr")
                },
            )
            listOf(
                TimeSceneSuggestion(
                    id = "local_afternoon_dua",
                    titleBn = if (isFriday) "জুমাবারের বিশেষ দোয়া" else "দুপুর ও বিকেলের দোয়া",
                    subtitleBn = afternoonDua?.titleBn?.ifBlank { "কল্যাণ ও প্রশান্তির দোয়া পড়ুন" }
                        ?: "ব্যস্ত সময়ের মাঝে আল্লাহর কাছে দোয়া করুন",
                    actionType = if (afternoonDua != null) TimeSceneActionType.OPEN_DUA else TimeSceneActionType.OPEN_LIBRARY,
                    duaId = afternoonDua?.id,
                    iconKey = "dua",
                ),
                TimeSceneSuggestion(
                    id = "local_afternoon_ai",
                    titleBn = "প্রসঙ্গ অনুযায়ী দোয়া চান",
                    subtitleBn = "আপনার বর্তমান অবস্থা লিখে AI-এর পরামর্শ নিন",
                    actionType = TimeSceneActionType.OPEN_AI_CHAT,
                    iconKey = "ai",
                ),
                TimeSceneSuggestion(
                    id = "local_afternoon_library",
                    titleBn = "ছোট যিকির ও দোয়া",
                    subtitleBn = "দোয়া লাইব্রেরি থেকে সংক্ষিপ্ত দোয়া দেখুন",
                    actionType = TimeSceneActionType.OPEN_LIBRARY,
                    iconKey = "library",
                ),
            )
        }

        ContextTimeSlot.EVENING -> {
            val eveningDua = findBestDua(
                verifiedDuas,
                preferredTags = listOf("evening", "protection", "gratitude", "family"),
                preferredKeywords = listOf("সন্ধ্যা", "সুরক্ষা", "পরিবার", "evening", "protection"),
            )
            listOf(
                TimeSceneSuggestion(
                    id = "local_evening_dua",
                    titleBn = "সন্ধ্যার যিকির ও সুরক্ষা",
                    subtitleBn = eveningDua?.titleBn?.ifBlank { "সন্ধ্যার দোয়া দিয়ে প্রশান্তি পান" }
                        ?: "দিন শেষে আল্লাহর সুরক্ষা প্রার্থনা করুন",
                    actionType = if (eveningDua != null) TimeSceneActionType.OPEN_DUA else TimeSceneActionType.OPEN_LIBRARY,
                    duaId = eveningDua?.id,
                    iconKey = "evening",
                ),
                TimeSceneSuggestion(
                    id = "local_evening_quran",
                    titleBn = "সন্ধ্যার কুরআন পাঠ",
                    subtitleBn = "মন শান্ত রাখতে কুরআন তেলাওয়াত শুনুন বা পড়ুন",
                    actionType = TimeSceneActionType.OPEN_QURAN,
                    iconKey = "quran",
                ),
                TimeSceneSuggestion(
                    id = "local_evening_family",
                    titleBn = "পরিবার ও কৃতজ্ঞতার দোয়া",
                    subtitleBn = "আপনজনদের কল্যাণের জন্য দোয়া খুঁজুন",
                    actionType = TimeSceneActionType.OPEN_LIBRARY,
                    iconKey = "library",
                ),
            )
        }

        ContextTimeSlot.NIGHT -> {
            val nightDua = findBestDua(
                verifiedDuas,
                preferredTags = listOf("sleep", "bedtime", "night", "forgiveness", "istighfar"),
                preferredKeywords = listOf("ঘুম", "রাত", "ক্ষমা", "তাওবা", "sleep", "night"),
            )
            listOf(
                TimeSceneSuggestion(
                    id = "local_night_sleep",
                    titleBn = "ঘুমানোর আগের দোয়া",
                    subtitleBn = nightDua?.titleBn?.ifBlank { "রাতের সুরক্ষা ও ঘুমের দোয়া পড়ুন" }
                        ?: "নিরাপদ ঘুমের জন্য দোয়া পড়ে বিশ্রাম নিন",
                    actionType = if (nightDua != null) TimeSceneActionType.OPEN_DUA else TimeSceneActionType.OPEN_LIBRARY,
                    duaId = nightDua?.id,
                    iconKey = "sleep",
                ),
                TimeSceneSuggestion(
                    id = "local_night_quran",
                    titleBn = "রাতের প্রশান্তিময় তেলাওয়াত",
                    subtitleBn = "ঘুমানোর আগে শান্তভাবে কুরআন পাঠ করুন",
                    actionType = TimeSceneActionType.OPEN_QURAN,
                    iconKey = "quran",
                ),
                TimeSceneSuggestion(
                    id = "local_night_istighfar",
                    titleBn = "তাওবা ও ইস্তিগফার",
                    subtitleBn = "দিন শেষে ক্ষমা প্রার্থনার দোয়া দেখুন",
                    actionType = TimeSceneActionType.OPEN_LIBRARY,
                    iconKey = "dua",
                ),
            )
        }
    }

    fun resolveDuaForScene(
        verifiedDuas: List<DuaEntity>,
        scene: ContextTimeSlot,
        isFriday: Boolean = false,
    ): DuaEntity? {
        val pool = verifiedDuas.filter { it.isEffectivelyVerified }
        if (pool.isEmpty()) return null
        return when (scene) {
            ContextTimeSlot.MORNING -> findBestDua(
                pool,
                preferredTags = listOf("waking", "morning", "fajr", "dhikr"),
                preferredKeywords = listOf("ঘুম থেকে", "সকাল", "waking", "morning"),
            )
            ContextTimeSlot.AFTERNOON -> findBestDua(
                pool,
                preferredTags = if (isFriday) {
                    listOf("friday", "afternoon", "dhikr", "gratitude")
                } else {
                    listOf("afternoon", "dhikr", "work", "study", "rizq", "forgiveness")
                },
                preferredKeywords = if (isFriday) {
                    listOf("জুমা", "দরুদ", "friday", "ক্ষমা")
                } else {
                    listOf("রিজিক", "কাজ", "পড়া", "দুপুর", "বিকেল", "afternoon", "dhikr")
                },
            )
            ContextTimeSlot.EVENING -> findBestDua(
                pool,
                preferredTags = listOf("evening", "protection", "gratitude", "family"),
                preferredKeywords = listOf("সন্ধ্যা", "সুরক্ষা", "পরিবার", "evening", "protection"),
            )
            ContextTimeSlot.NIGHT -> findBestDua(
                pool,
                preferredTags = listOf("sleep", "bedtime", "night", "forgiveness", "istighfar"),
                preferredKeywords = listOf("ঘুম", "রাত", "ক্ষমা", "তাওবা", "sleep", "night"),
            )
        }
    }

    private fun findBestDua(
        duas: List<DuaEntity>,
        preferredTags: List<String>,
        preferredKeywords: List<String>,
    ): DuaEntity? {
        if (duas.isEmpty()) return null
        return duas.maxByOrNull { dua ->
            val tags = dua.tagSet()
            var score = 0
            preferredTags.forEachIndexed { idx, tag ->
                if (tags.contains(tag)) score += (preferredTags.size - idx) * 4
            }
            val haystack = "${dua.titleBn} ${dua.titleEn} ${dua.category}".lowercase(Locale.ROOT)
            preferredKeywords.forEachIndexed { idx, kw ->
                if (haystack.contains(kw.lowercase(Locale.ROOT))) score += (preferredKeywords.size - idx) * 2
            }
            if (dua.isFavorite) score += 1
            score
        }?.takeIf { candidate ->
            val tags = candidate.tagSet()
            val haystack = "${candidate.titleBn} ${candidate.titleEn} ${candidate.category}".lowercase(Locale.ROOT)
            preferredTags.any { tags.contains(it) } ||
                preferredKeywords.any { haystack.contains(it.lowercase(Locale.ROOT)) }
        } ?: duas.firstOrNull()
    }

    companion object {
        fun formatDayOfWeekBn(dayOfWeek: Int): String = when (dayOfWeek) {
            Calendar.SUNDAY -> "রবিবার"
            Calendar.MONDAY -> "সোমবার"
            Calendar.TUESDAY -> "মঙ্গলবার"
            Calendar.WEDNESDAY -> "বুধবার"
            Calendar.THURSDAY -> "বৃহস্পতিবার"
            Calendar.FRIDAY -> "শুক্রবার (জুমাবার)"
            Calendar.SATURDAY -> "শনিবার"
            else -> ""
        }

        fun formatLocalTimeBn(hourOfDay: Int, minuteOfHour: Int): String {
            val hour12 = when (val h = hourOfDay % 12) {
                0 -> 12
                else -> h
            }
            val periodBn = when (hourOfDay) {
                in 5..11 -> "সকাল"
                in 12..15 -> "দুপুর"
                in 16..17 -> "বিকেল"
                in 18..20 -> "সন্ধ্যা"
                else -> "রাত"
            }
            val minPadded = minuteOfHour.toString().padStart(2, '0')
            return "$periodBn ${toBengaliDigits("$hour12:$minPadded")}"
        }

        private fun toBengaliDigits(input: String): String {
            val map = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
            val sb = StringBuilder(input.length)
            for (ch in input) {
                if (ch in '0'..'9') sb.append(map[ch - '0']) else sb.append(ch)
            }
            return sb.toString()
        }
    }
}
