package com.example

import com.example.audio.AyahPlaybackController
import com.example.audio.AzureCloudBengaliVoiceProvider
import com.example.audio.BengaliVoiceAudioResult
import com.example.audio.BengaliVoiceCache
import com.example.audio.BengaliVoiceChain
import com.example.audio.BengaliVoiceKind
import com.example.audio.BengaliVoiceProvider
import com.example.audio.BengaliVoiceSingleFlight
import com.example.audio.DeviceTtsBengaliVoiceProvider
import com.example.audio.DeviceTtsEngineAdapter
import com.example.data.local.db.DuaAudioType
import com.example.data.local.prefs.BengaliCloudVoiceSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class BengaliVoiceProviderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun providerChain_enforcesOrderPerAyah_realThenCloudThenDeviceThenNone() = runBlocking {
        val f1 = tempFolder.newFile("a1_real.mp3").apply { writeText("real") }
        val f2 = tempFolder.newFile("a2_cloud.mp3").apply { writeText("cloud") }
        val f3 = tempFolder.newFile("a3_device.wav").apply { writeText("device") }

        val realProvider = fakeProvider(BengaliVoiceKind.REAL, "real_api") { _, ayah, _, _ ->
            if (ayah == 1) BengaliVoiceAudioResult(BengaliVoiceKind.REAL, "real_api", "bn-real", file = f1, sizeBytes = f1.length())
            else null
        }
        val cloudProvider = fakeProvider(BengaliVoiceKind.CLOUD_TTS, "azure_cloud") { _, ayah, _, _ ->
            if (ayah == 2) BengaliVoiceAudioResult(BengaliVoiceKind.CLOUD_TTS, "azure_cloud", "bn-BD-NabanitaNeural", file = f2, sizeBytes = f2.length())
            else null
        }
        val deviceProvider = fakeProvider(BengaliVoiceKind.DEVICE_TTS, "device_tts") { _, ayah, _, _ ->
            if (ayah == 3) BengaliVoiceAudioResult(BengaliVoiceKind.DEVICE_TTS, "device_tts", "bn-BD", file = f3, sizeBytes = f3.length())
            else null
        }

        val chain = BengaliVoiceChain(listOf(realProvider, cloudProvider, deviceProvider))

        val r1 = chain.resolveForAyah(1, 1, "বিসমিল্লাহ", 1.0f)
        val r2 = chain.resolveForAyah(1, 2, "আলহামদুলিল্লাহ", 1.0f)
        val r3 = chain.resolveForAyah(1, 3, "আর রাহমানির রাহিম", 1.0f)
        val r4 = chain.resolveForAyah(1, 4, "মালিকি ইয়াওমিদ্দিন", 1.0f)

        assertEquals(BengaliVoiceKind.REAL, r1.kind)
        assertEquals("বাংলা: আসল কণ্ঠ", r1.kind.labelBn)

        assertEquals(BengaliVoiceKind.CLOUD_TTS, r2.kind)
        assertEquals("বাংলা: এআই ভয়েস", r2.kind.labelBn)
        assertTrue(r2.kind.isAiVoice)

        assertEquals(BengaliVoiceKind.DEVICE_TTS, r3.kind)
        assertEquals("বাংলা: এআই ভয়েস", r3.kind.labelBn)
        assertTrue(r3.kind.isAiVoice)

        assertEquals(BengaliVoiceKind.NONE, r4.kind)
        assertEquals("বাংলা: শুধু লেখা", r4.kind.labelBn)
        assertFalse(r4.hasPlayableAudio)
        assertTrue(r4.reason.contains("real_api"))
        assertTrue(r4.reason.contains("azure_cloud"))
        assertTrue(r4.reason.contains("device_tts"))
    }

    @Test
    fun singleFlight_concurrentPrefetchAndCurrentAyah_invokesProducerOnceAndReturnsSameFile() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val singleFlight = BengaliVoiceSingleFlight(scope)
            val target = File(tempFolder.root, "bn_s1_a1_azure_nabanita_1p0.mp3")
            val calls = AtomicInteger(0)

            val results = (1..2).map {
                async {
                    singleFlight.getOrCreate(target.name, target) {
                        calls.incrementAndGet()
                        delay(250L) // Longer than the old buggy 180 ms wait
                        target.writeBytes(byteArrayOf(1, 2, 3, 4))
                        target
                    }
                }
            }.awaitAll()

            assertEquals("Producer must run exactly once for concurrent requests", 1, calls.get())
            assertNotNull(results[0])
            assertNotNull(results[1])
            assertEquals(target.absolutePath, results[0]!!.absolutePath)
            assertEquals(target.absolutePath, results[1]!!.absolutePath)
            assertEquals(0, singleFlight.activeCount())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun textHoldDuration_scalesProportionalAndClampsTo2to12Seconds() {
        assertEquals(2_000L, BengaliVoiceCache.computeTextHoldDurationMs(""))
        assertEquals(2_000L, BengaliVoiceCache.computeTextHoldDurationMs("অল্প"))
        assertEquals(6_000L, BengaliVoiceCache.computeTextHoldDurationMs("ক".repeat(100)))
        assertEquals(12_000L, BengaliVoiceCache.computeTextHoldDurationMs("ক".repeat(500)))
        assertEquals(
            BengaliVoiceCache.computeTextHoldDurationMs("ক".repeat(80)),
            AyahPlaybackController.computeTextHoldDurationMs("ক".repeat(80)),
        )
    }

    @Test
    fun allProvidersFail_returnsNoneWithExactProbeFailureReasons_neverSilentlySkips() = runBlocking {
        val chain = BengaliVoiceChain(
            listOf(
                fakeProvider(BengaliVoiceKind.REAL, "real_api", "HEAD 404") { _, _, _, _ -> null },
                fakeProvider(BengaliVoiceKind.CLOUD_TTS, "azure_cloud", "ক্লাউড ভয়েস কী দেওয়া হয়নি") { _, _, _, _ -> null },
                fakeProvider(BengaliVoiceKind.DEVICE_TTS, "device_tts", "LANG_MISSING_DATA") { _, _, _, _ -> null },
            ),
        )
        val probe = chain.probeChain()
        assertFalse(probe.ok)
        assertEquals(BengaliVoiceKind.NONE, probe.kind)
        assertEquals(3, probe.failureDetails.size)
        assertTrue(probe.failureDetails.any { it.contains("HEAD 404") })
        assertTrue(probe.failureDetails.any { it.contains("ক্লাউড ভয়েস কী দেওয়া হয়নি") })
        assertTrue(probe.failureDetails.any { it.contains("LANG_MISSING_DATA") })
    }

    @Test
    fun deviceTtsProvider_checksSetLanguageReturnCode_rejectsMissingData_andCachesProbe() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val singleFlight = BengaliVoiceSingleFlight(scope)
            val probeLangCalls = AtomicInteger(0)
            val synthCalls = AtomicInteger(0)

            val missingAdapter = object : DeviceTtsEngineAdapter {
                override val isReady: Boolean = true
                override val engineName: String = "fake.tts"
                override fun setLanguageCode(languageTag: String): Int {
                    probeLangCalls.incrementAndGet()
                    return -1 // TextToSpeech.LANG_MISSING_DATA
                }
                override suspend fun synthesizeToFile(text: String, languageTag: String, speed: Float, outFile: File): Boolean {
                    synthCalls.incrementAndGet()
                    return true
                }
            }

            val missingProvider = DeviceTtsBengaliVoiceProvider(
                cacheDirProvider = { tempFolder.root },
                adapterProvider = { missingAdapter },
                singleFlight = singleFlight,
            )
            assertNull(missingProvider.audioFor(1, 1, "বিসমিল্লাহ", 1.0f))
            assertEquals("Must not synthesize when LANG_MISSING_DATA", 0, synthCalls.get())
            assertTrue(missingProvider.checkAvailabilityReason()!!.contains("LANG_MISSING_DATA"))
            assertEquals("Probe must be cached across calls", 2, probeLangCalls.get())

            // Now test bn-BD missing -> bn-IN available + 1s probe synthesis succeeds and caches
            val fallbackLangCalls = AtomicInteger(0)
            val fallbackSynthCalls = AtomicInteger(0)
            val fallbackAdapter = object : DeviceTtsEngineAdapter {
                override val isReady: Boolean = true
                override val engineName: String = "google.tts"
                override fun setLanguageCode(languageTag: String): Int {
                    fallbackLangCalls.incrementAndGet()
                    return if (languageTag == "bn-BD") -1 else 0 // LANG_AVAILABLE for bn-IN
                }
                override suspend fun synthesizeToFile(text: String, languageTag: String, speed: Float, outFile: File): Boolean {
                    fallbackSynthCalls.incrementAndGet()
                    outFile.writeBytes(byteArrayOf(82, 73, 70, 70))
                    return true
                }
            }
            val okProvider = DeviceTtsBengaliVoiceProvider(
                cacheDirProvider = { tempFolder.root },
                adapterProvider = { fallbackAdapter },
                singleFlight = singleFlight,
            )
            val first = okProvider.audioFor(1, 1, "বিসমিল্লাহ", 1.0f)
            val second = okProvider.audioFor(1, 2, "আলহামদুলিল্লাহ", 1.0f)

            assertNotNull(first)
            assertNotNull(second)
            assertEquals(BengaliVoiceKind.DEVICE_TTS, first!!.kind)
            assertEquals("bn-IN", first.voiceName)
            assertEquals("setLanguage must only run during the single cached probe", 2, fallbackLangCalls.get())
            assertEquals("1 probe + 2 ayah syntheses", 3, fallbackSynthCalls.get())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun deviceTtsProvider_doesNotAssumeAvailableBeforeReady() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val notReadyAdapter = object : DeviceTtsEngineAdapter {
                override val isReady: Boolean = false
                override val engineName: String = "google.tts"
                override fun setLanguageCode(languageTag: String): Int = 0
                override suspend fun synthesizeToFile(text: String, languageTag: String, speed: Float, outFile: File): Boolean = true
            }
            val provider = DeviceTtsBengaliVoiceProvider(
                cacheDirProvider = { tempFolder.root },
                adapterProvider = { notReadyAdapter },
                singleFlight = BengaliVoiceSingleFlight(scope),
            )
            assertNull(provider.audioFor(1, 1, "বিসমিল্লাহ", 1.0f))
            assertNull(provider.getCachedProbe())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun azureSsmlAndRegionSanitization_escapeXmlAndValidateRegion() {
        val ssml = AzureCloudBengaliVoiceProvider.buildSsml(
            voiceName = "bn-BD-NabanitaNeural",
            text = "আল্লাহ <মহান> & 'দয়ালু'",
            speed = 1.2f,
        )
        assertTrue(ssml.contains("rate='+20%'"))
        assertTrue(ssml.contains("&lt;মহান&gt; &amp; &apos;দয়ালু&apos;"))

        assertEquals("southeastasia", BengaliCloudVoiceSettings.sanitizeRegion(" SoutheastAsia "))
        assertEquals("", BengaliCloudVoiceSettings.sanitizeRegion("https://evil.example/foo"))
        assertEquals("", BengaliCloudVoiceSettings.sanitizeRegion("eastus;drop"))

        val voiceIds = com.example.data.local.prefs.BengaliCloudVoiceOption.VERIFIED_BN_BD_VOICES
            .map { it.shortName }
        assertTrue(voiceIds.contains("bn-BD-NabanitaNeural"))
        assertTrue(voiceIds.contains("bn-BD-PradeepNeural"))
        assertTrue(voiceIds.contains("bn-IN-TanishaaNeural"))
        assertTrue(voiceIds.contains("bn-IN-BashkarNeural"))

        val bnInSsml = AzureCloudBengaliVoiceProvider.buildSsml(
            voiceName = "bn-IN-TanishaaNeural",
            text = "বিসমিল্লাহ",
            speed = 1.0f,
        )
        assertTrue(bnInSsml.contains("xml:lang='bn-IN'"))
        assertTrue(bnInSsml.contains("name='bn-IN-TanishaaNeural'"))
        assertTrue(ssml.contains("xml:lang='bn-BD'"))
    }

    @Test
    fun ayahPlaybackController_skipsUnverifiedRealAudioToCloudOrDeviceOrNone() {
        val unverifiedRealToCloud = AyahPlaybackController.decideBengaliSource(
            realAudioUrlForAyah = "https://example.com/fake.mp3",
            hasBengaliText = true,
            bengaliTtsAvailable = true,
            cloudVoiceAvailable = true,
            realAudioVerified = false,
        )
        assertEquals(BengaliVoiceKind.CLOUD_TTS, unverifiedRealToCloud.voiceKind)
        assertEquals(DuaAudioType.AI_TTS, unverifiedRealToCloud.audioType)

        val unverifiedRealToDevice = AyahPlaybackController.decideBengaliSource(
            realAudioUrlForAyah = "https://example.com/fake.mp3",
            hasBengaliText = true,
            bengaliTtsAvailable = true,
            cloudVoiceAvailable = false,
            realAudioVerified = false,
        )
        assertEquals(BengaliVoiceKind.DEVICE_TTS, unverifiedRealToDevice.voiceKind)

        val unverifiedRealToNone = AyahPlaybackController.decideBengaliSource(
            realAudioUrlForAyah = "https://example.com/fake.mp3",
            hasBengaliText = true,
            bengaliTtsAvailable = false,
            cloudVoiceAvailable = false,
            realAudioVerified = false,
        )
        assertEquals(BengaliVoiceKind.NONE, unverifiedRealToNone.voiceKind)
        assertEquals(DuaAudioType.NONE, unverifiedRealToNone.audioType)
    }

    private fun fakeProvider(
        kind: BengaliVoiceKind,
        id: String,
        unavailableReason: String = "উপলব্ধ নয়",
        resolver: suspend (Int, Int, String, Float) -> BengaliVoiceAudioResult?,
    ): BengaliVoiceProvider = object : BengaliVoiceProvider {
        override val kind: BengaliVoiceKind = kind
        override val providerId: String = id
        override suspend fun audioFor(surah: Int, ayah: Int, text: String, speed: Float): BengaliVoiceAudioResult? =
            resolver(surah, ayah, text, speed)
        override suspend fun checkAvailabilityReason(): String = unavailableReason
    }
}
