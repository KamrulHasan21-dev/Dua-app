package com.example

import com.example.data.local.db.VerifiedSeedDuas
import com.example.data.remote.AiApiConfig
import com.example.data.remote.AiConnectionTestResult
import com.example.data.remote.AiSelectionResponse
import com.example.data.remote.AiTranslationResponse
import com.example.data.remote.OpenAiCompatibleProvider
import com.example.data.remote.TranslationTargetLanguage
import com.example.domain.model.ContextTimeSlot
import com.example.domain.model.RecommendationContext
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class OpenAiCompatibleProviderTest {

    @Test
    fun `validates base url schemes and rejects non-https remote urls`() {
        val provider = OpenAiCompatibleProvider()
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            provider.validateAndBuildChatEndpoint("https://api.openai.com/v1/"),
        )
        assertEquals(
            "http://localhost:11434/v1/chat/completions",
            provider.validateAndBuildChatEndpoint("http://localhost:11434/v1"),
        )
        assertNull(provider.validateAndBuildChatEndpoint("http://insecure.example.com/v1"))
        assertNull(provider.validateAndBuildChatEndpoint("not-a-url"))

        // Gemini OpenAI-compatible URL normalization
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
            provider.validateAndBuildChatEndpoint("https://generativelanguage.googleapis.com/v1beta"),
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
            provider.validateAndBuildChatEndpoint("https://generativelanguage.googleapis.com/v1beta/"),
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
            provider.validateAndBuildChatEndpoint("https://generativelanguage.googleapis.com/v1"),
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
            provider.validateAndBuildChatEndpoint("https://generativelanguage.googleapis.com"),
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
            provider.validateAndBuildChatEndpoint("https://generativelanguage.googleapis.com/v1beta/openai/"),
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
            provider.validateAndBuildChatEndpoint("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-lite:generateContent"),
        )
        assertEquals("gemini-2.5-flash-lite", OpenAiCompatibleProvider.normalizeModelName("models/gemini-2.5-flash-lite"))
    }

    @Test
    fun `extracts and redacts api key from http error bodies`() = runTest {
        val fakeClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                assertEquals(
                    "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
                    url,
                )
                val body = """[{"error":{"code":404,"message":"Model not found for key AIzaSySecretKey12345"}}]"""
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(404)
                    .message("Not Found")
                    .body(body.toResponseBody())
                    .build()
            }
            .build()

        val provider = OpenAiCompatibleProvider(client = fakeClient)
        val res = provider.testConnection(
            AiApiConfig(
                protocol = "OpenAI-Compatible",
                baseUrl = "https://generativelanguage.googleapis.com/v1beta",
                apiKey = "AIzaSySecretKey12345",
                modelName = "models/gemini-2.5-flash-lite",
            ),
        )
        assertTrue(res is AiConnectionTestResult.Failure)
        val msg = (res as AiConnectionTestResult.Failure).userSafeMessage
        assertTrue(msg.contains("HTTP 404"))
        assertTrue(!msg.contains("AIzaSySecretKey12345"))

        val redacted = provider.extractSafeErrorMessage(
            """{"error":{"message":"Bad key AIzaSySecretKey12345"}}""",
            "AIzaSySecretKey12345",
        )
        assertEquals("Bad key [REDACTED]", redacted)
    }

    @Test
    fun `rejects hallucinated dua id not present in verified database candidates`() = runTest {
        val fakeClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val json = """
                    {"choices":[{"message":{"role":"assistant","content":"{\"selectedDuaId\":\"invented_fake_999\",\"reason\":\"test\"}"}}]}
                """.trimIndent()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(json.toResponseBody())
                    .build()
            }
            .build()

        val provider = OpenAiCompatibleProvider(client = fakeClient)
        val ctx = RecommendationContext(10, Calendar.MONDAY, 1, ContextTimeSlot.MORNING, "", "", 22, 5)
        val res = provider.selectVerifiedDuaId(
            config = AiApiConfig("OpenAI-Compatible", "https://api.openai.com/v1", "sk-secret", "gpt-4o-mini"),
            context = ctx,
            candidates = VerifiedSeedDuas.INITIAL_VERIFIED_DUAS,
            topPreferredCategory = null,
        )
        assertTrue(res is AiSelectionResponse.Failed)
    }

    @Test
    fun `accepts valid verified dua id and testConnection succeeds without exposing key`() = runTest {
        val fakeClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val json = """
                    {"choices":[{"message":{"role":"assistant","content":"{\"selectedDuaId\":\"bukhari_6324_sleep\",\"reason\":\"রাতের দোয়া\"}"}}]}
                """.trimIndent()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(json.toResponseBody())
                    .build()
            }
            .build()

        val provider = OpenAiCompatibleProvider(client = fakeClient)
        val cfg = AiApiConfig("OpenAI-Compatible", "https://api.openai.com/v1", "sk-secret-key-1234", "gpt-4o-mini")
        val ctx = RecommendationContext(22, Calendar.MONDAY, 1, ContextTimeSlot.NIGHT, "", "", 22, 5)
        val res = provider.selectVerifiedDuaId(cfg, ctx, VerifiedSeedDuas.INITIAL_VERIFIED_DUAS, null)
        assertTrue(res is AiSelectionResponse.Selected)
        assertEquals("bukhari_6324_sleep", (res as AiSelectionResponse.Selected).duaId)

        val testRes = provider.testConnection(cfg)
        assertTrue(testRes is AiConnectionTestResult.Success)
        assertTrue(!(testRes as AiConnectionTestResult.Success).message.contains("sk-secret-key-1234"))
    }

    @Test
    fun `translateDua parses structured translation response and rejects empty or malformed payloads`() = runTest {
        val okClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val json = """
                    {"choices":[{"message":{"role":"assistant","content":"{\"translation\":\"হে আল্লাহ, আমাকে সঠিক পথ দেখান এবং অবিচল রাখুন\"}"}}]}
                """.trimIndent()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(json.toResponseBody())
                    .build()
            }
            .build()
        val cfg = AiApiConfig("OpenAI-Compatible", "https://api.openai.com/v1", "sk-key", "gpt-4o-mini")
        val dua = VerifiedSeedDuas.INITIAL_VERIFIED_DUAS.first()

        val successRes = OpenAiCompatibleProvider(client = okClient).translateDua(
            config = cfg,
            dua = dua,
            targetLanguage = TranslationTargetLanguage.BENGALI,
        )
        assertTrue(successRes is AiTranslationResponse.Success)
        assertEquals(
            "হে আল্লাহ, আমাকে সঠিক পথ দেখান এবং অবিচল রাখুন",
            (successRes as AiTranslationResponse.Success).translatedText,
        )

        val badClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val json = """{"choices":[{"message":{"role":"assistant","content":"{\"translation\":\"   \"}"}}]}"""
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(json.toResponseBody())
                    .build()
            }
            .build()
        val failRes = OpenAiCompatibleProvider(client = badClient).translateDua(
            config = cfg,
            dua = dua,
            targetLanguage = TranslationTargetLanguage.ENGLISH,
        )
        assertTrue(failRes is AiTranslationResponse.Failure)
    }

    @Test
    fun `chatWithAgent uses Gemini Google Search grounding with header key and returns verified web sources`() = runTest {
        var capturedUrl = ""
        var capturedHeaderKey = ""
        var capturedBody = ""

        val groundingClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                capturedUrl = chain.request().url.toString()
                capturedHeaderKey = chain.request().header("x-goog-api-key").orEmpty()
                val buf = okio.Buffer()
                chain.request().body?.writeTo(buf)
                capturedBody = buf.readUtf8()
                val json = """
                    {
                      "candidates": [
                        {
                          "content": {
                            "parts": [
                              { "text": "পড়া শুরুর আগে রাব্বি যিদনি ইলমা (সূরা ত্বাহা ২০:১১৪) পড়া উত্তম - ummah_126।" }
                            ]
                          },
                          "groundingMetadata": {
                            "webSearchQueries": ["পড়া শুরুর আগের দোয়া"],
                            "groundingChunks": [
                              { "web": { "uri": "https://quran.com/20/114", "title": "Surah Taha 20:114" } },
                              { "web": { "uri": "javascript:alert(1)", "title": "Bad Link" } }
                            ]
                          }
                        }
                      ]
                    }
                """.trimIndent()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(json.toResponseBody())
                    .build()
            }
            .build()

        val provider = OpenAiCompatibleProvider(client = groundingClient)
        val res = provider.chatWithAgent(
            config = AiApiConfig(
                protocol = "OpenAI-Compatible",
                baseUrl = OpenAiCompatibleProvider.GEMINI_OPENAI_BASE_URL,
                apiKey = "AIzaSyTestHeaderKey999",
                modelName = "models/gemini-2.5-flash",
            ),
            historyLast12 = listOf(
                com.example.data.remote.AiChatHistoryMessage(role = "user", content = "pora suror ager Dua"),
            ),
            userMemoryLines = emptyList(),
            settingsSnapshot = "",
            catalogSummaryLines = listOf("ummah_126|Dua Upon Completing the Quran|Completing Quran|quran|khatam"),
            enableWebSearch = true,
        )

        assertTrue(res is com.example.data.remote.AiChatAgentResponse.Success)
        val ok = res as com.example.data.remote.AiChatAgentResponse.Success
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent",
            capturedUrl,
        )
        assertTrue(!capturedUrl.contains("AIzaSyTestHeaderKey999"))
        assertEquals("AIzaSyTestHeaderKey999", capturedHeaderKey)
        assertTrue(capturedBody.contains("google_search"))
        assertTrue(ok.usedWebSearch)
        assertEquals(1, ok.webSources.size)
        assertEquals("https://quran.com/20/114", ok.webSources.first().url)
        assertTrue(!ok.reply.contains("ummah_126"))
        assertTrue(ok.reply.contains("রাব্বি যিদনি ইলমা"))
    }

    @Test
    fun `parseChatAgentContent rescues plain text and truncated JSON and strips leaked ids`() {
        val provider = OpenAiCompatibleProvider()

        val plainRes = provider.parseChatAgentContent(
            "পড়া শুরুর দোয়া: রাব্বি যিদনি ইলমা (ummah_126)",
        )
        assertTrue(plainRes is com.example.data.remote.AiChatAgentResponse.Success)
        val plainOk = plainRes as com.example.data.remote.AiChatAgentResponse.Success
        assertTrue(plainOk.reply.contains("রাব্বি যিদনি ইলমা"))
        assertTrue(!plainOk.reply.contains("ummah_126"))

        val truncatedRes = provider.parseChatAgentContent(
            """{"reply":"পড়া শুরুর আগে পড়ুন: রাব্বি যিদনি ইলমা।","actions":[{"name":"pi""",
        )
        assertTrue(truncatedRes is com.example.data.remote.AiChatAgentResponse.Success)
        assertEquals(
            "পড়া শুরুর আগে পড়ুন: রাব্বি যিদনি ইলমা।",
            (truncatedRes as com.example.data.remote.AiChatAgentResponse.Success).reply,
        )

        assertTrue(OpenAiCompatibleProvider.isLikelySettingsOrActionRequest("রিফ্রেশ ৩০ মিনিট"))
        assertTrue(!OpenAiCompatibleProvider.isLikelySettingsOrActionRequest("pora suror ager Dua"))
        assertTrue(!OpenAiCompatibleProvider.isLikelySettingsOrActionRequest("পড়া শুরুর আগের দোয়া"))

        val expanded = com.example.domain.recommendation.AiCatalogIndexBuilder.expandTokens(setOf("pora", "suror"))
        assertTrue(expanded.contains("knowledge"))
        assertTrue(expanded.contains("study"))
        assertTrue(expanded.contains("before"))

        val durudExpanded = com.example.domain.recommendation.AiCatalogIndexBuilder.expandTokens(setOf("durud"))
        assertTrue(durudExpanded.contains("salawat"))
        assertTrue(durudExpanded.contains("দরুদ"))
    }

    @Test
    fun `handles null message content, classifies timeout and json errors honestly, and fails fast on Gemini 401`() = runTest {
        val nullContentClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val json = """{"choices":[{"message":{"role":"assistant","content":null},"finish_reason":"length"}]}"""
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(json.toResponseBody())
                    .build()
            }
            .build()

        val provider = OpenAiCompatibleProvider(client = nullContentClient)
        val cfg = AiApiConfig("OpenAI-Compatible", "https://api.openai.com/v1", "sk-test", "gpt-4o-mini")
        val res = provider.searchDuasWithAi(
            config = cfg,
            query = "durud",
            catalogIndex = listOf(com.example.data.remote.AiCatalogIndexItem("d1", "দরুদ", "Durood", "Salawat", listOf("durud"))),
            userMemoryLines = emptyList(),
        )
        assertTrue(res is com.example.data.remote.AiSearchResponse.Failure)
        assertTrue((res as com.example.data.remote.AiSearchResponse.Failure).userSafeMessage.contains("অসম্পূর্ণ"))

        assertTrue(
            provider.classifyExceptionMessage(java.net.SocketTimeoutException("timeout"), "AI সার্চ").contains("টাইমআউট"),
        )
        assertTrue(
            provider.classifyExceptionMessage(com.squareup.moshi.JsonDataException("bad"), "AI চ্যাট").contains("ফরম্যাট"),
        )
        assertTrue(
            provider.classifyExceptionMessage(java.net.UnknownHostException("offline"), "AI চ্যাট").contains("DNS"),
        )

        var callCount = 0
        val authFailClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                callCount++
                val body = """{"error":{"message":"API key not valid"}}"""
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(401)
                    .message("Unauthorized")
                    .body(body.toResponseBody())
                    .build()
            }
            .build()
        val geminiRes = OpenAiCompatibleProvider(client = authFailClient).chatWithAgent(
            config = AiApiConfig("OpenAI-Compatible", OpenAiCompatibleProvider.GEMINI_OPENAI_BASE_URL, "bad-key", "gemini-2.5-flash"),
            historyLast12 = listOf(com.example.data.remote.AiChatHistoryMessage(role = "user", content = "Hello")),
            userMemoryLines = emptyList(),
            settingsSnapshot = "",
            catalogSummaryLines = emptyList(),
            enableWebSearch = true,
        )
        assertTrue(geminiRes is com.example.data.remote.AiChatAgentResponse.Failure)
        assertTrue((geminiRes as com.example.data.remote.AiChatAgentResponse.Failure).userSafeMessage.contains("HTTP 401"))
        assertEquals(1, callCount)
    }
}
