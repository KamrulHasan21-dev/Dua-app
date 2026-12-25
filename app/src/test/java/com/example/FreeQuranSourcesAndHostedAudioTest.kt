package com.example

import com.example.audio.AyahPlaybackController
import com.example.audio.AyahPlaybackPhase
import com.example.audio.AyahStepCommand
import com.example.audio.BengaliVoiceAudioResult
import com.example.audio.BengaliVoiceChain
import com.example.audio.BengaliVoiceKind
import com.example.audio.BengaliVoiceProvider
import com.example.data.local.prefs.QuranRepeatMode
import com.example.data.local.prefs.VoiceSettings
import com.example.data.remote.sources.BengaliMeaningSource
import com.example.data.remote.sources.BengaliMeaningSourceChain
import com.example.data.remote.sources.BengaliSurahResult
import com.example.data.remote.sources.HostedBengaliAudioProvider
import com.example.data.remote.sources.Mp3QuranSource
import com.example.data.remote.sources.QuranApiAudioEntry
import com.example.data.remote.sources.QuranApiPagesDevSource
import com.example.data.remote.sources.QuranReaderApi
import com.example.data.remote.sources.UmmahApiQuranSource
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class FreeQuranSourcesAndHostedAudioTest {

    @Test
    fun providerChain_withAiVoiceOff_skipsCloudAndDevice_returnsTextOnlyLabel() = runBlocking {
        val cloudCalls = AtomicInteger(0)
        val deviceCalls = AtomicInteger(0)

        val hosted = fakeProvider(BengaliVoiceKind.REAL, "hosted_bn_audio") { _, _, _, _ -> null }
        val realApi = fakeProvider(BengaliVoiceKind.REAL, "real_api") { _, _, _, _ -> null }
        val cloud = fakeProvider(BengaliVoiceKind.CLOUD_TTS, "azure_bn") { _, _, _, _ ->
            cloudCalls.incrementAndGet()
            BengaliVoiceAudioResult(BengaliVoiceKind.CLOUD_TTS, "azure_bn", uri = "https://example.com/c.mp3")
        }
        val device = fakeProvider(BengaliVoiceKind.DEVICE_TTS, "device_tts") { _, _, _, _ ->
            deviceCalls.incrementAndGet()
            BengaliVoiceAudioResult(BengaliVoiceKind.DEVICE_TTS, "device_tts", uri = "https://example.com/d.wav")
        }

        val chain = BengaliVoiceChain(
            providers = listOf(hosted, realApi, cloud, device),
            aiVoiceEnabledProvider = { false },
        )

        val resolved = chain.resolveForAyah(1, 1, "বিসমিল্লাহির রাহমানির রাহিম", 1.0f)
        assertEquals(BengaliVoiceKind.NONE, resolved.kind)
        assertEquals("বাংলা: শুধু লেখা", resolved.kind.labelBn)
        assertEquals(0, cloudCalls.get())
        assertEquals(0, deviceCalls.get())
    }

    @Test
    fun providerChain_withAiVoiceOn_enforcesHostedThenRealApiThenCloudThenDevice() = runBlocking {
        val hosted = fakeProvider(BengaliVoiceKind.REAL, "hosted_bn_audio") { _, ayah, _, _ ->
            if (ayah == 1) BengaliVoiceAudioResult(BengaliVoiceKind.REAL, "hosted_bn_audio", "মুহীউদ্দীন খান • কণ্ঠ: মানব কণ্ঠ", uri = "https://h/001_001.mp3") else null
        }
        val realApi = fakeProvider(BengaliVoiceKind.REAL, "real_api") { _, ayah, _, _ ->
            if (ayah == 2) BengaliVoiceAudioResult(BengaliVoiceKind.REAL, "real_api", "api", uri = "https://a/001_002.mp3") else null
        }
        val cloud = fakeProvider(BengaliVoiceKind.CLOUD_TTS, "azure_bn") { _, ayah, _, _ ->
            if (ayah == 3) BengaliVoiceAudioResult(BengaliVoiceKind.CLOUD_TTS, "azure_bn", "bn-BD-NabanitaNeural", uri = "https://c/001_003.mp3") else null
        }
        val device = fakeProvider(BengaliVoiceKind.DEVICE_TTS, "device_tts") { _, ayah, _, _ ->
            if (ayah == 4) BengaliVoiceAudioResult(BengaliVoiceKind.DEVICE_TTS, "device_tts", "bn-BD", uri = "file:///d.wav") else null
        }

        val chain = BengaliVoiceChain(
            providers = listOf(hosted, realApi, cloud, device),
            aiVoiceEnabledProvider = { true },
        )

        assertEquals("hosted_bn_audio", chain.resolveForAyah(1, 1, "১", 1f).providerId)
        assertEquals("বাংলা: আসল কণ্ঠ", chain.resolveForAyah(1, 1, "১", 1f).kind.labelBn)
        assertEquals("real_api", chain.resolveForAyah(1, 2, "২", 1f).providerId)
        assertEquals("azure_bn", chain.resolveForAyah(1, 3, "৩", 1f).providerId)
        assertEquals("বাংলা: এআই ভয়েস", chain.resolveForAyah(1, 3, "৩", 1f).kind.labelBn)
        assertEquals("device_tts", chain.resolveForAyah(1, 4, "৪", 1f).providerId)
        assertEquals("বাংলা: শুধু লেখা", chain.resolveForAyah(1, 5, "৫", 1f).kind.labelBn)
    }

    @Test
    fun hostedManifestParsing_validatesVersionAndResolvesPaddedUrls() {
        val provider = HostedBengaliAudioProvider(baseUrlProvider = { "" })

        val validJson = """
            {
              "version": 1,
              "voice": "আবদুল্লাহ",
              "translator": "মুহীউদ্দীন খান",
              "pattern": "{base}/bn/{surah3}_{ayah3}.mp3",
              "surahs": { "1": 7, "2": 286 }
            }
        """.trimIndent()
        val manifest = provider.parseManifest(validJson)
        assertNotNull(manifest)
        assertTrue(manifest!!.isValid)
        assertTrue(manifest.hasAyah(1, 7))
        assertFalse(manifest.hasAyah(1, 8))
        assertFalse(manifest.hasAyah(3, 1))
        assertEquals(
            "https://example.com/audio/bn/002_015.mp3",
            manifest.resolveAyahUrl("https://example.com/audio/", 2, 15),
        )
        assertEquals("মুহীউদ্দীন খান • কণ্ঠ: আবদুল্লাহ", manifest.attributionLabelBn())

        val badVersionJson = """{ "version": 2, "pattern": "{base}/{surah3}.mp3", "surahs": {"1": 7} }"""
        assertFalse(provider.parseManifest(badVersionJson)!!.isValid)
    }

    @Test
    fun hostedProvider_emptyBaseUrlSkips_andHeadVerificationCachesAndFallsThrough() = runBlocking {
        // Empty base URL skips cleanly
        val emptyProvider = HostedBengaliAudioProvider(baseUrlProvider = { "   " })
        assertNull(emptyProvider.audioFor(1, 1, "বিসমিল্লাহ", 1f))

        val manifestJson = """
            {
              "version": 1,
              "voice": "মানব কণ্ঠ",
              "translator": "তাইসীরুল কুরআন",
              "pattern": "{base}/bn/{surah3}_{ayah3}.mp3",
              "surahs": { "1": 7 }
            }
        """.trimIndent()
        val manifestRequests = AtomicInteger(0)
        val mockClient = fakeJsonHttpClient { url ->
            if (url.endsWith("/manifest.json")) {
                manifestRequests.incrementAndGet()
                200 to manifestJson
            } else {
                404 to ""
            }
        }
        val headCalls = AtomicInteger(0)
        val provider = HostedBengaliAudioProvider(
            baseUrlProvider = { "https://cdn.my-quran.example/bn" },
            client = mockClient,
            verifyHead = { url ->
                headCalls.incrementAndGet()
                url.endsWith("001_001.mp3")
            },
        )

        val ok1 = provider.audioFor(1, 1, "১", 1f)
        val ok1Cached = provider.audioFor(1, 1, "১", 1f)
        assertNotNull(ok1)
        assertNotNull(ok1Cached)
        assertEquals(BengaliVoiceKind.REAL, ok1!!.kind)
        assertEquals("তাইসীরুল কুরআন • কণ্ঠ: মানব কণ্ঠ", ok1.voiceName)
        assertEquals("https://cdn.my-quran.example/bn/bn/001_001.mp3", ok1.uri)
        assertEquals(1, manifestRequests.get())
        assertEquals(1, headCalls.get())

        // Ayah 2 HEAD fails -> cleanly returns null so chain falls back
        val miss2 = provider.audioFor(1, 2, "২", 1f)
        assertNull(miss2)
    }

    @Test
    fun hostedProvider_detectsQuranJsonAndHtmlWithHelpfulMessage() = runBlocking {
        assertTrue(HostedBengaliAudioProvider.isQuranJsonCatalogHost("https://quran-json.risanb.com"))
        assertTrue(HostedBengaliAudioProvider.isQuranJsonCatalogHost("https://quran-json.risanb.com/"))
        assertFalse(HostedBengaliAudioProvider.isQuranJsonCatalogHost("https://example.com/quran-bn"))

        val provider = HostedBengaliAudioProvider(baseUrlProvider = { "" })
        val res = provider.testServer("https://quran-json.risanb.com")
        assertFalse(res.ok)
        assertTrue(res.messageBn.contains("quran-json.risanb.com"))
        assertTrue(res.messageBn.contains("বাংলা অনুবাদক"))
        assertFalse(res.messageBn.contains("manifest.json অবৈধ"))

        val htmlClient = fakeJsonHttpClient { 200 to "<!doctype html><html><body>Not a manifest</body></html>" }
        val htmlProvider = HostedBengaliAudioProvider(
            baseUrlProvider = { "https://custom.example.com" },
            client = htmlClient,
        )
        val htmlRes = htmlProvider.testServer("https://custom.example.com")
        assertFalse(htmlRes.ok)
        assertTrue(htmlRes.messageBn.contains("manifest.json"))
    }

    @Test
    fun quranJsonRisanbSource_parsesBengaliChapterJsonAndResolvesSlug() = runBlocking {
        val sampleJson = """
            {
              "id": 1,
              "name": "الفاتحة",
              "verses": [
                { "id": 1, "translation": "শুরু করছি আল্লাহর নামে যিনি পরম দয়ালু।" },
                { "id": 2, "translation": "সকল প্রশংসা জগতসমূহের প্রতিপালক আল্লাহর জন্য।" }
              ]
            }
        """.trimIndent()
        val requestedUrls = mutableListOf<String>()
        val client = fakeJsonHttpClient { url ->
            requestedUrls.add(url)
            200 to sampleJson
        }
        val source = com.example.data.remote.sources.QuranJsonRisanbSource(client = client)
        val parsed = source.fetchSurah(1, "rj:bn-rwwad")
        assertNotNull(parsed)
        assertEquals("rj:bn-rwwad", parsed!!.editionId)
        assertEquals("quran-json", parsed.providerName)
        assertEquals(2, parsed.textByAyah.size)
        assertEquals("শুরু করছি আল্লাহর নামে যিনি পরম দয়ালু।", parsed.textByAyah[1])
        assertTrue(parsed.audioUrlByAyah.isEmpty())
        assertEquals(
            "https://quran-json.risanb.com/translations/bn-rwwad/chapters/1.json",
            requestedUrls.first(),
        )
    }

    @Test
    fun quranApiAudioParsing_prefersOriginalUrlOverGithubPagesUrl() {
        val source = QuranApiPagesDevSource()
        val json = """
            {
              "1": {
                "reciter": "Mishary Rashid Alafasy",
                "url": "https://the-quran-project.github.io/Quran-Audio/Data/1/1_1.mp3",
                "originalUrl": "https://everyayah.com/data/Alafasy_128kbps/001001.mp3"
              },
              "2": {
                "reciter": "Abu Bakr Al Shatri",
                "url": "https://the-quran-project.github.io/Quran-Audio/Data/2/1_1.mp3",
                "originalUrl": ""
              },
              "5": {
                "reciter": "Hani Ar Rifai",
                "url": "https://github.example/5/1_1.mp3",
                "originalUrl": "https://everyayah.com/data/Hani_Rifai_192kbps/001001.mp3"
              }
            }
        """.trimIndent()
        val parsed = source.parseAyahAudioJson(json)
        assertEquals(3, parsed.size)
        assertEquals(
            listOf(
                "https://everyayah.com/data/Alafasy_128kbps/001001.mp3",
                "https://the-quran-project.github.io/Quran-Audio/Data/1/1_1.mp3",
            ),
            parsed["1"]!!.preferredUrls(),
        )
        assertEquals(
            listOf("https://the-quran-project.github.io/Quran-Audio/Data/2/1_1.mp3"),
            parsed["2"]!!.preferredUrls(),
        )
        assertEquals("5", QuranApiPagesDevSource.mapReciterEditionToQuranApiKey("ar.haniarrifai"))
        assertEquals(
            listOf("https://everyayah.com/data/Hani_Rifai_192kbps/001001.mp3", "https://github.example/5/1_1.mp3"),
            parsed["5"]!!.preferredUrls(),
        )
        assertEquals(
            listOf("https://only-url.example/1.mp3"),
            QuranApiAudioEntry(reciter = "X", url = "https://only-url.example/1.mp3", originalUrl = null).preferredUrls(),
        )
    }

    @Test
    fun quranApiAndUmmahApiTextParsing_handlesAllDocumentedShapes() {
        val quranApi = QuranApiPagesDevSource()
        val versesShape = """
            {
              "surahNo": 1,
              "verses": [
                { "ayahNo": 1, "arabic1": "بِسْمِ اللَّهِ", "bengali": "শুরু করছি আল্লাহর নামে", "english": "In the name of Allah" }
              ]
            }
        """.trimIndent()
        val parsedVerses = quranApi.parseChapterToAyahs(versesShape, 1)
        assertEquals(1, parsedVerses.size)
        assertEquals("শুরু করছি আল্লাহর নামে", parsedVerses[0].bengaliText)

        val parallelShape = """
            {
              "surahNo": 1,
              "arabic1": ["بِسْمِ اللَّهِ", "الْحَمْدُ لِلَّهِ"],
              "bengali": ["প্রথম আয়াত", "দ্বিতীয় আয়াত"],
              "english": ["First", "Second"]
            }
        """.trimIndent()
        val parsedParallel = quranApi.parseChapterToAyahs(parallelShape, 1)
        assertEquals(2, parsedParallel.size)
        assertEquals("দ্বিতীয় আয়াত", parsedParallel[1].bengaliText)

        val ummah = UmmahApiQuranSource()
        val ummahJson = """
            {
              "data": {
                "number": 1,
                "ayahs": [
                  { "number": 1, "numberInSurah": 1, "text": "بِسْمِ اللَّهِ", "translation": "উম্মাহ এপিআই বাংলা", "juz": 1, "page": 1 }
                ]
              }
            }
        """.trimIndent()
        val parsedUmmah = ummah.parseSurahResponse(ummahJson, 1)
        assertEquals(1, parsedUmmah.size)
        assertEquals("উম্মাহ এপিআই বাংলা", parsedUmmah[0].bengaliText)
        assertTrue(parsedUmmah[0].sourceName.contains("UmmahAPI"))
    }

    @Test
    fun quranReaderApi_fallsBackFromAlQuranCloudToQuranApiToUmmahApi() = runBlocking {
        val ummahJson = """
            {
              "data": {
                "number": 1,
                "ayahs": [
                  { "number": 1, "numberInSurah": 1, "text": "بِسْمِ اللَّهِ", "translation": "উম্মাহ বাংলা" }
                ]
              }
            }
        """.trimIndent()
        val qapiJson = """
            {
              "surahNo": 1,
              "arabic1": ["بِسْمِ اللَّهِ"],
              "bengali": ["কুরআন এপিআই বাংলা"],
              "english": ["Quran API English"]
            }
        """.trimIndent()

        // Fail alquran.cloud -> succeeds on Quran API
        val clientQapi = fakeJsonHttpClient { url ->
            when {
                url.contains("api.alquran.cloud") -> 500 to ""
                url.contains("quranapi.pages.dev") -> 200 to qapiJson
                else -> 500 to ""
            }
        }
        val api1 = QuranReaderApi(
            client = clientQapi,
            quranApiSource = QuranApiPagesDevSource(client = clientQapi),
            ummahApiQuranSource = UmmahApiQuranSource(client = clientQapi),
        )
        val res1 = api1.fetchSurah(1)
        assertEquals("কুরআন এপিআই বাংলা", res1.first().bengaliText)

        // Fail alquran.cloud & Quran API -> succeeds on UmmahAPI
        val clientUmmah = fakeJsonHttpClient { url ->
            when {
                url.contains("api.alquran.cloud") -> 500 to ""
                url.contains("quranapi.pages.dev") -> 404 to ""
                url.contains("ummahapi.com") -> 200 to ummahJson
                else -> 500 to ""
            }
        }
        val api2 = QuranReaderApi(
            client = clientUmmah,
            quranApiSource = QuranApiPagesDevSource(client = clientUmmah),
            ummahApiQuranSource = UmmahApiQuranSource(client = clientUmmah),
        )
        val res2 = api2.fetchSurah(1)
        assertEquals("উম্মাহ বাংলা", res2.first().bengaliText)

        // Also verify BengaliMeaningSourceChain honors order
        val chain = BengaliMeaningSourceChain(
            sources = listOf(
                fakeMeaningSource("Al Quran Cloud", null),
                fakeMeaningSource("Quran API", BengaliSurahResult(1, mapOf(1 to "বাংলা ১"), emptyMap(), "অনুবাদ", "Quran API", "qapi:bengali")),
                fakeMeaningSource("UmmahAPI", BengaliSurahResult(1, mapOf(1 to "বাংলা ২"), emptyMap(), "অনুবাদ", "UmmahAPI", "ummah:bengali")),
            ),
        )
        assertEquals("Quran API", chain.fetchBestForSurah(1, "bn.bengali")!!.providerName)
    }

    @Test
    fun mp3QuranMergeParser_mergesBengaliLabelsAndBuildsSurahUrl() {
        val source = Mp3QuranSource()
        val arJson = """
            {
              "reciters": [
                { "id": "10", "name": "مشاري العفاسي", "Server": "https://server8.mp3quran.net/afs/" }
              ]
            }
        """.trimIndent()
        val bnJson = """
            {
              "reciters": [
                { "id": "10", "name": "মিশারি রশিদ আল-আফাসি", "Server": "https://server8.mp3quran.net/afs/" }
              ]
            }
        """.trimIndent()
        val merged = source.parseAndMerge(arJson, bnJson)
        assertEquals(1, merged.size)
        assertEquals("মিশারি রশিদ আল-আফাসি", merged[0].displayLabel)
        assertEquals("https://server8.mp3quran.net/afs/001.mp3", merged[0].buildSurahUrl(1))
        assertEquals("https://server8.mp3quran.net/afs/114.mp3", merged[0].buildSurahUrl(114))
    }

    @Test
    fun textOnlyMode_neverSkipsBengaliStepAndDefaultsAiVoiceOff() {
        val defaults = VoiceSettings()
        assertFalse("AI voice last-resort toggle must default OFF", defaults.quranAiVoiceEnabled)
        assertEquals("", defaults.hostedBengaliAudioBaseUrl)
        assertFalse(defaults.mp3QuranFullSurahMode)

        val controller = AyahPlaybackController()
        val start = controller.configure(
            ayahNumbers = listOf(1, 2),
            startIndex = 0,
            withBengali = true,
            repeatMode = QuranRepeatMode.NONE,
            gapMs = 400L,
            hasBengaliAudioForIndex = { false }, // even with ZERO audio
        )
        assertTrue(start is AyahStepCommand.PlayArabic)
        val afterArabic = controller.onArabicCompleted()
        assertTrue(afterArabic is AyahStepCommand.WaitGap)
        val afterGap = controller.onGapCompleted()
        assertTrue(afterGap is AyahStepCommand.PlayBengali)
        assertEquals(AyahPlaybackPhase.BENGALI, controller.phase)
        assertEquals("বাংলা: শুধু লেখা", BengaliVoiceKind.NONE.labelBn)
        assertEquals(2_000L, AyahPlaybackController.computeTextHoldDurationMs("অল্প"))
        assertEquals(6_000L, AyahPlaybackController.computeTextHoldDurationMs("ক".repeat(100)))
        assertEquals(12_000L, AyahPlaybackController.computeTextHoldDurationMs("ক".repeat(400)))
    }

    private fun fakeProvider(
        kind: BengaliVoiceKind,
        id: String,
        resolver: suspend (Int, Int, String, Float) -> BengaliVoiceAudioResult?,
    ): BengaliVoiceProvider = object : BengaliVoiceProvider {
        override val kind: BengaliVoiceKind = kind
        override val providerId: String = id
        override suspend fun audioFor(surah: Int, ayah: Int, text: String, speed: Float): BengaliVoiceAudioResult? =
            resolver(surah, ayah, text, speed)
    }

    private fun fakeMeaningSource(name: String, result: BengaliSurahResult?): BengaliMeaningSource =
        object : BengaliMeaningSource {
            override val providerName: String = name
            override suspend fun fetchSurah(surahNumber: Int, preferredEditionId: String?): BengaliSurahResult? = result
        }

    private fun fakeJsonHttpClient(handler: (String) -> Pair<Int, String>): OkHttpClient {
        val interceptor = Interceptor { chain ->
            val url = chain.request().url.toString()
            val (code, body) = handler(url)
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code in 200..299) "OK" else "ERR")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }
        return OkHttpClient.Builder().addInterceptor(interceptor).build()
    }
}
