package com.example

import com.example.data.local.db.VerifiedDuaImporter
import org.junit.Assert.assertEquals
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
    }

    @Test
    fun `rejects malformed json safely`() {
        val report = VerifiedDuaImporter.parseAndValidate("{not valid json")
        assertTrue(report.imported.isEmpty())
        assertTrue(!report.errorMessage.isNullOrBlank())
    }
}
