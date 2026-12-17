package com.example

import com.example.data.local.db.DuaSourceType
import com.example.data.local.db.DuaVerificationStatus
import com.example.data.local.db.VerifiedDuaImporter
import com.example.data.local.db.VerifiedSeedDuas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VerifiedDuaImporterTest {

    @Test
    fun `accepts verified dua with complete source reference and rejects unverified entries`() {
        val json = """
            [
              {
                "id": "valid_taha_114",
                "titleBn": "জ্ঞান বৃদ্ধির দোয়া",
                "titleEn": "Increase in Knowledge",
                "arabicText": "رَبِّ زِدْنِي عِلْمًا",
                "bengaliPronunciation": "রাব্বি যিদনী ‘ইলমা",
                "bengaliMeaning": "হে আমার প্রতিপালক, আমার জ্ঞান বৃদ্ধি করে দিন।",
                "englishTranslation": "My Lord, increase me in knowledge.",
                "sourceReference": "Surah Taha 20:114",
                "category": "Quranic Duas",
                "contextTags": "study,morning",
                "isVerified": true,
                "verificationNote": "Quran 20:114"
              },
              {
                "id": "unverified_fake",
                "arabicText": "test",
                "bengaliMeaning": "test",
                "sourceReference": "",
                "category": "General",
                "isVerified": false
              }
            ]
        """.trimIndent()

        val report = VerifiedDuaImporter.parseAndValidate(json)
        assertNull(report.errorMessage)
        assertEquals(1, report.imported.size)
        assertEquals(1, report.rejectedCount)
        assertEquals("valid_taha_114", report.imported.first().id)
        assertTrue(report.imported.first().isVerified)
        assertEquals(DuaVerificationStatus.VERIFIED, report.imported.first().verificationStatus)
    }

    @Test
    fun `detects and skips duplicates by id and diacritic-normalized arabic text`() {
        val existing = VerifiedSeedDuas.INITIAL_VERIFIED_DUAS
        val sleepDua = existing.first { it.id == "bukhari_6324_sleep" }
        // Remove tashkeel/spaces to simulate subtle duplicate formatting
        val strippedArabic = sleepDua.arabicText.replace(Regex("[\\u064B-\\u065F]"), "")

        val json = """
            [
              {
                "id": "bukhari_6324_sleep",
                "titleBn": "Duplicate ID",
                "arabicText": "${sleepDua.arabicText}",
                "bengaliMeaning": "ডুপ্লিকেট",
                "sourceReference": "Sahih al-Bukhari 6324",
                "category": "Sleep",
                "isVerified": true
              },
              {
                "id": "new_id_same_arabic",
                "titleBn": "Duplicate Arabic",
                "arabicText": "$strippedArabic",
                "bengaliMeaning": "ডুপ্লিকেট আরবি",
                "sourceReference": "Sahih al-Bukhari 6324",
                "category": "Sleep",
                "isVerified": true
              },
              {
                "id": "unique_dhikr_01",
                "titleBn": "সুবহানাল্লাহি ওয়া বিহামদিহি",
                "arabicText": "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ، سُبْحَانَ اللَّهِ الْعَظِيمِ",
                "bengaliMeaning": "আল্লাহর পবিত্রতা ও প্রশংসা, মহান আল্লাহর পবিত্রতা।",
                "sourceReference": "Sahih al-Bukhari 6406",
                "category": "Dhikr",
                "isVerified": true
              }
            ]
        """.trimIndent()

        val report = VerifiedDuaImporter.parseAndValidate(json, existingDuas = existing)
        assertNull(report.errorMessage)
        assertEquals(2, report.duplicateCount)
        assertEquals(1, report.imported.size)
        assertEquals("unique_dhikr_01", report.imported.first().id)
    }

    @Test
    fun `optional unverified import never elevates unverified content to verified status`() {
        val json = """
            [
              {
                "id": "user_note_01",
                "titleBn": "নোট",
                "arabicText": "اللهم اهدنا فيمن هديت",
                "bengaliMeaning": "হে আল্লাহ আমাদের হেদায়েত দিন",
                "sourceReference": "",
                "category": "Personal Notes",
                "isVerified": true
              }
            ]
        """.trimIndent()

        val report = VerifiedDuaImporter.parseAndValidate(
            rawJson = json,
            sourceType = DuaSourceType.USER_ADDED,
            allowUnverifiedImport = true,
        )
        assertEquals(1, report.imported.size)
        assertEquals(1, report.unverifiedCount)
        assertFalse(report.imported.first().isVerified)
        assertEquals(DuaVerificationStatus.UNVERIFIED, report.imported.first().verificationStatus)
    }

    @Test
    fun `rejects malformed json safely`() {
        val report = VerifiedDuaImporter.parseAndValidate("{not valid json")
        assertTrue(report.imported.isEmpty())
        assertTrue(!report.errorMessage.isNullOrBlank())
    }
}
