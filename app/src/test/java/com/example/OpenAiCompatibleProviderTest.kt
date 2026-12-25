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
}
